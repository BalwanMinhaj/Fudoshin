package com.fudoshin.app.ui.block

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.fudoshin.app.MainActivity
import com.fudoshin.app.R
import com.fudoshin.app.data.repository.ColdTurkeyManager
import com.fudoshin.app.data.repository.EmergencyExitManager
import com.fudoshin.app.domain.coldturkey.ColdTurkeyEdits
import com.fudoshin.app.ui.components.EmergencyExitDialog
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.fudoshin.app.data.apps.AppIconLoader
import com.fudoshin.app.domain.policy.BlockReason
import com.fudoshin.app.domain.policy.Decision
import com.fudoshin.app.domain.shorts.ShortsTarget
import com.fudoshin.app.domain.tamper.TamperKind
import com.fudoshin.app.domain.time.TrustedClock
import com.fudoshin.app.ui.components.LocalAppIconLoader
import com.fudoshin.app.ui.theme.FudoshinTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The full-screen block screen shown over a blocked app (spec §5.2). It belongs to Fudoshin, so
 * it is never blocked itself, and back goes home (spec §9). For YouTube Shorts, back returns to
 * YouTube instead: the Short is already gone and the rest of YouTube stays usable.
 */
@AndroidEntryPoint
class BlockActivity : ComponentActivity() {

    @Inject lateinit var iconLoader: AppIconLoader
    @Inject lateinit var clock: TrustedClock
    @Inject lateinit var exits: EmergencyExitManager
    @Inject lateinit var coldTurkeys: ColdTurkeyManager

