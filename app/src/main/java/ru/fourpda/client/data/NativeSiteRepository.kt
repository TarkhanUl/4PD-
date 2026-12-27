package ru.fourpda.client.data

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.safety.Safelist

data class NewsCard(
    val id: String,
    val title: String,
    val url: String,
    val imageUrl: String = "",
    val date: String = "",
    val author: String = "",
    val excerpt: String = ""
)

data class NewsArticleData(
    val title: String,
    val imageUrl: String,
    val date: String,
    val author: String,
    val contentHtml: String
)

data class ProfileRow(val label: String, val value: String)
data class ProfileContactData(val title: String, val url: String)
data class UserProfileData(
    val id: String,
    val nickname: String,
    val avatarUrl: String,
    val status: String,
    val group: String,
    val rows: List<ProfileRow>,
    val contacts: List<ProfileContactData>,
    val aboutHtml: String,
    val signatureHtml: String
)

data class QmsContactData(val id: String, val nickname: String, val avatarUrl: String, val unread: Int)
data class QmsThreadData(val id: String, val title: String, val count: Int, val unread: Int)
data class QmsMessageData(val id: String, val html: String, val date: String, val mine: Boolean)

object NativeSiteParser {
    private val safeHtml = Safelist.relaxed()
        .addTags("table", "thead", "tbody", "tfoot", "tr", "th", "td", "blockquote", "hr", "figure", "figcaption", "sub", "sup")
        .addAttributes("img", "src", "alt", "title", "width", "height")
        .addAttributes("td", "colspan", "rowspan")
        .addAttributes("th", "colspan", "rowspan")
        .addAttributes("a", "href", "title")
        .addProtocols("img", "src", "https", "http")
        .addProtocols("a", "href", "https", "http")

    fun news(document: Document): List<NewsCard> {
        val cards = document.select("article.post, article[class*=post], li[itemscope]")
        val parsed = cards.mapNotNull { card ->
            val link = card.selectFirst("h1 a, h2 a, h3 a, a[href*='?p='], a[href*='index.php?p='], a[itemprop=url]")
                ?: return@mapNotNull null
            val url = absolute(document, link.absUrl("href").ifBlank { link.attr("href") })
            if (!siteUrl(url)) return@mapNotNull null
            val titleNode = card.selectFirst("h1 a, h2 a, h3 a, [itemprop=headline], a[title]") ?: link
            val title = titleNode.attr("title").ifBlank { titleNode.text() }.clean()
            if (title.isBlank()) return@mapNotNull null
            val id = Regex("[?&]p=(\\d+)").find(url)?.groupValues?.get(1)
                ?: Regex("/(\\d+)(?:/|$)").find(url)?.groupValues?.get(1) ?: url
            val image = card.selectFirst("img[src], img[data-src]")
            NewsCard(
                id = id,
                title = title,
                url = url,
                imageUrl = image?.let { absolute(document, it.attr("src").ifBlank { it.attr("data-src") }) }.orEmpty(),
                date = firstText(card, "time", "em.date", ".date"),
                author = card.selectFirst("a[href*='showuser=']")?.text()?.clean().orEmpty(),
                excerpt = firstText(card, "[itemprop=description]", ".description", ".summary", ".excerpt")
            )
        }
        if (parsed.isNotEmpty()) return parsed.distinctBy { it.id }
        return document.select("article, .article-list > li, .news-list > li")
            .mapNotNull { card ->
                val link = card.selectFirst("a[href*='?p='], a[href*='index.php?p=']") ?: return@mapNotNull null
                val url = absolute(document, link.absUrl("href"))
                val title = link.attr("title").ifBlank { link.text() }.clean()
                if (!siteUrl(url) || title.isBlank()) null
                else NewsCard(Regex("[?&]p=(\\d+)").find(url)?.groupValues?.get(1) ?: url, title, url)
            }.distinctBy { it.id }
    }

    fun article(document: Document): NewsArticleData {
        val body = document.selectFirst("[itemprop=articleBody], .content-box, .article-content, .article-body, .post-content, article")
        return NewsArticleData(
            title = firstText(document, "h1", "[itemprop=headline]", ".article-title").ifBlank { document.title().clean() },
            imageUrl = document.selectFirst("meta[property=og:image]")?.attr("content")
                ?: document.selectFirst("article img[src]")?.absUrl("src").orEmpty(),
            date = firstText(document, "time", "em.date", ".date"),
            author = document.selectFirst("a[href*='showuser=']")?.text()?.clean().orEmpty(),
            contentHtml = body?.let { clean(it.html(), document.location()) }.orEmpty()
        )
    }

