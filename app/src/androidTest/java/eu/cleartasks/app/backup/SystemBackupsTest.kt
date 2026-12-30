package eu.cleartasks.app.backup

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.reminders.Notifier
import java.io.File
import java.io.IOException
import java.time.Duration
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith

/** What the backups need of Android itself. */
@RunWith(AndroidJUnit4::class)
class SystemBackupsTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theStoredSignInCannotBeReadWithoutTheKey() {
        val file = File(context.noBackupFilesDir, "test-${UUID.randomUUID()}")
        try {
            val link = BackupLink(service = BackupService.DROPBOX, accessToken = "access-token", refreshToken = "refresh-token", expiresAt = 5, savedAt = 7)
            LinkStore(file, KeystoreSealer).connect(link)
            assertFalse("token" in file.readBytes().decodeToString())
            assertEquals(link, LinkStore(file, KeystoreSealer).link.value)

            file.writeBytes(file.readBytes().also { it[20] = (it[20] + 1).toByte() })
            assertNull(LinkStore(file, KeystoreSealer).link.value)
            file.writeText("x")
            assertNull(LinkStore(file, KeystoreSealer).link.value)
        } finally {
            file.delete()
        }
    }

    @Test
    fun aBackupCanBePlannedAndCalledOff() {
        val system = SystemBackups(context, Notifier(context))
        val planned = system.isScheduled
        system.schedule(Duration.ofHours(1), Duration.ofDays(7), needsNetwork = true)
        assertTrue(system.isScheduled)
        system.schedule(Duration.ofHours(1), null, needsNetwork = false)
        assertTrue(system.isScheduled)
        if (!planned) {
            system.cancelScheduled()
            assertFalse(system.isScheduled)
        }
    }

    @Test
    fun theAppTalksToTheServicesOnly() {
        listOf(
            "https://example.com/", "http://app.koofr.net/", "https://app.koofr.net:8443/",
            "https://app.koofr.net@example.com/", "https://app.koofr.net.example.com/", "https://www.dropbox.com/", "https://accounts.google.com/",
        ).forEach { url ->
            try {
                ServiceTransport.send(HttpRequest("GET", url))
                throw AssertionError(url)
            } catch (_: IllegalArgumentException) {
                // As it should be.
            } catch (e: IOException) {
                throw AssertionError(url, e)
            }
        }
    }

    @Test
    fun theInstallationKeepsItsId() {
        val id = installId(context)
        assertTrue(isInstallId(id))
        assertEquals(id, installId(context))
    }

    /** With an answer that nobody waits for, so nothing is asked of a service. */
    @Test
    fun theBrowserLeadsBackToTheDataPage() {
        val app = context.applicationContext as App
        val before = app.backups.link.value
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("${context.packageName}://oauth/koofr?state=made-up&code=x"))
                    .setPackage(context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText(context.getString(R.string.backup_automatic)))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(before, app.backups.link.value)
        }
    }
}
