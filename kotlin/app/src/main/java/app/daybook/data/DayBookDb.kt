package app.daybook.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The database: Android's own SQLite, no ORM. Same tables, columns, indexes
 * and rules as the React Native app (drizzle/0000 + 0001), so the SQL in
 * queries can be ported as it is.
 *
 * Note: Android 8/9 ship SQLite 3.19/3.22, so no UPSERT (3.24) or window
 * functions (3.25) in queries.
 */
class DayBookDb(context: Context, name: String? = NAME) :
    SQLiteOpenHelper(context, name, null, VERSION) {

    private val _changes = MutableStateFlow(0L)

    /** Goes up after every write, so screens know to read again. */
    val changes: StateFlow<Long> = _changes.asStateFlow()

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
        if (databaseName != null) db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        for (statement in SCHEMA) db.execSQL(statement)
        insertCash(db, System.currentTimeMillis())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the first. Later versions add their steps here.
    }

    val db: SQLiteDatabase get() = writableDatabase

    /** Adds the starter categories when there are none (first launch, or after a restore with none). */
    fun seedIfEmpty(now: Long = System.currentTimeMillis()) {
        if (longQuery("SELECT count(*) FROM categories") > 0) return
        write {
            DefaultCategories.EXPENSE.forEachIndexed { i, c -> insertSeed(it, c, CategoryType.EXPENSE, i + 1, now) }
            DefaultCategories.INCOME.forEachIndexed { i, c -> insertSeed(it, c, CategoryType.INCOME, i + 1, now) }
        }
    }

    private fun insertSeed(db: SQLiteDatabase, c: DefaultCategories.Seed, type: String, position: Int, now: Long) {
        db.insertOrThrow("categories", null, ContentValues().apply {
            put("name", c.name)
            put("type", type)
            put("icon", c.icon)
            put("is_emoji", 0)
            put("color", c.color)
            put("position", position)
            put("created_at", now)
        })
    }

    /** Runs block in one transaction; all or nothing. Tells listeners afterwards. */
    fun <T> write(block: (SQLiteDatabase) -> T): T {
        val d = db
        val outermost = !d.inTransaction()
        d.beginTransaction()
        val result: T
        try {
            result = block(d)
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
        if (outermost) _changes.value = _changes.value + 1
        return result
    }

    fun <T> query(sql: String, args: Array<Any?> = emptyArray(), row: (Cursor) -> T): List<T> {
        db.rawQuery(sql, args.map { it?.toString() }.toTypedArray()).use { c ->
            val out = ArrayList<T>(c.count)
            while (c.moveToNext()) out += row(c)
            return out
        }
    }

    fun longQuery(sql: String, vararg args: Any?): Long =
        query(sql, arrayOf(*args)) { it.getLong(0) }.firstOrNull() ?: 0L

    companion object {
        const val NAME = "daybook.db"
        const val VERSION = 1
        const val CASH_ACCOUNT_ID = 1L

        val SCHEMA = listOf(
            """CREATE TABLE `accounts` (
                `id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` text NOT NULL,
                `kind` text NOT NULL,
                `icon` text NOT NULL,
                `color` text NOT NULL,
                `position` integer NOT NULL,
                `archived_at` integer,
                `created_at` integer NOT NULL
            )""",
            "CREATE UNIQUE INDEX `accounts_active_name` ON `accounts` (`name`) WHERE archived_at IS NULL",
            """CREATE TABLE `categories` (
                `id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` text NOT NULL,
                `type` text NOT NULL,
                `icon` text NOT NULL,
                `is_emoji` integer DEFAULT false NOT NULL,
                `color` text NOT NULL,
                `position` integer NOT NULL,
                `archived_at` integer,
                `created_at` integer NOT NULL
            )""",
            "CREATE UNIQUE INDEX `categories_active_name` ON `categories` (`type`,`name`) WHERE archived_at IS NULL",
            """CREATE TABLE `entries` (
                `id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
                `amount` integer NOT NULL,
                `currency` text DEFAULT 'BDT' NOT NULL,
                `category_id` integer NOT NULL,
                `account_id` integer DEFAULT 1 NOT NULL,
                `epoch_day` integer NOT NULL,
                `note` text,
                `created_at` integer NOT NULL,
                `updated_at` integer NOT NULL,
                FOREIGN KEY (`category_id`) REFERENCES `categories`(`id`) ON UPDATE no action ON DELETE no action,
                FOREIGN KEY (`account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action
            )""",
            "CREATE INDEX `entries_day` ON `entries` (`currency`,`epoch_day`)",
            "CREATE INDEX `entries_category_day` ON `entries` (`category_id`,`epoch_day`)",
            "CREATE INDEX `entries_account_day` ON `entries` (`account_id`,`epoch_day`)",
            """CREATE TABLE `people` (
                `id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` text NOT NULL,
                `phone` text,
                `created_at` integer NOT NULL
            )""",
            """CREATE TABLE `loan_entries` (
                `id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
                `person_id` integer NOT NULL,
                `dir` text NOT NULL,
                `amount` integer NOT NULL,
                `currency` text DEFAULT 'BDT' NOT NULL,
                `account_id` integer DEFAULT 1 NOT NULL,
                `epoch_day` integer NOT NULL,
                `note` text,
                `created_at` integer NOT NULL,
                FOREIGN KEY (`person_id`) REFERENCES `people`(`id`) ON UPDATE no action ON DELETE no action,
                FOREIGN KEY (`account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action
            )""",
            "CREATE INDEX `loan_entries_person` ON `loan_entries` (`person_id`)",
            "CREATE INDEX `loan_entries_day` ON `loan_entries` (`currency`,`epoch_day`)",
            "CREATE INDEX `loan_entries_account_day` ON `loan_entries` (`account_id`,`epoch_day`)",
            """CREATE TABLE `transfers` (
                `id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
                `from_account_id` integer NOT NULL,
                `to_account_id` integer NOT NULL,
                `amount` integer NOT NULL,
                `currency` text NOT NULL,
                `epoch_day` integer NOT NULL,
                `note` text,
                `fee_entry_id` integer,
                `created_at` integer NOT NULL,
                `updated_at` integer NOT NULL,
                FOREIGN KEY (`from_account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action,
                FOREIGN KEY (`to_account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action,
                FOREIGN KEY (`fee_entry_id`) REFERENCES `entries`(`id`) ON UPDATE no action ON DELETE set null
            )""",
            "CREATE INDEX `transfers_day` ON `transfers` (`currency`,`epoch_day`)",
            "CREATE INDEX `transfers_from` ON `transfers` (`from_account_id`,`epoch_day`)",
            "CREATE INDEX `transfers_to` ON `transfers` (`to_account_id`,`epoch_day`)",
            """CREATE TABLE `adjustments` (
                `id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
                `account_id` integer NOT NULL,
                `amount` integer NOT NULL,
                `currency` text NOT NULL,
                `epoch_day` integer NOT NULL,
                `note` text,
                `created_at` integer NOT NULL,
                FOREIGN KEY (`account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action
            )""",
            "CREATE INDEX `adjustments_day` ON `adjustments` (`currency`,`epoch_day`)",
            "CREATE INDEX `adjustments_account` ON `adjustments` (`account_id`,`epoch_day`)",
            """CREATE TABLE `meta` (
                `key` text PRIMARY KEY NOT NULL,
                `value` text NOT NULL
            )""",
        )

        /** Account 1, which always exists. */
        val CASH = Account(1, "Cash", AccountKind.CASH, "cash", "#1FA37A", 1, null, 0)

        internal fun insertCash(db: SQLiteDatabase, now: Long) = insertAccount(db, CASH.copy(createdAt = now))

        internal fun insertAccount(db: SQLiteDatabase, a: Account) {
            db.insertOrThrow("accounts", null, ContentValues().apply {
                put("id", a.id)
                put("name", a.name)
                put("kind", a.kind)
                put("icon", a.icon)
                put("color", a.color)
                put("position", a.position)
                put("archived_at", a.archivedAt)
                put("created_at", a.createdAt)
            })
        }
    }
}

/** Starter categories. Icon values are icon-font names (see ui/Icons.kt). */
object DefaultCategories {
    data class Seed(val name: String, val icon: String, val color: String)

    val EXPENSE = listOf(
        Seed("Food", "silverware-fork-knife", "#FF5A1F"),
        Seed("Transport", "bus", "#2F80ED"),
        Seed("Rent", "home", "#141210"),
        Seed("Bills", "receipt", "#F2B705"),
        Seed("Shopping", "shopping", "#E5484D"),
        Seed("Health", "medical-bag", "#1FA37A"),
        Seed("Mobile & Net", "wifi", "#12A4B7"),
        Seed("Family", "account-group", "#A0522D"),
        Seed("Fun", "movie-open", "#FF8A4C"),
        Seed("Education", "school", "#6E655C"),
    )

    val INCOME = listOf(
        Seed("Salary", "cash", "#1FA37A"),
        Seed("Business", "storefront", "#FF5A1F"),
        Seed("Freelance", "laptop", "#2F80ED"),
        Seed("Gift", "gift", "#E5484D"),
        Seed("Other", "piggy-bank", "#141210"),
    )
}
