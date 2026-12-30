package com.automateandroid.message

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.action.askYesOrNo
import com.automateandroid.brain.MessageCommand
import com.automateandroid.brain.MessageLanguage
import com.automateandroid.brain.MessageTone
import com.automateandroid.brain.Polish
import com.automateandroid.brain.Reworded
import com.automateandroid.brain.SensitiveCheck
import com.automateandroid.brain.Sms
import com.automateandroid.brain.WhatsApp
import com.automateandroid.claude.ClaudeSettings
import com.automateandroid.claude.title
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.voice.AnswerLine
import com.automateandroid.voice.SpokenCard
import com.automateandroid.voice.Talk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What Claude made of the user's words. Each answer is a new one, also when the words are the same. */
class Better(val text: String)

/** One message being worded. Claude gets only the user's own words, not who they are for. */
class Draft(
    val entry: PhoneEntry,
    private val command: MessageCommand,
    private val claude: ClaudeSettings,
    private val scope: CoroutineScope,
    private val onNoKey: () -> Unit,
) {
    var rough by mutableStateOf(command.text)
    var polish by mutableStateOf(command.polish ?: Polish())
        private set
    var better by mutableStateOf<Better?>(null)
        private set

    /** What is sent on, which the user may still change. */
    var text by mutableStateOf("")

    @get:StringRes
    var problem by mutableStateOf<Int?>(null)
        private set
    var asking by mutableStateOf(false)
        private set
    private var job: Job? = null

    fun change(polish: Polish) {
        this.polish = polish
        if (rough.isNotBlank()) ask()
    }

    fun ask() {
        stop()
        better = null
        problem = null
        if (SensitiveCheck.isSensitive(rough)) {
            problem = R.string.stopped_sensitive
            return
        }
        val brain = claude.brain() ?: return onNoKey()
        asking = true
        job = scope.launch {
            when (val answer = brain.reword(rough.trim(), polish)) {
                is Reworded.Done -> {
                    text = answer.text
                    better = Better(answer.text)
                }
                is Reworded.Failed -> problem = answer.problem.title()
            }
            asking = false
        }
    }

    /** Back to the user's own words. */
    fun edit() {
        stop()
        better = null
    }

    fun stop() {
        job?.cancel()
        asking = false
    }

    fun finished(byWhatsApp: Boolean): MessageCommand = if (byWhatsApp) WhatsApp(entry.name, text.trim()) else Sms(entry.name, text.trim())
}

/** Shows the card for wording a message and returns what opens it. [onSend] opens the chat with the message, where the user taps send. */
@Composable
fun rememberBetterMessages(
    claude: ClaudeSettings,
    talk: Talk,
    homePresses: Int,
    onOpenSettings: () -> Unit,
    onSend: (MessageCommand, PhoneEntry) -> Unit,
): (PhoneEntry, MessageCommand) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnOpenSettings by rememberUpdatedState(onOpenSettings)
    var draft by remember { mutableStateOf<Draft?>(null) }

    fun close() {
        draft?.stop()
        draft = null
    }

    fun send(finished: Draft, byWhatsApp: Boolean) {
        close()
        onSend(finished.finished(byWhatsApp), finished.entry)
    }

    LaunchedEffect(homePresses) { close() }

    SpokenCard(talk, draft?.better) { better ->
        val current = draft ?: return@SpokenCard
        talk.say(better.text, spokenLanguage(better.text))
        when (talk.askYesOrNo(context, context.getString(R.string.ask_open_whatsapp), ::close)) {
            true -> send(current, byWhatsApp = true)
            false -> {
                close()
                talk.say(context.getString(R.string.cancelled))
            }
            null -> Unit
        }
    }
    SpokenCard(talk, draft?.problem) { talk.say(context.getString(it)) }

    draft?.let { DraftCard(it, talk, onSend = { byWhatsApp -> send(it, byWhatsApp) }, onClose = ::close) }

    return { entry, command ->
        close()
        val new = Draft(entry, command, claude, scope, onNoKey = {
            close()
            latestOnOpenSettings()
        })
        draft = new
        if (new.rough.isNotBlank()) new.ask()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DraftCard(draft: Draft, talk: Talk, onSend: (byWhatsApp: Boolean) -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.message_to, draft.entry.name.ifEmpty { draft.entry.number })) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            when {
                draft.asking -> {
                    Text(draft.rough)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                draft.better != null -> {
                    OutlinedTextField(
                        value = draft.text,
                        onValueChange = { draft.text = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.check_message)) },
                        maxLines = 10,
                    )
                    TextButton(draft::edit) { Text(stringResource(R.string.change_my_words)) }
                }
                else -> OutlinedTextField(
                    value = draft.rough,
                    onValueChange = { draft.rough = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.rough_message)) },
                    supportingText = { Text(stringResource(R.string.rough_detail)) },
                    maxLines = 10,
                )
            }
            draft.problem?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MessageLanguage.entries.forEach {
                    FilterChip(it == draft.polish.language, { draft.change(draft.polish.copy(language = it)) }, { Text(stringResource(it.label)) })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MessageTone.entries.forEach {
                    FilterChip(it == draft.polish.tone, { draft.change(draft.polish.copy(tone = it)) }, { Text(stringResource(it.label)) })
                }
            }
            AnswerLine(talk, R.string.say_yes_or_no)
        }
    },
    confirmButton = {
        if (draft.better != null) {
            Button({ onSend(true) }, enabled = draft.text.isNotBlank()) { Text(stringResource(R.string.open_whatsapp)) }
        } else {
            Button(draft::ask, enabled = !draft.asking && draft.rough.isNotBlank()) { Text(stringResource(R.string.make_better)) }
        }
    },
    dismissButton = {
        if (draft.better != null) TextButton({ onSend(false) }, enabled = draft.text.isNotBlank()) { Text(stringResource(R.string.open_sms)) }
        TextButton(onClose) { Text(stringResource(R.string.cancel)) }
    },
)

@get:StringRes
private val MessageLanguage.label
    get() = when (this) {
        MessageLanguage.English -> R.string.english
        MessageLanguage.Hindi -> R.string.hindi
        MessageLanguage.Odia -> R.string.odia
    }

@get:StringRes
private val MessageTone.label
    get() = when (this) {
        MessageTone.Polite -> R.string.tone_polite
        MessageTone.Friendly -> R.string.tone_friendly
        MessageTone.Short -> R.string.tone_short
    }

/** The voice that can read [text], by its script. Null for the user's usual one. */
internal fun spokenLanguage(text: String): String? = when {
    text.any { it in '\u0900'..'\u097F' } -> "hi-IN"
    text.any { it in '\u0B00'..'\u0B7F' } -> "or-IN"
    else -> null
}
