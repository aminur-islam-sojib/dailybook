package app.daybook.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ApplicationProvider
import app.daybook.DayBookApp
import app.daybook.data.CategoryType
import app.daybook.data.CoinPieSample
import app.daybook.data.Cloud
import app.daybook.data.FakeAuth
import app.daybook.data.FakeStore
import app.daybook.data.GoogleAuth
import app.daybook.data.GoogleDrive
import app.daybook.ui.settings.FileHooks
import org.junit.After
import app.daybook.data.AccountInput
import app.daybook.data.AccountKind
import app.daybook.data.EntryInput
import app.daybook.data.TransferInput
import app.daybook.data.LoanDir
import app.daybook.data.LoanInput
import app.daybook.lib.Dates
import app.daybook.ui.theme.DayBookTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws screens off the phone (Robolectric), on the test phone's size
 * (360×760 dp). Checks they render and work; with the env var DAYBOOK_SHOTS
 * set to a folder it also saves PNGs to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h760dp-xhdpi")
class ScreenTest {
    @get:Rule val compose = createComposeRule()

    private val app: DayBookApp get() = ApplicationProvider.getApplicationContext()

    /** A made-up week of spending, ending today. */
    private fun withSample() {
        app.settings.update { it.copy(mainCurrency = "BDT") }
        val today = Dates.today()
        val expense = app.queries.activeCategories(CategoryType.EXPENSE).associate { it.name to it.id }
        val income = app.queries.activeCategories(CategoryType.INCOME).associate { it.name to it.id }
        var at = 1L
        fun add(cat: Long, amount: Long, daysAgo: Int, note: String? = null) {
            app.entries.add(EntryInput(cat, amount, "BDT", today - daysAgo, note), now = at++)
        }
        add(income.getValue("Salary"), 4_500_000, 6)
        add(expense.getValue("Rent"), 1_800_000, 6)
        add(expense.getValue("Food"), 45_000, 3, "Lunch")
        add(expense.getValue("Transport"), 12_000, 2)
        add(expense.getValue("Shopping"), 230_000, 1)
        add(expense.getValue("Food"), 18_000, 0, "Tea and snacks")
        add(expense.getValue("Mobile & Net"), 50_000, 0)
    }

    /** Two made-up people: one owes you, you owe the other. */
    private fun withLoans(): Long {
        app.settings.update { it.copy(mainCurrency = "BDT") }
        val today = Dates.today()
        val a = app.loans.createPerson("Test Person", "0100000000")
        val b = app.loans.createPerson("Sample Friend")
        app.loans.addLoan(LoanInput(a, LoanDir.GAVE, 300_000, "BDT", today - 5, "Bike repair"), now = 1)
        app.loans.addLoan(LoanInput(a, LoanDir.GOT, 50_000, "BDT", today - 1, null), now = 2)
        app.loans.addLoan(LoanInput(b, LoanDir.GOT, 120_000, "BDT", today - 2, null), now = 3)
        return a
    }

    /** A made-up wallet next to Cash, with a salary in it, a cash-out with a fee and a correction. */
    private fun withAccounts(): Long {
        app.settings.update { it.copy(mainCurrency = "BDT") }
        val today = Dates.today()
        val wallet = app.accounts.create(AccountInput("bKash", AccountKind.MOBILE, "cellphone", "#E2136E"), 1)
        val salary = app.queries.activeCategories(CategoryType.INCOME).first { it.name == "Salary" }.id
        val food = app.queries.activeCategories(CategoryType.EXPENSE).first { it.name == "Food" }.id
        app.entries.add(EntryInput(salary, 2_000_000, "BDT", today - 3, null, wallet), now = 100)
        app.entries.add(EntryInput(food, 35_000, "BDT", today - 2, "Groceries", wallet), now = 101)
        app.transfers.add(TransferInput(wallet, 1, 500_000, "BDT", today - 1, "ATM", 9_250), now = 102)
        app.accounts.setBalance(wallet, "BDT", 1_400_000, today, 103)
        return wallet
    }

