package app.daybook.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant

/** A backup file in the person's Google Drive. */
data class CloudFile(val id: String, val name: String, val createdAt: Long, val size: Long, val entries: Int?)

/** unauthorized: the sign-in token ran out or was taken back; sign in again. */
class CloudError(message: String, val unauthorized: Boolean = false) : Exception(message)

/** Where cloud backups live. Tests use a fake. */
interface CloudStore {
    fun list(token: String): List<CloudFile>
    fun upload(token: String, name: String, text: String, entries: Int): CloudFile
    fun download(token: String, id: String): String
    fun delete(token: String, id: String)
}

/**
 * Google Drive's hidden app folder ("appDataFolder"): only DayBook can see
 * it, and DayBook can't see anything else in the person's Drive. Plain HTTPS
 * calls to the Drive v3 REST API, so no big client library.
 */
object GoogleDrive : CloudStore {
    /** Backups kept in Drive; older ones are deleted after an upload. */
    const val KEEP = 10

    private const val API = "https://www.googleapis.com/drive/v3/files"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
    private const val FIELDS = "id,name,createdTime,size,appProperties"

    private fun call(method: String, url: String, token: String, contentType: String? = null, body: ByteArray? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", contentType)
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            if (code == 401) throw CloudError("Your Google sign-in ran out. Sign in again.", unauthorized = true)
            if (code !in 200..299) {
                val detail = runCatching { c.errorStream?.use { it.readBytes().decodeToString() } }.getOrNull().orEmpty()
                throw CloudError(messageFor(code, detail))
            }
            return c.inputStream.use { it.readBytes().decodeToString() }
        } catch (e: IOException) {
            throw CloudError("Couldn't reach Google Drive. Check your internet and try again.")
        } finally {
            c.disconnect()
        }
    }

    private fun messageFor(code: Int, detail: String): String = when {
        code == 403 && "storageQuotaExceeded" in detail -> "Your Google Drive is full. Free some space, then try again."
        code == 403 && ("accessNotConfigured" in detail || "SERVICE_DISABLED" in detail) ->
            "Google Drive isn't turned on for this app yet (Drive API in Google Cloud)."
        code == 403 -> "Google Drive refused the request. Sign out and sign in again."
        code == 404 -> "That backup is no longer in Google Drive."
        code >= 500 -> "Google Drive is having trouble. Try again in a minute."
        else -> "Google Drive said no (error $code)."
    }

    internal fun parseFile(o: JsonObject): CloudFile {
        fun s(k: String) = (o[k] as? JsonPrimitive)?.content
        val props = o["appProperties"] as? JsonObject
        return CloudFile(
            id = s("id") ?: throw CloudError("Google Drive sent a file without an id."),
            name = s("name").orEmpty(),
            createdAt = s("createdTime")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L,
            size = s("size")?.toLongOrNull() ?: 0L,
            entries = (props?.get("entries") as? JsonPrimitive)?.content?.toIntOrNull(),
        )
    }

    override fun list(token: String): List<CloudFile> {
        val q = "spaces=appDataFolder&orderBy=${enc("createdTime desc")}&pageSize=100&fields=${enc("files($FIELDS)")}"
        val root = Json.parseToJsonElement(call("GET", "$API?$q", token)) as JsonObject
        return (root["files"] as? JsonArray).orEmpty().map { parseFile(it as JsonObject) }.sortedByDescending { it.createdAt }
    }

    override fun upload(token: String, name: String, text: String, entries: Int): CloudFile {
        val meta = buildJsonObject {
            put("name", name)
            put("mimeType", "application/json")
            put("parents", buildJsonArray { add(JsonPrimitive("appDataFolder")) })
            put("appProperties", buildJsonObject { put("entries", entries.toString()) })
        }
        val boundary = "daybook-${System.nanoTime()}"
        val body = buildString {
            append("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n")
            append(meta.toString())
            append("\r\n--$boundary\r\nContent-Type: application/json\r\n\r\n")
            append(text)
            append("\r\n--$boundary--\r\n")
        }.toByteArray()
        val res = call("POST", "$UPLOAD?uploadType=multipart&fields=${enc(FIELDS)}", token, "multipart/related; boundary=$boundary", body)
        return parseFile(Json.parseToJsonElement(res) as JsonObject)
    }

    override fun download(token: String, id: String): String = call("GET", "$API/${enc(id)}?alt=media", token)

    override fun delete(token: String, id: String) {
        call("DELETE", "$API/${enc(id)}", token)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}

/** Deletes all but the newest [GoogleDrive.KEEP] backups. Failures don't matter: next time tries again. */
fun CloudStore.prune(token: String, keep: Int = GoogleDrive.KEEP) {
    list(token).sortedByDescending { it.createdAt }.drop(keep).forEach { runCatching { delete(token, it.id) } }
}
