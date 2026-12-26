package ru.fourpda.client

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.net.http.SslError
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import ru.fourpda.client.data.ForumHtml
import ru.fourpda.client.data.ForumPost
import ru.fourpda.client.data.ForumSection
import ru.fourpda.client.data.ForumTopic

private fun isAllowedForumUrl(value: String): Boolean {
    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return false
    val host = uri.host?.lowercase() ?: return false
    return uri.scheme == "https" && (host == "4pda.to" || host.endsWith(".4pda.to"))
}

private data class ParsedForumPage(
    val title: String,
    val sections: List<ForumSection> = emptyList(),
    val topics: List<ForumTopic> = emptyList(),
    val posts: List<ForumPost> = emptyList()
) {
    val hasContent: Boolean
        get() = sections.isNotEmpty() || topics.isNotEmpty() || posts.isNotEmpty()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ForumBrowserScreen(initialUrl: String, modifier: Modifier = Modifier, active: Boolean = true, onUrlChanged: (String) -> Unit = {}, onUserProfileFound: (String) -> Unit = {}) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var parsingPage by remember { mutableStateOf(false) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var currentUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var parsedPage by remember { mutableStateOf<ParsedForumPage?>(null) }
    var showWebsite by remember { mutableStateOf(false) }
    var diagnosticReport by remember { mutableStateOf<String?>(null) }
    var diagnosticsExpanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val currentOnUserProfileFound = rememberUpdatedState(onUserProfileFound)

    fun parseCurrentPage(view: WebView, attempt: Int = 0) {
        val pageUrl = view.url ?: currentUrl
        if (!isAllowedForumUrl(pageUrl)) return
        parsingPage = true
        view.evaluateJavascript("""(function(){
 const d=document, q=s=>d.querySelectorAll(s).length;
 const postBodyParents=Array.from(d.querySelectorAll(".post_body")).slice(0,3).map(e=>{let a=[],n=e;for(let i=0;n&&i<5;i++,n=n.parentElement){a.push(n.tagName.toLowerCase()+"#"+(n.id||"")+"."+String(n.className||"").trim().replace(/\\s+/g,"."));}return a.join(" <- ");}).join(" || ");
 const profileLinks=Array.from(d.querySelectorAll("a[href*='showuser=']"));
 const userProfileLink=profileLinks.find(a=>!a.closest(".post_container,.post_body,.post_header") && a.closest("header,nav,#header,#user_panel,.user_panel,.userbar,.user_bar,#userlinks,.userlinks,.ipsUserNav,[id*='user'],[class*='user'],[id*='menu'],[class*='menu']"))
   || profileLinks.find(a=>!a.closest(".post_container,.post_body,.post_header") && (a.textContent||"").trim().length>0);
 const currentUserProfileUrl=userProfileLink ? new URL(userProfileLink.getAttribute("href"),location.href).href : "";
 // Diagnostics intentionally collect structure only, never message text, form values, or cookies.
 const bodyStructure=Array.from(d.body?.children||[]).slice(0,16).map(e=>e.tagName.toLowerCase()+"#"+(e.id||"")+"."+String(e.className||"").trim().replace(/\\s+/g,".")+"["+e.children.length+"]").join(" | ");
 const classCounts=new Map();
 Array.from(d.body?.querySelectorAll("*")||[]).forEach(e=>String(e.className||"").split(/\\s+/).filter(Boolean).forEach(c=>classCounts.set(c,(classCounts.get(c)||0)+1)));
 const classSummary=Array.from(classCounts.entries()).filter(x=>x[1]>=2).sort((a,b)=>b[1]-a[1]).slice(0,28).map(x=>x[0]+":"+x[1]).join(", ");
 return JSON.stringify({currentUserProfileUrl,profileLinkCount:q("a[href*='showuser=']").length,qmsLinkCount:q("a[href*=qms]").length,formCount:q("form"),inputCount:q("input"),bodyStructure,classSummary,newsArticle:q("article"),newsLike:q("[class*='news'],[id*='news']"),qmsLike:q("[class*='qms'],[id*='qms'],[class*='message'],[id*='message']"),profileLike:q("[class*='profile'],[id*='profile'],[class*='user'],[id*='user']"),html:d.documentElement?d.documentElement.outerHTML:"",url:location.href,title:d.title,readyState:d.readyState,htmlLength:d.documentElement?.outerHTML?.length||0,textLength:d.body?.innerText?.length||0,bodyId:d.body?.id||"",topic:q("body#topic"),postContainer:q(".post_container"),postContainerWithId:q(".post_container[data-post-id]"),postBody:q(".post_body"),legacyPostId:q("div[id^='post_id_']"),postBlock:q(".post_block"),divPost:q("div.post"),postBodyParents});
})()""") { encoded ->
            if (encoded.isNullOrBlank() || encoded == "null") {
                if (attempt < 3) {
                    view.postDelayed({ if (view.url == pageUrl) parseCurrentPage(view, attempt + 1) }, 700L)
                } else {
                    parsedPage = null
                    parsingPage = false
                    showWebsite = true
                }
                return@evaluateJavascript
            }
            val payload = runCatching { JSONObject(JSONArray("[$encoded]").getString(0)) }.getOrNull()
            val discoveredProfile = payload?.optString("currentUserProfileUrl").orEmpty()
            if (discoveredProfile.isNotBlank() && isAllowedForumUrl(discoveredProfile) && discoveredProfile.contains("showuser=")) {
                currentOnUserProfileFound.value(discoveredProfile)
            }
            val html = payload?.optString("html")
            if (html.isNullOrBlank()) {
                if (attempt < 3) {
                    view.postDelayed({ if (view.url == pageUrl) parseCurrentPage(view, attempt + 1) }, 700L)
                } else {
                    parsedPage = null
                    parsingPage = false
                    showWebsite = true
                }
                return@evaluateJavascript
            }
            scope.launch {
                val result = withContext(Dispatchers.Default) {
                    runCatching {
                        val document = Jsoup.parse(html, pageUrl)
                        val topicPage = pageUrl.contains("showtopic=")
                        val sectionPage = pageUrl.contains("showforum=")
                        val pageUri = Uri.parse(pageUrl)
                        val route = pageUri.path.orEmpty()
                        val queryNames = pageUri.queryParameterNames
                        val forumHomePage = route == "/forum/index.php" &&
                            queryNames.none { it in setOf("act", "showforum", "showtopic", "showuser") }
                        val searchPage = pageUrl.contains("act=search")
                        val postSearch = searchPage && Regex("[?&]result=posts", RegexOption.IGNORE_CASE).containsMatchIn(pageUrl)
                        ParsedForumPage(
                            title = ForumHtml.pageTitle(document),
                            // Only the forum home may turn global navigation links into section cards.
                            // News, QMS and profile pages must remain their own pages, not show forum navigation.
                            sections = if (forumHomePage && !sectionPage && !topicPage && !searchPage) ForumHtml.sections(document) else emptyList(),
                            topics = when {
                                sectionPage -> ForumHtml.topics(document)
                                searchPage && !postSearch -> ForumHtml.searchTopics(document)
                                else -> emptyList()
                            },
                            posts = when {
                                topicPage -> ForumHtml.posts(document)
                                postSearch -> ForumHtml.searchPosts(document)
                                else -> emptyList()
                            }
                        )
                    }.getOrNull()
                }
                val nativePage = result?.takeIf { it.hasContent }
                diagnosticReport = if (nativePage == null) listOf("URL: " + (payload?.optString("url") ?: pageUrl), "Заголовок: " + (payload?.optString("title") ?: ""), "Ссылка на профиль: " + (payload?.optString("currentUserProfileUrl") ?: ""), "Ссылок showuser: " + (payload?.optInt("profileLinkCount") ?: -1), "Ссылок QMS: " + (payload?.optInt("qmsLinkCount") ?: -1), "Форм: " + (payload?.optInt("formCount") ?: -1), "Полей ввода (без значений): " + (payload?.optInt("inputCount") ?: -1), "readyState: " + (payload?.optString("readyState") ?: ""), "HTML: " + (payload?.optInt("htmlLength") ?: html.length), "Текст: " + (payload?.optInt("textLength") ?: -1), "body id: " + (payload?.optString("bodyId") ?: ""), "body#topic: " + (payload?.optInt("topic") ?: -1), ".post_container: " + (payload?.optInt("postContainer") ?: -1), ".post_container[data-post-id]: " + (payload?.optInt("postContainerWithId") ?: -1), ".post_body: " + (payload?.optInt("postBody") ?: -1), "div[id^=post_id_]: " + (payload?.optInt("legacyPostId") ?: -1), ".post_block: " + (payload?.optInt("postBlock") ?: -1), "div.post: " + (payload?.optInt("divPost") ?: -1), "Родители .post_body: " + (payload?.optString("postBodyParents") ?: ""), "Структура body: " + (payload?.optString("bodyStructure") ?: ""), "Повторяющиеся классы: " + (payload?.optString("classSummary") ?: ""), "Элементы article: " + (payload?.optInt("newsArticle") ?: -1), "News-похожие блоки: " + (payload?.optInt("newsLike") ?: -1), "QMS/message-похожие блоки: " + (payload?.optInt("qmsLike") ?: -1), "Profile/user-похожие блоки: " + (payload?.optInt("profileLike") ?: -1)).joinToString("\\n") else null
                if (nativePage == null && attempt < 3 && view.url == pageUrl) {
                    view.postDelayed({ if (view.url == pageUrl) parseCurrentPage(view, attempt + 1) }, 700L)
                } else {
                    parsedPage = nativePage
                    showWebsite = nativePage == null
                    parsingPage = false
                }
            }
        }
    }

    BackHandler(enabled = active && webView?.canGoBack() == true) {
        webView?.goBack()
        parsedPage = null
        loading = true
    }

    Box(modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize().then(
                if (!showWebsite && pageError == null && (loading || parsingPage || parsedPage != null)) {
                    Modifier.alpha(0f)
                } else {
                    Modifier
                }
            ),
            factory = { context ->
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(context).apply {
                    CookieManager.getInstance().setAcceptCookie(true)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    settings.setGeolocationEnabled(false)
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.safeBrowsingEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val target = request?.url?.toString() ?: return true
                            return !isAllowedForumUrl(target)
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            loading = true
                            pageError = null
                            parsedPage = null
                            showWebsite = false
                            if (url != null && isAllowedForumUrl(url)) { currentUrl = url; onUrlChanged(url) }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            // Persist the shared 4PDA WebView session so QMS/profile
                            // remain signed in after switching tabs or restarting the app.
                            CookieManager.getInstance().flush()
                            loading = false
                            if (url != null && isAllowedForumUrl(url)) {
                                currentUrl = url
                                onUrlChanged(url)
                                view?.let(::parseCurrentPage)
                            }
                        }

                        override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                            if (request?.isForMainFrame == true) {
                                loading = false
                                pageError = "Не удалось загрузить страницу: " + (error?.description ?: "ошибка сети")
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: android.webkit.WebResourceResponse?
                        ) {
                            if (request?.isForMainFrame == true && errorResponse != null) {
                                loading = false
                                pageError = "Сайт вернул HTTP ${errorResponse.statusCode}"
                            }
                        }

                        override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                            handler?.cancel()
                            loading = false
                            pageError = "Ошибка проверки сертификата HTTPS. Соединение остановлено."
                        }
                    }
                    webView = this
                    loadUrl(initialUrl)
                }
            },
            update = { view ->
                if (view.url != currentUrl && isAllowedForumUrl(currentUrl)) {
                    view.loadUrl(currentUrl)
                }
            },
            onRelease = { view ->
                CookieManager.getInstance().flush()
                view.stopLoading()
                view.destroy()
                if (webView === view) webView = null
            }
        )

        if (parsedPage != null && !showWebsite) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            parsedPage?.title ?: "Форум",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showWebsite = true }) { Text("Версия сайта") }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val page = parsedPage
                        if (page != null && page.sections.isNotEmpty()) {
                            items(page.sections, key = { "section-${it.id}" }) { section ->
                                ElevatedCard(
                                    onClick = {
                                        parsedPage = null
                                        loading = true
                                        webView?.loadUrl(section.url)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(section.title, style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                            }
                        }
                        if (page != null && page.topics.isNotEmpty()) {
                            items(page.topics, key = { "topic-${it.id}" }) { topic ->
                                ElevatedCard(
                                    onClick = {
                                        parsedPage = null
                                        loading = true
                                        webView?.loadUrl(topic.url)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(topic.title, Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                        if (page != null && page.posts.isNotEmpty()) {
                            items(page.posts, key = { "post-${it.id}" }) { post ->
                                ElevatedCard(Modifier.fillMaxWidth()) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (post.avatarUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = post.avatarUrl,
                                                    contentDescription = "Аватар " + post.author,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.size(40.dp).clip(CircleShape)
                                                )
                                            } else {
                                                Surface(
                                                    modifier = Modifier.size(40.dp),
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.secondaryContainer
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            post.author.trim().firstOrNull()?.uppercase() ?: "?",
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                                        )
                                                    }
                                                }
                                            }
                                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                                if (post.profileUrl.isNotBlank()) {
                                                    TextButton(
                                                        onClick = {
                                                            if (isAllowedForumUrl(post.profileUrl)) {
                                                                parsedPage = null
                                                                loading = true
                                                                webView?.loadUrl(post.profileUrl)
                                                            }
                                                        },
                                                        contentPadding = PaddingValues(0.dp)
                                                    ) {
                                                        Text(post.author, style = MaterialTheme.typography.titleMedium)
                                                    }
                                                } else {
                                                    Text(post.author, style = MaterialTheme.typography.titleMedium)
                                                }
                                                if (post.date.isNotBlank()) {
                                                    Text(
                                                        post.date,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                        ForumPostContent(
                                            html = post.contentHtml,
                                            onLinkClick = { target ->
                                                if (isAllowedForumUrl(target)) {
                                                    parsedPage = null
                                                    loading = true
                                                    webView?.loadUrl(target)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (!loading && pageError == null && parsedPage == null) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = MaterialTheme.shapes.medium,
                tonalElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Страница открыта в режиме сайта", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { webView?.let(::parseCurrentPage) }) { Text("Попробовать нативный вид") }
                }
            }
        }
        diagnosticReport?.let { report ->
            if (!loading && !parsingPage && parsedPage == null && pageError == null) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 6.dp
                ) {
                    if (diagnosticsExpanded) {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Диагностика", style = MaterialTheme.typography.titleSmall)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        clipboardManager.setText(AnnotatedString(report))
                                    }) {
                                        Text("Копировать лог")
                                    }
                                    TextButton(onClick = { diagnosticsExpanded = false }) {
                                        Text("Свернуть")
                                    }
                                }
                            }
                            Text(
                                report,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        TextButton(
                            onClick = { diagnosticsExpanded = true },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Text("Диагностика · развернуть")
                        }
                    }
                }
            }
        }

        if (loading || parsingPage) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
                Text(
                    if (parsingPage) "Подготавливаем нативный интерфейс…" else "Загрузка форума…",
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
        }
        pageError?.let {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                tonalElevation = 4.dp
            ) {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
            }
        }
    }
}
