package app.daybook.lib

import app.daybook.ui.Glyphs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Port of src/lib/categoryIcons.test.ts. */
class CategoryIconsTest {
    @Test fun everyIconExistsInGlyphFont() {
        val missing = CategoryIcons.ICON_CHOICES.map { it.name }.filter { !Glyphs.has(it) }
        assertEquals(emptyList<String>(), missing)
    }

    @Test fun hasNoDuplicateIconsOrEmojisAndUniqueLabels() {
        assertEquals(CategoryIcons.ICON_CHOICES.size, CategoryIcons.ICON_CHOICES.map { it.name }.toSet().size)
        assertEquals(CategoryIcons.EMOJI_CHOICES.size, CategoryIcons.EMOJI_CHOICES.toSet().size)
        assertEquals(
            CategoryIcons.ICON_CHOICES.size,
            CategoryIcons.ICON_CHOICES.map { it.label.lowercase(Locale.ROOT) }.toSet().size,
        )
    }

    @Test fun searchesByEverydayWords() {
        assertEquals(CategoryIcons.ICON_CHOICES.size, CategoryIcons.searchIcons("").size)
        assertTrue(CategoryIcons.searchIcons("rickshaw").any { it.name == "rickshaw" })
        assertEquals(listOf("gas-station"), CategoryIcons.searchIcons("Petrol").map { it.name })
        assertEquals(emptyList<IconChoice>(), CategoryIcons.searchIcons("zzz"))
    }

    @Test fun firstEmojiKeepsMultiPartWholeAndRejectsPlainText() {
        assertEquals("👨‍👩‍👧", CategoryIcons.firstEmoji("👨‍👩‍👧"))
        assertEquals("👍🏽", CategoryIcons.firstEmoji("👍🏽 nice"))
        assertEquals("🇧🇩", CategoryIcons.firstEmoji("🇧🇩"))
        assertEquals("☕", CategoryIcons.firstEmoji(" ☕☕ "))
        assertNull(CategoryIcons.firstEmoji(""))
        assertNull(CategoryIcons.firstEmoji("abc"))
        assertNull(CategoryIcons.firstEmoji("1"))
    }

    @Test fun nameProblemChecksEmptyAndMaxLength() {
        assertNotNull(CategoryIcons.nameProblem("  "))
        assertNotNull(CategoryIcons.nameProblem("x".repeat(31)))
        assertNull(CategoryIcons.nameProblem(" Food "))
        val longImported = "x".repeat(35)
        assertNull(CategoryIcons.nameProblem(longImported, previous = longImported))
    }

    @Test fun nameKeyFoldsCaseAcrossAlphabets() {
        assertEquals(CategoryIcons.nameKey(" Food "), CategoryIcons.nameKey("FOOD"))
        assertEquals(CategoryIcons.nameKey("Éducation"), CategoryIcons.nameKey("éDUCATION"))
        assertEquals(CategoryIcons.nameKey("ПРОЧЕЕ"), CategoryIcons.nameKey("прочее"))
    }
}
