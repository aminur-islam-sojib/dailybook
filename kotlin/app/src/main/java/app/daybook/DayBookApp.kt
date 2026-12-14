package app.daybook

import android.app.Application
import app.daybook.data.Accounts
import app.daybook.data.Categories
import app.daybook.data.DayBookDb
import app.daybook.data.Entries
import app.daybook.data.Loans
import app.daybook.data.Transfers
import app.daybook.data.Queries
import app.daybook.data.Settings

/** Holds the one database connection and the settings for the whole app. */
class DayBookApp : Application() {
    lateinit var db: DayBookDb
        private set
    lateinit var queries: Queries
        private set
    lateinit var settings: Settings
        private set
    lateinit var entries: Entries
        private set
    lateinit var transfers: Transfers
        private set
    lateinit var categories: Categories
        private set
    lateinit var loans: Loans
        private set
    lateinit var accounts: Accounts
        private set

    override fun onCreate() {
        super.onCreate()
        db = DayBookDb(this)
        db.seedIfEmpty()
        queries = Queries(db)
        settings = Settings(this)
        entries = Entries(db)
        transfers = Transfers(db)
        categories = Categories(db)
        loans = Loans(db)
        accounts = Accounts(db)
    }
}