    fun profile(document: Document, url: String): UserProfileData {
        val id = Regex("[?&]showuser=(\\d+)").find(url)?.groupValues?.get(1).orEmpty()
        val root = document.selectFirst(".profile, #profile, .profile-content, .user-profile") ?: document.body()
        val nickname = firstText(root, "h1", ".maintitle", ".profile-title", ".user-name")
            .ifBlank { document.title().substringBefore(" - ").clean() }
        val avatar = root.selectFirst("img.avatar, .profile-avatar img, .user-avatar img, img[src*=avatar]")
            ?.let { absolute(document, it.absUrl("src").ifBlank { it.attr("data-src") }) }.orEmpty()
        val rows = root.select(".info-list li, .profile-info li, .profile-list li, .info-list .area, dl > div")
            .mapNotNull { row ->
                val label = firstText(row, ".title", ".label", "dt", "strong", "b")
                val value = firstText(row, ".area", ".value", "dd", "span:last-child")
                    .ifBlank { row.text().removePrefix(label).clean() }
                if (label.isBlank() || value.isBlank() || label == value) null else ProfileRow(label.trimEnd(' ', ':'), value)
            }.distinct()
        val contacts = root.select(".contacts a[href], .profile-contacts a[href], .profile-edit-links a[href], .info-list a[href]")
            .mapNotNull { link ->
                val title = link.text().clean()
                val target = absolute(document, link.absUrl("href").ifBlank { link.attr("href") })
                if (title.isBlank() || !httpsUrl(target)) null else ProfileContactData(title, target)
            }.distinctBy { it.url }
        val about = root.selectFirst("#div-custom-about, .div-custom-about, .profile-about, .about, .a-content")
            ?.let { clean(it.html(), document.location()) }.orEmpty()
        val signature = root.selectFirst(".signature, .profile-signature")
            ?.let { clean(it.html(), document.location()) }.orEmpty()
        return UserProfileData(
            id, nickname, avatar,
            firstText(root, ".profile-status", ".status", ".user-status"),
            firstText(root, ".user-group", ".group", ".member-title", ".group-name"),
            rows, contacts, about, signature
        )
    }

    fun qmsContacts(html: String, baseUrl: String): List<QmsContactData> {
        val doc = wrapped(html, baseUrl)
        return doc.select("a.list-group-item[data-member-id], a[data-member-id]").mapNotNull { item ->
            val id = item.attr("data-member-id").takeIf { it.matches(Regex("\\d+")) } ?: return@mapNotNull null
            val nick = item.selectFirst("img[title]")?.attr("title")?.clean()
                .orEmpty().ifBlank { firstText(item, ".nick", ".name", "strong", "b") }
                .ifBlank { item.text().clean() }
            if (nick.isBlank()) return@mapNotNull null
            QmsContactData(
                id, nick,
                item.selectFirst("img[src]")?.let { absolute(doc, it.absUrl("src")) }.orEmpty(),
                item.attr("data-unread-count").toIntOrNull() ?: 0
            )
        }.distinctBy { it.id }
    }

    fun qmsThreads(html: String, baseUrl: String): List<QmsThreadData> {
        val doc = wrapped(html, baseUrl)
        return doc.select("a.list-group-item[data-thread-id], a[data-thread-id]").mapNotNull { item ->
            val id = item.attr("data-thread-id").takeIf { it.matches(Regex("\\d+")) } ?: return@mapNotNull null
            val title = firstText(item, "strong", ".title", ".thread-title", ".name").ifBlank { item.text().clean() }
            if (title.isBlank()) return@mapNotNull null
            val numbers = Regex("(\\d+)(?:\\s*/\\s*(\\d+))?").find(item.text())
            QmsThreadData(id, title, numbers?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0,
                numbers?.groupValues?.getOrNull(2)?.toIntOrNull() ?: firstText(item, ".bage", ".badge").toIntOrNull() ?: 0)
        }.distinctBy { it.id }
    }

    fun qmsMessages(html: String, baseUrl: String): List<QmsMessageData> {
        val doc = wrapped(html, baseUrl)
        val nodes = doc.select(".list-group-item[data-message-id], .mess_container[data-mess-id]")
        return nodes.mapNotNull { item ->
            val id = item.attr("data-message-id").ifBlank { item.attr("data-mess-id") }
            if (id.isBlank()) return@mapNotNull null
            val body = item.selectFirst(".msg-content, .content, .message-content, .text") ?: item
            val bodyHtml = clean(body.html(), doc.location())
            if (Jsoup.parse(bodyHtml).text().isBlank()) return@mapNotNull null
            val classes = item.classNames().joinToString(" ").lowercase()
            QmsMessageData(
                id, bodyHtml, firstText(item, ".time span", ".time", ".date", "time"),
                classes.contains("our-message") || classes.contains("my-message") || classes.contains("outgoing")
            )
        }.distinctBy { it.id }
    }

