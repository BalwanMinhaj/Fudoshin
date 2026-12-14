package com.unhooked.app.service.tamper

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo
import com.unhooked.app.R
import com.unhooked.app.domain.tamper.ScreenText
import com.unhooked.app.domain.tamper.TamperPhrases

/**
 * Collects the text of one window for the tamper rules. Web page content (WebView subtrees) is
 * skipped: Unhooked never reads what you browse, only browser settings screens.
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
            secureDns = res.getStringArray(R.array.tamper_secure_dns).toList(),
            developer = res.getStringArray(R.array.tamper_developer).toList(),
        )
    }

    fun protectedPackages(context: Context): Set<String> =
        context.resources.getStringArray(R.array.tamper_protected_packages).toSet()
}
