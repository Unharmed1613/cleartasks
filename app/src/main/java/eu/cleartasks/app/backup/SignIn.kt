package eu.cleartasks.app.backup

import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException
import org.json.JSONObject

/** The service answered, but not with what it was asked for; later it may. */
open class ServiceException(message: String) : IOException(message)

/** There is no room left in the user's storage. */
class StorageFullException : ServiceException("Storage full")

/** The service no longer lets the app in. Only signing in again helps. */
class SignInNeededException : IOException("Not signed in")

class Tokens(val access: String, val refresh: String?, val expiresAt: Long)

/** Signing in to Koofr or Dropbox, on their page in the browser. Google has [GoogleAccess]. */
class BrowserSignIn(
    private val registration: Registration,
    /** The package of the app, which is also the scheme that leads back to it. */
    private val scheme: String,
    private val transport: Transport,
    private val now: () -> Long,
) {
    fun begin(service: BackupService) = PendingSignIn(service, randomText(), randomText(), now())

    fun isFresh(pending: PendingSignIn) = now() - pending.startedAt in 0..SIGN_IN_MILLIS

    fun pageFor(pending: PendingSignIn): String = when (pending.service) {
        BackupService.KOOFR -> "https://app.koofr.net/oauth2/auth?" + formOf(
            "client_id" to registration.koofrClientId,
            "response_type" to "code",
            "scope" to "mounts.read files.read files.edit",
            "redirect_uri" to redirect(pending.service),
            "state" to pending.state,
        )
        BackupService.DROPBOX -> "https://www.dropbox.com/oauth2/authorize?" + formOf(
            "client_id" to registration.dropboxAppKey,
            "response_type" to "code",
            "token_access_type" to "offline",
            "redirect_uri" to redirect(pending.service),
            "state" to pending.state,
            "code_challenge" to challengeOf(pending.verifier),
            "code_challenge_method" to "S256",
        )
        BackupService.GOOGLE_DRIVE, BackupService.FOLDER -> notInTheBrowser()
    }

    fun exchange(pending: PendingSignIn, code: String): Tokens {
        val proof = when (pending.service) {
            BackupService.DROPBOX -> arrayOf("code_verifier" to pending.verifier)
            else -> emptyArray()
        }
        val tokens = ask(
            pending.service,
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to redirect(pending.service),
            *proof,
        )
        if (tokens.refresh == null) throw ServiceException("No refresh token")
        return tokens
    }

    fun renew(service: BackupService, refreshToken: String): Tokens =
        ask(service, "grant_type" to "refresh_token", "refresh_token" to refreshToken)

    private fun redirect(service: BackupService) = "$scheme://oauth/${service.name.lowercase()}"

    private fun ask(service: BackupService, vararg fields: Pair<String, String>): Tokens {
        val (url, app) = when (service) {
            BackupService.KOOFR -> "https://app.koofr.net/oauth2/token" to arrayOf(
                "client_id" to registration.koofrClientId,
                "client_secret" to registration.koofrClientSecret,
            )
            BackupService.DROPBOX ->
                "https://api.dropboxapi.com/oauth2/token" to arrayOf("client_id" to registration.dropboxAppKey)
            BackupService.GOOGLE_DRIVE, BackupService.FOLDER -> notInTheBrowser()
        }
        val response = transport.send(
            HttpRequest(
                "POST",
                url,
                mapOf("Content-Type" to "application/x-www-form-urlencoded"),
                formOf(*fields, *app).toByteArray(),
            ),
        )
        if (response.status in 400..401 && jsonOf(response.text)?.textOf("error") == "invalid_grant") {
            throw SignInNeededException()
        }
        if (!response.ok) throw ServiceException("Token: ${response.status}")
        val answer = jsonOf(response.text)
        return Tokens(
            access = answer?.textOf("access_token") ?: throw ServiceException("No access token"),
            refresh = answer.textOf("refresh_token"),
            // A minute early, so that it does not run out on the way.
            expiresAt = now() + (answer.optLong("expires_in", 3600) - 60).coerceAtLeast(0) * 1000,
        )
    }

    private fun notInTheBrowser(): Nothing = error("Only Koofr and Dropbox are signed in to in the browser")

    companion object {
        const val SIGN_IN_MILLIS = 15 * 60 * 1000L
    }
}

fun interface Access {
    /** A token to ask with; [refused] is one that the service has just turned down. */
    suspend fun token(refused: String?): String
}

/** The tokens of the link with [linkId], renewed when they run out. */
class LinkAccess(
    private val linkId: String,
    private val store: LinkStore,
    private val signIn: BrowserSignIn,
    private val now: () -> Long,
) : Access {
    private val mutex = Mutex()

    override suspend fun token(refused: String?): String = mutex.withLock {
        val current = store.link.value?.takeIf { it.id == linkId } ?: throw SignInNeededException()
        val usable = if (refused == null) now() < current.expiresAt else current.accessToken != refused
        if (usable) return current.accessToken
        val tokens = signIn.renew(current.service, current.refreshToken)
        store.update(linkId) {
            it.copy(
                accessToken = tokens.access,
                refreshToken = tokens.refresh ?: it.refreshToken,
                expiresAt = tokens.expiresAt,
            )
        }
        tokens.access
    }
}

internal fun challengeOf(verifier: String): String = Base64.getUrlEncoder().withoutPadding()
    .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

private fun randomText(): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))

/** Null when it is not an object. */
internal fun jsonOf(text: String): JSONObject? = try {
    JSONObject(text)
} catch (_: JSONException) {
    null
}

/** Null when it is missing, empty or something else. */
internal fun JSONObject.textOf(name: String): String? = (opt(name) as? String)?.ifEmpty { null }
