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
    fun searchTopicsReadOnlyExplicitResultCardsAndIgnoreNavigationLinks() {
        val document = Jsoup.parse(
            """
            <nav><a href="https://4pda.to/forum/index.php?showtopic=111">Старая тема из меню</a></nav>
            <div class="posts_list">
                <div class="post_container" data-post-id="9001"
                     data-open-url="https://4pda.to/forum/index.php?showtopic=222&amp;view=findpost&amp;p=9001">
                    <div class="post_title">
                        <a href="https://4pda.to/forum/index.php?showtopic=222">Нужная тема из результатов</a>
                    </div>
                </div>
            </div>
            """.trimIndent(),
            "https://4pda.to/forum/index.php?act=search"
        )

        val topics = ForumHtml.searchTopics(document)

        assertEquals(1, topics.size)
        assertEquals("222", topics.single().id)
        assertEquals("Нужная тема из результатов", topics.single().title)
    }

    @Test
    fun searchTopicsUse4pdaTopicTitleRowsInsteadOfOtherShowtopicLinks() {
        val document = Jsoup.parse(
            """
            <nav><a href="https://4pda.to/forum/index.php?showtopic=111">Старая тема из меню</a></nav>
            <div class="search_results">
                <div class="topic_title">
                    <a href="https://4pda.to/forum/index.php?showtopic=222">Тема из результата поиска</a>
                </div>
            </div>
            """.trimIndent(),
            "https://4pda.to/forum/index.php?act=search"
        )

        val topics = ForumHtml.searchTopics(document)

        assertEquals(1, topics.size)
        assertEquals("222", topics.single().id)
        assertEquals("Тема из результата поиска", topics.single().title)
    }

    @Test
    fun searchTopicsDoNotFallBackToEveryShowtopicLink() {
        val document = Jsoup.parse(
            """<nav><a href="https://4pda.to/forum/index.php?showtopic=111">Старая тема</a></nav>""",
            "https://4pda.to/forum/index.php?act=search"
        )

        assertTrue(ForumHtml.searchTopics(document).isEmpty())
    }

    @Test
    fun searchPostsRead4pdaPlusPostCardMetadata() {
        val document = Jsoup.parse(
            """
            <div class="posts_list">
                <div class="post_container" data-post-id="321" data-nick="Автор"
                     data-open-url="https://4pda.to/forum/index.php?showtopic=100&amp;findpost=321&amp;p=321">
                    <div class="post_title"><a href="https://4pda.to/forum/index.php?showtopic=100">Тема</a></div>
                    <div class="post_header">
                        <span class="nick"><b>Автор</b></span>
                        <span class="post_meta"><span class="date">Сегодня, 12:30</span></span>
                    </div>
                    <div class="post_body"><p>Текст найденного сообщения</p></div>
                </div>
            </div>
            """.trimIndent(),
            "https://4pda.to/forum/index.php?act=search"
        )

        val posts = ForumHtml.searchPosts(document)

        assertEquals(1, posts.size)
        assertEquals("321", posts.single().id)
        assertEquals("Автор", posts.single().author)
        assertEquals("Сегодня, 12:30", posts.single().date)
        assertTrue(posts.single().contentHtml.contains("Текст найденного сообщения"))
        assertTrue(posts.single().url.contains("p=321"))
    }

    @Test
    fun topicPostsParseModern4pdaPostContainerMarkup() {
        val document = Jsoup.parse(
            """
            <body id="topic">
              <div class="post_container" data-post-id="456">
                <div class="post_header">
                  <div class="header_wrapper">
                    <span class="inf nick">Автор темы</span>
                    <span class="inf post_meta"><span class="date">Сегодня, 10:15</span></span>
                  </div>
                </div>
                <div class="post_body"><div class="postcolor"><p>Текст сообщения</p></div></div>
                <div class="post_footer"></div>
              </div>
              <div class="post_container topic_hat_entry" data-post-id="999">
                <div class="post_body">Шапка темы, не сообщение</div>
              </div>
            </body>
            """.trimIndent(),
            "https://4pda.to/forum/index.php?showtopic=123"
        )

        val posts = ForumHtml.posts(document)

        assertEquals(1, posts.size)
        assertEquals("456", posts.single().id)
        assertEquals("Автор темы", posts.single().author)
        assertEquals("Сегодня, 10:15", posts.single().date)
        assertTrue(posts.single().contentHtml.contains("Текст сообщения"))
    }

    @Test
    fun topicPostsFallBackToLegacyMarkupWhenModernContainersHaveNoBody() {
        val document = Jsoup.parse(
            """
            <body id="topic">
              <div class="post_container" data-post-id="456">
                <div class="post_header"><span class="nick">Обёртка без тела</span></div>
              </div>
              <div class="post_block" id="post_id_789">
                <span class="author">Автор старой темы</span>
                <time class="post_date">12.05.16, 09:35</time>
                <div class="post_body"><p>Сообщение в старом формате</p></div>
              </div>
            </body>
            """.trimIndent(),
            "https://4pda.to/forum/index.php?showtopic=744977"
        )

        val posts = ForumHtml.posts(document)

        assertEquals(1, posts.size)
        assertEquals("789", posts.single().id)
        assertEquals("Автор старой темы", posts.single().author)
        assertTrue(posts.single().contentHtml.contains("Сообщение в старом формате"))
    }

    @Test
    fun topicPostsParseStandalonePostMainBodyElements() {
        val document = Jsoup.parse(
            """
            <body>
              <div id="topic-wrapper">
                <div>
                  <div class="post_header">
                    <a class="inf nick" href="https://4pda.to/forum/index.php?showuser=77">Автор новой разметки</a>
                    <img class="avatar" src="https://4pda.to/uploads/avatar77.jpg" />
                    <span class="inf post_meta"><span class="date">Сегодня, 14:20</span></span>
                  </div>
                  <div id="post-main-49549047" class="post_body">
                    <p>Сообщение из актуальной разметки 4PDA</p>
                  </div>
                </div>
                <div>
                  <div class="post_header"><span class="inf nick">Второй автор</span></div>
                  <div id="post-main-49552744" class="post_body">
                    <p>Второе сообщение</p>
                  </div>
                </div>
              </div>
            </body>
            """.trimIndent(),
            "https://4pda.to/forum/index.php?showtopic=744977"
        )

        val posts = ForumHtml.posts(document)

        assertEquals(2, posts.size)
        assertEquals("49549047", posts[0].id)
        assertEquals("Автор новой разметки", posts[0].author)
        assertEquals("Сегодня, 14:20", posts[0].date)
        assertEquals("https://4pda.to/forum/index.php?showuser=77", posts[0].profileUrl)
        assertEquals("https://4pda.to/uploads/avatar77.jpg", posts[0].avatarUrl)
        assertTrue(posts[0].contentHtml.contains("Сообщение из актуальной разметки 4PDA"))
        assertEquals("49552744", posts[1].id)
        assertEquals("Второй автор", posts[1].author)
        assertTrue(posts[1].contentHtml.contains("Второе сообщение"))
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
