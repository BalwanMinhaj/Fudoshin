package com.fudoshin.app.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import com.fudoshin.app.R
import com.fudoshin.app.domain.model.FilterStatus
import com.fudoshin.app.domain.policy.Decision
import com.fudoshin.app.domain.shorts.ShortsDetector
import com.fudoshin.app.domain.shorts.ShortsTarget
import com.fudoshin.app.domain.tamper.TamperKind
import com.fudoshin.app.domain.tamper.TamperRules
import com.fudoshin.app.domain.tamper.WindowSource
import com.fudoshin.app.service.enforcement.Enforcer
import com.fudoshin.app.service.permissions.PermissionChecker
import com.fudoshin.app.service.permissions.PermissionKind
import com.fudoshin.app.service.shorts.ShortsReader
import com.fudoshin.app.service.tamper.AppInfoPass
import com.fudoshin.app.service.tamper.ScreenReader
import com.fudoshin.app.ui.block.BlockActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Detects the app on screen and blocks it when a rule or cold turkey says so (spec §7.1, §7.2),
 * guards the screens that could switch protection off (spec §7.3, D1, D3), and leaves YouTube
 * Shorts when a rule or cold turkey naming them says so (docs/DECISIONS.md, "YouTube Shorts").
 *
 * Checks run on window changes (content changes throttled to ~700 ms) and on a 2-second tick,
 * so an app is also blocked mid-session when its limit runs out or a schedule starts.
 */
@AndroidEntryPoint
class BlockerAccessibilityService : AccessibilityService() {

    @Inject lateinit var enforcer: Enforcer
    @Inject lateinit var permissions: PermissionChecker
    @Inject lateinit var appInfoPass: AppInfoPass

    private var scope: CoroutineScope? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastContentCheck = 0L
    private var lastBlockedPackage: String? = null
    private var lastBlockedAt = 0L
    private val recheck = Runnable { check() }

    /** Checks once more at the end of a throttled burst, so its last change isn't missed. */
    private val trailingCheck = Runnable {
        lastContentCheck = SystemClock.elapsedRealtime()
        check()
    }
    private var lastShortsExit = 0L
    private val recentShortsExits = ArrayDeque<Long>()

    private val appLabel by lazy { getString(R.string.app_name) }
    private val phrases by lazy { ScreenReader.phrases(this) }
    private val protectedPackages by lazy { ScreenReader.protectedPackages(this) }
    private val grantPhrasesByKind by lazy { ScreenReader.grantPhrases(this) }
    private var missing: Set<PermissionKind> = emptySet()
    private var missingAt = 0L