    private fun shot(name: String) {
        val dir = System.getenv("DAYBOOK_SHOTS") ?: return
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(mode: String) {
        Snackbar.hide() // it's app-wide, so one from an earlier test could still be up
        compose.setContent { DayBookTheme(mode, 1f) { AppNavigation() } }
        compose.waitForIdle()
    }

    @Test fun homeLight() {
        withSample()
        show("light")
        compose.onAllNodesWithText("Today")[0].assertExists()
        shot("home-light-top")
        compose.onAllNodesWithText("Today")[0].performScrollTo()
        shot("home-light-middle")
        compose.onNodeWithText("Recent").performScrollTo()
        compose.onNodeWithText("Tea and snacks").performScrollTo()
        shot("home-light-recent")
    }

    @Test fun homeDark() {
        withSample()
        show("dark")
        shot("home-dark-top")
    }

    @Test fun welcomeWhenEmpty() {
        show("light")
        compose.onNodeWithText("Start with Income or Expenses below").assertExists()
        shot("welcome-light")
    }

    @Test fun addAnExpense() {
        withSample()
        show("light")
        compose.onAllNodesWithText("Expenses").onLast().performClick() // the bottom button, not the tab
        compose.waitForIdle()
        shot("sheet-add-expense")
        val before = app.queries.entryCount()
        compose.onNodeWithContentDescription("Amount").performTextInput("120+130")
        compose.onNodeWithText("= ", substring = true).assertExists()
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertEquals(before + 1, app.queries.entryCount())
        compose.onNodeWithText("Expense of ৳250 saved", substring = true).assertExists()
        shot("saved-snackbar")
    }

    @Test fun editAnEntry() {
        withSample()
        show("light")
        compose.onNodeWithText("Tea and snacks").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("Tea and snacks").fetchSemanticsNodes().isNotEmpty())
        shot("sheet-edit")
    }

    @Test fun menuAndRestore() {
        show("dark")
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.waitForIdle()
        shot("menu-dark")
        compose.onNodeWithText("Back up & restore").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Choose backup file").assertExists()
        compose.onNodeWithText("No backup yet").assertExists()
        shot("backup-dark")
    }

