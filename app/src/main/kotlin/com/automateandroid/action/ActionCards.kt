package com.automateandroid.action

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.brain.MessageCommand
import com.automateandroid.brain.PersonCommand
import com.automateandroid.look.AnswerRing
import com.automateandroid.look.Glass
import com.automateandroid.look.Next
import com.automateandroid.look.RingScreen
import com.automateandroid.look.RingWords
import com.automateandroid.look.WideButton
import com.automateandroid.phone.PHONE_DECIDES
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SmsResult
import com.automateandroid.phone.WhatsAppResult
import com.automateandroid.voice.AnswerLine
import com.automateandroid.voice.SpokenCard
import com.automateandroid.voice.Talk
import kotlinx.coroutines.launch

private data class AgreedSms(val entry: PhoneEntry, val text: String)

/**
 * [start] is given the ways a command could have been heard. [confirmCall] asks before it calls.
 * [message] opens a finished message to someone, for the user to send.
 */
class PersonActions(
    val start: (options: List<PersonCommand>) -> Unit,
    val confirmCall: (PhoneEntry) -> Unit,
    val message: (MessageCommand, PhoneEntry) -> Unit,
)

/**
 * Shows the cards for commands about a person and returns what starts one. Permissions are asked for here, the first time each is needed.
 * [homePresses] going up closes any open card. [onAskClaude] is offered when no contact matches.
 */
