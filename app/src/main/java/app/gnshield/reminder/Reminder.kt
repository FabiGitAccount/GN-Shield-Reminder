package app.gnshield.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Gespeicherter Zustand, Alarmplanung und Bestätigung. */
object Reminder {
    private const val KEY_CONFIRMED = "confirmed_night"
    private const val KEY_INITIAL = "initial_night"
    private const val KEY_REMIND_AT = "remind_at"
    private const val KEY_CALL_AT = "call_at"
    private const val KEY_REMIND_EVERY = "remind_every_minutes"
    private const val CATCH_UP_SECONDS = 10L

    // Geräteverschlüsselter Speicher: auch vor dem ersten Entsperren nach einem Neustart lesbar.
    private fun prefs(context: Context): SharedPreferences =
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences("state", Context.MODE_PRIVATE)

    private fun confirmedNight(context: Context): LocalDate? =
        prefs(context).getString(KEY_CONFIRMED, null)?.let(LocalDate::parse)

    private fun saveConfirmed(context: Context, night: LocalDate) {
        prefs(context).edit().putString(KEY_CONFIRMED, night.toString()).commit()
    }

    fun plan(context: Context): NightPlan {
        val prefs = prefs(context)
        val default = NightPlan()
        return NightPlan(
            prefs.getString(KEY_REMIND_AT, null)?.let(LocalTime::parse) ?: default.remindAt,
            prefs.getString(KEY_CALL_AT, null)?.let(LocalTime::parse) ?: default.callAt,
            prefs.getInt(KEY_REMIND_EVERY, default.remindEveryMinutes),
        )
    }

    /** Neue Zeiten gelten sofort, auch für den laufenden Abend. */
    fun savePlan(context: Context, plan: NightPlan) {
        prefs(context).edit()
            .putString(KEY_REMIND_AT, plan.remindAt.toString())
            .putString(KEY_CALL_AT, plan.callAt.toString())
            .putInt(KEY_REMIND_EVERY, plan.remindEveryMinutes)
            .commit()
        schedule(context)
        if (stage(context) == NightPlan.Stage.DONE) {
            Notifications.cancelReminder(context)
        } else {
            restoreNotification(context)
        }
    }

    /** Erster Start: tagsüber nicht sofort wegen der vergangenen Nacht klingeln. */
    fun initialize(context: Context) {
        if (prefs(context).contains(KEY_CONFIRMED)) return
        val now = ZonedDateTime.now()
        val night = plan(context).night(now)
        val initial = if (night == now.toLocalDate()) night.minusDays(1) else night
        prefs(context).edit().putString(KEY_INITIAL, initial.toString()).commit()
        saveConfirmed(context, initial)
    }

    fun stage(context: Context): NightPlan.Stage =
        plan(context).stage(ZonedDateTime.now(), confirmedNight(context))

    fun next(context: Context): ZonedDateTime =
        plan(context).next(ZonedDateTime.now(), confirmedNight(context))

    fun nextIsCall(context: Context): Boolean =
        plan(context).stage(next(context), confirmedNight(context)) == NightPlan.Stage.CALL

    fun confirm(context: Context) {
        saveConfirmed(context, plan(context).night(ZonedDateTime.now()))
        schedule(context)
        Notifications.cancelReminder(context)
        RingService.stop(context)
    }

    /** Nur eine echte Bestätigung der laufenden Nacht, nicht der Startwert der Installation. */
    fun canUndo(context: Context): Boolean {
        val night = plan(context).night(ZonedDateTime.now())
        return confirmedNight(context) == night &&
            prefs(context).getString(KEY_INITIAL, null) != night.toString()
    }

    fun undo(context: Context) {
        if (!canUndo(context)) return
        saveConfirmed(context, plan(context).night(ZonedDateTime.now()).minusDays(1))
        schedule(context)
        Notifications.showReminder(context, alert = false)
    }

    /** Zeigt die Benachrichtigung lautlos wieder an, solange nicht bestätigt wurde. */
    fun restoreNotification(context: Context) {
        if (stage(context) != NightPlan.Stage.DONE) {
            Notifications.showReminder(context, alert = false)
        }
    }

    fun schedule(context: Context) = setAlarm(context, next(context))

    /** Nach einem Neustart: Offenes gleich nachholen statt auf den nächsten Termin zu warten. */
    fun scheduleAfterBoot(context: Context) {
        if (stage(context) == NightPlan.Stage.DONE) {
            schedule(context)
        } else {
            setAlarm(context, ZonedDateTime.now().plusSeconds(CATCH_UP_SECONDS))
        }
    }

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun setAlarm(context: Context, at: ZonedDateTime) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val millis = at.toInstant().toEpochMilli()
        val fire = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (canScheduleExact(context)) {
            // setAlarmClock wird als Einziges auch im Tiefschlaf (Doze) nicht verzögert.
            val info = AlarmManager.AlarmClockInfo(millis, Notifications.openApp(context))
            alarms.setAlarmClock(info, fire)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, fire)
        }
    }
}
