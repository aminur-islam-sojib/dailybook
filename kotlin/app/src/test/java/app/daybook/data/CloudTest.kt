package app.daybook.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CloudTest {
    @Test fun readsADriveFile() {
        val o = Json.parseToJsonElement(
            """{"id":"abc","name":"daybook-backup-2026-12-14-1049.json","createdTime":"2026-12-14T04:49:00.123Z","size":"20480","appProperties":{"entries":"42"}}""",
        ) as JsonObject
        val f = GoogleDrive.parseFile(o)
        assertEquals(CloudFile("abc", "daybook-backup-2026-12-14-1049.json", java.time.Instant.parse("2026-12-14T04:49:00.123Z").toEpochMilli(), 20480, 42), f)
        val bare = GoogleDrive.parseFile(Json.parseToJsonElement("""{"id":"x"}""") as JsonObject)
        assertNull(bare.entries)
        assertEquals(0L, bare.createdAt)
    }

    @Test fun keepsOnlyTheNewestBackups() {
        val store = FakeStore()
        repeat(13) { store.upload("t", "b$it.json", "{}", it) }
        store.prune("t")
        assertEquals(GoogleDrive.KEEP, store.files.size)
        assertEquals((3..12).map { "b$it.json" }.toSet(), store.files.map { it.first.name }.toSet())
    }
}
