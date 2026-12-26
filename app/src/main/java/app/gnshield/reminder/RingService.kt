package app.gnshield.reminder

import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log

/** Klingelt wie ein Anruf, bis bestätigt, stummgeschaltet oder [RING_MILLIS] abgelaufen ist. */
class RingService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var previousVolume: Int? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Notifications.ID_CALL, Notifications.call(this))
        stopRinging()
        testing = intent?.getBooleanExtra(EXTRA_TEST, false) ?: false
        running = true
        startRinging()
        handler.postDelayed({ stopSelf() }, RING_MILLIS)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopRinging()
        running = false
        testing = false
        onStopped?.invoke()
        super.onDestroy()
    }

    private fun startRinging() {
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gnshield:ring")
            .apply { acquire(RING_MILLIS + 5_000) }

        // Wecker-Kanal auf volle Lautstärke: klingelt auch, wenn das Handy lautlos ist.
        val audio = getSystemService(AudioManager::class.java)
        try {
            val volume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
            previousVolume = volume
        } catch (e: SecurityException) {
            Log.w(TAG, "Lautstärke nicht änderbar", e)
        }

        player = createPlayer()
        if (player == null) {
            // Kein Klingelton lesbar (z. B. "Lautlos" gewählt oder Handy noch gesperrt).
            try {
                tone = ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME)
                    .apply { startTone(ToneGenerator.TONE_SUP_RINGTONE) }
            } catch (e: RuntimeException) {
                Log.e(TAG, "Kein Ton möglich", e)
            }
        }

        getSystemService(Vibrator::class.java).vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 1000, 500), 0),
            attributes,
        )
    }

    private fun createPlayer(): MediaPlayer? {
        for (type in listOf(RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_ALARM)) {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(this, type) ?: continue
            val candidate = MediaPlayer()
            try {
                candidate.setAudioAttributes(attributes)
                candidate.setDataSource(this, uri)
                candidate.isLooping = true
                candidate.prepare()
                candidate.start()
                return candidate
            } catch (e: Exception) {
                Log.w(TAG, "Klingelton nicht abspielbar: $uri", e)
                candidate.release()
            }
        }
        return null
    }

    private fun stopRinging() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        tone?.release()
        tone = null
        getSystemService(Vibrator::class.java).cancel()
        previousVolume?.let {
            try {
                getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, it, 0)
            } catch (e: SecurityException) {
                Log.w(TAG, "Lautstärke nicht wiederherstellbar", e)
            }
        }
        previousVolume = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    companion object {
        private const val TAG = "GNShield"
        private const val EXTRA_TEST = "test"
        private const val RING_MILLIS = 2 * 60 * 1000L

        var running = false
            private set
        private var testing = false

        /** Wird vom Anrufbildschirm gesetzt, damit er sich mit dem Klingeln schließt. */
        var onStopped: (() -> Unit)? = null

        fun start(context: Context, test: Boolean) {
            context.startForegroundService(
                Intent(context, RingService::class.java).putExtra(EXTRA_TEST, test),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RingService::class.java))
        }

        /** Ein Testanruf darf die echte Erinnerung nicht als erledigt markieren. */
        fun confirmOrEndTest(context: Context) {
            if (testing) stop(context) else Reminder.confirm(context)
        }
    }
}
