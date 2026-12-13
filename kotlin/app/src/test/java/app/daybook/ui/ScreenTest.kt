package app.daybook.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.daybook.DayBookApp
import app.daybook.DayBookRoot
import app.daybook.data.BackupFormat
import app.daybook.data.BackupStore
import app.daybook.data.Categories
import app.daybook.data.CategoryType
import app.daybook.data.Entries
import app.daybook.data.EntryInput
import app.daybook.lib.Dates
import app.daybook.ui.theme.DayBookTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws screens off the phone (Robolectric), on the test phone's size
 * (360×760 dp). Checks they render; with the env var DAYBOOK_SHOTS it also
 * saves PNGs to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h760dp-xhdpi")
class ScreenTest {
    @get:Rule val compose = createComposeRule()

    private val app: DayBookApp get() = ApplicationProvider.getApplicationContext()

    private fun withSample() {
        val text = javaClass.classLoader!!.getResource("small-backup.json")!!.readText()
        val b = (BackupFormat.parse(text) as BackupFormat.ParseResult.Ok).backup
        BackupStore.restore(app.db, b.data)
        app.settings.update { it.copy(mainCurrency = "BDT") }
    }

    private fun shot(name: String) {
        val dir = System.getenv("DAYBOOK_SHOTS") ?: return
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun showPhaseOne(mode: String) {
        compose.setContent { DayBookTheme(mode, 1f) { PhaseOneScreen(app) } }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Categories").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun phaseOneLight() {
        withSample()
        showPhaseOne("light")
        compose.onNodeWithText("Where your money is").performScrollTo()
        compose.onNodeWithText("Restore a DayBook backup").assertExists()
        compose.onNodeWithText("bKash").assertExists()
        shot("phase1-light")
    }

    @Test fun homeWelcomeEmptyDark() {
        compose.setContent { DayBookTheme("dark", 1f) { DayBookRoot(app) } }
        compose.onNodeWithText("Your money, day by day.").assertExists()
        compose.onNodeWithText("New phone? Restore a DayBook backup").assertExists()
        shot("home-welcome-dark")
    }

    @Test fun homeWithSampleLight() {
        withSample()
        Entries.add(
            app.db,
            EntryInput(categoryId = 1L, amount = 25_000L, currency = "BDT", epochDay = Dates.today(), note = "Coffee", accountId = 2L),
        )
        compose.setContent { DayBookTheme("light", 1f) { DayBookRoot(app) } }
        compose.onAllNodesWithText("Income")[0].assertExists()
        compose.onNodeWithText("Expense").assertExists()
        compose.onAllNodesWithText("Balance")[0].assertExists()
        compose.onAllNodesWithText("Food")[0].assertExists()
        compose.onAllNodesWithText("Today")[0].performScrollTo()
        compose.onNodeWithText("Recent").performScrollTo()
        compose.onNodeWithText("bKash · Coffee").assertExists()
        shot("home-sample-light")
    }

    @Test fun addExpenseFlowWithExpression() {
        compose.setContent { DayBookTheme("light", 1f) { DayBookRoot(app) } }
        compose.onNodeWithContentDescription("Add expense").performClick()
        compose.onNodeWithContentDescription("Amount").performTextInput("120+40")
        compose.onNodeWithText("= ৳160").assertExists()
        compose.onNodeWithContentDescription("Note").performTextInput("Lunch")
        compose.onNodeWithText("Save").performClick()

        compose.waitUntil(5_000) { app.queries.entryCount() == 1L }
        assertEquals(1L, app.queries.entryCount())
        compose.onNodeWithText("Recent").performScrollTo()
        compose.onNodeWithText("Lunch").assertExists()
        shot("home-after-add")
    }

    @Test fun categoriesCreateAndStatsNavigation() {
        withSample()
        Entries.add(
            app.db,
            EntryInput(categoryId = 1L, amount = 35_000L, currency = "BDT", epochDay = Dates.today(), note = "Dinner", accountId = 2L),
        )
        compose.setContent { DayBookTheme("light", 1f) { DayBookRoot(app) } }

        // Open Menu -> Categories -> New category
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText("Categories").performClick()
        compose.onNodeWithText("New expense category").performClick()
        compose.onNodeWithContentDescription("Category name").performTextInput("Snacks")
        compose.onNodeWithText("Add category").performClick()

        compose.waitUntil(5_000) {
            Categories.list(app.db, CategoryType.EXPENSE).first.any { it.category.name == "Snacks" }
        }

        // Back to Menu -> Statistics -> Category Detail
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Statistics").performClick()
        compose.onNodeWithText("By category").assertExists()
        compose.onNodeWithText("Food").performScrollTo().performClick()
        compose.onNodeWithText("Dinner").assertExists()
        shot("category-detail")
    }
}