@Composable
fun rememberPersonActions(
    phone: PhoneControl,
    people: People,
    ready: ReadyMessages,
    talk: Talk,
    homePresses: Int,
    onAskClaude: (() -> Unit)?,
    onGuessPicked: (heard: String, name: String) -> Unit,
    onPolish: (PhoneEntry, MessageCommand) -> Unit,
): PersonActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnPolish by rememberUpdatedState(onPolish)
    val flow = remember(phone) { ActionFlow(phone, people, ready) { entry, command -> latestOnPolish(entry, command) } }
    var waitingOptions by remember { mutableStateOf<List<PersonCommand>?>(null) }
    var agreedNumber by remember { mutableStateOf<String?>(null) }
    var agreedSms by remember { mutableStateOf<AgreedSms?>(null) }

    fun allowed(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        talk.say(message)
    }

    fun call(number: String) {
        if (!phone.call(number)) toast(context.getString(R.string.cannot_call))
    }

    fun send(sms: AgreedSms) {
        scope.launch {
            when (flow.sendSms(sms.entry, sms.text)) {
                SmsResult.Sent -> toast(context.getString(R.string.sms_sent, sms.entry.nameOrNumber()))
                SmsResult.Unknown -> toast(context.getString(R.string.sms_unknown))
                SmsResult.Failed -> Unit // The flow shows a card.
            }
        }
    }

    val askContacts = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        val options = waitingOptions
        waitingOptions = null
        if (!granted) flow.contactsRefused() else if (options != null) scope.launch { flow.start(options) }
    }
    val askPhone = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        // Also when refused: the phone app then opens with the number filled in.
        agreedNumber?.let(::call)
        agreedNumber = null
    }
    val askSms = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        val sms = agreedSms
        agreedSms = null
        if (sms != null) if (granted) send(sms) else flow.smsRefused(sms.entry, sms.text)
    }

    LaunchedEffect(homePresses) { flow.close() }

    /** Only after the user has tapped Call or said yes. */
    fun agreedCall(entry: PhoneEntry) {
        flow.close()
        // Android asks once for both, as they are one group. The second is for picking the SIM.
        val needed = listOfNotNull(
            Manifest.permission.CALL_PHONE,
            if (phone.callSim == PHONE_DECIDES) null else Manifest.permission.READ_PHONE_STATE,
        )
        if (needed.all(::allowed)) {
            call(entry.number)
        } else {
            agreedNumber = entry.number
            askPhone.launch(needed.toTypedArray())
        }
    }

    /** Only after the user has tapped Send or said yes. */
    fun agreedSend(entry: PhoneEntry, text: String) {
        flow.close()
        if (allowed(Manifest.permission.SEND_SMS)) {
            send(AgreedSms(entry, text))
        } else {
            agreedSms = AgreedSms(entry, text)
            askSms.launch(Manifest.permission.SEND_SMS)
        }
    }

    fun refuse() {
        flow.close()
        talk.say(context.getString(R.string.cancelled))
    }

    fun choose(command: PersonCommand, entry: PhoneEntry) {
        if ((flow.card as? ActionCard.Choose)?.guesses == true) onGuessPicked(command.who, entry.name)
        flow.choose(command, entry)
    }

    SpokenCard(talk, flow.card) { card ->
        when (card) {
            is ActionCard.Choose -> when (val picked = talk.askWhich(context, card, flow::close)) {
                null -> Unit
                Picked.Nobody -> refuse()
                is Picked.Entry -> choose(card.command, picked.entry)
            }
            is ActionCard.ConfirmCall -> when (talk.askYesOrNo(context, card.title(context), flow::close)) {
                true -> agreedCall(card.entry)
                false -> refuse()
                null -> Unit
            }
            is ActionCard.ConfirmSms -> if (card.text.isNotBlank()) {
                val question = context.getString(R.string.ask_send_sms, card.entry.nameOrNumber(), card.text)
                when (talk.askYesOrNo(context, question, flow::close)) {
                    true -> agreedSend(card.entry, card.text)
                    false -> refuse()
                    null -> Unit
                }
            }
            is ActionCard.NobodyFound -> talk.say(context.getString(R.string.nobody_found, card.who))
            is ActionCard.WhatsAppProblem -> talk.say(
                context.getString(
                    if (card.problem == WhatsAppResult.NumberNotComplete) R.string.number_not_complete else R.string.whatsapp_missing,
                ),
            )
            is ActionCard.SmsNotAllowed -> talk.say(context.getString(R.string.sms_not_allowed))
            is ActionCard.SmsFailed -> talk.say(context.getString(R.string.sms_failed))
            ActionCard.NoMessagesApp -> talk.say(context.getString(R.string.cannot_open_messages))
            ActionCard.ContactsNeeded -> talk.say(context.getString(R.string.contacts_needed))
        }
    }

    ActionCards(
        card = flow.card,
        talk = talk,
        onChoose = ::choose,
        onCall = ::agreedCall,
        onSendSms = ::agreedSend,
        onUseMessagesApp = { entry, text ->
            flow.close()
            if (!phone.openSms(entry.number, text)) toast(context.getString(R.string.cannot_open_messages))
        },
        onOpenSettings = {
            flow.close()
            phone.openOwnAppInfo()
        },
        onAskClaude = onAskClaude?.let { ask ->
            {
                flow.close()
                ask()
            }
        },
        onClose = flow::close,
    )

    fun start(options: List<PersonCommand>) {
        if (!flow.needsContacts(options) || allowed(Manifest.permission.READ_CONTACTS)) {
            scope.launch { flow.start(options) }
        } else {
            waitingOptions = options
            askContacts.launch(Manifest.permission.READ_CONTACTS)
        }
    }
    return PersonActions(::start, flow::confirmCall, flow::choose)
}

