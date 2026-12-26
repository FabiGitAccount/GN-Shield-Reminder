package app.gnshield.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Geplante Alarme und die Knöpfe in den Benachrichtigungen. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FIRE -> fire(context)
            ACTION_CONFIRM -> RingService.confirmOrEndTest(context)
            ACTION_SILENCE -> RingService.stop(context)
            ACTION_RESTORE -> Reminder.restoreNotification(context)
        }
    }

    private fun fire(context: Context) {
        // Zuerst den Folgetermin setzen, damit die Kette auch bei einem Fehler nie abreißt.
        Reminder.schedule(context)
        when (Reminder.stage(context)) {
            NightPlan.Stage.DONE -> Unit
            NightPlan.Stage.REMIND -> Notifications.showReminder(context, alert = true)
            NightPlan.Stage.CALL -> {
                try {
                    RingService.start(context, test = false)
                    Notifications.showReminder(context, alert = false)
                } catch (e: IllegalStateException) {
                    Log.e("GNShield", "Anruf konnte nicht gestartet werden", e)
                    Notifications.showReminder(context, alert = true)
                }
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "app.gnshield.reminder.FIRE"
        const val ACTION_CONFIRM = "app.gnshield.reminder.CONFIRM"
        const val ACTION_SILENCE = "app.gnshield.reminder.SILENCE"
        const val ACTION_RESTORE = "app.gnshield.reminder.RESTORE"
    }
}

/** Neustart, App-Update und Uhr-/Zeitzonenwechsel: Alarm neu setzen. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminder.initialize(context)
        when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> Reminder.scheduleAfterBoot(context)
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Reminder.schedule(context)
                Reminder.restoreNotification(context)
            }
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> Reminder.schedule(context)
        }
    }
}
