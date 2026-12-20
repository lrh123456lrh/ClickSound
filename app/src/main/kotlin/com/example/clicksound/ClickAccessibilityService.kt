package com.example.clicksound

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class ClickAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "ClickA11yService"
        private const val DEBOUNCE_MS = 80L

        @Volatile
        private var lastPlayUptimeMs = 0L

        @Volatile
        private var instance: ClickAccessibilityService? = null

        fun isRunning(): Boolean = instance != null

        fun resetDebounce() {
            lastPlayUptimeMs = 0L
        }
    }

    private val soundEngine: SoundEngine by lazy {
        SoundEngine.getInstance(applicationContext)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "onServiceConnected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return
        if (event.packageName?.toString() == packageName) return

        handleClick()
    }

    override fun onInterrupt() {
        Log.w(TAG, "onInterrupt")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    @Synchronized
    private fun handleClick() {
        val now = SystemClock.uptimeMillis()
        if (now - lastPlayUptimeMs < DEBOUNCE_MS) return

        lastPlayUptimeMs = now
        Log.d(TAG, "handleClick")
        soundEngine.playClickSound()
    }
}