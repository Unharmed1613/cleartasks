package eu.cleartasks.app.reminders

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionStepTest {
    private val flags = listOf(false, true)

    private fun step(
        hasReminder: Boolean = true,
        notificationsGranted: Boolean = false,
        notificationsAsked: Boolean = false,
        exactAlarmsGranted: Boolean = false,
        exactAlarmsExplained: Boolean = false,
    ) = nextPermissionStep(
        hasReminder,
        notificationsGranted,
        notificationsAsked,
        exactAlarmsGranted,
        exactAlarmsExplained,
    )

    @Test
    fun withoutAReminderThereIsNeverAQuestion() {
        for (granted in flags) for (asked in flags) for (exact in flags) for (explained in flags) {
            assertEquals(PermissionStep.NONE, step(false, granted, asked, exact, explained))
        }
    }

    @Test
    fun theFirstReminderAsksForNotifications() {
        assertEquals(PermissionStep.ASK_NOTIFICATIONS, step())
        assertEquals(PermissionStep.ASK_NOTIFICATIONS, step(exactAlarmsGranted = true))
    }

    @Test
    fun allowedNotificationsAreFollowedByTheExactAlarms() {
        assertEquals(
            PermissionStep.EXPLAIN_EXACT_ALARMS,
            step(notificationsGranted = true, notificationsAsked = true),
        )
        // Granted without a question, as below Android 13.
        assertEquals(PermissionStep.EXPLAIN_EXACT_ALARMS, step(notificationsGranted = true))
    }

    @Test
    fun refusedNotificationsEndTheQuestions() {
        assertEquals(PermissionStep.NONE, step(notificationsAsked = true))
        assertEquals(PermissionStep.NONE, step(notificationsAsked = true, exactAlarmsExplained = true))
    }

    @Test
    fun whatHasBeenAskedIsNotAskedAgain() {
        assertEquals(
            PermissionStep.NONE,
            step(notificationsGranted = true, notificationsAsked = true, exactAlarmsExplained = true),
        )
    }

    @Test
    fun allowedExactAlarmsNeedNoExplanation() {
        assertEquals(PermissionStep.NONE, step(notificationsGranted = true, exactAlarmsGranted = true))
    }
}
