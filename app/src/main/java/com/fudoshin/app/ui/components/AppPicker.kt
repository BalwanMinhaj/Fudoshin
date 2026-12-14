package com.fudoshin.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.fudoshin.app.R
import com.fudoshin.app.data.apps.InstalledApp

/**
 * Searchable app list with checkboxes (spec §5.2): recently used apps first, system apps hidden
 * unless asked for. Used by the rule editor and cold turkey setup.
 *
 * @param apps null while loading.
 * @param lastUsed package → last time used, from Usage access. Empty without it.
 * @param locked apps that can't be unchecked (a locked rule's apps).
 */
@Composable
fun AppPicker(
    apps: List<InstalledApp>?,
    lastUsed: Map<String, Long>,
    selected: Set<String>,
    onToggle: (packageName: String, checked: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    locked: Set<String> = emptySet(),
    contentPadding: PaddingValues = PaddingValues(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            modifier = Modifier
                .widthIn(max = ContentMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().testTag(SEARCH_TAG),
                placeholder = { Text(stringResource(R.string.picker_search)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.picker_clear_search))
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
            FilterChip(
                selected = showSystem,
                onClick = { showSystem = !showSystem },
                label = { Text(stringResource(R.string.picker_show_system)) },
                leadingIcon = if (showSystem) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
                colors = FilterChipDefaults.filterChipColors(),
            )
        }

        if (apps == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
            return@Column
        }

        val lists = remember(apps, lastUsed, selected, query, showSystem) {
            pickerLists(apps, lastUsed, selected, query, showSystem)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (lists.recent.isNotEmpty()) {
                header(R.string.picker_recent)
                appRows(lists.recent, "recent", selected, locked, onToggle)
                header(R.string.picker_all)
            }
            appRows(lists.all, "app", selected, locked, onToggle)
            if (lists.all.isEmpty() && query.isNotBlank()) {
                item(key = "none") {
                    Text(
                        text = stringResource(R.string.picker_none_found, query),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}

private data class PickerLists(val recent: List<InstalledApp>, val all: List<InstalledApp>)

private const val RECENT_COUNT = 8

/** Test tag of the search field. Rows are tagged "app:<package>" (and "recent:<package>"). */
const val SEARCH_TAG = "picker_search"

private fun pickerLists(
    apps: List<InstalledApp>,
    lastUsed: Map<String, Long>,
    selected: Set<String>,
    query: String,
    showSystem: Boolean,
): PickerLists {
    // System apps the user actually opens (YouTube on a new Pixel, say) still show.
    val visible = apps.filter { !it.isSystem || showSystem || it.packageName in selected || it.packageName in lastUsed }
    val q = query.trim()
    if (q.isNotEmpty()) {
        val matches = visible.filter { it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true) }
        return PickerLists(recent = emptyList(), all = matches)
    }
    val recent = visible
        .filter { it.packageName in lastUsed }
        .sortedByDescending { lastUsed[it.packageName] }
        .take(RECENT_COUNT)
    return PickerLists(recent, visible)
}

private fun LazyListScope.header(title: Int) {
    item(key = "header:$title") {
        SectionHeader(
            text = stringResource(title),
            modifier = Modifier
                .widthIn(max = ContentMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .semantics { heading() },
        )
    }
}

private fun LazyListScope.appRows(
    apps: List<InstalledApp>,
    section: String,
    selected: Set<String>,
    locked: Set<String>,
    onToggle: (String, Boolean) -> Unit,
) {
    items(apps, key = { "$section:${it.packageName}" }) { app ->
        val checked = app.packageName in selected
        val isLocked = app.packageName in locked && checked
        ListItem(
            modifier = Modifier
                .widthIn(max = ContentMaxWidth)
                .fillMaxWidth()
                .testTag("$section:${app.packageName}")
                .toggleable(
                    value = checked,
                    enabled = !isLocked,
                    role = Role.Checkbox,
                    onValueChange = { onToggle(app.packageName, it) },
                ),
            leadingContent = { AppIcon(app.packageName, app.label) },
            supportingContent = if (isLocked) {
                { Text(stringResource(R.string.editor_locked_app)) }
            } else {
                null
            },
            trailingContent = { Checkbox(checked = checked, onCheckedChange = null, enabled = !isLocked) },
        ) {
            Text(app.label)
        }
    }
}
