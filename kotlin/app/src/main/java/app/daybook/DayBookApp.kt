package app.daybook

import android.app.Application
import app.daybook.data.DayBookDb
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

    override fun onCreate() {
        super.onCreate()
        db = DayBookDb(this)
        db.seedIfEmpty()
        queries = Queries(db)
        settings = Settings(this)
    }
}
