package ir.khamooshi.app.detect

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import ir.khamooshi.app.block.BlockActivity
import ir.khamooshi.app.khamooshi

/**
 * Reads only the package name of the window that came to the front. The service config sets
 * canRetrieveWindowContent="false", so no screen text is ever available here.
 */
class KhamooshiAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        try { khamooshi.lockController.refresh() } catch (_: Throwable) { }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
            val pkg = event.packageName?.toString() ?: return
            val controller = khamooshi.lockController
            controller.onForeground(pkg)
            if (controller.shouldBlock(pkg)) BlockActivity.show(this, pkg)
        } catch (t: Throwable) {
            Log.w("A11yDetector", "event handling failed, failing open", t)
        }
    }

    override fun onInterrupt() = Unit
}
