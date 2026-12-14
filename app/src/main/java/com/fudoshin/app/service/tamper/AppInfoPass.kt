package com.fudoshin.app.service.tamper

import android.os.SystemClock
import com.fudoshin.app.service.permissions.PermissionKind
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A short window in which Fudoshin's own App info page stays open while protection is on.
 *
 * Installs from outside the Play Store must tap "Allow restricted settings" in App info before
 * Android lets them turn on device admin or accessibility (Android 13+). App info is a guarded
 * page, so without this a permission skipped at setup could never be granted while the filter is
 * on. The pass is opened only from Fudoshin's own hint, lasts [DURATION_MS], and ends as soon as
 * the permission is granted. Dialogs about Fudoshin (uninstall, force stop, clear storage) are
 * still closed during it (docs/DECISIONS.md).
 */
@Singleton
class AppInfoPass @Inject constructor() {

    private class Pass(val kind: PermissionKind, val untilElapsed: Long)

    @Volatile private var pass: Pass? = null

    fun open(kind: PermissionKind) {
        pass = Pass(kind, SystemClock.elapsedRealtime() + DURATION_MS)
    }

    /** True while the pass runs and its permission is still in [missing]. */
    fun isOpen(missing: Set<PermissionKind>): Boolean {
        val current = pass ?: return false
        return SystemClock.elapsedRealtime() < current.untilElapsed && current.kind in missing
    }

    companion object {
        const val DURATION_MS = 2 * 60_000L
    }
}
