package eu.cleartasks.app.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** Why there is no backup, where the user can do something about it or should know. */
enum class BackupProblem { NO_ANSWER, SIGN_IN_AGAIN, STORAGE_FULL, TOO_LARGE, FOLDER_GONE }

/** The connection to one of the services or to a folder, and what became of the last backup. Moments are epoch milliseconds. */
data class BackupLink(
    /** Tells this connection from a later one, which work begun for this one must not touch. */
    val id: String = UUID.randomUUID().toString(),
    val service: BackupService,
    /** Empty for a folder and for Google, as are the next two: Play services keep the tokens. */
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAt: Long = 0,
    /**
     * The address of the Google account or the name of the folder; null for the others, which would want a
     * further permission to tell.
     */
    val account: String? = null,
    /** Where the folder is; null for a service. */
    val folder: String? = null,
    val savedAt: Long? = null,
    /** The [fingerprint] of what was saved then. */
    val savedPrint: String? = null,
    val problem: BackupProblem? = null,
    /** The user has said what to do with backups found when connecting, or there were none. */
    val settled: Boolean = false,
    /** Such backups have been found, so the user has to be asked. */
    val found: Boolean = false,
    /** Since when there have been changes that are in no backup. */
    val unsavedSince: Long? = null,
    /** The user has been told that backups have not worked for days. */
    val warned: Boolean = false,
)

/** A sign-in that is under way in the browser. */
data class PendingSignIn(
    val service: BackupService,
    val state: String,
    /** Proves to Dropbox that the answer comes back to the app that asked. */
    val verifier: String,
    val startedAt: Long,
)

/** Turns text into bytes for the disk and back; null for bytes it cannot read. */
interface Sealer {
    @Throws(IOException::class)
    fun seal(text: String): ByteArray
    fun open(bytes: ByteArray): String?
}

/** Keeps the connection in [file]. What cannot be read counts as not connected. */
class LinkStore(private val file: File, private val sealer: Sealer) {
    private var pending: PendingSignIn? = null
    private val links = MutableStateFlow<BackupLink?>(null)

    val link: StateFlow<BackupLink?> = links.asStateFlow()

    init {
        val stored = try {
            if (file.exists()) sealer.open(file.readBytes())?.let(::jsonOf) else null
        } catch (_: IOException) {
            null
        }
        links.value = stored?.optJSONObject("link")?.toLink()
        pending = stored?.optJSONObject("signIn")?.toPending()
    }

    /** Changes the link with [id]; does nothing when it has been cut or replaced since. */
    @Synchronized
    fun update(id: String, change: (BackupLink) -> BackupLink) {
        val old = links.value?.takeIf { it.id == id } ?: return
        val new = change(old)
        if (new != old) save(new, pending)
    }

    @Synchronized
    fun connect(link: BackupLink) = save(link, null)

    @Synchronized
    fun disconnect() = save(null, null)

    @Synchronized
    fun begin(signIn: PendingSignIn) = save(links.value, signIn)

    /** The sign-in that waits for this answer; each one counts for one answer only. */
    @Synchronized
    fun takeSignIn(state: String): PendingSignIn? {
        val signIn = pending?.takeIf { it.state == state } ?: return null
        save(links.value, null)
        return signIn
    }

    private fun save(link: BackupLink?, signIn: PendingSignIn?) {
        val json = JSONObject().put("link", link?.toJson()).put("signIn", signIn?.toJson())
        // Written aside first, so that a crash leaves the old one.
        val next = File(file.path + ".new")
        next.writeBytes(sealer.seal(json.toString()))
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        pending = signIn
        links.value = link
    }
}

private fun BackupLink.toJson() = JSONObject()
    .put("id", id)
    .put("service", service.name)
    .put("account", account)
    .put("folder", folder)
    .put("access", accessToken)
    .put("refresh", refreshToken)
    .put("expiresAt", expiresAt)
    .put("savedAt", savedAt)
    .put("savedPrint", savedPrint)
    .put("problem", problem?.name)
    .put("settled", settled)
    .put("found", found)
    .put("unsavedSince", unsavedSince)
    .put("warned", warned)

private fun JSONObject.toLink(): BackupLink? {
    val service = serviceOf() ?: return null
    val google = service == BackupService.GOOGLE_DRIVE
    val folder = service == BackupService.FOLDER
    return BackupLink(
        id = textOf("id") ?: return null,
        service = service,
        accessToken = textOf("access") ?: if (google || folder) "" else return null,
        refreshToken = textOf("refresh") ?: if (google || folder) "" else return null,
        account = textOf("account") ?: if (google) return null else null,
        folder = textOf("folder") ?: if (folder) return null else null,
        expiresAt = optLong("expiresAt"),
        savedAt = momentOf("savedAt"),
        savedPrint = textOf("savedPrint"),
        problem = BackupProblem.entries.firstOrNull { it.name == textOf("problem") },
        settled = optBoolean("settled"),
        found = optBoolean("found"),
        unsavedSince = momentOf("unsavedSince"),
        warned = optBoolean("warned"),
    )
}

private fun PendingSignIn.toJson() = JSONObject()
    .put("service", service.name)
    .put("state", state)
    .put("verifier", verifier)
    .put("startedAt", startedAt)

private fun JSONObject.toPending(): PendingSignIn? {
    return PendingSignIn(
        service = serviceOf() ?: return null,
        state = textOf("state") ?: return null,
        verifier = textOf("verifier") ?: return null,
        startedAt = optLong("startedAt"),
    )
}

/** Links from before there was a choice name none: they lead to Koofr. */
private fun JSONObject.serviceOf(): BackupService? {
    val name = textOf("service") ?: return BackupService.KOOFR
    return BackupService.entries.firstOrNull { it.name == name }
}

private fun JSONObject.momentOf(name: String): Long? = if (has(name)) optLong(name) else null

/** With a key that never leaves the keystore of the device. */
object KeystoreSealer : Sealer {
    private const val KEY = "backup-link"
    private const val STORE = "AndroidKeyStore"
    private const val CIPHER = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12

    override fun seal(text: String): ByteArray = try {
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, key() ?: newKey())
        cipher.iv + cipher.doFinal(text.toByteArray())
    } catch (e: GeneralSecurityException) {
        throw IOException(e)
    } catch (e: ProviderException) {
        throw IOException(e)
    }

    override fun open(bytes: ByteArray): String? = try {
        val key = key()
        if (key == null || bytes.size <= IV_BYTES) {
            null
        } else {
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, IV_BYTES))
            cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString()
        }
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: ProviderException) {
        null
    }

    private fun key(): SecretKey? =
        KeyStore.getInstance(STORE).apply { load(null) }.getKey(KEY, null) as SecretKey?

    private fun newKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
        init(
            KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        generateKey()
    }
}

/** Outside of any backup by Android: a second phone must not get the tokens of the first. */
fun linkFile(context: Context) = File(context.noBackupFilesDir, "backup-link")

/** Tells the backups of this installation from those of others; made up at the first call. */
fun installId(context: Context): String {
    val file = File(context.noBackupFilesDir, "install-id")
    if (file.exists()) file.readText().takeIf(::isInstallId)?.let { return it }
    return newInstallId().also(file::writeText)
}
