package eu.cleartasks.app.ui.settings

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.core.ics.IcsFile
import eu.cleartasks.app.core.ics.IcsResult
import eu.cleartasks.app.core.ics.ImportPlan
import eu.cleartasks.app.core.ics.icsText
import eu.cleartasks.app.core.ics.readIcs
import eu.cleartasks.app.data.TaskRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZonedDateTime

/** What the settings say once an export or import is over. */
sealed interface DataMessage {
    data class Exported(val count: Int) : DataMessage
    data object ExportFailed : DataMessage
    data object Imported : DataMessage
    data object ImportFailed : DataMessage
    data object NotACalendar : DataMessage
    data object Incomplete : DataMessage
    data object NoTasks : DataMessage
    data object TooLarge : DataMessage
    data object ReadFailed : DataMessage
}

/** [unnamed] is the name of a list for tasks from a file without any name. */
class DataViewModel(
    private val repository: TaskRepository,
    private val documents: Documents,
    private val clock: () -> ZonedDateTime,
    private val unnamed: String,
) : ViewModel() {
    /** The file that has been read, and the name for its tasks without a list. */
    private var file: Pair<IcsFile, String>? = null

    /** What the import would do; null while there is nothing to decide. */
    var preview by mutableStateOf<ImportPlan?>(null)
        private set
    var message by mutableStateOf<DataMessage?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /** Reminders have been imported: the permissions are due. */
    var remindersImported by mutableStateOf(false)
        private set

    fun today(): LocalDate = clock().toLocalDate()

    fun export(uri: Uri) = work(DataMessage.ExportFailed) {
        val exported = repository.exportIcs()
        documents.write(uri, exported.text)
        message = DataMessage.Exported(exported.count)
    }

    fun read(uri: Uri) = work(DataMessage.ReadFailed) {
        val bytes = documents.read(uri)
        if (bytes == null) {
            message = DataMessage.TooLarge
            return@work
        }
        preview(bytes) { documents.name(uri) }
    }

    /** The same for a backup. Its lists have names of their own. */
    fun readBackup(bytes: ByteArray) = work(DataMessage.ReadFailed) { preview(bytes) { null } }

    private suspend fun preview(bytes: ByteArray, fileName: suspend () -> String?) {
        val now = clock()
        val result = withContext(Dispatchers.Default) { readIcs(icsText(bytes), now.zone, now.toInstant()) }
        when (result) {
            IcsResult.NotACalendar -> message = DataMessage.NotACalendar
            IcsResult.Incomplete -> message = DataMessage.Incomplete
            IcsResult.NoTasks -> message = DataMessage.NoTasks
            is IcsResult.Ok -> {
                val name = cleanTitle(fileName().orEmpty().substringBeforeLast('.')).ifEmpty { unnamed }
                file = result.file to name
                preview = repository.previewImport(result.file, name)
            }
        }
    }

    fun confirmImport() {
        val (read, name) = file ?: return
        cancelImport()
        work(DataMessage.ImportFailed) {
            val done = repository.importFile(read, name)
            message = DataMessage.Imported
            if (done.remindersAhead) remindersImported = true
        }
    }

    fun cancelImport() {
        file = null
        preview = null
    }

    /** There is no app for picking files. */
    fun noPicker(exporting: Boolean) {
        message = if (exporting) DataMessage.ExportFailed else DataMessage.ReadFailed
    }

    fun messageShown() {
        message = null
    }

    fun remindersHandled() {
        remindersImported = false
    }

    /** One at a time, and finished even if the screen goes: half a file is of no use. */
    private fun work(failure: DataMessage, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            try {
                withContext(NonCancellable) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Files of other apps fail in many ways, not only with an IOException.
                message = failure
            } finally {
                busy = false
            }
        }
    }
}
