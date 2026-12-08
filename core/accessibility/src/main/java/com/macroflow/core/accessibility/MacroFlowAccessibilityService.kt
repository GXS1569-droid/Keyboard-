package com.macroflow.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Native AccessibilityService for MacroFlow.
 * Privacy boundary: only records foreground package transitions when connected;
 * does not passively collect, log, or upload unrelated screen content.
 */
class MacroFlowAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityServiceRegistry.onServiceConnected(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            AccessibilityServiceRegistry.updateForegroundPackage(event.packageName?.toString())
        }
    }

    override fun onInterrupt() {
        // No continuous background speech/overlay loop to interrupt
    }

    override fun onUnbind(intent: Intent?): Boolean {
        AccessibilityServiceRegistry.onServiceDisconnected()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        AccessibilityServiceRegistry.onServiceDisconnected()
        super.onDestroy()
    }
}
