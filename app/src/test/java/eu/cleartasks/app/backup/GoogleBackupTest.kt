package eu.cleartasks.app.backup

import android.app.backup.BackupAgent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleBackupTest {
    private val encrypted = BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED
    private val toNewPhone = BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER

    @Test
    fun `switched off nothing leaves the phone, not even to a new one`() {
        for (flags in listOf(0, encrypted, toNewPhone)) assertFalse(mayLeave(false, 36, flags))
    }

    @Test
    fun `switched on it leaves encrypted or straight to a new phone`() {
        assertTrue(mayLeave(true, 28, encrypted))
        assertTrue(mayLeave(true, 36, encrypted))
        assertTrue(mayLeave(true, 36, toNewPhone))
        assertFalse(mayLeave(true, 36, 0))
    }

    @Test
    fun `Android 8 does not say whether it encrypts`() = assertFalse(mayLeave(true, 27, encrypted))
}
