package com.automateandroid.home

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.automateandroid.R
import com.automateandroid.phone.PhoneControl

/** Helps the user switch on the ways to open Jarvis from another app. */
@Composable
fun ShortcutCard(phone: PhoneControl, onClose: () -> Unit) {
    val context = LocalContext.current
    var isAssistant by remember { mutableStateOf(phone.isAssistant()) }
    var cannotOpen by remember { mutableStateOf(false) }
    // The choice is made on the phone's own screen, so look again on the way back.
    LifecycleResumeEffect(phone) {
        isAssistant = phone.isAssistant()
        onPauseOrDispose {}
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.open_from_any_app)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.assistant_button), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(if (isAssistant) R.string.is_assistant else R.string.not_assistant))
                OutlinedButton({ cannotOpen = !phone.openAssistantSettings() }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.choose_assistant))
                }
                if (cannotOpen) Text(stringResource(R.string.cannot_open_settings))
                Text(stringResource(R.string.quick_settings_button), style = MaterialTheme.typography.titleSmall)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Text(stringResource(R.string.quick_settings_detail))
                    OutlinedButton({ context.offerTile() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_button)) }
                } else {
                    Text(stringResource(R.string.quick_settings_by_hand))
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}

/** The phone itself asks the user, and says so if the button is already there. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun Context.offerTile() = getSystemService(StatusBarManager::class.java).requestAddTileService(
    ComponentName(this, ListenTile::class.java),
    getString(R.string.app_name),
    Icon.createWithResource(this, R.drawable.ic_mic),
    mainExecutor,
) {}
