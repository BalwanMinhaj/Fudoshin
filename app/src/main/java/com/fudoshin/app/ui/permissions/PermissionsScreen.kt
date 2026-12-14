package com.fudoshin.app.ui.permissions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fudoshin.app.R
import com.fudoshin.app.service.permissions.PermissionKind
import com.fudoshin.app.service.permissions.PermissionStatus
import com.fudoshin.app.ui.components.BackButton
import com.fudoshin.app.ui.components.BottomActions
import com.fudoshin.app.ui.components.ContentMaxWidth
import com.fudoshin.app.ui.components.SectionHeader

/** The permissions checklist (spec §5.2, §6), used in onboarding and from Settings. */
@Composable
fun PermissionsScreen(
    fromOnboarding: Boolean,
    onBack: (() -> Unit)?,
    onOpen: (PermissionKind) -> Unit,
    onContinue: () -> Unit,
    viewModel: PermissionsViewModel = hiltViewModel(),
) {
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(stringResource(if (fromOnboarding) R.string.permissions_title else R.string.permissions_title_settings))
                },
                navigationIcon = { if (onBack != null) BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            if (fromOnboarding) BottomActions(stringResource(R.string.action_continue), onContinue)
        },
    ) { padding ->
        val list = statuses ?: return@Scaffold
        val required = list.filter { it.kind.required }
        val optional = list.filterNot { it.kind.required }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Text(
                    text = stringResource(R.string.permissions_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
            item { Group(stringResource(R.string.permissions_needed), required, onOpen) }
            item { Group(stringResource(R.string.permissions_recommended), optional, onOpen) }
            if (fromOnboarding) {
                item {
                    Text(
                        text = stringResource(R.string.permissions_finish_later),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Group(title: String, items: List<PermissionStatus>, onOpen: (PermissionKind) -> Unit) {
    Column(
        modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SectionHeader(title, Modifier.padding(horizontal = 8.dp))
        items.forEachIndexed { index, status ->
            PermissionRow(status, index, items.size) { onOpen(status.kind) }
        }
    }
}

@Composable
private fun PermissionRow(status: PermissionStatus, index: Int, count: Int, onClick: () -> Unit) {
    val copy = status.kind.copy
    val name = stringResource(copy.name)
    ListItem(
        onClick = onClick,
        leadingContent = { Icon(copy.icon, contentDescription = null) },
        supportingContent = { Text(stringResource(copy.short)) },
        trailingContent = { StatusLabel(status.granted, name) },
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(),
    ) {
        Text(name)
    }
}

@Composable
private fun StatusLabel(granted: Boolean, name: String) {
    val description = stringResource(
        if (granted) R.string.permission_status_on_description else R.string.permission_status_off_description,
        name,
    )
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (granted) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(stringResource(R.string.permission_status_on), color = MaterialTheme.colorScheme.primary)
        } else {
            Text(
                text = stringResource(R.string.permission_status_off),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}
