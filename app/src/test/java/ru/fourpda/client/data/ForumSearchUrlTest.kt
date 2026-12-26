package ru.fourpda.client.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ForumSearchUrlTest {
    @Test
    fun buildsWholeForumSearchWithCorrectParameters() {
        assertEquals(
            "https://4pda.to/forum/index.php?act=search&result=topics&sort=rel&source=all&query=%D0%BF%D1%80%D0%B8%D0%B2%D0%B5%D1%82&subforums=1&noform=1&st=0&exclude_trash=0",
            ForumSearchUrl.build("привет")
        )
    }

    @Test
    fun supportsTopicScopedPostSearchAndAuthor() {
        val url = ForumSearchUrl.build(
            query = "android", author = "Tester", scope = "topic",
            currentUrl = "https://4pda.to/forum/index.php?showtopic=12345",
            source = "pst", result = "posts", sort = "dd"
        )
        assert(url.contains("result=posts"))
        assert(url.contains("sort=dd"))
        assert(url.contains("source=pst"))
        assert(url.contains("username=Tester"))
        assert(url.contains("topics=12345")) { "Generated URL: $url" }
    }

    @Test
    fun detectsCurrentTopicAndForum() {
        assertEquals("topic", ForumSearchUrl.detectScope("https://4pda.to/forum/index.php?showtopic=123"))
        assertEquals("forum", ForumSearchUrl.detectScope("https://4pda.to/forum/index.php?showforum=456"))
        assertEquals("all", ForumSearchUrl.detectScope("https://4pda.to/forum/index.php"))
    }

    @Test
    fun rejectsShortQueriesAndMissingContext() {
        assertThrows(IllegalArgumentException::class.java) { ForumSearchUrl.build("ab") }
        assertThrows(IllegalArgumentException::class.java) {
            ForumSearchUrl.build("hello", scope = "topic", currentUrl = "https://4pda.to/forum/index.php")
        }
    }
}
