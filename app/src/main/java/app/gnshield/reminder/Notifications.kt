package app.gnshield.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object Notifications {
    const val ID_CALL = 2
    private const val ID_REMINDER = 1
    private const val CHANNEL_REMINDER = "reminder"
    private const val CHANNEL_CALL = "call"

    private fun manager(context: Context) =
        context.getSystemService(NotificationManager::class.java)

    fun createChannels(context: Context) {
        val reminder = NotificationChannel(
            CHANNEL_REMINDER,
            context.getString(R.string.channel_reminder),
            NotificationManager.IMPORTANCE_HIGH,
        )
        val call = NotificationChannel(
            CHANNEL_CALL,
            context.getString(R.string.channel_call),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            // Ton und Vibration übernimmt RingService über die Wecker-Lautstärke.
            setSound(null, null)
            enableVibration(false)
        }
        manager(context).createNotificationChannels(listOf(reminder, call))
    }

    fun enabled(context: Context): Boolean {
        val manager = manager(context)
        return manager.areNotificationsEnabled() &&
            listOf(CHANNEL_REMINDER, CHANNEL_CALL).none {
                manager.getNotificationChannel(it)?.importance ==
                    NotificationManager.IMPORTANCE_NONE
            }
    }

    fun canShowFullScreen(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            manager(context).canUseFullScreenIntent()

    fun showReminder(context: Context, alert: Boolean) {
        createChannels(context)
        if (alert) cancelReminder(context) // sonst unterdrückt OnlyAlertOnce den Ton
        val notification = base(context, CHANNEL_REMINDER)
            .setContentText(context.getString(R.string.reminder_text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(openApp(context))
            .setOnlyAlertOnce(true)
            .setDeleteIntent(broadcast(context, AlarmReceiver.ACTION_RESTORE))
            .addAction(action(context, R.string.confirm, AlarmReceiver.ACTION_CONFIRM))
        if (!alert) notification.setGroup("silent").setGroupAlertBehavior(
            Notification.GROUP_ALERT_SUMMARY, // stumm, das Klingeln läuft schon
        )
        manager(context).notify(ID_REMINDER, notification.build())
    }

    fun cancelReminder(context: Context) = manager(context).cancel(ID_REMINDER)

    fun call(context: Context): Notification {
        createChannels(context)
        val screen = PendingIntent.getActivity(
            context,
            1,
            Intent(context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = base(context, CHANNEL_CALL)
            .setContentText(context.getString(R.string.call_text))
            .setCategory(Notification.CATEGORY_CALL)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .setDeleteIntent(broadcast(context, AlarmReceiver.ACTION_SILENCE))
            .addAction(action(context, R.string.later, AlarmReceiver.ACTION_SILENCE))
            .addAction(action(context, R.string.confirm, AlarmReceiver.ACTION_CONFIRM))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun base(context: Context, channel: String) =
        Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_shield)
            .setColor(context.getColor(R.color.shield))
            .setContentTitle(context.getString(R.string.activate_shield))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)

    private fun action(context: Context, label: Int, action: String) =
        Notification.Action.Builder(null, context.getString(label), broadcast(context, action))
            .build()

    private fun broadcast(context: Context, action: String) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, AlarmReceiver::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
