package eu.cleartasks.app.backup

import eu.cleartasks.app.data.ExportedTasks
import java.io.IOException
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the data page says once. */
enum class BackupMessage { CONNECTED, NOT_CONNECTED, NOTHING_TO_SAVE, SAVED, NOT_SAVED, NO_BACKUPS, NOT_READ }

/** [ASKING]: the user first has to say whether to restore one of the backups that are there. */
enum class SaveResult { SAVED, UNCHANGED, EMPTY, NOT_CONNECTED, ASKING, RETRY, FAILED }

/** What [Backups] needs of the system. */
interface BackupSystem {
    /** Has [Backups.save] called after [wait], once there is a network, and after [atLatest] without one. */
    fun schedule(wait: Duration, atLatest: Duration?)
    val isScheduled: Boolean
    fun cancelScheduled()

    /** Tells the user that backups have not worked for days; false when that cannot be shown. */
    fun warn(): Boolean
    fun cancelWarning()
}

/** Keeps a backup for each day with changes in the user's Koofr, the last [KEPT] of them. */
class Backups(
    private val store: LinkStore,
    private val signIn: KoofrSignIn,
    private val transport: Transport,
    private val installId: () -> String,
    private val export: suspend () -> ExportedTasks,
    private val clock: () -> ZonedDateTime,
    private val system: BackupSystem,
) {
    private val saving = Mutex()
    private val messages = MutableStateFlow<BackupMessage?>(null)

    val link: StateFlow<BackupLink?> = store.link
    val message: StateFlow<BackupMessage?> = messages.asStateFlow()

    fun tell(message: BackupMessage) {
        messages.value = message
    }

    fun messageShown() {
        messages.value = null
    }

    /** A list or task has changed. */
    suspend fun changed() = withContext(Dispatchers.IO) {
        val link = link.value ?: return@withContext
        if (link.unsavedSince == null) remember(link.id) { it.copy(unsavedSince = millis()) }
        schedule()
    }

    /** The app has been opened. Finds what [changed] was not told of. */
    suspend fun started() = withContext(Dispatchers.IO) {
        if (link.value != null && !system.isScheduled) schedule()
    }

    /** Some minutes after the last change, but not more often than once an hour. */
    private fun schedule() {
        val link = link.value ?: return
        val now = millis()
        // A clock that was set back must not put it off for longer than that.
        val pause = link.savedAt?.let { (it + PAUSE.toMillis() - now).coerceAtMost(PAUSE.toMillis()) } ?: 0
        val wait = maxOf(WAIT.toMillis(), pause)
        val atLatest = link.unsavedSince?.takeUnless { link.warned }
            ?.let { (it + PATIENCE.toMillis() - now).coerceAtLeast(wait) }
        system.schedule(Duration.ofMillis(wait), atLatest?.let(Duration::ofMillis))
    }

    /** The page to sign in on; null when that cannot be begun. The answer goes to [finishSignIn]. */
    suspend fun signInPage(): String? = withContext(Dispatchers.IO) {
        try {
            signIn.pageFor(signIn.begin().also(store::begin))
        } catch (_: IOException) {
            null
        }
    }

    /** Takes what the browser came back with; [code] is null when the user said no. */
    suspend fun finishSignIn(state: String?, code: String?): Unit = withContext(Dispatchers.IO) {
        try {
            // Any app can send such an answer, so one that nobody waits for is not worth a word.
            val pending = state?.let(store::takeSignIn) ?: return@withContext
            if (code.isNullOrBlank() || !signIn.isFresh(pending)) return@withContext tell(BackupMessage.NOT_CONNECTED)
            val tokens = signIn.exchange(code)
            val fresh = BackupLink(
                accessToken = tokens.access,
                refreshToken = tokens.refresh.orEmpty(),
                expiresAt = tokens.expiresAt,
            )
            // Signed in again, there is nothing to ask. It may be another account, so nothing counts as saved.
            val old = link.value
            store.connect(
                if (old == null) fresh
                else fresh.copy(
                    savedAt = old.savedAt, settled = old.settled, found = old.found,
                    unsavedSince = old.unsavedSince, warned = old.warned,
                ),
            )
        } catch (_: IOException) {
            return@withContext tell(BackupMessage.NOT_CONNECTED)
        }
        tell(BackupMessage.CONNECTED)
        if (save() == SaveResult.RETRY) schedule()
    }

    /** Forgets the sign-in. The backups in Koofr stay. */
    suspend fun disconnect(): Unit = withContext(Dispatchers.IO) {
        try {
            store.disconnect()
            system.cancelScheduled()
            system.cancelWarning()
        } catch (_: IOException) {
            // Still connected, as the data page shows.
        }
    }

    /** The user has restored one of the backups found, or does not want to. */
    suspend fun settle(): Unit = withContext(Dispatchers.IO) {
        val link = link.value ?: return@withContext
        remember(link.id) { it.copy(settled = true, found = false) }
        schedule()
    }

    /** Saves when something has changed since the last time, or in any case when [asked] by the user. */
    suspend fun save(asked: Boolean = false): SaveResult = withContext(Dispatchers.IO) {
        saving.withLock {
            val link = link.value ?: return@withLock SaveResult.NOT_CONNECTED
            val result = attempt(link, asked)
            when (result) {
                SaveResult.SAVED, SaveResult.UNCHANGED, SaveResult.EMPTY -> system.cancelWarning()
                else -> warnIfLate(link.id)
            }
            result
        }
    }

    private suspend fun attempt(link: BackupLink, asked: Boolean): SaveResult {
        fun failed(problem: BackupProblem, result: SaveResult): SaveResult {
            remember(link.id) { it.copy(problem = problem) }
            return result
        }
        // Koofr has said no for good.
        if (link.problem == BackupProblem.SIGN_IN_AGAIN) return SaveResult.FAILED
        return try {
            val files = filesOf(link)
            if (!link.settled && !settledBy(files, link)) return SaveResult.ASKING

            val began = millis()
            val exported = export()
            // Most likely a new phone. It must not take the place of what it is yet to get.
            if (exported.count == 0) {
                done(link) { it }
                return SaveResult.EMPTY
            }
            val print = fingerprint(exported.text)
            if (!asked && print == link.savedPrint) {
                done(link) { it }
                return SaveResult.UNCHANGED
            }
            val content = exported.text.toByteArray()
            if (content.size > MAX_BACKUP_BYTES) return failed(BackupProblem.TOO_LARGE, SaveResult.FAILED)

            val name = backupName(clock().toLocalDate(), installId())
            files.write(name, content)
            done(link) { it.copy(savedAt = began, savedPrint = print) }
            tidyUp(files, name)
            SaveResult.SAVED
        } catch (_: SignInNeededException) {
            failed(BackupProblem.SIGN_IN_AGAIN, SaveResult.FAILED)
        } catch (_: StorageFullException) {
            failed(BackupProblem.STORAGE_FULL, SaveResult.RETRY)
        } catch (_: KoofrException) {
            failed(BackupProblem.NO_ANSWER, SaveResult.RETRY)
        } catch (_: IOException) {
            // No network, most likely: nothing to trouble the user with.
            SaveResult.RETRY
        }
    }

    private fun done(link: BackupLink, change: (BackupLink) -> BackupLink) =
        store.update(link.id) { change(it).copy(problem = null, unsavedSince = null, warned = false) }

    /** Nothing is saved before it is known whether there is something to restore. */
    private suspend fun settledBy(files: BackupFiles, link: BackupLink): Boolean {
        val none = link.found.not() && backupsAmong(files.list(), installId()).isEmpty()
        store.update(link.id) { it.copy(settled = none, found = !none, problem = null) }
        return none
    }

    /** Only backups of this installation, and only once the new one is seen to be there. */
    private suspend fun tidyUp(files: BackupFiles, saved: String) = try {
        val own = backupsAmong(files.list(), installId()).filter { it.own }
        if (own.any { it.name == saved }) {
            (own.filter { it.name != saved }.drop(KEPT - 1)).forEach { files.delete(it.name) }
        }
        Unit
    } catch (_: IOException) {
        // The backup itself is safe, and the next one tidies up.
    }

    /** Newest first; null when Koofr does not answer. */
    suspend fun list(): List<SavedBackup>? = asking { backupsAmong(it.list(), installId()) }

    /** Null when Koofr does not answer. */
    suspend fun read(backup: SavedBackup): ByteArray? = asking { it.read(backup.name) }

    private suspend fun <T> asking(question: suspend (BackupFiles) -> T): T? = withContext(Dispatchers.IO) {
        val link = link.value ?: return@withContext null
        try {
            question(filesOf(link))
        } catch (_: SignInNeededException) {
            remember(link.id) { it.copy(problem = BackupProblem.SIGN_IN_AGAIN) }
            null
        } catch (_: IOException) {
            null
        }
    }

    private fun warnIfLate(id: String) {
        val link = link.value?.takeIf { it.id == id } ?: return
        val since = link.unsavedSince ?: return
        if (link.warned || millis() - since < PATIENCE.toMillis()) return
        if (system.warn()) remember(id) { it.copy(warned = true) }
    }

    /** Notes something that is no reason to fail when it cannot be written. */
    private fun remember(id: String, change: (BackupLink) -> BackupLink) = try {
        store.update(id, change)
    } catch (_: IOException) {
        // The next time.
    }

    private fun filesOf(link: BackupLink): BackupFiles =
        KoofrFiles(LinkAccess(link.id, store, signIn, ::millis), transport)

    private fun millis() = clock().toInstant().toEpochMilli()

    companion object {
        const val KEPT = 7
        val WAIT: Duration = Duration.ofMinutes(5)
        val PAUSE: Duration = Duration.ofHours(1)

        /** How long backups may fail before the user is told. */
        val PATIENCE: Duration = Duration.ofDays(7)
    }
}
