package ru.fourpda.client.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ForumSearchUrlTest {
    @Test
    fun buildsWholeForumSearchUrlAndEncodesCyrillic() {
        assertEquals(
            "forum/index.php?act=search&source=all&forums=all&subforums=1&query=%D0%BF%D1%80%D0%B8%D0%B2%D0%B5%D1%82",
            ForumSearchUrl.forAllForums("привет")
        )
    }

    @Test
    fun trimsQueryAndEncodesSpacesAndReservedCharacters() {
        assertEquals(
            "forum/index.php?act=search&source=all&forums=all&subforums=1&query=android+%2B+%D1%82%D0%B5%D1%81%D1%82%26",
            ForumSearchUrl.forAllForums("  android + тест&  ")
        )
    }

    @Test
    fun rejectsQueriesShorterThanThreeCharacters() {
        assertThrows(IllegalArgumentException::class.java) {
            ForumSearchUrl.forAllForums("ab")
        }
    }
}
