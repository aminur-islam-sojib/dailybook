package app.daybook.lib

import app.daybook.ui.Glyphs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Same cases as src/lib/categoryIcons.test.ts. */
class CategoryIconsTest {
    @Test fun everyIconIsInTheIconFont() {
        assertEquals(emptyList<String>(), ICON_CHOICES.map { it.name }.filter { !Glyphs.has(it) })
    }

    @Test fun hasNoDuplicatesAndEveryIconHasItsOwnLabel() {
        assertEquals(ICON_CHOICES.size, ICON_CHOICES.map { it.name }.toSet().size)
        assertEquals(EMOJI_CHOICES.size, EMOJI_CHOICES.toSet().size)
        assertEquals(ICON_CHOICES.size, ICON_CHOICES.map { it.label.lowercase() }.toSet().size)
    }

    @Test fun searchesByEverydayWords() {
        assertEquals(ICON_CHOICES.size, CategoryIcons.search("").size)
        assertTrue("rickshaw" in CategoryIcons.search("rickshaw").map { it.name })
        assertEquals(listOf("gas-station"), CategoryIcons.search("Petrol").map { it.name })
        assertEquals(emptyList<IconChoice>(), CategoryIcons.search("zzz"))
    }

    @Test fun firstEmojiKeepsMultiPartEmojiWhole() {
        assertEquals("👨‍👩‍👧", CategoryIcons.firstEmoji("👨‍👩‍👧"))
        assertEquals("👍🏽", CategoryIcons.firstEmoji("👍🏽 nice"))
        assertEquals("🇧🇩", CategoryIcons.firstEmoji("🇧🇩"))
        assertEquals("☕", CategoryIcons.firstEmoji(" ☕☕ "))
        assertEquals("🛍️", CategoryIcons.firstEmoji("🛍️"))
        EMOJI_CHOICES.forEach { assertEquals(it, CategoryIcons.firstEmoji(it)) }
    }

    @Test fun firstEmojiRejectsPlainText() {
        assertNull(CategoryIcons.firstEmoji(""))
        assertNull(CategoryIcons.firstEmoji("abc"))
        assertNull(CategoryIcons.firstEmoji("1"))
    }

    @Test fun namesMustBeShortAndNotEmpty() {
        assertNotNull(CategoryIcons.nameProblem("  "))
        assertNotNull(CategoryIcons.nameProblem("x".repeat(31)))
        assertNull(CategoryIcons.nameProblem(" Food "))
    }

    @Test fun nameKeyFoldsCaseInAnyAlphabet() {
        assertEquals(CategoryIcons.nameKey(" Food "), CategoryIcons.nameKey("FOOD"))
        assertEquals(CategoryIcons.nameKey("Éducation"), CategoryIcons.nameKey("éDUCATION"))
        assertEquals(CategoryIcons.nameKey("ПРОЧЕЕ"), CategoryIcons.nameKey("прочее"))
    }
}
