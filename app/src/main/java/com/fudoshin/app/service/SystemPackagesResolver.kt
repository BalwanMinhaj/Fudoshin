package com.fudoshin.app.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.core.net.toUri
import com.fudoshin.app.domain.policy.SystemPackages
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds the packages the policy engine treats specially (spec §3.5, §7.3): the ones that are
 * never blocked, the apps with a launcher icon, and the installed browsers.
 *
 * Only reads what the manifest's `<queries>` make visible; no QUERY_ALL_PACKAGES.
 */
@Singleton
class SystemPackagesResolver @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val pm: PackageManager get() = context.packageManager

    fun resolve(): SystemPackages = SystemPackages(
        self = context.packageName,
        neverBlock = neverBlock(),
        allowlistExtras = setOfNotNull(defaultSmsPackage()),
        launchable = launchablePackages(),
        browsers = browserPackages(),
    )

    /** System UI, the default home screen, the keyboard, the dialer, emergency and in-call screens. */
    fun neverBlock(): Set<String> = buildSet {
        addAll(ALWAYS_ALLOWED)
        defaultHomePackage()?.let(::add)
        currentKeyboardPackage()?.let(::add)
        val telecom = context.getSystemService(TelecomManager::class.java)
        telecom?.defaultDialerPackage?.let(::add)
        telecom?.systemDialerPackage?.let(::add)
    }

    fun launchablePackages(): Set<String> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .mapTo(mutableSetOf()) { it.activityInfo.packageName }

    fun browserPackages(): Set<String> {
        // A generic https link only opens in browsers; apps that handle their own sites don't match it.
        val intent = Intent(Intent.ACTION_VIEW, "https://example.com".toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
        return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .mapTo(mutableSetOf()) { it.activityInfo.packageName }
    }

    private fun defaultHomePackage(): String? =
        pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
            ?.takeUnless { it == "android" } // the "choose a home app" dialog when no default is set

    private fun currentKeyboardPackage(): String? =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.let(ComponentName::unflattenFromString)
            ?.packageName

    private fun defaultSmsPackage(): String? = Telephony.Sms.getDefaultSmsPackage(context)

    companion object {
        private val ALWAYS_ALLOWED = setOf(
            "com.android.systemui",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.incallui",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
        )
    }
}
