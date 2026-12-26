package ru.fourpda.client.data

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Builds standard 4PDA forum search URLs; the forum performs the actual search. */
object ForumSearchUrl {
    fun detectScope(currentUrl: String): String = when {
        contextId(currentUrl, "topic") != null -> "topic"
        contextId(currentUrl, "forum") != null -> "forum"
        else -> "all"
    }

    fun contextId(currentUrl: String, scope: String): String? {
        val parameter = when (scope) {
            "topic" -> "showtopic"
            "forum" -> "showforum"
            else -> return null
        }
        return Regex("[?&]$parameter=(\\d+)", RegexOption.IGNORE_CASE)
            .find(currentUrl)?.groupValues?.get(1)
    }

    fun build(
        query: String,
        author: String = "",
        scope: String = "all",
        currentUrl: String = "",
        source: String = "all",
        result: String = "topics",
        sort: String = "rel"
    ): String {
        val term = query.trim()
        val user = author.trim()
        require(term.length >= 3 || user.length >= 3) {
            "Введите минимум три символа в запросе или имени автора"
        }
        require(scope in setOf("all", "topic", "forum")) { "Неизвестная область поиска" }
        require(source in setOf("all", "tit", "pst")) { "Неизвестный тип поиска" }
        require(result in setOf("topics", "posts")) { "Неизвестный тип результатов" }
        require(sort in setOf("rel", "dd")) { "Неизвестная сортировка" }

        val params = mutableListOf(
            "act=search",
            "result=$result",
            "sort=$sort",
            "source=$source",
            "query=${encode(term)}",
            "subforums=1",
            "noform=1",
            "st=0",
            "exclude_trash=0"
        )
        if (user.isNotBlank()) params += "username=${encode(user)}"

        when (scope) {
            "topic" -> {
                val id = contextId(currentUrl, "topic")
                    ?: throw IllegalArgumentException("Откройте тему, чтобы искать только в ней")
                params += "topics%5B%5D=$id"
            }
            "forum" -> {
                val id = contextId(currentUrl, "forum")
                    ?: throw IllegalArgumentException("Откройте раздел, чтобы искать только в нём")
                params += "forums%5B%5D=$id"
            }
        }
        return "https://4pda.to/forum/index.php?${params.joinToString("&")}"
    }

    fun forAllForums(query: String): String = build(query = query)

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}
