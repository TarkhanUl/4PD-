package ru.fourpda.client.data

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Builds the public 4PDA forum search URL.
 * Search scope is the whole forum, including subforums.
 */
object ForumSearchUrl {
    fun forAllForums(query: String): String {
        val term = query.trim()
        require(term.length >= 3) { "Введите не менее трёх символов" }
        val encoded = URLEncoder.encode(term, StandardCharsets.UTF_8.name())
        return "forum/index.php?act=search&source=all&forums=all&subforums=1&query=$encoded"
    }
}