    private fun wrapped(html: String, baseUrl: String): Document {
        val fragment = runCatching {
            val json = org.json.JSONObject(html)
            listOf("html", "content", "body", "data", "response")
                .firstNotNullOfOrNull { key -> json.optString(key).takeIf { it.contains("<") } }
        }.getOrNull()
        return Jsoup.parse(fragment ?: html, baseUrl)
    }

    private fun clean(html: String, baseUrl: String): String = Jsoup.clean(html, baseUrl, safeHtml).trim()
    private fun firstText(element: Element, vararg selectors: String): String =
        selectors.firstNotNullOfOrNull { element.selectFirst(it)?.text()?.clean()?.takeIf(String::isNotBlank) }.orEmpty()
    private fun absolute(doc: Document, value: String): String =
        if (value.isBlank()) "" else runCatching { java.net.URI(doc.location()).resolve(value).toString() }.getOrElse { value }
    private fun siteUrl(value: String): Boolean = runCatching {
        val uri = java.net.URI(value)
        uri.scheme.equals("https", true) && (uri.host.equals("4pda.to", true) || uri.host.endsWith(".4pda.to", true))
    }.getOrDefault(false)
    private fun httpsUrl(value: String): Boolean = runCatching { java.net.URI(value).scheme.equals("https", true) }.getOrDefault(false)
    private fun String.clean(): String = replace(Regex("\\s+"), " ").trim()
}

class NativeSiteRepository(private val http: ForumHttpClient) {
    fun loadNews(): List<NewsCard> = NativeSiteParser.news(http.getDocument("https://4pda.to/"))

    fun loadArticle(url: String): NewsArticleData {
        requireSiteUrl(url)
        return NativeSiteParser.article(http.getDocument(url))
    }

    fun loadProfile(url: String): UserProfileData {
        requireSiteUrl(url)
        require(Regex("[?&]showuser=\\d+").containsMatchIn(url)) { "Ссылка не ведёт на профиль" }
        return NativeSiteParser.profile(http.getDocument(url), url)
    }

    fun loadQmsContacts(): List<QmsContactData> {
        val url = "https://4pda.to/forum/index.php?act=qms-xhr&action=userlist"
        return NativeSiteParser.qmsContacts(http.getText(url, xhr = true), url)
    }

    fun loadQmsThreads(userId: String): List<QmsThreadData> {
        require(userId.matches(Regex("\\d+"))) { "Некорректный ID пользователя" }
        val url = "https://4pda.to/forum/index.php?act=qms&mid=" + userId + "&xhr=body"
        return NativeSiteParser.qmsThreads(http.getText(url, xhr = true), url)
    }

    fun loadQmsMessages(userId: String, threadId: String): List<QmsMessageData> {
        require(userId.matches(Regex("\\d+")) && threadId.matches(Regex("\\d+"))) { "Некорректный адрес диалога" }
        val url = "https://4pda.to/forum/index.php?act=qms&mid=" + userId + "&t=" + threadId + "&xhr=body"
        return NativeSiteParser.qmsMessages(http.getText(url, xhr = true), url)
    }

    fun sendQmsMessage(userId: String, threadId: String, text: String): List<QmsMessageData> {
        require(userId.matches(Regex("\\d+")) && threadId.matches(Regex("\\d+"))) { "Некорректный адрес диалога" }
        require(text.isNotBlank()) { "Введите текст сообщения" }
        val url = "https://4pda.to/forum/index.php"
        val result = http.postForm(url, mapOf(
            "act" to "qms-xhr", "action" to "send-message",
            "message" to text.trim(), "mid" to userId, "t" to threadId, "attaches" to ""
        ), xhr = true)
        return NativeSiteParser.qmsMessages(result, url)
    }

    private fun requireSiteUrl(value: String) {
        val uri = runCatching { java.net.URI(value) }.getOrNull() ?: error("Некорректная ссылка")
        require(uri.scheme.equals("https", true) && (uri.host.equals("4pda.to", true) || uri.host.endsWith(".4pda.to", true))) {
            "Разрешены только HTTPS-страницы официального сайта 4PDA"
        }
    }
}