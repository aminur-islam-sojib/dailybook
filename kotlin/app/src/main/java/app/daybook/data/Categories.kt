package app.daybook.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import app.daybook.lib.CategoryIcons

/** What the category editor saves. */
data class CategoryInput(val name: String, val icon: String, val isEmoji: Boolean, val color: String)

/** A problem the user can fix (shown as it is). `duplicateOf` is set when the name is taken. */
class CategoryError(message: String, val duplicateOf: String? = null) : Exception(message)

data class CategoryRow(val category: Category, val entryCount: Long)

data class CategoryLists(val active: List<CategoryRow>, val archived: List<CategoryRow>)

/** Creating, editing, ordering, archiving and deleting categories. Port of src/db/categories.ts. */
class Categories(private val db: DayBookDb) {

    private fun readCategory(c: android.database.Cursor) = Category(
        c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4) == 1L, c.getString(5),
        c.getLong(6), if (c.isNull(7)) null else c.getLong(7), c.getLong(8),
    )

    private fun get(id: Long): Category? = db.query("$COLS WHERE id = ?", arrayOf(id), ::readCategory).firstOrNull()

    /** Active categories in the user's order, then archived ones (newest archived first), each with its entry count. */
    fun list(type: String): CategoryLists {
        val rows = db.query(
            "SELECT c.id, c.name, c.type, c.icon, c.is_emoji, c.color, c.position, c.archived_at, c.created_at, " +
                "(SELECT count(*) FROM entries e WHERE e.category_id = c.id) FROM categories c WHERE c.type = ? ORDER BY c.position, c.id",
            arrayOf(type),
        ) { CategoryRow(readCategory(it), it.getLong(9)) }
        return CategoryLists(
            rows.filter { it.category.archivedAt == null },
            rows.filter { it.category.archivedAt != null }.sortedByDescending { it.category.archivedAt ?: 0L },
        )
    }

    fun entryCountFor(id: Long): Long = db.longQuery("SELECT count(*) FROM entries WHERE category_id = ?", id)

    private fun clean(input: CategoryInput, previousName: String? = null): CategoryInput {
        CategoryIcons.nameProblem(input.name, previousName)?.let { throw CategoryError(it) }
        if (input.icon.isEmpty()) throw CategoryError("Pick an icon or emoji.")
        if (!Regex("^#[0-9A-Fa-f]{6}$").matches(input.color)) throw CategoryError("Pick a colour.")
        return input.copy(name = input.name.trim())
    }

    /** Active categories of a type may not share a name (case doesn't count). */
    private fun assertNameFree(type: String, name: String, exceptId: Long? = null) {
        val key = CategoryIcons.nameKey(name)
        val clash = db.query("SELECT id, name FROM categories WHERE type = ? AND archived_at IS NULL", arrayOf(type)) {
            it.getLong(0) to it.getString(1)
        }.firstOrNull { (id, n) -> id != exceptId && CategoryIcons.nameKey(n) == key }
        if (clash != null) {
            val kind = if (type == CategoryType.EXPENSE) "n expense" else "n income"
            throw CategoryError("You already have a$kind category called \"${clash.second}\".", clash.second)
        }
    }

    private fun activeIds(type: String, except: Long? = null): List<Pair<Long, Long>> = db.query(
        "SELECT id, position FROM categories WHERE type = ? AND archived_at IS NULL ORDER BY position, id",
        arrayOf(type),
    ) { it.getLong(0) to it.getLong(1) }.filter { it.first != except }

    private fun renumber(d: SQLiteDatabase, type: String, orderedIds: List<Long>) {
        orderedIds.forEachIndexed { i, id ->
            d.execSQL("UPDATE categories SET position = ? WHERE id = ? AND type = ?", arrayOf<Any>(i + 1, id, type))
        }
    }

    /** Puts an active category back where its saved position was, then numbers the list 1..N. */
    private fun placeAt(d: SQLiteDatabase, type: String, id: Long, position: Long) {
        val rows = activeIds(type, except = id)
        val at = rows.count { it.second < position }
        val ids = rows.map { it.first }.toMutableList()
        ids.add(at, id)
        renumber(d, type, ids)
    }

    private fun nextPosition(type: String): Long =
        db.longQuery("SELECT coalesce(max(position), 0) FROM categories WHERE type = ? AND archived_at IS NULL", type) + 1

    private fun activeCount(type: String) = db.longQuery("SELECT count(*) FROM categories WHERE type = ? AND archived_at IS NULL", type)

    fun create(type: String, input: CategoryInput, now: Long = System.currentTimeMillis()): Long {
        val c = clean(input)
        return db.write { d ->
            assertNameFree(type, c.name)
            d.insertOrThrow("categories", null, ContentValues().apply {
                put("name", c.name); put("type", type); put("icon", c.icon); put("is_emoji", if (c.isEmoji) 1 else 0)
                put("color", c.color); put("position", nextPosition(type)); put("created_at", now)
            })
        }
    }

    /** Name, icon and colour can change. The type can't: entries depend on it. */
    fun update(id: Long, input: CategoryInput) {
        db.write { d -> update(d, id, input) }
    }

    private fun update(d: SQLiteDatabase, id: Long, input: CategoryInput) {
        val current = get(id) ?: throw CategoryError("This category no longer exists.")
        val c = clean(input, current.name)
        // Only check when the name really changes, so an old clash doesn't block a colour change.
        if (current.archivedAt == null && CategoryIcons.nameKey(c.name) != CategoryIcons.nameKey(current.name)) {
            assertNameFree(current.type, c.name, id)
        }
        d.update("categories", ContentValues().apply {
            put("name", c.name); put("icon", c.icon); put("is_emoji", if (c.isEmoji) 1 else 0); put("color", c.color)
        }, "id = ?", arrayOf(id.toString()))
    }

    /** Hides a category from the Add sheet. Its entries keep it. */
    fun archive(id: Long, now: Long = System.currentTimeMillis()) {
        db.write { d ->
            val current = get(id)
            if (current == null || current.archivedAt != null) return@write
            if (activeCount(current.type) <= 1) throw CategoryError(KEEP_ONE)
            d.execSQL("UPDATE categories SET archived_at = ? WHERE id = ?", arrayOf<Any>(now, id))
        }
    }

    /** Brings an archived category back: at the end, or at `position` (Undo right after archiving). */
    fun restore(id: Long, position: Long? = null) {
        db.write { d -> restore(d, id, position) }
    }

    private fun restore(d: SQLiteDatabase, id: Long, position: Long? = null) {
        val current = get(id)
        if (current == null || current.archivedAt == null) return
        assertNameFree(current.type, current.name)
        d.execSQL("UPDATE categories SET archived_at = NULL, position = ? WHERE id = ?", arrayOf<Any>(nextPosition(current.type), id))
        if (position != null) placeAt(d, current.type, id, position)
    }

    /** Restore from the editor: saves the form first, so a new name can fix a clash. All or nothing. */
    fun updateAndRestore(id: Long, input: CategoryInput) {
        db.write { d ->
            update(d, id, input)
            restore(d, id)
        }
    }

    /** Deletes a category for good. Only when no entry uses it (otherwise archive it). */
    fun delete(id: Long): Category? = db.write { d ->
        if (entryCountFor(id) > 0) throw CategoryError("This category has entries. Archive it instead, so they keep it.")
        val current = get(id) ?: return@write null
        if (current.archivedAt == null && activeCount(current.type) <= 1) throw CategoryError(KEEP_ONE)
        d.delete("categories", "id = ?", arrayOf(id.toString()))
        current
    }

    /** Undo for delete: the row comes back as it was, in its old place; archived if its name was taken meanwhile. */
    fun undelete(row: Category, now: Long = System.currentTimeMillis()) {
        db.write { d ->
            var archivedAt = row.archivedAt
            if (archivedAt == null) {
                try {
                    assertNameFree(row.type, row.name)
                } catch (_: CategoryError) {
                    archivedAt = now
                }
            }
            val inserted = d.insertWithOnConflict("categories", null, ContentValues().apply {
                put("id", row.id); put("name", row.name); put("type", row.type); put("icon", row.icon)
                put("is_emoji", if (row.isEmoji) 1 else 0); put("color", row.color); put("position", row.position)
                put("archived_at", archivedAt); put("created_at", row.createdAt)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            if (inserted != -1L && archivedAt == null) placeAt(d, row.type, row.id, row.position)
        }
    }

    /** Saves a new order for the active categories of a type (ids top to bottom). */
    fun reorder(type: String, orderedIds: List<Long>) {
        db.write { d -> renumber(d, type, orderedIds) }
    }

    /** Moves one category up (-1) or down (+1). False at either end. */
    fun move(id: Long, direction: Int): Boolean {
        val current = get(id)
        if (current == null || current.archivedAt != null) return false
        val ids = list(current.type).active.map { it.category.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + direction
        if (from < 0 || to < 0 || to >= ids.size) return false
        ids[from] = ids[to].also { ids[to] = ids[from] }
        reorder(current.type, ids)
        return true
    }

    companion object {
        const val COLS = "SELECT id, name, type, icon, is_emoji, color, position, archived_at, created_at FROM categories"
        const val KEEP_ONE = "Keep at least one category, or there would be nothing to pick when adding."
    }
}
