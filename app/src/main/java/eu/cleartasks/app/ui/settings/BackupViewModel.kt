package eu.cleartasks.app.ui.settings

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.backup.BackupLink
import eu.cleartasks.app.backup.BackupMessage
import eu.cleartasks.app.backup.BackupService
import eu.cleartasks.app.backup.Backups
import eu.cleartasks.app.backup.GoogleBackup
import eu.cleartasks.app.backup.GoogleGrant
import eu.cleartasks.app.backup.SaveResult
import eu.cleartasks.app.backup.SavedBackup
import eu.cleartasks.app.backup.Told
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Where the user has to go to sign in or to pick a folder. */
sealed interface SignInStep {
    data class Page(val url: String) : SignInStep
    class Window(val window: PendingIntent) : SignInStep
    data object Folder : SignInStep
}

class BackupViewModel(private val backups: Backups, private val google: GoogleBackup) : ViewModel() {
    /** False where Android's own backup is not safe enough to be offered. */
    val googleAvailable: Boolean get() = google.available

    var googleOn by mutableStateOf(google.on)
        private set

    fun switchGoogle(on: Boolean) {
        google.on = on
        googleOn = google.on
    }

    val link: StateFlow<BackupLink?> = backups.link
    val message: StateFlow<Told?> = backups.message

    /** Something is under way that a second tap must not start again. */
    var busy by mutableStateOf(false)
        private set

    /** To be opened; null when there is nothing to open. */
    var step by mutableStateOf<SignInStep?>(null)
        private set

    /** To choose from; null while that choice is not open. */
    var services by mutableStateOf<List<BackupService>?>(null)
        private set

    /** The one that [step] leads to. */
    private var wanted = BackupService.KOOFR

    /** To choose from; null while no choice is open. */
    var choice by mutableStateOf<List<SavedBackup>?>(null)
        private set

    fun chooseService() {
        services = backups.services
    }

    fun closeServices() {
        services = null
    }

    fun connect(service: BackupService) = work {
        wanted = service
        when (service) {
            BackupService.FOLDER -> step = SignInStep.Folder
            BackupService.GOOGLE_DRIVE -> take(backups.askGoogle())
            BackupService.KOOFR, BackupService.DROPBOX -> {
                step = backups.signInPage(service)?.let(SignInStep::Page)
                if (step == null) backups.tell(BackupMessage.NOT_CONNECTED, service)
            }
        }
    }

    /** Null when the user has picked none, which needs no word. */
    fun folderPicked(folder: String?) = work { if (folder != null) backups.chooseFolder(folder) }

    fun googleAnswered(answer: Intent?) = work { take(backups.googleGrantFrom(answer)) }

    private suspend fun take(grant: GoogleGrant?) {
        when (grant) {
            is GoogleGrant.Granted -> backups.finishGoogle(grant.token)
            is GoogleGrant.Ask -> step = SignInStep.Window(grant.window)
            null -> backups.tell(BackupMessage.NOT_CONNECTED, BackupService.GOOGLE_DRIVE)
        }
    }

    fun stepTaken(opened: Boolean) {
        step = null
        if (!opened) backups.tell(BackupMessage.NOT_CONNECTED, wanted)
    }

    fun disconnect() = work { backups.disconnect() }

    fun saveNow() = work {
        when (backups.save(asked = true)) {
            SaveResult.SAVED, SaveResult.UNCHANGED -> backups.tell(BackupMessage.SAVED)
            SaveResult.EMPTY -> backups.tell(BackupMessage.NOTHING_TO_SAVE)
            SaveResult.RETRY, SaveResult.FAILED -> backups.tell(BackupMessage.NOT_SAVED)
            // The question comes up by itself.
            SaveResult.ASKING, SaveResult.NOT_CONNECTED -> Unit
        }
    }

    fun choose() = work {
        val found = backups.list()
        when {
            found == null -> backups.tell(BackupMessage.NOT_READ)
            found.isEmpty() -> {
                // Those that were found have been deleted since.
                if (link.value?.found == true) backups.settle()
                backups.tell(BackupMessage.NO_BACKUPS)
            }
            else -> choice = found
        }
    }

    fun closeChoice() {
        choice = null
    }

    /** Hands the backup to [onRead], which asks before it changes anything. */
    fun read(backup: SavedBackup, onRead: (ByteArray) -> Unit) {
        choice = null
        work {
            val content = backups.read(backup)
            if (content == null) {
                backups.tell(BackupMessage.NOT_READ)
            } else {
                if (link.value?.found == true) backups.settle()
                onRead(content)
            }
        }
    }

    /** The user does not want any of the backups found. */
    fun restoreNothing() = work { backups.settle() }

    fun messageShown() = backups.messageShown()

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                busy = false
            }
        }
    }
}
