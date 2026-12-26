package app.gnshield.reminder

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class MainActivity : Activity() {
    private var settings: AlertDialog? = null
    private var settingsView: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Notifications.createChannels(this)
        Reminder.initialize(this)

        findViewById<View>(R.id.confirm).setOnClickListener {
            Reminder.confirm(this)
            render()
        }
        findViewById<View>(R.id.undo).setOnClickListener {
            Reminder.undo(this)
            render()
        }
        findViewById<View>(R.id.fix).setOnClickListener { fixProblem() }
        findViewById<View>(R.id.settings).setOnClickListener { openSettings() }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && savedInstanceState == null) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
        if (!getPreferences(MODE_PRIVATE).getBoolean(KEY_HINT_SEEN, false)) showReliability()
    }

    override fun onResume() {
        super.onResume()
        Reminder.schedule(this)
        Reminder.restoreNotification(this)
        refresh.run()
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    override fun onDestroy() {
        settings?.dismiss()
        super.onDestroy()
    }

    private fun render() {
        val done = Reminder.stage(this) == NightPlan.Stage.DONE
        val time = Reminder.next(this).format(CLOCK)
        findViewById<TextView>(R.id.status).setText(
            if (done) R.string.status_done else R.string.activate_shield,
        )
        findViewById<TextView>(R.id.next).text =
            getString(
                if (Reminder.nextIsCall(this)) R.string.next_call else R.string.next_reminder,
                time,
            )

        // INVISIBLE statt GONE: Nichts verrutscht, ein Doppeltipp trifft keinen anderen Knopf.
        findViewById<View>(R.id.confirm).visibility = if (done) View.INVISIBLE else View.VISIBLE
        findViewById<View>(R.id.undo).visibility =
            if (Reminder.canUndo(this)) View.VISIBLE else View.INVISIBLE

        val problem = findProblem()
        findViewById<Button>(R.id.fix).apply {
            visibility = if (problem == null) View.GONE else View.VISIBLE
            if (problem != null) setText(problem.label)
        }
    }

    private fun openSettings() {
        if (settings?.isShowing == true) return
        val view = layoutInflater.inflate(R.layout.dialog_settings, null)
        view.findViewById<View>(R.id.remind_at).setOnClickListener { pickReminderTime() }
        view.findViewById<View>(R.id.remind_every).setOnClickListener { pickInterval() }
        view.findViewById<View>(R.id.call_at).setOnClickListener { pickCallTime() }
        view.findViewById<View>(R.id.reliability).setOnClickListener { showReliability() }
        view.findViewById<View>(R.id.test).setOnClickListener {
            RingService.start(this, test = true)
        }
        showPlan(view)
        settings = AlertDialog.Builder(this)
            .setTitle(R.string.settings)
            .setView(view)
            .setPositiveButton(R.string.close, null)
            .show()
        settingsView = view
    }

    private fun showPlan(view: View) {
        val plan = Reminder.plan(this)
        view.findViewById<Button>(R.id.remind_at).text =
            getString(R.string.setting_remind_at, plan.remindAt.format(CLOCK))
        view.findViewById<Button>(R.id.remind_every).text =
            getString(R.string.setting_remind_every, intervalLabel(plan.remindEveryMinutes))
        view.findViewById<Button>(R.id.call_at).text =
            getString(R.string.setting_call_at, plan.callAt.format(CLOCK))
    }

    private fun pickReminderTime() {
        val old = Reminder.plan(this)
        pickTime(old.remindAt) { time ->
            var plan = old.copy(remindAt = time)
            if (!plan.isValid) {
                // Sonst läge der Anruf vor der Erinnerung: mit gleichem Abstand mitverschieben.
                plan = plan.copy(callAt = time.plus(old.lead))
                toast(getString(R.string.call_moved, plan.callAt.format(CLOCK)))
            }
            save(plan)
        }
    }

    private fun pickCallTime() {
        val old = Reminder.plan(this)
        pickTime(old.callAt) { time ->
            val plan = old.copy(callAt = time)
            if (plan.isValid) save(plan) else toast(getString(R.string.call_invalid))
        }
    }

    private fun pickInterval() {
        val plan = Reminder.plan(this)
        AlertDialog.Builder(this)
            .setTitle(R.string.interval_title)
            .setSingleChoiceItems(
                INTERVALS.map(::intervalLabel).toTypedArray(),
                INTERVALS.indexOf(plan.remindEveryMinutes),
            ) { dialog, index ->
                save(plan.copy(remindEveryMinutes = INTERVALS[index]))
                dialog.dismiss()
            }
            .show()
    }

    private fun pickTime(current: LocalTime, onPicked: (LocalTime) -> Unit) {
        TimePickerDialog(
            this,
            { _, hour, minute -> onPicked(LocalTime.of(hour, minute)) },
            current.hour,
            current.minute,
            true,
        ).show()
    }

    private fun save(plan: NightPlan) {
        Reminder.savePlan(this, plan)
        settingsView?.let(::showPlan)
        render()
    }

    private fun intervalLabel(minutes: Int): String =
        if (minutes == 0) getString(R.string.interval_off)
        else getString(R.string.interval_minutes, minutes)

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private class Problem(val label: Int, val settings: Intent)

    /** Das wichtigste Hindernis zuerst, null wenn alles passt. */
    private fun findProblem(): Problem? {
        val app = Uri.parse("package:$packageName")
        if (!Notifications.enabled(this)) {
            return Problem(
                R.string.fix_notifications,
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !Reminder.canScheduleExact(this)) {
            return Problem(
                R.string.fix_alarms,
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !Notifications.canShowFullScreen(this)
        ) {
            return Problem(
                R.string.fix_full_screen,
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app),
            )
        }
        if (!getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) {
            return Problem(
                R.string.fix_battery,
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app),
            )
        }
        // Lange ungenutzte Apps beendet Android ganz und löscht dabei ihre Alarme.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !packageManager.isAutoRevokeWhitelisted
        ) {
            return Problem(
                R.string.fix_hibernation,
                Intent(Intent.ACTION_AUTO_REVOKE_PERMISSIONS, app),
            )
        }
        return null
    }

    private fun fixProblem() {
        val problem = findProblem() ?: return
        try {
            startActivity(problem.settings)
        } catch (_: ActivityNotFoundException) {
            // Manche Hersteller entfernen einzelne Seiten, die App-Info gibt es immer.
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName"),
                ),
            )
        }
    }

    private fun showReliability() {
        AlertDialog.Builder(this)
            .setTitle(R.string.reliability_title)
            .setMessage(R.string.reliability_text)
            .setPositiveButton(R.string.understood) { _, _ ->
                getPreferences(MODE_PRIVATE).edit().putBoolean(KEY_HINT_SEEN, true).apply()
            }
            .show()
    }

    private companion object {
        const val KEY_HINT_SEEN = "reliability_hint_seen"
        val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val INTERVALS = listOf(0, 5, 10, 15, 20, 30, 45, 60)
    }
}
