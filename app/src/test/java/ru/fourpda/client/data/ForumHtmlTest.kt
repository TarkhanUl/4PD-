package ru.fourpda.client.data

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumHtmlTest {
    @Test
    fun sectionsExtractUniqueForumLinksAndIgnoreNavigationLabels() {
        val document = Jsoup.parse(
            """
            <a href="https://4pda.to/forum/index.php?showforum=5">Android</a>
            <a href="https://4pda.to/forum/index.php?showforum=5">Android — обсуждение</a>
            <a href="https://4pda.to/forum/index.php?showforum=6">+</a>
            <a href="https://example.com/?showforum=7">Внешняя ссылка</a>
            """.trimIndent(),
            "https://4pda.to/forum/index.php"
        )

        val sections = ForumHtml.sections(document)

        assertEquals(1, sections.size)
        assertEquals("5", sections.single().id)
        assertEquals("Android — обсуждение", sections.single().title)
    }

    @Test
    fun topicsExtractUniqueTopicsAndIgnorePageNumbers() {
        val document = Jsoup.parse(
            """
            <a href="https://4pda.to/forum/index.php?showtopic=100">Тема для проверки</a>
            <a href="https://4pda.to/forum/index.php?showtopic=100">Тема для проверки — полное название</a>
            <a href="https://4pda.to/forum/index.php?showtopic=100">2</a>
            <a href="https://example.com/?showtopic=200">Внешняя тема</a>
            """.trimIndent(),
            "https://4pda.to/forum/index.php?showforum=5"
        )

        val topics = ForumHtml.topics(document)

        assertEquals(1, topics.size)
        assertEquals("100", topics.single().id)
        assertEquals("Тема для проверки — полное название", topics.single().title)
    }

    @Test
    fun postsExtractAuthorDateTextAndPostId() {
        val document = Jsoup.parse(
            """
            <div class="post_block" id="post_id_321">
                <span class="author">Автор теста</span>
                <time class="post_date">Сегодня, 12:30</time>
                <div class="post_body"><p>Первый абзац</p><p>Второй абзац</p></div>
                <a href="https://4pda.to/forum/index.php?showtopic=100&amp;findpost=321&amp;p=321">Ссылка</a>
            </div>
            """.trimIndent(),
            "https://4pda.to/forum/index.php?showtopic=100"
        )

        val posts = ForumHtml.posts(document)

        assertEquals(1, posts.size)
        assertEquals("321", posts.single().id)
        assertEquals("Автор теста", posts.single().author)
        assertEquals("Сегодня, 12:30", posts.single().date)
        assertTrue(posts.single().contentHtml.contains("<p>Первый абзац</p>"))
        assertTrue(posts.single().contentHtml.contains("<p>Второй абзац</p>"))
        assertTrue(posts.single().url.contains("p=321"))
    }

    @Test
    fun postHtmlKeepsSafeFormattingAndRemovesScript() {
        val document = Jsoup.parse(
            """<div class="post_block" id="post_id_999"><div class="post_body"><p><strong>Важно</strong></p><script>alert(1)</script><a href="javascript:alert(2)">опасная ссылка</a><table><tr><td>ячейка</td></tr></table></div></div>"""
        )

        val post = ForumHtml.posts(document).single()
        assertTrue(post.contentHtml.contains("<strong>Важно</strong>"))
        assertTrue(post.contentHtml.contains("<table>"))
        assertTrue(!post.contentHtml.contains("<script"))
        assertTrue(!post.contentHtml.contains("javascript:"))
    }
}