@Composable
private fun ActionCards(
    card: ActionCard?,
    talk: Talk,
    onChoose: (PersonCommand, PhoneEntry) -> Unit,
    onCall: (PhoneEntry) -> Unit,
    onSendSms: (PhoneEntry, String) -> Unit,
    onUseMessagesApp: (PhoneEntry, String) -> Unit,
    onOpenSettings: () -> Unit,
    onAskClaude: (() -> Unit)?,
    onClose: () -> Unit,
) {
    when (card) {
        null -> Unit
        is ActionCard.Choose -> Card(
            stringResource(if (card.guesses) R.string.did_you_mean else R.string.which_one, card.command.who),
            onClose,
        ) {
            Column {
                AnswerLine(talk, R.string.say_which)
                LazyColumn {
                    items(card.entries) { entry ->
                        Column(
                            Modifier.fillMaxWidth().clickable { onChoose(card.command, entry) }.padding(vertical = 12.dp),
                        ) {
                            Text(entry.name, style = MaterialTheme.typography.titleMedium)
                            Text(entry.numberAndLabel())
                        }
                    }
                }
            }
        }
        is ActionCard.ConfirmCall -> RingScreen(
            title = stringResource(R.string.ready_to_call),
            titleColor = Next,
            onClose = onClose,
            ring = { size ->
                AnswerRing(size, talk.listening?.ready == true, { talk.loudness }) {
                    RingWords(
                        card.title(LocalContext.current),
                        size,
                    )
                    Text(
                        card.entry.numberAndLabel(),
                        Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            },
            details = { AnswerLine(talk, R.string.say_yes_or_no) },
            buttons = {
                WideButton(stringResource(R.string.call_now), { onCall(card.entry) }, Glass.Go) {
                    Icon(painterResource(R.drawable.ic_call), contentDescription = null, Modifier.padding(end = 10.dp).size(22.dp))
                }
                WideButton(stringResource(R.string.cancel), onClose)
            },
        )
        is ActionCard.ConfirmSms -> ConfirmSms(card, talk, onSendSms, onClose)
        is ActionCard.SmsNotAllowed -> Card(
            title = stringResource(R.string.sms_not_allowed),
            onClose = onClose,
            action = { Button(onOpenSettings) { Text(stringResource(R.string.open_settings)) } },
            otherAction = { MessagesAppButton { onUseMessagesApp(card.entry, card.text) } },
        ) { Text(stringResource(R.string.sms_not_allowed_detail)) }
        is ActionCard.SmsFailed -> Card(
            title = stringResource(R.string.sms_failed),
            onClose = onClose,
            action = { MessagesAppButton { onUseMessagesApp(card.entry, card.text) } },
        ) { Text(stringResource(R.string.sms_failed_detail)) }
        is ActionCard.WhatsAppProblem -> if (card.problem == WhatsAppResult.NumberNotComplete) {
            Card(stringResource(R.string.number_not_complete), onClose) {
                Text(stringResource(R.string.number_not_complete_detail, card.entry.number))
            }
        } else {
            Card(stringResource(R.string.whatsapp_missing), onClose) {}
        }
        is ActionCard.NobodyFound -> Card(
            title = stringResource(R.string.nobody_found, card.who),
            onClose = onClose,
            action = { if (onAskClaude != null) Button(onAskClaude) { Text(stringResource(R.string.ask_claude)) } },
        ) {
            Text(stringResource(R.string.nobody_found_detail))
        }
        ActionCard.NoMessagesApp -> Card(stringResource(R.string.cannot_open_messages), onClose) {}
        ActionCard.ContactsNeeded -> Card(
            title = stringResource(R.string.contacts_needed),
            onClose = onClose,
            action = { Button(onOpenSettings) { Text(stringResource(R.string.open_settings)) } },
        ) { Text(stringResource(R.string.contacts_needed_detail)) }
    }
}

/** The message can be corrected or written here, so its words never have to be part of the command. */
@Composable
private fun ConfirmSms(card: ActionCard.ConfirmSms, talk: Talk, onSend: (PhoneEntry, String) -> Unit, onClose: () -> Unit) {
    var text by remember(card) { mutableStateOf(card.text) }
    Card(
        title = stringResource(R.string.confirm_sms, card.entry.nameOrNumber()),
        onClose = onClose,
        action = {
            Button({ onSend(card.entry, text.trim()) }, enabled = text.isNotBlank()) {
                Text(stringResource(R.string.send))
            }
        },
    ) {
        Column {
            Text(card.entry.numberAndLabel())
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                label = { Text(stringResource(R.string.message)) },
                maxLines = 8,
            )
            AnswerLine(talk, R.string.say_yes_or_no)
        }
    }
}

@Composable
private fun MessagesAppButton(onClick: () -> Unit) =
    TextButton(onClick) { Text(stringResource(R.string.use_messages_app)) }

@Composable
private fun Card(
    title: String,
    onClose: () -> Unit,
    action: @Composable () -> Unit = {},
    otherAction: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = content,
    confirmButton = action,
    dismissButton = {
        otherAction()
        TextButton(onClose) { Text(stringResource(R.string.cancel)) }
    },
)

private fun ActionCard.ConfirmCall.title(context: Context) =
    if (entry.name.isEmpty()) context.getString(R.string.confirm_call_number) else context.getString(R.string.confirm_call, entry.name)

internal fun PhoneEntry.nameOrNumber() = name.ifEmpty { number }

private fun PhoneEntry.numberAndLabel() = if (label.isEmpty()) number else "$number · $label"
