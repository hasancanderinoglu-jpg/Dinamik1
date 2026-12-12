package com.example.dynamicisland

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Yalnızca hangi uygulamanın öne geldiğini öğrenir (ekran içeriği okunmaz).
 * Video uygulamaları öndeyken adayı gizler.
 */
class IslandAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        // Klavye, sistem arayüzü ve kendi penceremiz öndeki uygulamayı değiştirmesin.
        if (pkg == "com.android.systemui" || pkg == packageName) return
        if (event.className?.toString()?.contains("InputMethod") == true) return
        IslandBus.hidden.value = pkg in IslandBus.hideInPackages
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        IslandBus.hidden.value = false
        super.onDestroy()
    }
}
