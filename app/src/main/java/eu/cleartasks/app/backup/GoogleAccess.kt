package eu.cleartasks.app.backup

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What Play services say when the app asks for the user's Drive. */
sealed interface GoogleGrant {
    class Granted(val token: String) : GoogleGrant

    /** The user has to choose and agree first, in this window. */
    class Ask(val window: PendingIntent) : GoogleGrant
}

/** Signing in to Google. Everything throws an [IOException] when it fails. */
interface GoogleAccess {
    val available: Boolean
    suspend fun authorize(): GoogleGrant

    /** Reads the answer of the window; null when the user did not agree. */
    fun grantFrom(answer: Intent?): GoogleGrant?
    fun forAccount(account: String): Access
}

/** Play services keep the grant and the tokens. The app may only touch files it has made itself. */
class PlayGoogleAccess(private val context: Context) : GoogleAccess {
    private val client get() = Identity.getAuthorizationClient(context)

    override val available: Boolean
        get() = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    override suspend fun authorize(): GoogleGrant = withContext(Dispatchers.IO) {
        val request = request().setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT).build()
        await(client.authorize(request)).toGrant() ?: throw ServiceException("Neither token nor window")
    }

    override fun grantFrom(answer: Intent?): GoogleGrant? = try {
        client.getAuthorizationResultFromIntent(answer).toGrant()
    } catch (_: ApiException) {
        null
    }

    override fun forAccount(account: String) = Access { refused ->
        withContext(Dispatchers.IO) {
            if (refused != null) await(client.clearToken(ClearTokenRequest.builder().setToken(refused).build()))
            val request = request().setAccount(Account(account, "com.google")).build()
            when (val grant = await(client.authorize(request)).toGrant()) {
                is GoogleGrant.Granted -> grant.token
                is GoogleGrant.Ask -> throw SignInNeededException()
                null -> throw ServiceException("No token")
            }
        }
    }

    private fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE)))

    private fun AuthorizationResult.toGrant(): GoogleGrant? {
        val window = pendingIntent
        val token = accessToken
        return when {
            hasResolution() && window != null -> GoogleGrant.Ask(window)
            !token.isNullOrEmpty() -> GoogleGrant.Granted(token)
            else -> null
        }
    }

    private fun <T> await(task: Task<T>): T = try {
        Tasks.await(task, 30, TimeUnit.SECONDS)
    } catch (e: ExecutionException) {
        when ((e.cause as? ApiException)?.statusCode) {
            // The account has left the phone, or the grant was taken back.
            CommonStatusCodes.SIGN_IN_REQUIRED, CommonStatusCodes.INVALID_ACCOUNT,
            CommonStatusCodes.RESOLUTION_REQUIRED,
            -> throw SignInNeededException()
            // No reason to trouble the user, as with the other services.
            CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> throw IOException(e)
            else -> throw ServiceException("Play services: ${e.cause}")
        }
    } catch (e: TimeoutException) {
        throw IOException(e)
    }

    private companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}
