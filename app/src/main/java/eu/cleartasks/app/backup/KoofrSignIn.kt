package eu.cleartasks.app.backup

import java.io.IOException
import java.security.SecureRandom
import java.util.Base64
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException
import org.json.JSONObject

/** Koofr answered, but not with what it was asked for; later it may. */
open class KoofrException(message: String) : IOException(message)

/** There is no room left in the user's Koofr. */
class StorageFullException : KoofrException("Storage full")

/** Koofr no longer lets the app in. Only signing in again helps. */
class SignInNeededException : IOException("Not signed in")

/** How cleartasks is registered with Koofr (app.koofr.net, Preferences, Developer, OAuth applications). */
class KoofrKeys(val clientId: String, val clientSecret: String) {
    companion object {
        /**
         * The secret is public on purpose, as in clearnotes: Koofr has no PKCE yet and lets public
         * apps carry it. Once Koofr has PKCE, switch to it and drop the secret.
         */
        val REGISTERED = KoofrKeys(
            clientId = "PLJP65IU4S5QLDGGRWNLBQ7VFVHKJS2M",
            clientSecret = "G7XGULPFTWDRYGZKHDZAHCQT7HXFUJ5I3FKU2WKIBHOECJW5ML43ASGDWPX2DWDQ",
        )
    }
}

class Tokens(val access: String, val refresh: String?, val expiresAt: Long)

/** Signing in on Koofr's page in the browser. */
class KoofrSignIn(
    private val keys: KoofrKeys,
    /** The package of the app, which is also the scheme that leads back to it. */
    scheme: String,
    private val transport: Transport,
    private val now: () -> Long,
) {
    private val redirect = "$scheme://oauth/koofr"

    fun begin() = PendingSignIn(randomText(), now())

    fun isFresh(pending: PendingSignIn) = now() - pending.startedAt in 0..SIGN_IN_MILLIS

    fun pageFor(pending: PendingSignIn): String = "https://app.koofr.net/oauth2/auth?" + formOf(
        "client_id" to keys.clientId,
        "response_type" to "code",
        "scope" to "mounts.read files.read files.edit",
        "redirect_uri" to redirect,
        "state" to pending.state,
    )

    fun exchange(code: String): Tokens {
        val tokens = ask("grant_type" to "authorization_code", "code" to code, "redirect_uri" to redirect)
        if (tokens.refresh == null) throw KoofrException("No refresh token")
        return tokens
    }

    fun renew(refreshToken: String): Tokens =
        ask("grant_type" to "refresh_token", "refresh_token" to refreshToken)

    private fun ask(vararg fields: Pair<String, String>): Tokens {
        val response = transport.send(
            HttpRequest(
                "POST",
                "https://app.koofr.net/oauth2/token",
                mapOf("Content-Type" to "application/x-www-form-urlencoded"),
                formOf(*fields, "client_id" to keys.clientId, "client_secret" to keys.clientSecret).toByteArray(),
            ),
        )
        if (response.status in 400..401 && jsonOf(response.text)?.textOf("error") == "invalid_grant") {
            throw SignInNeededException()
        }
        if (!response.ok) throw KoofrException("Token: ${response.status}")
        val answer = jsonOf(response.text)
        return Tokens(
            access = answer?.textOf("access_token") ?: throw KoofrException("No access token"),
            refresh = answer.textOf("refresh_token"),
            // A minute early, so that it does not run out on the way.
            expiresAt = now() + (answer.optLong("expires_in", 3600) - 60).coerceAtLeast(0) * 1000,
        )
    }

    companion object {
        const val SIGN_IN_MILLIS = 15 * 60 * 1000L
    }
}

fun interface Access {
    /** A token to ask with; [refused] is one that Koofr has just turned down. */
    suspend fun token(refused: String?): String
}

/** The tokens of the link with [linkId], renewed when they run out. */
class LinkAccess(
    private val linkId: String,
    private val store: LinkStore,
    private val signIn: KoofrSignIn,
    private val now: () -> Long,
) : Access {
    private val mutex = Mutex()

    override suspend fun token(refused: String?): String = mutex.withLock {
        val current = store.link.value?.takeIf { it.id == linkId } ?: throw SignInNeededException()
        val usable = if (refused == null) now() < current.expiresAt else current.accessToken != refused
        if (usable) return current.accessToken
        val tokens = signIn.renew(current.refreshToken)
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
