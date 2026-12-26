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
    val url: String,
    val profileUrl: String = "",
    val avatarUrl: String = ""
)

object ForumHtml {
    private val postSafelist = Safelist.relaxed()
        .addTags("table", "thead", "tbody", "tfoot", "tr", "th", "td", "blockquote", "hr", "figure", "figcaption", "video", "audio", "source", "sub", "sup", "del", "ins", "details", "summary")
        .addAttributes("img", "src", "alt", "title", "width", "height")
        .addAttributes("video", "src", "controls", "poster", "width", "height")
        .addAttributes("audio", "src", "controls")
        .addAttributes("source", "src", "type")
        .addAttributes("td", "colspan", "rowspan")
        .addAttributes("th", "colspan", "rowspan")
        .addAttributes("table", "border", "cellpadding", "cellspacing")
        .addProtocols("img", "src", "https", "http")
        .addProtocols("video", "src", "https", "http")
        .addProtocols("video", "poster", "https", "http")
        .addProtocols("audio", "src", "https", "http")
        .addProtocols("source", "src", "https", "http")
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

    /**
     * Reads only real search-result cards. Unlike topics(), this never scans
     * navigation/sidebar links across the entire document.
     */
    fun searchTopics(document: Document): List<ForumTopic> {
        // SearchParser in 4PDA+ identifies topic hits by this exact result-row selector.
        val titleLinks = document.select("div.topic_title a[href*='showtopic=']")
        if (titleLinks.isNotEmpty()) {
            return titleLinks.mapNotNull { link -> topicFromLink(link) }.distinctBy { it.id }
        }

        // Also support the dedicated rendered search template used by 4PDA+.
        val renderedCards = document.select(".posts_list > .post_container[data-post-id][data-open-url]")
            .mapNotNull { card ->
                val titleLink = card.selectFirst(".post_title a") ?: return@mapNotNull null
                val title = titleLink.text().replace(Regex("\\s+"), " ").trim()
                val openUrl = resolveForumUrl(document, card.attr("data-open-url"))
                val titleUrl = titleLink.absUrl("href")
                val targetUrl = openUrl.ifBlank { titleUrl }
                val id = Regex("[?&]showtopic=(\\d+)", RegexOption.IGNORE_CASE)
                    .find(targetUrl)?.groupValues?.get(1)
                    ?: Regex("[?&]showtopic=(\\d+)", RegexOption.IGNORE_CASE)
                        .find(titleUrl)?.groupValues?.get(1)
                if (id.isNullOrBlank() || title.isBlank() || !isForumUrl(targetUrl)) null
                else ForumTopic(id, title, targetUrl)
            }
        if (renderedCards.isNotEmpty()) return renderedCards.distinctBy { it.id }

        val resultRoots = document.select(
            "#search-results, .search-results, .search_results, " +
                ".search-results-list, .search_results_table, .search-results-container"
        )
        return resultRoots.flatMap { root -> root.select("div.topic_title a[href*='showtopic=']").mapNotNull { topicFromLink(it) } }
            .distinctBy { it.id }
    }

    private fun topicFromLink(link: Element): ForumTopic? {
        val href = link.absUrl("href")
        val title = link.text().replace(Regex("\\s+"), " ").trim()
        val id = Regex("[?&]showtopic=(\\d+)", RegexOption.IGNORE_CASE)
            .find(href)?.groupValues?.get(1)
        if (id.isNullOrBlank() || title.isBlank() || !isForumUrl(href)) return null
        return ForumTopic(id, title, href)
    }

    /** Parses search-result post cards from the 4PDA+ template when available. */
    fun searchPosts(document: Document): List<ForumPost> {
        val cards = document.select(".posts_list > .post_container[data-post-id]")
        if (cards.isNotEmpty()) {
            return cards.mapNotNull { card ->
                val body = card.selectFirst(".post_body") ?: return@mapNotNull null
                val safeHtml = Jsoup.clean(body.html(), document.baseUri(), postSafelist).trim()
                if (Jsoup.parse(safeHtml).text().isBlank()) return@mapNotNull null
                val postId = card.attr("data-post-id").trim()
                ForumPost(
                    id = postId.ifBlank { card.hashCode().toString() },
                    author = firstText(card, ".nick b", ".nick", ".author", ".username")
                        .ifBlank { card.attr("data-nick").ifBlank { "Пользователь" } },
                    date = firstText(card, ".post_meta .date", ".date", "time"),
                    contentHtml = safeHtml,
                    url = resolveForumUrl(document, card.attr("data-open-url")),
                    profileUrl = safeForumLink(card, ".nick a[href*='showuser=']", ".post_header a[href*='showuser=']", "a[href*='showuser=']"),
                    avatarUrl = safeForumImage(card, ".post_header img.avatar", ".post_header .avatar img", ".post_header img[src]", ".post_header [data-src]", "img.avatar")
                )
            }.distinctBy { it.id }
        }
        return posts(document)
    }

