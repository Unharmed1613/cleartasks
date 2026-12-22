package eu.cleartasks.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant

/** The one wake-up call for the next reminder; null takes it back. */
interface AlarmSetter {
    fun set(at: Instant?)
}

/**
 * Two alarms for the same moment. The exact one needs a permission, and Android drops it without
 * telling the app when that is taken away; the inexact one then still goes off.
 */
class ReminderAlarms(private val context: Context) : AlarmSetter {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    override fun set(at: Instant?) {
        val inexact = wakeUp(INEXACT)
        val exact = wakeUp(EXACT)
        if (at == null) {
            alarmManager.cancel(inexact)
            alarmManager.cancel(exact)
            return
        }

        val millis = at.toEpochMilli()
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, inexact)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, exact)
        } else {
            alarmManager.cancel(exact)
        }
    }

    private fun wakeUp(requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val INEXACT = 1
        const val EXACT = 2
    }
}
