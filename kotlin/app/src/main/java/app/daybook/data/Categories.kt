package app.daybook.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.daybook.lib.CategoryIcons

data class CategoryInput(
    val name: String,
    val icon: String,
    val isEmoji: Boolean,
    val color: String,
)

class CategoryError(
    message: String,
    val duplicateOf: String? = null,
) : Exception(message)

data class CategoryRow(
    val category: Category,
    val entryCount: Long,
)

/** Category CRUD, ordering, archive/restore, and undo. Port of src/db/categories.ts. */
object Categories {
    private val HEX_COLOR = Regex("^#[0-9A-Fa-f]{6}$")

    fun list(db: DayBookDb, type: String): Pair<List<CategoryRow>, List<CategoryRow>> {
        val rows = db.query(
            """
            SELECT c.id, c.name, c.type, c.icon, c.is_emoji, c.color, c.position, c.archived_at, c.created_at,
                   (SELECT count(*) FROM entries e WHERE e.category_id = c.id) AS entry_count
            FROM categories c
            WHERE c.type = ?
            ORDER BY c.position, c.id
            """.trimIndent(),
            arrayOf(type),
        ) {
            CategoryRow(it.toCategory(), it.getLong(9))
        }
        val active = rows.filter { it.category.archivedAt == null }
        val archived = rows.filter { it.category.archivedAt != null }
            .sortedByDescending { it.category.archivedAt ?: 0L }
        return active to archived
    }

    fun entryCountFor(db: DayBookDb, id: Long): Long =
        db.longQuery("SELECT count(*) FROM entries WHERE category_id = ?", id)

    private fun clean(input: CategoryInput, previousName: String? = null): CategoryInput {
        val problem = CategoryIcons.nameProblem(input.name, previousName)
        if (problem != null) throw CategoryError(problem)
        if (input.icon.isEmpty()) throw CategoryError("Pick an icon or emoji.")
        if (!HEX_COLOR.matches(input.color)) throw CategoryError("Pick a colour.")
        return input.copy(name = input.name.trim())
    }

    private fun queryCategories(d: SQLiteDatabase, sql: String, args: Array<String>): List<Category> {
        d.rawQuery(sql, args).use { c ->
            val out = ArrayList<Category>(c.count)
            while (c.moveToNext()) out += c.toCategory()
            return out
        }
    }

    private fun getIn(d: SQLiteDatabase, id: Long): Category? =
        queryCategories(
            d,
            "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories WHERE id = ?",
            arrayOf(id.toString()),
        ).firstOrNull()

    private fun assertNameFree(d: SQLiteDatabase, type: String, name: String, exceptId: Long? = null) {
        val key = CategoryIcons.nameKey(name)
        val active = queryCategories(
            d,
            "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories " +
                "WHERE type = ? AND archived_at IS NULL",
            arrayOf(type),
        )
        val clash = active.firstOrNull { it.id != exceptId && CategoryIcons.nameKey(it.name) == key }
        if (clash != null) {
            val kind = if (type == CategoryType.EXPENSE) "n expense" else "n income"
            throw CategoryError(
                "You already have a$kind category called \"${clash.name}\".",
                clash.name,
            )
        }
    }

    private fun renumber(d: SQLiteDatabase, type: String, orderedIds: List<Long>) {
        orderedIds.forEachIndexed { idx, id ->
            d.update(
                "categories",
                ContentValues().apply { put("position", idx + 1L) },
                "id = ? AND type = ?",
                arrayOf(id.toString(), type),
            )
        }
    }

    private fun placeAt(d: SQLiteDatabase, type: String, id: Long, position: Long) {
        val rows = queryCategories(
            d,
            "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories " +
                "WHERE type = ? AND archived_at IS NULL ORDER BY position, id",
            arrayOf(type),
        ).filter { it.id != id }
        val at = rows.count { it.position < position }
        val ids = rows.map { it.id }.toMutableList()
        ids.add(at, id)
        renumber(d, type, ids)
    }

    private fun nextPosition(d: SQLiteDatabase, type: String): Long {
        d.rawQuery(
            "SELECT coalesce(max(position), 0) FROM categories WHERE type = ? AND archived_at IS NULL",
            arrayOf(type),
        ).use { c ->
            return if (c.moveToFirst()) c.getLong(0) + 1L else 1L
        }
    }

    fun create(db: DayBookDb, type: String, input: CategoryInput, now: Long = System.currentTimeMillis()): Long {
        val c = clean(input)
        return db.write { d ->
            assertNameFree(d, type, c.name)
            d.insertOrThrow("categories", null, ContentValues().apply {
                put("name", c.name)
                put("type", type)
                put("icon", c.icon)
                put("is_emoji", if (c.isEmoji) 1 else 0)
                put("color", c.color)
                put("position", nextPosition(d, type))
                put("created_at", now)
            })
        }
    }

