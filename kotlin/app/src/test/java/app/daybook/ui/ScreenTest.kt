package app.daybook.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.daybook.DayBookApp
import app.daybook.data.BackupFormat
import app.daybook.data.BackupStore
import app.daybook.ui.theme.DayBookTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws screens off the phone (Robolectric), on the test phone's size
 * (360×760 dp). Checks they render; with -Pdaybook.shots=DIR (or the env var
 * DAYBOOK_SHOTS) it also saves PNGs to look at.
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

    private fun show(mode: String) {
        compose.setContent { DayBookTheme(mode, 1f) { PhaseOneScreen(app) } }
        // Data is read off the main thread; wait until it's on screen.
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Categories").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun phaseOneLight() {
        withSample()
        show("light")
        compose.onNodeWithText("Where your money is").performScrollTo()
        compose.onNodeWithText("Restore a DayBook backup").assertExists()
        compose.onNodeWithText("bKash").assertExists()
        shot("phase1-light")
    }

    @Test fun phaseOneDarkEmpty() {
        show("dark")
        compose.onNodeWithText("Food").assertExists()
        shot("phase1-dark-empty")
    }
}
