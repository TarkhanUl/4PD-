package ru.fourpda.client.data

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

data class ForumSection(
    val id: String,
    val title: String,
    val url: String
)

data class ForumTopic(
    val id: String,
    val title: String,
    val url: String
)

data class ForumPost(
    val id: String,
    val author: String,
    val date: String,
    val content: String,
    val url: String
)

object ForumHtml {
    fun pageTitle(document: Document): String =
        document.title().ifBlank { "Форум 4PDA" }

    fun sections(document: Document): List<ForumSection> {
        return document.select("a[href*='showforum=']")
            .mapNotNull { link ->
                val href = link.absUrl("href")
                val title = link.text().trim()
                val id = Regex("[?&]showforum=(\\d+)").find(href)?.groupValues?.get(1)
                if (id.isNullOrBlank() || title.isBlank() || title == "+" || title == "»") {
                    null
                } else {
                    ForumSection(id, title, href)
                }
            }
            .filter { it.url.startsWith("https://4pda.to/") }
            .groupBy { it.id }
            .values
            .mapNotNull { matches -> matches.maxByOrNull { it.title.length } }
    }

    fun topics(document: Document): List<ForumTopic> {
        return document.select("a[href*='showtopic=']")
            .mapNotNull { link ->
                val href = link.absUrl("href")
                val title = link.text().replace(Regex("\\s+"), " ").trim()
                val id = Regex("[?&]showtopic=(\\d+)").find(href)?.groupValues?.get(1)
                val isNavigationLabel = title.isBlank() ||
                    title == "+" || title == "»" || title == "..." ||
                    title.matches(Regex("\\d+"))
                if (id.isNullOrBlank() || isNavigationLabel ||
                    !href.startsWith("https://4pda.to/")) {
                    null
                } else {
                    ForumTopic(id, title, href)
                }
            }
            .groupBy { it.id }
            .values
            .mapNotNull { matches -> matches.maxByOrNull { it.title.length } }
    }

    fun posts(document: Document): List<ForumPost> {
        val containers = document.select("div[id^=post_id_], .post_block")
            .distinctBy { it.id().ifBlank { it.outerHtml().hashCode().toString() } }

        return containers.mapNotNull { container ->
            val body = firstPresent(
                container,
                ".post_body", ".entry-content", ".postcolor", ".post-content"
            ) ?: return@mapNotNull null

            val id = container.id()
                .removePrefix("post_id_")
                .ifBlank {
                    container.selectFirst("a[href*='findpost'], a[href*='p=']")
                        ?.let { Regex("[?&]p=(\\d+)").find(it.absUrl("href"))?.groupValues?.get(1) }
                        .orEmpty()
                }
            val author = firstText(container, ".author", ".normalname", ".username", ".member_name")
                .ifBlank { "Пользователь" }
            val date = firstText(container, ".post_date", ".published", "time")
            val text = body.text().replace(Regex("\\s+"), " ").trim()
            if (text.isBlank()) null else ForumPost(
                id = id.ifBlank { container.hashCode().toString() },
                author = author,
                date = date,
                content = text,
                url = container.selectFirst("a[href*='findpost'], a[href*='p=']")
                    ?.absUrl("href").orEmpty()
            )
        }.distinctBy { it.id }
    }

    private fun firstPresent(element: Element, vararg selectors: String): Element? =
        selectors.firstNotNullOfOrNull { selector -> element.selectFirst(selector) }

    private fun firstText(element: Element, vararg selectors: String): String =
        selectors.firstNotNullOfOrNull { selector ->
            element.selectFirst(selector)?.text()?.trim()?.takeIf { it.isNotBlank() }
        }.orEmpty()
}
