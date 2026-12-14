package app.daybook.data

import android.content.Context
import android.content.Intent

/** A Drive in memory and a sign-in that always says yes, for tests. */
class FakeStore : CloudStore {
    val files = mutableListOf<Pair<CloudFile, String>>()
    var clock = System.currentTimeMillis()
    /** Tokens that count as expired: the call fails as unauthorized. */
    val expired = mutableSetOf<String>()

    private fun check(token: String) { if (token in expired) throw CloudError("expired", unauthorized = true) }

    override fun list(token: String): List<CloudFile> { check(token); return files.map { it.first }.sortedByDescending { it.createdAt } }
    override fun upload(token: String, name: String, text: String, entries: Int): CloudFile {
        check(token)
        val f = CloudFile("id${files.size + 1}", name, clock++, text.length.toLong(), entries)
        files += f to text
        return f
    }
    override fun download(token: String, id: String): String { check(token); return files.first { it.first.id == id }.second }
    override fun delete(token: String, id: String) { check(token); files.removeAll { it.first.id == id } }
}

class FakeAuth(var email: String? = "test.person@example.com") : CloudAuth {
    var tokens = 0
    var signedOut = false
    override suspend fun authorize(context: Context): AuthOutcome = AuthOutcome.Token("token${++tokens}", email)
    override fun fromIntent(context: Context, data: Intent?): AuthOutcome = AuthOutcome.Failed("not used")
    override suspend fun clearToken(context: Context, token: String) {}
    override suspend fun signOut(context: Context, email: String?) { signedOut = true }
}