    private fun extractTopics(root: Element): List<ForumTopic> =
        root.select("a[href*='showtopic=']").mapNotNull { link ->
            val href = link.absUrl("href")
            val title = link.text().replace(Regex("\\s+"), " ").trim()
            val id = Regex("[?&]showtopic=(\\d+)", RegexOption.IGNORE_CASE)
                .find(href)?.groupValues?.get(1)
            if (id.isNullOrBlank() || title.isBlank() || title in setOf("+", "»", "...")
                || title.matches(Regex("\\d+")) || !isForumUrl(href)) null
            else ForumTopic(id, title, href)
        }

    private fun resolveForumUrl(document: Document, value: String): String {
        if (value.isBlank() || value == "#") return ""
        return runCatching { java.net.URI(document.baseUri()).resolve(value).toString() }
            .getOrElse { value }
    }

    private fun isForumUrl(value: String): Boolean {
        val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme.equals("https", true) &&
            (host == "4pda.to" || host.endsWith(".4pda.to"))
    }

    fun topics(document: Document): List<ForumTopic> {
        // TopicsParser uses div.topic_title links for actual topic rows.
        val titleLinks = document.select("div.topic_title a[href*='showtopic=']")
        val candidates = if (titleLinks.isNotEmpty()) {
            titleLinks.mapNotNull { topicFromLink(it) }
        } else {
            document.select("a[href*='showtopic=']").mapNotNull { link ->
                val href = link.absUrl("href")
                val title = link.text().replace(Regex("\\s+"), " ").trim()
                val id = Regex("[?&]showtopic=(\\d+)").find(href)?.groupValues?.get(1)
                val navigation = title.isBlank() || title in setOf("+", "»", "...")
                    || title.matches(Regex("\\d+"))
                if (id.isNullOrBlank() || navigation || !isForumUrl(href)) null
                else ForumTopic(id, title, href)
            }
        }
        return candidates.groupBy { it.id }.values
            .mapNotNull { it.maxByOrNull { topic -> topic.title.length } }
    }