    private var info by mutableStateOf<BlockInfo?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        info = BlockInfo.from(intent, ::labelOf)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = leave()
            },
        )
        setContent {
            FudoshinTheme {
                CompositionLocalProvider(LocalAppIconLoader provides iconLoader) {
                    val exitState by exits.state.collectAsStateWithLifecycle(initialValue = null)
                    var askExit by rememberSaveable { mutableStateOf(false) }
                    // Ticks every second for the cold turkey countdown.
                    val tick by produceState(clock.stamp()) {
                        while (true) {
                            delay(1_000)
                            value = clock.stamp()
                        }
                    }
                    val storedColdTurkey by coldTurkeys.coldTurkey.collectAsStateWithLifecycle(initialValue = null)
                    info?.let { current ->
                        val coldTurkey = current.kind == BlockKind.COLD_TURKEY
                        val endsAt = remember(current) { if (coldTurkey) clock.now() + current.remainingMs else null }
                        val progress = if (coldTurkey) {
                            storedColdTurkey?.advanced(tick)?.takeIf { it.isActive }?.let { ColdTurkeyEdits.progress(it, tick.trusted) }
                        } else {
                            null
                        }
                        BlockScreen(
                            info = current,
                            nowTrusted = tick.trusted,
                            onGoHome = ::leave,
                            onOpenApp = ::openFudoshin,
                            coldTurkeyEndsAt = endsAt,
                            coldTurkeyProgress = progress,
                            exitButton = { ExitButton(exitState?.left ?: 0, onClick = { askExit = true }) },
                        )
                        if (askExit) {
                            EmergencyExitDialog(
                                exitsLeft = exitState?.left ?: 0,
                                onConfirm = {
                                    askExit = false
                                    useExit(current.packageName)
                                },
                                onDismiss = { askExit = false },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        info = BlockInfo.from(intent, ::labelOf)
    }

    /** Spec §3.7: pauses time rules for 15 minutes, then reopens the app that was blocked. */
    private fun useExit(packageName: String) {
        lifecycleScope.launch {
            if (exits.use() == null) return@launch
            val launch = packageManager.getLaunchIntentForPackage(ShortsTarget.appOf(packageName))
            if (launch != null) {
                startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            } else {
                goHome()
            }
        }
    }

    /** Go home, or for YouTube Shorts back to YouTube: Fudoshin already left the Short. */
    private fun leave() {
        if (info?.packageName == ShortsTarget.ID) finish() else goHome()
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(home)
        finish()
    }

    private fun openFudoshin() {
        startActivity(MainActivity.openAdultFilter(this))
        finish()
    }

    private fun labelOf(packageName: String): String = if (packageName == ShortsTarget.ID) {
        getString(R.string.shorts_target_label)
    } else {
        appLabelOf(packageName)
    }

    private fun appLabelOf(packageName: String): String = try {
        val app = packageManager.getApplicationInfo(packageName, 0)
        packageManager.getApplicationLabel(app).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }

    companion object {
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_RULE_NAME = "rule_name"
        private const val EXTRA_UNTIL = "until"
        private const val EXTRA_REMAINING = "remaining"
        private const val EXTRA_EXIT_ALLOWED = "exit_allowed"
        private const val EXTRA_TAMPER = "tamper"
        private const val EXTRA_STRICT = "strict"

        /** A guarded screen was closed (spec §7.3). */
        fun tamperIntent(context: Context, packageName: String, kind: TamperKind, strict: Boolean): Intent =
            Intent(context, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_KIND, BlockKind.TAMPER)
                .putExtra(EXTRA_TAMPER, kind)
                .putExtra(EXTRA_STRICT, strict)

        fun intent(context: Context, packageName: String, decision: Decision.Block): Intent {
            val intent = Intent(context, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_EXIT_ALLOWED, decision.exitAllowed)
            when (val reason = decision.reason) {
                is BlockReason.ColdTurkeyActive -> intent
                    .putExtra(EXTRA_KIND, BlockKind.COLD_TURKEY)
                    .putExtra(EXTRA_REMAINING, reason.remainingMs)
                is BlockReason.DailyLimitReached -> intent
                    .putExtra(EXTRA_KIND, BlockKind.DAILY_LIMIT)
                    .putExtra(EXTRA_RULE_NAME, reason.ruleName)
                    .putExtra(EXTRA_UNTIL, reason.untilTrusted)
                is BlockReason.Scheduled -> intent
                    .putExtra(EXTRA_KIND, BlockKind.SCHEDULE)
                    .putExtra(EXTRA_RULE_NAME, reason.ruleName)
                    .putExtra(EXTRA_UNTIL, reason.untilTrusted ?: NONE)
                is BlockReason.OutsideAllowedWindow -> intent
                    .putExtra(EXTRA_KIND, BlockKind.ALLOWED_WINDOW)
                    .putExtra(EXTRA_RULE_NAME, reason.ruleName)
                    .putExtra(EXTRA_UNTIL, reason.untilTrusted ?: NONE)
                BlockReason.AdultFilterOff -> intent.putExtra(EXTRA_KIND, BlockKind.ADULT_FILTER_OFF)
            }
            return intent
        }

        internal fun BlockInfo.Companion.from(intent: Intent, label: (String) -> String): BlockInfo? {
            val pkg = intent.getStringExtra(EXTRA_PACKAGE) ?: return null
            val kind = IntentCompat.getSerializableExtra(intent, EXTRA_KIND, BlockKind::class.java) ?: return null
            return BlockInfo(
                packageName = pkg,
                appLabel = label(pkg),
                kind = kind,
                ruleName = intent.getStringExtra(EXTRA_RULE_NAME).orEmpty(),
                untilTrusted = intent.getLongExtra(EXTRA_UNTIL, NONE).takeIf { it != NONE },
                remainingMs = intent.getLongExtra(EXTRA_REMAINING, 0),
                exitAllowed = intent.getBooleanExtra(EXTRA_EXIT_ALLOWED, false),
                tamper = IntentCompat.getSerializableExtra(intent, EXTRA_TAMPER, TamperKind::class.java),
                strict = intent.getBooleanExtra(EXTRA_STRICT, false),
            )
        }

        private const val NONE = -1L
    }
}

enum class BlockKind { COLD_TURKEY, DAILY_LIMIT, SCHEDULE, ALLOWED_WINDOW, ADULT_FILTER_OFF, TAMPER }

/** What the block screen shows. */
data class BlockInfo(
    val packageName: String,
    val appLabel: String,
    val kind: BlockKind,
    val ruleName: String,
    /** Trusted time the block ends, if known. */
    val untilTrusted: Long?,
    /** Cold turkey only. */
    val remainingMs: Long,
    /** The block comes only from time rules, so an emergency exit can lift it. */
    val exitAllowed: Boolean,
    /** For [BlockKind.TAMPER]: which guarded screen. */
    val tamper: TamperKind? = null,
    /** For [BlockKind.TAMPER]: a cold turkey or locked rule is running (else only the filter guard). */
    val strict: Boolean = false,
) {
    companion object
}
