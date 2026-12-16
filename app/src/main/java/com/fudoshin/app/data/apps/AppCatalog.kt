package com.fudoshin.app.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import com.fudoshin.app.R
import com.fudoshin.app.data.db.AppInfoDao
import com.fudoshin.app.data.db.AppInfoEntity
import com.fudoshin.app.data.repository.RuleRepository
import com.fudoshin.app.domain.shorts.ShortsTarget
import com.fudoshin.app.service.SystemPackagesResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** An app the user can put in a rule or a cold turkey. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    /** Came with the phone and was never updated. Hidden unless "Show system apps" is on. */
    val isSystem: Boolean,
)

/** The names of [packages] (the package name for apps not installed), sorted for display. */
fun List<InstalledApp>?.labelsOf(packages: Collection<String>): List<String> {
    val byPackage = orEmpty().associate { it.packageName to it.label }
    return packages.map { byPackage[it] ?: it }.sortedBy { it.lowercase() }
}

/**
 * The apps with a launcher icon, minus Fudoshin and the apps that are never blocked.
 *
 * Labels are also saved to Room (spec §8 AppInfo) so rule cards can still name an app after
 * it was uninstalled; rules keep applying by package name if it comes back (spec §9).
 */
@Singleton
class AppCatalog @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dao: AppInfoDao,
    private val rules: RuleRepository,
    private val systemPackages: SystemPackagesResolver,
) {
    /** Package → label, for every app seen so far. */
    val labels: Flow<Map<String, String>> =
        dao.observeAll().map { list -> list.associate { it.packageName to it.label } }

    suspend fun installedApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val hidden = systemPackages.neverBlock() + context.packageName
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcherIntent, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName !in hidden }
            .map { info ->
                val updated = info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
                val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
                InstalledApp(
                    packageName = info.packageName,
                    label = info.loadLabel(pm).toString().trim().ifEmpty { info.packageName },
                    isSystem = system && !updated,
                )
            }
            .let { it + listOfNotNull(shortsEntry(it)) }
            .sortedBy { it.label.lowercase() }

        remember(apps)
        apps
    }

    /** "YouTube Shorts", listed next to YouTube so a rule or cold turkey can take only Shorts. */
    private fun shortsEntry(apps: List<InstalledApp>): InstalledApp? {
        if (apps.none { it.packageName == ShortsTarget.APP }) return null
        return InstalledApp(ShortsTarget.ID, context.getString(R.string.shorts_target_label), isSystem = false)
    }

    private suspend fun remember(apps: List<InstalledApp>) {
        val now = System.currentTimeMillis()
        dao.upsertAll(apps.map { AppInfoEntity(it.packageName, it.label, it.isSystem, lastSeen = now) })
        // Forget uninstalled apps, unless a rule still names them.
        val keep = apps.map { it.packageName } + rules.getAll().flatMap { it.targetPackages }
        dao.deleteMissing(keep.distinct())
    }
}
