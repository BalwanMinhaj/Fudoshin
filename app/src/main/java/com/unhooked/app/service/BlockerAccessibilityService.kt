package com.unhooked.app.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Detects the app on screen, shows the block screen and guards Unhooked's settings (spec §7.1).
 *
 * Phase 3 only declares the service so it can be enabled during setup. Blocking arrives in
 * Phase 5 and tamper protection in Phase 8.
 */
class BlockerAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
