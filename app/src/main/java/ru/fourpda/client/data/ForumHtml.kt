package ru.fourpda.client.data

import org.jsoup.nodes.Document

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
}
