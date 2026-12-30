package com.automateandroid.claude

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.automateandroid.R
import com.automateandroid.brain.BrainProblem
import com.automateandroid.brain.ClaudeModel
import com.automateandroid.brain.Command
import com.automateandroid.voice.SpokenCard
import com.automateandroid.voice.Talk
import kotlinx.coroutines.launch

/** Shows the cards for asking Claude and returns the function that sends it one command. */
@Composable
fun rememberClaude(
    settings: ClaudeSettings,
    talk: Talk,
    homePresses: Int,
    onOpenSettings: () -> Unit,
    onCommand: (Command) -> Unit,
): (words: String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnCommand by rememberUpdatedState(onCommand)
    val latestOnOpenSettings by rememberUpdatedState(onOpenSettings)
    val flow = remember(settings) { ClaudeFlow(settings, scope, { latestOnOpenSettings() }) { latestOnCommand(it) } }

    LaunchedEffect(homePresses) { if (homePresses > 0) flow.close() }

    SpokenCard(talk, flow.card) { card ->
        when (card) {
            ClaudeCard.Thinking -> Unit
            ClaudeCard.Sensitive -> talk.say(context.getString(R.string.stopped_sensitive))
            is ClaudeCard.NotUnderstood -> talk.say(card.reason.ifEmpty { context.getString(R.string.not_understood) })
            is ClaudeCard.Failed -> talk.say(context.getString(card.problem.title()))
        }
    }

    when (val card = flow.card) {
        null -> Unit
        ClaudeCard.Thinking -> Card(R.string.asking_claude, flow::close, close = R.string.cancel) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        ClaudeCard.Sensitive -> Card(R.string.stopped_sensitive, flow::close) {
            Text(stringResource(R.string.stopped_sensitive_detail))
        }
        is ClaudeCard.NotUnderstood -> Card(R.string.not_understood, flow::close) {
            Text(card.reason.ifEmpty { stringResource(R.string.not_understood_detail) })
        }
        is ClaudeCard.Failed -> Card(
            title = card.problem.title(),
            onClose = flow::close,
            action = if (card.problem == BrainProblem.KeyRefused) {
                {
                    flow.close()
                    onOpenSettings()
                }
            } else {
                null
            },
        ) { Text(stringResource(R.string.offline_commands_work)) }
    }
    return flow::ask
}

@StringRes
internal fun BrainProblem.title() = when (this) {
    BrainProblem.NoInternet -> R.string.claude_no_internet
    BrainProblem.KeyRefused -> R.string.claude_key_refused
    BrainProblem.NoCredit -> R.string.claude_no_credit
    BrainProblem.Busy -> R.string.claude_busy
    BrainProblem.Declined -> R.string.claude_declined
    BrainProblem.Other -> R.string.claude_failed
}

@Composable
private fun Card(
    @StringRes title: Int,
    onClose: () -> Unit,
    @StringRes close: Int = R.string.close,
    action: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(title)) },
    text = content,
    confirmButton = { if (action != null) Button(action) { Text(stringResource(R.string.claude_settings)) } },
    dismissButton = { TextButton(onClose) { Text(stringResource(close)) } },
)

/** Where the API key is entered. The key is never shown again, and screenshots of this card are blocked. */
@Composable
fun ClaudeSettingsCard(settings: ClaudeSettings, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<Int?>(null) }
    var checking by remember { mutableStateOf(false) }

    fun save() {
        val entered = key.trim()
        if (!entered.startsWith("sk-ant-") || entered.startsWith("sk-ant-admin") || entered.any { it <= ' ' || it > '~' }) {
            status = R.string.not_a_key
            return
        }
        checking = true
        status = null
        scope.launch {
            val problem = settings.check(entered)
            checking = false
            if (problem == BrainProblem.KeyRefused) {
                status = R.string.claude_key_refused
            } else {
                settings.save(entered)
                key = ""
                status = if (problem == null) R.string.key_works else R.string.key_not_checked
            }
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        // Together these keep the Save button above the keyboard.
        modifier = Modifier.imePadding(),
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, decorFitsSystemWindows = false),
        title = { Text(stringResource(R.string.claude)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.claude_detail))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    label = { Text(stringResource(if (settings.hasKey) R.string.replace_key else R.string.api_key)) },
                    singleLine = true,
                    enabled = !checking,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
                status?.let { Text(stringResource(it), Modifier.padding(bottom = 12.dp)) }
                if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (settings.hasKey) {
                    TextButton({
                        settings.removeKey()
                        status = R.string.key_removed
                    }) { Text(stringResource(R.string.remove_key)) }
                }
                ClaudeModel.entries.forEach { model ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(settings.model == model, role = Role.RadioButton) { settings.model = model }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(settings.model == model, onClick = null)
                        Text(model.label, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            Button(::save, enabled = key.isNotBlank() && !checking) { Text(stringResource(R.string.save_key)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}
