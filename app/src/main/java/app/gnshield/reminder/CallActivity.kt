package app.gnshield.reminder

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowManager

/** Vollbild wie bei einem eingehenden Anruf, auch über dem Sperrbildschirm. */
class CallActivity : Activity() {
    private val close: () -> Unit = { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_call)
        findViewById<View>(R.id.confirm).setOnClickListener {
            RingService.confirmOrEndTest(this)
            finish()
        }
        findViewById<View>(R.id.later).setOnClickListener {
            RingService.stop(this)
            finish()
        }
    }

    override fun onStart() {
        super.onStart()
        RingService.onStopped = close
        if (!RingService.running) finish()
    }

    override fun onDestroy() {
        if (RingService.onStopped === close) RingService.onStopped = null
        super.onDestroy()
    }
}