    private fun openMenuItem(label: String) {
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    @Test fun categoriesListAndNewCategory() {
        withSample()
        show("light")
        openMenuItem("Categories")
        compose.onNodeWithText("Tap a category to change its name, icon or colour.").assertExists()
        shot("categories-light")
        compose.onNodeWithText("Reorder").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Move Transport up").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Transport", "Food"), app.queries.activeCategories(CategoryType.EXPENSE).take(2).map { it.name })
        shot("categories-reorder")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("New expense category").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Category name").performTextInput("Groceries")
        compose.onNodeWithContentDescription("Search icons").performTextInput("bazar")
        compose.onNodeWithContentDescription("Groceries").performClick()
        compose.onNodeWithContentDescription("Blue").performClick()
        compose.waitForIdle()
        shot("category-new")
        compose.onNodeWithText("Add category").performClick()
        compose.waitForIdle()
        val added = app.queries.activeCategories(CategoryType.EXPENSE).last()
        assertEquals(listOf("Groceries", "cart", "#2F80ED"), listOf(added.name, added.icon, added.color))
        compose.onNodeWithText("Groceries added").assertExists()
    }

    @Test fun editAndArchiveACategory() {
        withSample()
        show("dark")
        openMenuItem("Categories")
        compose.onNodeWithContentDescription("Food, 2 entries").performClick()
        compose.waitForIdle()
        shot("category-detail-dark")
        compose.onNodeWithContentDescription("Edit Food").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Emoji").performClick()
        compose.waitForIdle()
        shot("category-edit-dark")
        compose.onNodeWithText("Archive category").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(app.queries.activeCategories(CategoryType.EXPENSE).none { it.name == "Food" })
        compose.onNodeWithText("Food archived").assertExists()
        compose.onNodeWithText("Expense · archived").assertExists() // back on the detail page
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Archived (1)").performClick()
        compose.waitForIdle()
        shot("categories-archived-dark")
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        compose.waitForIdle()
        assertEquals("Food", app.queries.activeCategories(CategoryType.EXPENSE).first().name)
    }

    @Test fun statisticsAndCategoryDetail() {
        withSample()
        show("light")
        openMenuItem("Statistics")
        compose.onNodeWithText("Left over").assertExists()
        shot("stats-month")
        compose.onNodeWithText("Week").performClick()
        compose.waitForIdle()
        shot("stats-week")
        compose.onNodeWithText("Year").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("By category").performScrollTo()
        shot("stats-year-categories")
        compose.onAllNodesWithText("Rent").onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Edit Rent").assertExists()
        shot("category-detail")
    }

    @Test fun homeDonutRowOpensCategoryDetail() {
        withSample()
        show("light")
        compose.onAllNodesWithText("Shopping").onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Edit Shopping").assertExists()
        compose.onNodeWithText("Custom").performClick()
        compose.waitForIdle()
        shot("category-detail-custom")
    }

    @Test fun lendAndBorrowFirstLoan() {
        show("light")
        openMenuItem("Lend & Borrow")
        compose.onNodeWithText("No loans yet").assertExists()
        shot("loans-empty")
        compose.onNodeWithText("I gave").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Person's name").performTextInput("Sample Friend")
        compose.waitForIdle()
        compose.onNodeWithText("Add “Sample Friend”").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Amount").performTextInput("1500")
        compose.waitForIdle()
        compose.onNodeWithText("Sample Friend will owe you ৳1,500.").assertExists()
        shot("loan-edit-new")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("You gave Sample Friend ৳1,500", substring = true).assertExists()
        compose.onNodeWithText("Open").assertExists()
        shot("loans-one")
    }

    @Test fun personSettleUpAndEditRecord() {
        val id = withLoans()
        show("light")
        openMenuItem("Lend & Borrow")
        compose.onNodeWithText("Open").assertExists()
        shot("loans-list")
        compose.onNodeWithContentDescription("Test Person, Owes you", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Test Person owes you ৳2,500").assertExists()
        shot("person")
        compose.onNodeWithText("Settle up").performClick()
        compose.waitForIdle()
        assertEquals(0L, app.loans.personBalances(id).single().balance)
        compose.onNodeWithContentDescription("You and Test Person are even").assertExists()
        compose.onNodeWithText("All settled", substring = true).assertExists()
        shot("person-settled")
        compose.onNodeWithContentDescription("You lent Test Person", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Edit record").assertExists()
        compose.onNodeWithText("Save changes").assertExists()
        shot("loan-edit-existing")
    }

    @Test fun editAndDeleteAPerson() {
        withLoans()
        show("light")
        openMenuItem("Lend & Borrow")
        compose.onNodeWithContentDescription("Sample Friend, You owe", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Edit Sample Friend").performClick()
        compose.waitForIdle()
        shot("person-edit")
        compose.onNodeWithText("Delete Sample Friend and 1 record").performClick()
        compose.waitForIdle()
        assertEquals(null, app.loans.findPersonByName("Sample Friend"))
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(1, app.loans.listPeople().count { it.name == "Sample Friend" })
    }

    @Test fun homeLoansTabOpensPerson() {
        withSample()
        withLoans()
        show("light")
        compose.onNodeWithText("Loans").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("See everyone").performScrollTo()
        shot("home-loans")
        compose.onNodeWithContentDescription("Test Person, owes you", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Edit Test Person").assertExists()
    }

    @Test fun setUpAccountsFromHome() {
        withSample()
        show("light")
        // the card sits under the floating bottom bar after scrolling, so invoke the click action
        compose.onNodeWithText("Set up accounts").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Set up your accounts").assertExists()
        compose.onNodeWithContentDescription("bKash").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("What bKash holds now").performTextInput("5000")
        compose.waitForIdle()
        shot("accounts-setup")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("1 account added").assertExists()
        assertEquals(500_000L, app.queries.accountBalance(app.queries.listActiveAccounts()[1].id, "BDT", Dates.today()))
        compose.onNodeWithText("Where your money is").performScrollTo().performTouchInput { swipeUp(startY = centerY, endY = centerY - 600f) }
        compose.mainClock.advanceTimeBy(2_000)
        Snackbar.hide(); compose.waitForIdle()
        shot("home-accounts")
    }

    @Test fun accountsMenuAccountPageAndSetBalance() {
        withSample()
        val wallet = withAccounts()
        show("light")
        openMenuItem("Accounts")
        compose.onNodeWithText("New account").assertExists()
        shot("accounts-list")
        compose.onNodeWithContentDescription("bKash, Mobile wallet", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Money in").assertExists()
        shot("account-page")
        compose.onNodeWithText("Set balance").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("New balance of bKash").performTextInput("15000")
        compose.waitForIdle()
        shot("account-set-balance")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertEquals(1_500_000L, app.queries.accountBalance(wallet, "BDT", Dates.today()))
        compose.onNodeWithText("bKash set to ৳15,000").assertExists()
    }

    @Test fun moveMoneyFromHome() {
        withSample()
        val wallet = withAccounts()
        show("light")
        compose.onNodeWithText("Move money").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Amount").performTextInput("1000")
        compose.onNodeWithContentDescription("Fee").performTextInput("18.5")
        compose.waitForIdle()
        compose.onAllNodesWithText("will have", substring = true)[0].assertExists()
        shot("transfer-new")
        val before = app.queries.accountBalance(wallet, "BDT", Dates.today())
        compose.onAllNodesWithText("Move money").onLast().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Moved ৳1,000 from", substring = true).assertExists()
        assertEquals(before - 101_850, app.queries.accountBalance(wallet, "BDT", Dates.today()))
    }

    @Test fun transferRowOpensItsEditor() {
        withSample()
        withAccounts()
        show("light")
        compose.onNodeWithText("bKash → Cash").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Edit transfer").assertExists()
        compose.onNodeWithText("Save changes").assertExists()
        shot("transfer-edit")
    }

    @Test fun newAccountThenDeleteIt() {
        withSample()
        withAccounts()
        show("light")
        openMenuItem("Accounts")
        compose.onNodeWithText("New account").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Account name").performTextInput("Test Wallet")
        compose.onNodeWithText("Bank").performClick()
        compose.waitForIdle()
        shot("account-new")
        compose.onNodeWithText("Add account").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Test Wallet added").assertExists()
        compose.onNodeWithContentDescription("Test Wallet, Bank account", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Edit Test Wallet").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Delete account").performScrollTo().performClick()
        compose.waitForIdle()
        // Back on the list: the account's page closed with the editor.
        compose.onNodeWithText("New account").assertExists()
        compose.onNodeWithText("Test Wallet deleted").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(3, app.queries.listActiveAccounts().size)
    }

    @After fun noFakeFiles() {
        FileHooks.pickedFile = null
        FileHooks.saveBackup = null
        Cloud.auth = GoogleAuth
        Cloud.store = GoogleDrive
    }

    @Test fun settingsThemeTextSizeAndCurrency() {
        withSample()
        show("light")
        openMenuItem("Settings")
        compose.onNodeWithText("Not backed up yet").assertExists()
        compose.onNodeWithContentDescription("Dark theme").performClick()
        compose.onNodeWithContentDescription("Large text").performClick()
        compose.waitForIdle()
        assertEquals("dark", app.settings.values.value.themeMode)
        assertEquals(1.15, app.settings.values.value.textScale, 0.0)
        shot("settings")
        compose.onNodeWithText("Main currency").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("US Dollar, USD").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("USD", app.settings.values.value.mainCurrency)
        compose.onNodeWithText("USD · US Dollar").assertExists()
        compose.onNodeWithText("Import CoinPie backup").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Choose backup file").assertExists()
    }

    @Test fun backUpDeleteEverythingAndRestore() {
        withSample()
        var saved = ""
        FileHooks.saveBackup = { name, text -> saved = text; name }
        show("light")
        openMenuItem("Back up & restore")
        compose.onNodeWithText("Back up now").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Saved daybook-backup-", substring = true).assertExists()
        compose.onNodeWithText("7 entries · saved in Download").assertExists()
        assertTrue(saved.startsWith("""{"app":"Daybook","format":2,"""))
        shot("backup")

        compose.onNodeWithText("Delete all data…").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Delete everything").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(0L, app.queries.entryCount())
        compose.onNodeWithText("All data deleted").assertExists()

        FileHooks.pickedFile = "daybook-backup.json" to saved
        compose.onNodeWithText("Choose backup file").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("daybook-backup.json").performScrollTo()
        shot("restore-preview")
        compose.onNodeWithText("Replace my data with this backup").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(7L, app.queries.entryCount())
        compose.onNodeWithText("Restored 7 entries").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(0L, app.queries.entryCount())
        compose.onNodeWithText("Your earlier data is back").assertExists()
        compose.onNodeWithText("Go to Home").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Menu").assertExists()
    }

    @Test fun aCoinPieFileOnTheRestoreCardPointsToImport() {
        FileHooks.pickedFile = "coinpie.json" to CoinPieSample.TEXT
        show("light")
        openMenuItem("Back up & restore")
        compose.onNodeWithText("Choose backup file").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("This is a CoinPie backup", substring = true).assertExists()
        compose.onNodeWithText("Open CoinPie import").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Choose backup file").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Merge people with the same name").assertExists()
    }

    @Test fun importACoinPieBackup() {
        withSample()
        FileHooks.pickedFile = "coinpie-backup.json" to CoinPieSample.TEXT
        show("light")
        openMenuItem("Import CoinPie backup")
        shot("import-pick")
        compose.onNodeWithText("Choose backup file").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("You already have 7 entries in DayBook").performScrollTo()
        shot("import-preview")
        compose.onNodeWithContentDescription("Keep \"Loan\" category entries").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Import 4 entries").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Import finished").assertExists()
        compose.onNodeWithText("4 entries added").assertExists()
        compose.onNodeWithText("1 people and 4 loan records", substring = true).assertDoesNotExist()
        compose.onNodeWithText("2 people and 4 loan records").assertExists()
        assertEquals(11L, app.queries.entryCount())
        shot("import-done")
        compose.onNodeWithText("Go to Home").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Menu").assertExists()
    }

    @Test fun googleDriveSignInBackUpAndRestore() {
        withSample()
        val auth = FakeAuth()
        val store = FakeStore()
        Cloud.auth = auth
        Cloud.store = store
        show("light")
        openMenuItem("Back up & restore")
        compose.onNodeWithText("Sign in with Google").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Signed in as test.person@example.com").assertExists()
        assertEquals("test.person@example.com", app.settings.values.value.cloudAccount)

        compose.onNodeWithText("Back up to Google Drive").performScrollTo().performClick()
        compose.waitUntil(5_000) { store.files.size == 1 && compose.onAllNodesWithText("Back up to Google Drive").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, store.files.size)
        assertTrue(store.files[0].second.startsWith("""{"app":"Daybook","format":2,"""))
        compose.onNodeWithText("Backed up to Google Drive", substring = true).assertExists()
        compose.onNodeWithText("7 entries · saved in Google Drive").assertExists()
        compose.onNodeWithText("Signed in as test.person@example.com").performScrollTo()
        shot("cloud-signed-in")

        // An expired token is renewed once without bothering the person.
        store.expired += "token${auth.tokens + 1}"
        app.entries.delete(app.db.longQuery("SELECT max(id) FROM entries"))
        assertEquals(6L, app.queries.entryCount())
        compose.onNodeWithText("Restore from Google Drive").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Pick a backup to restore").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Pick a backup to restore").assertExists()
        compose.onAllNodesWithText("7 entries", substring = true).onLast().performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Replace my data with this backup").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Replace my data with this backup").performScrollTo()
        shot("cloud-restore-preview")
        compose.onNodeWithText("Replace my data with this backup").performClick()
        compose.waitForIdle()
        assertEquals(7L, app.queries.entryCount())
        compose.onNodeWithText("Restored 7 entries").assertExists()

        compose.onNodeWithText("Restore another file").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Sign out").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(null, app.settings.values.value.cloudAccount)
        assertTrue(auth.signedOut)
        compose.onNodeWithText("Sign in with Google").assertExists()
    }
}
