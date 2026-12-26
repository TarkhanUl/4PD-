package ru.fourpda.client.data

import org.jsoup.Jsoup

object ForumHtml {
    fun pageTitle(html: String): String =
        Jsoup.parse(html).title().ifBlank { "4PDA" }
}
