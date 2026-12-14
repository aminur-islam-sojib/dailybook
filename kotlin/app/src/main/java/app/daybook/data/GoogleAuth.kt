package app.daybook.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What asking Google for access gave. */
sealed interface AuthOutcome {
    /** Access granted: a short-lived token for Drive, and the account's email when Google shares it. */
    data class Token(val token: String, val email: String?) : AuthOutcome
    /** Google needs the person to pick an account or agree first: launch this, then call [CloudAuth.fromIntent]. */
    data class NeedsConsent(val intent: PendingIntent) : AuthOutcome
    data class Failed(val message: String) : AuthOutcome
}

/** Google sign-in for Drive backups. Tests use a fake. */
interface CloudAuth {
    suspend fun authorize(context: Context): AuthOutcome
    fun fromIntent(context: Context, data: Intent?): AuthOutcome
    /** Forgets a token that stopped working, so the next authorize gets a fresh one. */
    suspend fun clearToken(context: Context, token: String)
    /** Takes back DayBook's access to Drive. */
    suspend fun signOut(context: Context, email: String?)
}

/** Which sign-in and cloud the app uses; tests swap in fakes. */
object Cloud {
    var auth: CloudAuth = GoogleAuth
    var store: CloudStore = GoogleDrive
}

/**
 * Google's Authorization API (Play services). Asks only for Drive's hidden
 * app folder and the email address (to show who is signed in). No client id
 * in the code: Google matches the app by its package name and signing key,
 * registered in Google Cloud (docs/RELEASE-KEY-AND-DRIVE.md).
 */
object GoogleAuth : CloudAuth {
    private val SCOPES = listOf(Scope("https://www.googleapis.com/auth/drive.appdata"), Scope("email"))

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }

    private fun outcome(r: AuthorizationResult): AuthOutcome {
        val pending = r.pendingIntent
        if (r.hasResolution() && pending != null) return AuthOutcome.NeedsConsent(pending)
        val token = r.accessToken ?: return AuthOutcome.Failed("Google didn't give access to Drive. Try again.")
        @Suppress("DEPRECATION")
        val email = runCatching { r.toGoogleSignInAccount()?.email }.getOrNull()
        return AuthOutcome.Token(token, email)
    }

    private fun failed(e: Exception): AuthOutcome.Failed {
        val code = (e as? ApiException)?.statusCode
        return AuthOutcome.Failed(
            when (code) {
                CommonStatusCodes.CANCELED -> "Sign-in was cancelled."
                CommonStatusCodes.NETWORK_ERROR -> "Couldn't reach Google. Check your internet and try again."
                CommonStatusCodes.DEVELOPER_ERROR -> "Google sign-in isn't set up for this copy of DayBook yet. Its signing key must be registered in Google Cloud."
                CommonStatusCodes.API_NOT_CONNECTED -> "Google sign-in needs Google Play services on this phone."
                else -> "Couldn't sign in to Google${code?.let { " (error $it)" }.orEmpty()}. Try again."
            },
        )
    }

    override suspend fun authorize(context: Context): AuthOutcome = try {
        val request = AuthorizationRequest.builder().setRequestedScopes(SCOPES).build()
        outcome(Identity.getAuthorizationClient(context).authorize(request).await())
    } catch (e: Exception) {
        failed(e)
    }

    override fun fromIntent(context: Context, data: Intent?): AuthOutcome = try {
        outcome(Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data))
    } catch (e: Exception) {
        failed(e)
    }

    override suspend fun clearToken(context: Context, token: String) {
        runCatching { Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
    }

    override suspend fun signOut(context: Context, email: String?) {
        runCatching {
            val b = RevokeAccessRequest.builder().setScopes(SCOPES)
            if (email != null && "@" in email) b.setAccount(android.accounts.Account(email, "com.google"))
            Identity.getAuthorizationClient(context).revokeAccess(b.build()).await()
        }
    }
}
