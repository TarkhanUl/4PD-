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
        assertEquals("Первый абзац Второй абзац", posts.single().content)
        assertTrue(posts.single().url.contains("p=321"))
    }

    @Test
    fun postsReturnEmptyListWhenMarkupHasNoRecognizedPostBody() {
        val document = Jsoup.parse(
            """<div class="post_block" id="post_id_999"><p>Обычный текст</p></div>"""
        )

        assertTrue(ForumHtml.posts(document).isEmpty())
    }
}
