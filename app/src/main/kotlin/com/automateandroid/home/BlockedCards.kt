package com.automateandroid.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.phone.InstalledApp

@Composable
fun AppBlockedCard(app: InstalledApp, onEdit: () -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.app_blocked, app.label)) },
    text = { Text(stringResource(R.string.app_blocked_detail)) },
    confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    dismissButton = { TextButton(onEdit) { Text(stringResource(R.string.blocked_apps)) } },
)

/** Ticked apps are never opened by a command. */
@Composable
fun BlockedAppsCard(apps: List<InstalledApp>, blocked: BlockedApps, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.blocked_apps)) },
    text = {
        LazyColumn {
            item { Text(stringResource(R.string.blocked_apps_detail), Modifier.padding(bottom = 8.dp)) }
            items(apps.distinctBy { it.packageName }, key = { it.packageName }) { app ->
                val isBlocked = app in blocked
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(isBlocked, role = Role.Checkbox) { blocked.set(app, it) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(isBlocked, onCheckedChange = null)
                    Text(app.label, Modifier.padding(start = 12.dp))
                }
            }
        }
    },
    confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
)