    fun update(db: DayBookDb, id: Long, input: CategoryInput) {
        db.write { d -> updateIn(d, id, input) }
    }

    private fun updateIn(d: SQLiteDatabase, id: Long, input: CategoryInput) {
        val current = getIn(d, id) ?: throw CategoryError("This category no longer exists.")
        val c = clean(input, current.name)
        if (current.archivedAt == null && CategoryIcons.nameKey(c.name) != CategoryIcons.nameKey(current.name)) {
            assertNameFree(d, current.type, c.name, id)
        }
        d.update(
            "categories",
            ContentValues().apply {
                put("name", c.name)
                put("icon", c.icon)
                put("is_emoji", if (c.isEmoji) 1 else 0)
                put("color", c.color)
            },
            "id = ?",
            arrayOf(id.toString()),
        )
    }

    fun archive(db: DayBookDb, id: Long, now: Long = System.currentTimeMillis()) {
        db.write { d ->
            val current = getIn(d, id) ?: return@write
            if (current.archivedAt != null) return@write
            val activeCount = d.rawQuery(
                "SELECT count(*) FROM categories WHERE type = ? AND archived_at IS NULL",
                arrayOf(current.type),
            ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            if (activeCount <= 1L) {
                throw CategoryError("Keep at least one category, or there would be nothing to pick when adding.")
            }
            d.update("categories", ContentValues().apply { put("archived_at", now) }, "id = ?", arrayOf(id.toString()))
        }
    }

    fun restore(db: DayBookDb, id: Long, position: Long? = null) {
        db.write { d -> restoreIn(d, id, position) }
    }

    private fun restoreIn(d: SQLiteDatabase, id: Long, position: Long?) {
        val current = getIn(d, id) ?: return
        if (current.archivedAt == null) return
        assertNameFree(d, current.type, current.name)
        d.update(
            "categories",
            ContentValues().apply {
                putNull("archived_at")
                put("position", nextPosition(d, current.type))
            },
            "id = ?",
            arrayOf(id.toString()),
        )
        if (position != null) placeAt(d, current.type, id, position)
    }

    fun updateAndRestore(db: DayBookDb, id: Long, input: CategoryInput) {
        db.write { d ->
            updateIn(d, id, input)
            restoreIn(d, id, null)
        }
    }

    fun delete(db: DayBookDb, id: Long): Category? {
        if (entryCountFor(db, id) > 0L) {
            throw CategoryError("This category has entries. Archive it instead, so they keep it.")
        }
        return db.write { d ->
            val current = getIn(d, id) ?: return@write null
            if (current.archivedAt == null) {
                val activeCount = d.rawQuery(
                    "SELECT count(*) FROM categories WHERE type = ? AND archived_at IS NULL",
                    arrayOf(current.type),
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
                if (activeCount <= 1L) {
                    throw CategoryError("Keep at least one category, or there would be nothing to pick when adding.")
                }
            }
            d.delete("categories", "id = ?", arrayOf(id.toString()))
            current
        }
    }

    fun undelete(db: DayBookDb, row: Category, now: Long = System.currentTimeMillis()) {
        db.write { d ->
            var archivedAt = row.archivedAt
            if (archivedAt == null) {
                try {
                    assertNameFree(d, row.type, row.name)
                } catch (_: CategoryError) {
                    archivedAt = now
                }
            }
            val inserted = d.insertWithOnConflict("categories", null, ContentValues().apply {
                put("id", row.id)
                put("name", row.name)
                put("type", row.type)
                put("icon", row.icon)
                put("is_emoji", if (row.isEmoji) 1 else 0)
                put("color", row.color)
                put("position", row.position)
                if (archivedAt == null) putNull("archived_at") else put("archived_at", archivedAt)
                put("created_at", row.createdAt)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            if (inserted != -1L && archivedAt == null) placeAt(d, row.type, row.id, row.position)
        }
    }

    fun reorder(db: DayBookDb, type: String, orderedIds: List<Long>) {
        db.write { d -> renumber(d, type, orderedIds) }
    }

    fun move(db: DayBookDb, id: Long, direction: Int): Boolean {
        val current = db.query(
            "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories WHERE id = ?",
            arrayOf(id),
        ) { it.toCategory() }.firstOrNull() ?: return false
        if (current.archivedAt != null) return false
        val ids = list(db, current.type).first.map { it.category.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + direction
        if (from < 0 || to < 0 || to >= ids.size) return false
        val tmp = ids[from]
        ids[from] = ids[to]
        ids[to] = tmp
        reorder(db, current.type, ids)
        return true
    }

    private fun Cursor.toCategory() = Category(
        id = getLong(0),
        name = getString(1),
        type = getString(2),
        icon = getString(3),
        isEmoji = getLong(4) == 1L,
        color = getString(5),
        position = getLong(6),
        archivedAt = if (isNull(7)) null else getLong(7),
        createdAt = getLong(8),
    )
}