    /**
     * Supports both legacy IP.Board markup and the newer 4PDA post layout.
     * In current 4PDA styles post containers use ".post"; ".post-block" is
     * also supported as a body wrapper, not assumed to be the whole post.
     */
    fun posts(document: Document): List<ForumPost> {
        // Modern 4PDA topic pages have one .post_container[data-post-id] per reply.
        val modernContainers = document.select(
            "body#topic .post_container[data-post-id]:not(.topic_hat_entry):not(.top_hat_entry), " +
                ".post_container[data-post-id]:not(.topic_hat_entry):not(.top_hat_entry)"
        )
        if (modernContainers.isNotEmpty()) {
            val modernPosts = modernContainers.mapNotNull { container ->
                val body = container.selectFirst(".post_body") ?: return@mapNotNull null
                val safeHtml = Jsoup.clean(body.html(), document.baseUri(), postSafelist).trim()
                if (Jsoup.parse(safeHtml).text().isBlank()) return@mapNotNull null
                val id = container.attr("data-post-id").trim()
                val author = firstText(
                    container,
                    ".post_header .header_wrapper > .inf.nick",
                    ".post_header .inf.nick",
                    ".post_header .nick",
                    ".nick b",
                    ".nick",
                    ".author"
                ).ifBlank { "Пользователь" }
                val date = firstText(
                    container,
                    ".post_header .header_wrapper > .inf.post_meta > .date",
                    ".post_header .inf.post_meta > .date",
                    ".post_header .post_meta .date",
                    ".post_date",
                    ".date",
                    "time"
                )
                val url = container.selectFirst("a[href*=findpost], a[href*=&p=], a[href*=?p=]")
                    ?.absUrl("href").orEmpty()
                ForumPost(
                    id.ifBlank { container.hashCode().toString() }, author, date, safeHtml, url,
                    profileUrl = safeForumLink(container, ".post_header a[href*='showuser=']", ".nick a[href*='showuser=']", "a[href*='showuser=']"),
                    avatarUrl = safeForumImage(container, ".post_header img.avatar", ".post_header .avatar img", ".post_header img[src]", "img.avatar")
                )
            }.distinctBy { it.id }
            if (modernPosts.isNotEmpty()) return modernPosts
        }

        // Current 4PDA topic markup can expose each message body itself as
        // div.post_body#post-main-<id>, without any .post_container wrapper.
        // The immediate parent is the per-post metadata scope; the next ancestor
        // may wrap the entire topic, so do not search beyond the immediate parent.
        val standaloneBodies = document.select("div.post_body[id^=post-main-]")
        if (standaloneBodies.isNotEmpty()) {
            val parsedBodies = standaloneBodies.mapNotNull { body ->
                val id = body.id().removePrefix("post-main-").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val postRoot = body.parent() ?: body
                val safeHtml = Jsoup.clean(body.html(), document.baseUri(), postSafelist).trim()
                if (Jsoup.parse(safeHtml).text().isBlank()) return@mapNotNull null

                val author = firstText(
                    postRoot, ".post_header .inf.nick", ".post_header .nick",
                    ".nick b", ".nick", ".author", ".username", "[id^=post-member-] a"
                ).ifBlank { "Пользователь" }
                val date = firstText(
                    postRoot, ".post_header .post_meta .date", ".post_meta .date",
                    ".post_date", ".date", "time"
                )
                val url = postRoot.selectFirst(
                    "a[href*='findpost'], a[href*='&p='], a[href*='?p=']"
                )?.absUrl("href").orEmpty()

                ForumPost(
                    id, author, date, safeHtml, url,
                    profileUrl = safeForumLink(postRoot, ".post_header a[href*='showuser=']", ".nick a[href*='showuser=']", "a[href*='showuser=']"),
                    avatarUrl = safeForumImage(postRoot, ".post_header img.avatar", ".post_header .avatar img", ".post_header img[src]", "img.avatar")
                )
            }.distinctBy { it.id }
            if (parsedBodies.isNotEmpty()) return parsedBodies
        }

        // Some legacy topic pages contain modern wrapper elements but keep the actual
        // message body in the older IP.Board structure. Do not stop on an empty modern parse.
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
            val dataPostId = container.attr("data-post-id").takeIf { it.isNotBlank() }
            val id = container.id().removePrefix("post_id_").takeIf { it != container.id() && it.isNotBlank() }
                ?: dataPostId
                ?: markerId?.takeIf { it.isNotBlank() }
                ?: container.selectFirst("a[href*='findpost'], a[href*='&p='], a[href*='?p=']")
                    ?.let { Regex("[?&]p=(\\d+)").find(it.absUrl("href"))?.groupValues?.get(1) }
                    .orEmpty()

            val author = firstText(
                container, ".author", ".normalname", ".username", ".member_name",
                ".post-author", ".post-author-name", ".nick b", ".nick", "[id^=post-member-] a"
            ).ifBlank { "Пользователь" }
            val date = firstText(container, ".post_date", ".post-date", ".published", ".post_meta .date", ".date", "time")
            val safeHtml = Jsoup.clean(body.html(), document.baseUri(), postSafelist).trim()
            if (Jsoup.parse(safeHtml).text().isBlank()) null else ForumPost(
                id = id.ifBlank { container.hashCode().toString() },
                author = author,
                date = date,
                contentHtml = safeHtml,
                url = container.selectFirst("a[href*='findpost'], a[href*='&p='], a[href*='?p=']")
                    ?.absUrl("href").orEmpty(),
                profileUrl = safeForumLink(container, ".post_header a[href*='showuser=']", ".nick a[href*='showuser=']", "a[href*='showuser=']"),
                avatarUrl = safeForumImage(container, ".post_header img.avatar", ".post_header .avatar img", ".post_header img[src]", "img.avatar")
            )
        }.distinctBy { it.id }
    }

    private fun safeForumLink(element: Element, vararg selectors: String): String =
        selectors.asSequence().mapNotNull { element.selectFirst(it) }
            .map { it.absUrl("href") }.firstOrNull { isForumUrl(it) }.orEmpty()

    private fun safeForumImage(element: Element, vararg selectors: String): String =
        selectors.asSequence().mapNotNull { element.selectFirst(it) }
            .map { image -> image.absUrl("src").ifBlank { image.absUrl("data-src") } }
            .firstOrNull { value ->
                val uri = runCatching { java.net.URI(value) }.getOrNull()
                uri?.scheme.equals("https", true) &&
                    (uri?.host?.equals("4pda.to", true) == true || uri?.host?.endsWith(".4pda.to", true) == true)
            }.orEmpty()

    private fun firstPresent(element: Element, vararg selectors: String): Element? =
        selectors.firstNotNullOfOrNull { element.selectFirst(it) }

    private fun firstText(element: Element, vararg selectors: String): String =
        selectors.firstNotNullOfOrNull { selector ->
            element.selectFirst(selector)?.text()?.trim()?.takeIf { it.isNotBlank() }
        }.orEmpty()
}
