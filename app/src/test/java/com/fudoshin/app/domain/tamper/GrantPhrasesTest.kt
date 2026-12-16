package com.fudoshin.app.domain.tamper

import com.fudoshin.app.domain.policy.ProtectionState
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.w3c.dom.Element

/**
 * The real grant phrases in res/values/tamper.xml against the wording phones actually show.
 * The texts come from stock Android and from Samsung's Settings app (One UI 7).
 */
class GrantPhrasesTest {

    private val filterOnly = ProtectionState(strictActive = false, filterGuardActive = true)
    private val noPhrases = TamperPhrases(
        appActions = listOf("Force stop", "Uninstall"),
        privateDns = emptyList(),
        dateTime = emptyList(),
        dateTimeTitles = emptyList(),
        secureDns = emptyList(),
        developer = emptyList(),
    )

    private fun stringArray(name: String): List<String> {
        val file = listOf("src/main/res/values/tamper.xml", "app/src/main/res/values/tamper.xml")
            .map(::File).first { it.exists() }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val arrays = doc.getElementsByTagName("string-array")
        for (i in 0 until arrays.length) {
            val array = arrays.item(i) as Element
            if (array.getAttribute("name") != name) continue
            val items = array.getElementsByTagName("item")
            return (0 until items.length).map { items.item(it).textContent.trim() }
        }
        error("No string-array $name")
    }

    private fun dialog(vararg texts: String) = texts.map { ScreenText(it, dialog = true) }

    private fun check(texts: List<ScreenText>, grants: List<String>) =
        TamperRules.check(WindowSource.PROTECTED_APP, null, texts, "Fudoshin", filterOnly, false, noPhrases, grants)

    @Test
    fun `the battery dialog stays open while the permission is missing`() {
        val battery = stringArray("tamper_grant_battery")
        val dialogs = listOf(
            dialog("Let app always run in background?", "Allowing Fudoshin to always run in the background may reduce battery life."),
            // Samsung, UK and Indian English.
            dialog("Stop optimising battery usage?", "Fudoshin will be able to run in the background. Its battery usage won't be restricted."),
            // Samsung, US English.
            dialog("Stop optimizing battery usage?", "Fudoshin will be able to run in the background. Its battery usage won't be restricted."),
        )
        for (texts in dialogs) {
            assertNull(texts.first().text, check(texts, battery))
            // Once battery is allowed its phrases aren't passed in, and the dialog is guarded again.
            assertEquals(texts.first().text, TamperKind.APP_PAGE, check(texts, emptyList()))
        }
    }

    @Test
    fun `battery phrases don't open Fudoshin's app info`() {
        val appInfo = listOf(
            ScreenText("App info", heading = true),
            ScreenText("Fudoshin", heading = true),
            ScreenText("Battery"),
            ScreenText("Optimised"),
            ScreenText("Force stop"),
            ScreenText("Uninstall"),
        )
        assertEquals(TamperKind.APP_PAGE, check(appInfo, stringArray("tamper_grant_battery")))
    }
}
