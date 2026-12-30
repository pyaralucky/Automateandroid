package com.automateandroid.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.automateandroid.R

/** [onTeach] keeps what the user had really said. It returns false if that is refused. */
@Composable
fun RecentCommandsCard(recent: RecentCommands, onTeach: (heard: String, meant: String) -> Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var wrong by remember { mutableStateOf<String?>(null) }
    wrong?.let { heard ->
        FixCard(heard, onTeach, onClose = { wrong = null })
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.recent_commands)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.recent_detail), style = MaterialTheme.typography.bodySmall)
                if (recent.all.isEmpty()) Text(stringResource(R.string.recent_empty))
                recent.all.forEach {
                    Column {
                        Text(it.describe(context))
                        if (it.spoken) TextButton({ wrong = it.words }) { Text(stringResource(R.string.heard_wrong)) }
                    }
                }
            }
        },
        confirmButton = {
            if (recent.all.isNotEmpty()) Button({ context.share(recent.all) }) { Text(stringResource(R.string.share)) }
        },
        dismissButton = {
            if (recent.all.isNotEmpty()) TextButton(recent::clear) { Text(stringResource(R.string.clear_list)) }
            TextButton(onClose) { Text(stringResource(R.string.close)) }
        },
    )
}

@Composable
private fun FixCard(heard: String, onTeach: (heard: String, meant: String) -> Boolean, onClose: () -> Unit) {
    var meant by remember { mutableStateOf(heard) }
    var refused by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.what_did_you_say)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.recent_heard, heard))
                OutlinedTextField(
                    value = meant,
                    onValueChange = {
                        meant = it
                        refused = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.you_said)) },
                    isError = refused,
                    supportingText = { Text(stringResource(if (refused) R.string.teach_refused else R.string.fix_detail)) },
                )
            }
        },
        confirmButton = {
            Button({ if (onTeach(heard, meant)) onClose() else refused = true }, enabled = meant.isNotBlank() && meant.trim() != heard) {
                Text(stringResource(R.string.teach_remember))
            }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun RecentCommand.describe(context: Context) = listOfNotNull(
    context.getString(if (spoken) R.string.recent_heard else R.string.recent_typed, words),
    others.takeIf { it.isNotEmpty() }?.let { context.getString(R.string.recent_others, it.joinToString(" / ")) },
    context.getString(R.string.recent_understood, result),
).joinToString("\n")

/** The user picks the app and still has to press send there. */
private fun Context.share(commands: List<RecentCommand>) {
    val version = packageManager.getPackageInfo(packageName, 0).versionName
    val text = (listOf("${getString(R.string.app_name)} $version") + commands.map { it.describe(this) }).joinToString("\n\n")
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        // Android's own chooser is always there.
    }
}
