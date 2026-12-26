package ru.fourpda.client.data

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.safety.Safelist

data class ForumSection(val id: String, val title: String, val url: String)
data class ForumTopic(val id: String, val title: String, val url: String)
data class ForumPost(
    val id: String,
    val author: String,
    val date: String,
    val contentHtml: String,
    val url: String
)

object ForumHtml {
    private val postSafelist = Safelist.relaxed()
        .addTags("table", "thead", "tbody", "tfoot", "tr", "th", "td", "blockquote", "hr")
        .addAttributes("img", "src", "alt", "title", "width", "height")
        .addAttributes("td", "colspan", "rowspan")
        .addAttributes("th", "colspan", "rowspan")
        .addAttributes("table", "border", "cellpadding", "cellspacing")
        .addProtocols("img", "src", "https", "http")
        .addProtocols("a", "href", "https", "http")

    fun pageTitle(document: Document): String =
        document.title().ifBlank { "Форум 4PDA" }

    fun sections(document: Document): List<ForumSection> =
        document.select("a[href*='showforum=']")
            .mapNotNull { link ->
                val href = link.absUrl("href")
                val title = link.text().trim()
                val id = Regex("[?&]showforum=(\\d+)").find(href)?.groupValues?.get(1)
                if (id.isNullOrBlank() || title.isBlank() || title == "+" || title == "»") null
                else ForumSection(id, title, href)
            }
            .filter { it.url.startsWith("https://4pda.to/") }
            .groupBy { it.id }
            .values
            .mapNotNull { it.maxByOrNull { section -> section.title.length } }

    fun topics(document: Document): List<ForumTopic> =
        document.select("a[href*='showtopic=']")
            .mapNotNull { link ->
                val href = link.absUrl("href")
                val title = link.text().replace(Regex("\\s+"), " ").trim()
                val id = Regex("[?&]showtopic=(\\d+)").find(href)?.groupValues?.get(1)
                val navigation = title.isBlank() || title in setOf("+", "»", "...")
                    || title.matches(Regex("\\d+"))
                if (id.isNullOrBlank() || navigation || !href.startsWith("https://4pda.to/")) null
                else ForumTopic(id, title, href)
            }
            .groupBy { it.id }
            .values
            .mapNotNull { it.maxByOrNull { topic -> topic.title.length } }

    /**
     * Supports both legacy IP.Board markup and the newer 4PDA post layout.
     * In current 4PDA styles post containers use ".post"; ".post-block" is
     * also supported as a body wrapper, not assumed to be the whole post.
     */
    fun posts(document: Document): List<ForumPost> {
        val containers = document.select("div[id^=post_id_], .post_block, div.post")
            .distinctBy { element ->
                element.id().ifBlank {
                    element.selectFirst("[id^=post-member-]")?.id()
                        ?: element.outerHtml().hashCode().toString()
                }
            }

        return containers.mapNotNull { candidate ->
            val container = generateSequence(candidate as Element?) { it.parent() }
                .take(4)
                .firstOrNull { root ->
                    firstPresent(
                        root,
                        ".post_body", ".post-body", ".entry-content", ".postcolor",
                        ".post-content", ".post-content-body", ".block-body"
                    ) != null || root.hasClass("post")
                } ?: candidate

            val body = firstPresent(
                container,
                ".post_body", ".post-body", ".entry-content", ".postcolor",
                ".post-content", ".post-content-body", ".block-body"
            ) ?: container.takeIf { it.hasClass("post") }
                ?: return@mapNotNull null

            val memberMarker = container.selectFirst("[id^=post-member-]")
                ?: candidate.selectFirst("[id^=post-member-]")
            val markerId = memberMarker?.id()?.removePrefix("post-member-")
            val id = container.id().removePrefix("post_id_").takeIf { it != container.id() && it.isNotBlank() }
                ?: markerId?.takeIf { it.isNotBlank() }
                ?: container.selectFirst("a[href*='findpost'], a[href*='&p='], a[href*='?p=']")
                    ?.let { Regex("[?&]p=(\\d+)").find(it.absUrl("href"))?.groupValues?.get(1) }
                    .orEmpty()

            val author = firstText(
                container, ".author", ".normalname", ".username", ".member_name",
                ".post-author", ".post-author-name", "[id^=post-member-] a"
            ).ifBlank { "Пользователь" }
            val date = firstText(container, ".post_date", ".post-date", ".published", "time")
            val safeHtml = Jsoup.clean(body.html(), document.baseUri(), postSafelist).trim()
            if (Jsoup.parse(safeHtml).text().isBlank()) null else ForumPost(
                id = id.ifBlank { container.hashCode().toString() },
                author = author,
                date = date,
                contentHtml = safeHtml,
                url = container.selectFirst("a[href*='findpost'], a[href*='&p='], a[href*='?p=']")
                    ?.absUrl("href").orEmpty()
            )
        }.distinctBy { it.id }
    }

    private fun firstPresent(element: Element, vararg selectors: String): Element? =
        selectors.firstNotNullOfOrNull { element.selectFirst(it) }

    private fun firstText(element: Element, vararg selectors: String): String =
        selectors.firstNotNullOfOrNull { selector ->
            element.selectFirst(selector)?.text()?.trim()?.takeIf { it.isNotBlank() }
        }.orEmpty()
}
