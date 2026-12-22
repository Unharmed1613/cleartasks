package eu.cleartasks.app.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** What to do next about the permissions reminders need. */
enum class PermissionStep { ASK_NOTIFICATIONS, EXPLAIN_EXACT_ALARMS, NONE }

/** The step after a save; each question is put once. */
fun nextPermissionStep(
    hasReminder: Boolean,
    notificationsGranted: Boolean,
    notificationsAsked: Boolean,
    exactAlarmsGranted: Boolean,
    exactAlarmsExplained: Boolean,
): PermissionStep = when {
    !hasReminder -> PermissionStep.NONE
    !notificationsGranted ->
        if (notificationsAsked) PermissionStep.NONE else PermissionStep.ASK_NOTIFICATIONS
    !exactAlarmsGranted && !exactAlarmsExplained -> PermissionStep.EXPLAIN_EXACT_ALARMS
    else -> PermissionStep.NONE
}

/** What the system allows the app right now; each read asks anew. */
interface PermissionStates {
    /** Whether apps have to ask for notifications here (Android 13 and newer). */
    val notificationsAreAsked: Boolean

    /** The system can still be asked for them. */
    val notificationPermissionMissing: Boolean

    /** Reminders can show: neither the app nor their channel is switched off. */
    val notificationsOn: Boolean

    /** Whether exact alarms can be allowed and refused here (Android 12 and newer). */
    val exactAlarmsAreAChoice: Boolean
    val exactAlarmsOn: Boolean
}

class SystemPermissions(private val context: Context) : PermissionStates {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    override val notificationsAreAsked: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    // Lint does not follow the version check through notificationsAreAsked.
    @get:SuppressLint("InlinedApi")
    override val notificationPermissionMissing: Boolean
        get() = notificationsAreAsked &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    override val notificationsOn: Boolean
        get() = notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(REMINDER_CHANNEL)?.importance !=
            NotificationManager.IMPORTANCE_NONE

    override val exactAlarmsAreAChoice: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    override val exactAlarmsOn: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
}

/** The system's page for the app's notifications. */
fun openNotificationSettings(context: Context) = context.openOrDetails(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
)

/** The system's page for "Alarms & reminders"; only asked for from Android 12 on. */
@SuppressLint("InlinedApi")
fun openExactAlarmSettings(context: Context) = context.openOrDetails(
    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, context.packageUri()),
)

/** Not every device has every page; that of the app leads to all of them. */
private fun Context.openOrDetails(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        } catch (_: ActivityNotFoundException) {
            // Nothing left to open.
        }
    }
}

private fun Context.packageUri(): Uri = Uri.fromParts("package", packageName, null)
