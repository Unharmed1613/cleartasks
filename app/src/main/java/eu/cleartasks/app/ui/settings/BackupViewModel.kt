package eu.cleartasks.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.backup.BackupLink
import eu.cleartasks.app.backup.BackupMessage
import eu.cleartasks.app.backup.Backups
import eu.cleartasks.app.backup.SaveResult
import eu.cleartasks.app.backup.SavedBackup
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class BackupViewModel(private val backups: Backups) : ViewModel() {
    val link: StateFlow<BackupLink?> = backups.link
    val message: StateFlow<BackupMessage?> = backups.message

    /** Something is under way that a second tap must not start again. */
    var busy by mutableStateOf(false)
        private set

    /** The page to be opened in the browser. */
    var page by mutableStateOf<String?>(null)
        private set

    /** To choose from; null while no choice is open. */
    var choice by mutableStateOf<List<SavedBackup>?>(null)
        private set

    fun connect() = work {
        page = backups.signInPage()
        if (page == null) backups.tell(BackupMessage.NOT_CONNECTED)
    }

    fun pageOpened(opened: Boolean) {
        page = null
        if (!opened) backups.tell(BackupMessage.NOT_CONNECTED)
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
