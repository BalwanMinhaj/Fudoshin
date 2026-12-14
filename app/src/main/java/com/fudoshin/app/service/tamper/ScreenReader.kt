package com.fudoshin.app.service.tamper

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo
import com.fudoshin.app.R
import com.fudoshin.app.domain.tamper.ScreenText
import com.fudoshin.app.domain.tamper.TamperPhrases
import com.fudoshin.app.service.permissions.PermissionKind

/**
 * Collects the text of one window for the tamper rules. Web page content (WebView subtrees) is
 * skipped: Fudoshin never reads what you browse, only browser settings screens.
 */
object ScreenReader {

    private val HEADING_IDS = listOf(
        ":id/entity_header_title",
        ":id/app_detail_title",
        ":id/admin_name",
        ":id/app_name",
        ":id/action_bar_title",
        ":id/toolbar_title",
        ":id/collapsing_toolbar_title",
        // Android's Settings puts the page title on its collapsing toolbar as a description.
        ":id/collapsing_toolbar",
    )
    private val DIALOG_IDS = listOf(":id/alertTitle", ":id/message")
    private const val WEB_VIEW = "android.webkit.WebView"
    private const val MAX_NODES = 600

    fun read(root: AccessibilityNodeInfo): List<ScreenText> {
        val out = ArrayList<ScreenText>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_NODES) {
            val node = stack.removeLast()
            visited++
            if (node.className?.toString() == WEB_VIEW) continue
            val text = (node.text ?: node.contentDescription)?.toString()
            if (!text.isNullOrBlank()) {
                val id = node.viewIdResourceName.orEmpty()
                out += ScreenText(
                    text = text,
                    heading = node.isHeading || HEADING_IDS.any { id.endsWith(it) },
                    dialog = DIALOG_IDS.any { id.endsWith(it) },
                )
            }
            // Push children in reverse so they're read top to bottom.
            for (i in node.childCount - 1 downTo 0) {
                node.getChild(i)?.let(stack::addLast)
            }
        }
        return out
    }

    fun phrases(context: Context): TamperPhrases {
        val res = context.resources
        return TamperPhrases(
            appActions = res.getStringArray(R.array.tamper_app_actions).toList(),
            privateDns = res.getStringArray(R.array.tamper_private_dns).toList(),
            dateTime = res.getStringArray(R.array.tamper_date_time).toList(),
            dateTimeTitles = res.getStringArray(R.array.tamper_date_time_titles).toList(),
            secureDns = res.getStringArray(R.array.tamper_secure_dns).toList(),
            developer = res.getStringArray(R.array.tamper_developer).toList(),
        )
    }

    /** Phrases of the pages that grant each permission (see tamper.xml). */
    fun grantPhrases(context: Context): Map<PermissionKind, List<String>> {
        val res = context.resources
        return mapOf(
            PermissionKind.DEVICE_ADMIN to res.getStringArray(R.array.tamper_grant_device_admin).toList(),
            PermissionKind.USAGE_ACCESS to res.getStringArray(R.array.tamper_grant_usage_access).toList(),
            PermissionKind.BATTERY to res.getStringArray(R.array.tamper_grant_battery).toList(),
            PermissionKind.NOTIFICATIONS to res.getStringArray(R.array.tamper_grant_notifications).toList(),
        )
    }

    fun protectedPackages(context: Context): Set<String> =
        context.resources.getStringArray(R.array.tamper_protected_packages).toSet()
}
