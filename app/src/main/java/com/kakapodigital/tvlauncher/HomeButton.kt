package com.kakapodigital.tvlauncher

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Makes the Home button open this launcher, for as long as it's switched on in the TV's
 * accessibility settings.
 *
 * Google TV always prefers its own launcher as the home app, whatever is chosen, so this answers the
 * button instead. It handles Home and nothing else: every other button passes straight through.
 */
class HomeButton : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var held = false

    private var screensaverOn = false

    /** Set while Home is closing the screensaver, for a press that began with it showing. */
    private var closingScreensaver = false

    private val screensaver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screensaverOn = intent.action == Intent.ACTION_DREAMING_STARTED
            // Google's home screen can open itself as the screensaver closes, so go back in front.
            if (!screensaverOn && closingScreensaver) openLauncher()
            closingScreensaver = false
        }
    }

    /** Holding Home still opens the TV's own panel. */
    private val onHeld = Runnable {
        held = true
        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    }

    override fun onCreate() {
        super.onCreate()
        registerReceiver(
            screensaver,
            IntentFilter(Intent.ACTION_DREAMING_STARTED).apply { addAction(Intent.ACTION_DREAMING_STOPPED) },
        )
    }

    override fun onDestroy() {
        unregisterReceiver(screensaver)
        super.onDestroy()
    }

    override fun onServiceConnected() {
        isOn = true
        // The TV has just started, and is showing its own home screen.
        if (SystemClock.elapsedRealtime() < JUST_STARTED_MS) openLauncher()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) closingScreensaver = screensaverOn
        if (closingScreensaver) {
            // Only the TV itself can close the screensaver, and on Home that's all it does. The
            // launcher opens behind it, ready for when it's gone.
            if (event.action == KeyEvent.ACTION_UP) openLauncher()
            return false
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            held = false
            handler.postDelayed(onHeld, HOLD_MS)
        } else if (event.action == KeyEvent.ACTION_UP) {
            handler.removeCallbacks(onHeld)
            if (!held && !event.isCanceled) openLauncher()
        }
        return true
    }

    private fun openLauncher() = startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    override fun onUnbind(intent: Intent?): Boolean {
        isOn = false
        handler.removeCallbacks(onHeld)
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        /** Longer than Android's usual 400, so that a slow press still goes home. */
        private const val HOLD_MS = 650L

        private const val JUST_STARTED_MS = 3 * 60 * 1000L

        var isOn by mutableStateOf(false)
            private set
    }
}