    private val packageChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            scope?.launch { enforcer.refreshSystemPackages() }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (scope != null) return
        val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = serviceScope
        enforcer.start(serviceScope)
        serviceScope.launch {
            while (isActive) {
                check()
                delay(TICK_MS)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, packageChanges, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        val defaults = IntentFilter(Intent.ACTION_INPUT_METHOD_CHANGED)
        ContextCompat.registerReceiver(this, packageChanges, defaults, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        when (event?.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                check()
                // The new window's content can lag the event a little.
                handler.removeCallbacks(recheck)
                handler.postDelayed(recheck, RECHECK_MS)
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val now = SystemClock.elapsedRealtime()
                val sinceLast = now - lastContentCheck
                if (sinceLast >= CONTENT_THROTTLE_MS) {
                    lastContentCheck = now
                    handler.removeCallbacks(trailingCheck)
                    check()
                } else if (!handler.hasCallbacks(trailingCheck)) {
                    // E.g. a Short's player finishing its layout just after the last check.
                    handler.postDelayed(trailingCheck, CONTENT_THROTTLE_MS - sinceLast)
                }
            }
            else -> Unit // the service only subscribes to the window events above
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        shutdown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        val serviceScope = scope ?: return
        scope = null
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(packageChanges) }
        // Save what's pending, then stop. A fresh scope: the service's one is being torn down.
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                enforcer.stop()
            } finally {
                serviceScope.cancel()
            }
        }
    }

    /** Counts usage for the app in front and blocks any visible app that should be blocked. */
    private fun check() {
        if (scope == null) return
        val screenOn = isScreenInUse()
        val active = if (screenOn) activePackage() else null
        val shorts = screenOn && shortsOnScreen()
        enforcer.onForeground(active, shorts)
        if (!screenOn) return
        if (checkTamper()) return
        for (pkg in visibleApps(active)) {
            val decision = enforcer.decide(pkg)
            if (decision is Decision.Block) {
                block(pkg, decision)
                return
            }
        }
        if (shorts) checkShorts()
    }

    /**
     * Whether Shorts are playing in a YouTube window on screen. Only looked for while a rule or
     * cold turkey names YouTube Shorts.
     */
    private fun shortsOnScreen(): Boolean {
        if (!enforcer.watchesShorts()) return false
        for ((root, _) in appWindowRoots()) {
            if (root.packageName?.toString() != ShortsDetector.YOUTUBE) continue
            val signals = try {
                ShortsReader.read(root)
            } catch (_: RuntimeException) {
                continue
            }
            if (ShortsDetector.isShorts(signals)) return true
        }
        return false
    }

    /** Shorts are on screen: leave them if a rule or cold turkey naming YouTube Shorts blocks them now. */
    private fun checkShorts() {
        val decision = enforcer.decide(ShortsTarget.ID)
        if (decision is Decision.Block) leaveShorts(decision)
    }

    /**
     * Back returns to where the Short was opened from: the feed, search, or YouTube's Home tab.
     * If Back keeps landing on Shorts (a link that opened YouTube straight into one), go home.
     * Then the block screen says why; its button returns to YouTube.
     */
    private fun leaveShorts(decision: Decision.Block) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastShortsExit < SHORTS_COOLDOWN_MS) return
        lastShortsExit = now
        while (recentShortsExits.isNotEmpty() && now - recentShortsExits.first() > SHORTS_LOOP_WINDOW_MS) {
            recentShortsExits.removeFirst()
        }
        recentShortsExits.addLast(now)
        if (recentShortsExits.size >= SHORTS_BACKS_BEFORE_HOME) {
            recentShortsExits.clear()
            performGlobalAction(GLOBAL_ACTION_HOME)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        handler.postDelayed({ startActivity(BlockActivity.intent(this, ShortsTarget.ID, decision)) }, LAUNCH_DELAY_MS)
    }

    private fun isScreenInUse(): Boolean {
        val power = getSystemService(PowerManager::class.java)
        val keyguard = getSystemService(KeyguardManager::class.java)
        return power?.isInteractive != false && keyguard?.isKeyguardLocked != true
    }

    private fun activePackage(): String? = activeRoot()?.packageName?.toString()

    /** The app in front, plus any other app window on screen (split screen, spec §9). */
    private fun visibleApps(active: String?): List<String> {
        val result = ArrayList<String>(2)
        active?.let(result::add)
        val appWindows = try {
            windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        } catch (_: RuntimeException) {
            emptyList()
        }
        for (window in appWindows) {
            val pkg = try {
                window.root?.packageName?.toString()
            } catch (_: RuntimeException) {
                null
            }
            if (pkg != null && pkg !in result) result += pkg
        }
        return result
    }

    /**
     * Guarded screens (spec §7.3): pages about Fudoshin, Private DNS, date & time, browser secure
     * DNS and Developer options. Returns true if one was closed.
     */
    private fun checkTamper(): Boolean {
        val protection = enforcer.protection()
        if (!protection.tamperGuardActive) return false
        val system = enforcer.systemPackages() ?: return false
        val filterBroken = enforcer.filterStatus().let { it == FilterStatus.OFF || it == FilterStatus.WRONG_HOST }
        val missing = missingPermissions()
        val grantPhrases = missing.flatMap { grantPhrasesByKind[it].orEmpty() }
        val appInfoOpen = appInfoPass.isOpen(missing)
        for ((root, title) in appWindowRoots()) {
            val pkg = root.packageName?.toString() ?: continue
            if (pkg == packageName || pkg in system.neverBlock) continue
            val source = when (pkg) {
                in protectedPackages -> WindowSource.PROTECTED_APP
                in system.browsers -> WindowSource.BROWSER
                else -> continue
            }
            val texts = try {
                ScreenReader.read(root)
            } catch (_: RuntimeException) {
                continue
            }
            val kind = TamperRules.check(source, title, texts, appLabel, protection, filterBroken, phrases, grantPhrases, appInfoOpen)
                ?: continue
            closeGuarded(pkg, kind, protection.strictActive)
            return true
        }
        return false
    }

    /** Permissions Fudoshin doesn't have yet; re-read every few seconds. */
    private fun missingPermissions(): Set<PermissionKind> {
        val now = SystemClock.elapsedRealtime()
        if (now - missingAt > GRANT_CHECK_MS || missingAt == 0L) {
            missing = permissions.missingNow()
            missingAt = now
        }
        return missing
    }

    /** Every app window's root with its title, the focused one first. */
    private fun appWindowRoots(): List<Pair<AccessibilityNodeInfo, String?>> {
        val result = ArrayList<Pair<AccessibilityNodeInfo, String?>>(2)
        try {
            for (window in windows) {
                if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val root = window.root ?: continue
                val entry = root to window.title?.toString()
                if (window.isFocused) result.add(0, entry) else result += entry
            }
        } catch (_: RuntimeException) {
            // Window lists can change while being read; the next check catches up.
        }
        if (result.isEmpty()) activeRoot()?.let { result += it to null }
        return result
    }

    private fun activeRoot(): AccessibilityNodeInfo? = try {
        rootInActiveWindow
    } catch (_: RuntimeException) {
        null
    }

    /** Back (closes a dialog), home, then say why. */
    private fun closeGuarded(pkg: String, kind: TamperKind, strict: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val key = "tamper:$kind"
        if (key == lastBlockedPackage && now - lastBlockedAt < DEBOUNCE_MS) return
        lastBlockedPackage = key
        lastBlockedAt = now
        performGlobalAction(GLOBAL_ACTION_BACK)
        performGlobalAction(GLOBAL_ACTION_HOME)
        handler.postDelayed({ startActivity(BlockActivity.tamperIntent(this, pkg, kind, strict)) }, LAUNCH_DELAY_MS)
    }

    /** Go home, then show the block screen (spec §7.2). Debounced so it can't loop. */
    private fun block(pkg: String, decision: Decision.Block) {
        val now = SystemClock.elapsedRealtime()
        if (pkg == lastBlockedPackage && now - lastBlockedAt < DEBOUNCE_MS) return
        lastBlockedPackage = pkg
        lastBlockedAt = now
        performGlobalAction(GLOBAL_ACTION_HOME)
        handler.postDelayed({ startActivity(BlockActivity.intent(this, pkg, decision)) }, LAUNCH_DELAY_MS)
    }

    private companion object {
        const val TICK_MS = 2_000L
        const val CONTENT_THROTTLE_MS = 700L
        const val RECHECK_MS = 400L
        const val DEBOUNCE_MS = 1_500L
        const val LAUNCH_DELAY_MS = 150L
        const val GRANT_CHECK_MS = 3_000L
        /**
         * Long enough for YouTube to finish leaving the Short before Shorts are checked again.
         * On a slow emulator the player stayed on screen for about a second after Back.
         */
        const val SHORTS_COOLDOWN_MS = 2_000L
        /** Three exits this close together mean Back keeps landing on Shorts. */
        const val SHORTS_LOOP_WINDOW_MS = 10_000L
        const val SHORTS_BACKS_BEFORE_HOME = 3
    }
}
