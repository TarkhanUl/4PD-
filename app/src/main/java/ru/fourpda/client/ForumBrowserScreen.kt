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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private fun isAllowedForumUrl(value: String): Boolean {
    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return false
    val host = uri.host?.lowercase() ?: return false
    return uri.scheme == "https" && (host == "4pda.to" || host.endsWith(".4pda.to"))
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ForumBrowserScreen(initialUrl: String, modifier: Modifier = Modifier) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var currentUrl by remember(initialUrl) { mutableStateOf(initialUrl) }

    BackHandler(enabled = webView?.canGoBack() == true) { webView?.goBack() }

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = { webView?.goBack() }, enabled = webView?.canGoBack() == true) { Text("Назад") }
            Button(onClick = { webView?.reload() }, enabled = webView != null) { Text("Обновить") }
            if (loading) CircularProgressIndicator()
        }
        pageError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(context).apply {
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
                            if (url != null && isAllowedForumUrl(url)) currentUrl = url
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            if (url != null && isAllowedForumUrl(url)) currentUrl = url
                        }
                        override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                            if (request?.isForMainFrame == true) {
                                loading = false
                                pageError = "Не удалось загрузить страницу: " + (error?.description ?: "ошибка сети")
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
                if (view.url != currentUrl && currentUrl != initialUrl && isAllowedForumUrl(currentUrl)) view.loadUrl(currentUrl)
            },
            onRelease = { view ->
                view.stopLoading()
                view.destroy()
                if (webView === view) webView = null
            }
        )
    }
}
