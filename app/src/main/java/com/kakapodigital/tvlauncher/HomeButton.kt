package com.kakapodigital.tvlauncher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewConfiguration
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

    /** Holding Home still opens the TV's own panel. */
    private val onHeld = Runnable {
        held = true
        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    }

    override fun onServiceConnected() {
        isOn = true
        // The TV has just started, and is showing its own home screen.
        if (SystemClock.elapsedRealtime() < JUST_STARTED_MS) openLauncher()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            held = false
            handler.postDelayed(onHeld, ViewConfiguration.getLongPressTimeout().toLong())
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
        private const val JUST_STARTED_MS = 3 * 60 * 1000L

        var isOn by mutableStateOf(false)
            private set
    }
}
