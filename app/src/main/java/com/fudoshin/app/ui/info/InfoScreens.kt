package com.fudoshin.app.ui.info

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.AppBlocking
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.fudoshin.app.R
import com.fudoshin.app.ui.components.BackButton
import com.fudoshin.app.ui.components.ContentMaxWidth

/** The pages Settings links to. */
enum class InfoPage { HOW_PROTECTION_WORKS, PRIVACY, LICENSES }

@Composable
fun InfoScreen(page: InfoPage, onBack: () -> Unit) {
    when (page) {
        InfoPage.HOW_PROTECTION_WORKS -> InfoScaffold(R.string.how_title, onBack) {
            section(Icons.Outlined.AppBlocking, R.string.how_blocking_title, R.string.how_blocking_body)
            section(Icons.Outlined.Lock, R.string.how_on_title, R.string.how_on_body)
            section(Icons.Outlined.Shield, R.string.how_guarded_title, R.string.how_guarded_intro, R.array.how_guarded_items, R.string.how_guarded_outro)
            section(Icons.Outlined.FilterAlt, R.string.how_filter_title, R.string.how_filter_body)
            section(Icons.AutoMirrored.Outlined.ExitToApp, R.string.settings_emergency_exits, R.string.exits_info_body)
            section(Icons.Outlined.WarningAmber, R.string.how_limits_title, R.string.how_limits_intro, R.array.how_limits_items)
        }
        InfoPage.PRIVACY -> InfoScaffold(R.string.privacy_title, onBack) {
            section(Icons.Outlined.Policy, R.string.privacy_nothing_title, R.string.privacy_nothing_body)
            section(Icons.Outlined.Storage, R.string.privacy_kept_title, R.string.privacy_kept_body)
            section(Icons.Outlined.Visibility, R.string.privacy_accessibility_title, R.string.privacy_accessibility_body)
            section(Icons.Outlined.TouchApp, R.string.privacy_usage_title, R.string.privacy_usage_body)
            section(Icons.Outlined.FilterAlt, R.string.privacy_filter_title, R.string.privacy_filter_body)
        }
        InfoPage.LICENSES -> LicensesScreen(onBack)
    }
}

@Composable
private fun InfoScaffold(@StringRes title: Int, onBack: () -> Unit, content: LazyListScope.() -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(title)) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

private fun LazyListScope.section(
    icon: ImageVector,
    @StringRes title: Int,
    @StringRes body: Int,
    items: Int? = null,
    @StringRes outro: Int? = null,
) = item(key = title) {
    InfoCard(icon, stringResource(title)) {
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
        items?.let { res -> stringArrayResource(res).forEach { Bullet(it) } }
        outro?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun InfoCard(icon: ImageVector, title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
            }
            content()
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

private enum class License(@StringRes val title: Int, @RawRes val text: Int) {
    APACHE_2_0(R.string.licenses_apache, R.raw.apache_license_2_0),
    OFL_1_1(R.string.licenses_ofl, R.raw.ofl_1_1),
}

/**
 * Every library and font Fudoshin ships (spec: AndroidX, Hilt, Room and Kotlin libraries only;
 * the two fonts are bundled files, not code).
 */
private data class Library(@StringRes val name: Int, @StringRes val owner: Int, val license: License = License.APACHE_2_0)

private val LIBRARIES = listOf(
    Library(R.string.lib_androidx, R.string.lib_owner_aosp),
    Library(R.string.lib_compose, R.string.lib_owner_aosp),
    Library(R.string.lib_room, R.string.lib_owner_aosp),
    Library(R.string.lib_hilt, R.string.lib_owner_dagger),
    Library(R.string.lib_kotlin, R.string.lib_owner_jetbrains),
    Library(R.string.lib_font_inter, R.string.lib_owner_inter, License.OFL_1_1),
    Library(R.string.lib_font_jetbrains_mono, R.string.lib_owner_jetbrains_mono, License.OFL_1_1),
)

@Composable
private fun LicensesScreen(onBack: () -> Unit) {
    InfoScaffold(R.string.licenses_title, onBack) {
        item {
            Text(
                text = stringResource(R.string.licenses_intro),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
            )
        }
        items(LIBRARIES, key = { it.name }) { lib ->
            InfoCard(Icons.Outlined.PhoneAndroid, stringResource(lib.name)) {
                Text(stringResource(lib.owner), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = stringResource(lib.license.title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        items(License.entries, key = { it.name }) { LicenseTextCard(it) }
    }
}

@Composable
private fun LicenseTextCard(license: License) {
    val resources = LocalResources.current
    var showText by rememberSaveable(license) { mutableStateOf(false) }
    val licenseText = remember(showText, resources) {
        if (!showText) "" else resources.openRawResource(license.text).bufferedReader().use { it.readText() }
    }
    InfoCard(Icons.Outlined.Description, stringResource(license.title)) {
        OutlinedButton(onClick = { showText = !showText }) {
            Text(stringResource(if (showText) R.string.licenses_hide_text else R.string.licenses_show_text))
        }
        AnimatedVisibility(visible = showText) {
            Text(
                text = licenseText,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
        }
    }
}
