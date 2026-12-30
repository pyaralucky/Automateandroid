package com.automateandroid.action

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.automateandroid.brain.Call
import com.automateandroid.brain.MessageCommand
import com.automateandroid.brain.PersonCommand
import com.automateandroid.brain.Sms
import com.automateandroid.brain.WhatsApp
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SmsResult
import com.automateandroid.phone.WhatsAppResult
import com.automateandroid.phone.isCalled
import com.automateandroid.phone.phoneNumberIn
import com.automateandroid.phone.similarContacts

/** What the user sees between giving a command and it being carried out. */
sealed interface ActionCard {
    data class Choose(
        val command: PersonCommand,
        val entries: List<PhoneEntry>,
        /** True when no name matched and these only sound alike. */
        val guesses: Boolean = false,
    ) : ActionCard
    data class ConfirmCall(val entry: PhoneEntry) : ActionCard
    data class ConfirmSms(val entry: PhoneEntry, val text: String) : ActionCard
    data class SmsNotAllowed(val entry: PhoneEntry, val text: String) : ActionCard
    data class SmsFailed(val entry: PhoneEntry, val text: String) : ActionCard
    data class WhatsAppProblem(val entry: PhoneEntry, val problem: WhatsAppResult) : ActionCard
    data class NobodyFound(val who: String) : ActionCard
    data object NoMessagesApp : ActionCard
    data object ContactsNeeded : ActionCard
}

// "Tell Ravi to call me" is sent as "call me".
private val joiner = Regex("""^(?:that|to)\s+""", RegexOption.IGNORE_CASE)

/**
 * Turns a command about a person into one number the user has agreed to. Calls and SMS stop at a
 * confirm card. WhatsApp and the messages app open at once, because nothing is sent until the
 * user taps send there.
 */
class ActionFlow(
    private val phone: PhoneControl,
    private val people: People,
    private val ready: ReadyMessages,
    private val onPolish: (PhoneEntry, MessageCommand) -> Unit = { _, _ -> },
) {
    var card by mutableStateOf<ActionCard?>(null)
        private set

    /** True if there is a name in [options] that is not in the user's own list, so the contacts permission is needed. */
    fun needsContacts(options: List<PersonCommand>) =
        known(options.first().who).isEmpty() && options.any { known(it.who).isEmpty() }

    /** [options] are ways the command could have been heard, best first. The first that matches is used. */
    suspend fun start(options: List<PersonCommand>) {
        for (option in options) {
            val (command, entries) = match(option) ?: continue
            if (entries.size == 1) choose(command, entries.single()) else card = ActionCard.Choose(command, entries)
            return
        }
        for (command in options) {
            val (guessed, entries) = guess(command) ?: continue
            // Even a single guess has to be picked by the user.
            card = ActionCard.Choose(guessed, entries, guesses = true)
            return
        }
        card = ActionCard.NobodyFound(options.first().who)
    }

    fun choose(command: PersonCommand, entry: PhoneEntry) {
        if (command is MessageCommand && command.polish != null) {
            card = null
            onPolish(entry, command)
            return
        }
        card = when (command) {
            is Call -> ActionCard.ConfirmCall(entry)
            is Sms -> when {
                phone.canSendSms -> ActionCard.ConfirmSms(entry, ready.wording(command.text))
                phone.openSms(entry.number, ready.wording(command.text)) -> null
                else -> ActionCard.NoMessagesApp
            }
            is WhatsApp -> when (val result = phone.openWhatsApp(entry.number, ready.wording(command.text))) {
                WhatsAppResult.Opened -> null
                else -> ActionCard.WhatsAppProblem(entry, result)
            }
        }
    }

    /** Only after the user has tapped Send. */
    suspend fun sendSms(entry: PhoneEntry, text: String): SmsResult {
        val result = phone.sendSms(entry.number, text)
        if (result == SmsResult.Failed) card = ActionCard.SmsFailed(entry, text)
        return result
    }

    /** For a number that is known already, such as a missed call. */
    fun confirmCall(entry: PhoneEntry) {
        card = ActionCard.ConfirmCall(entry)
    }

    fun smsRefused(entry: PhoneEntry, text: String) {
        card = ActionCard.SmsNotAllowed(entry, text)
    }

    fun contactsRefused() {
        card = ActionCard.ContactsNeeded
    }

    fun close() {
        card = null
    }

    private suspend fun match(command: PersonCommand): Pair<PersonCommand, List<PhoneEntry>>? {
        find(command.who).ifEmpty { null }?.let { return command to it }
        return splits(command).firstNotNullOfOrNull { split ->
            val who = split.who
            known(who).ifEmpty { find(who).filter { it.isCalled(who.withoutMy()) } }.ifEmpty { null }?.let { split to it }
        }
    }

    private suspend fun guess(command: PersonCommand): Pair<PersonCommand, List<PhoneEntry>>? =
        (listOf(command) + splits(command)).firstNotNullOfOrNull { option ->
            val who = option.who.withoutMy()
            (similarContacts(people.all, who) + phone.findSimilarContacts(who)).ifEmpty { null }?.let { option to it }
        }

    /** "Text Ravi I'm late" has no "saying", so these are the ways the name could end and the message begin. */
    private fun splits(command: PersonCommand): List<PersonCommand> {
        val withText: (who: String, text: String) -> PersonCommand = when {
            command is Sms && command.text.isEmpty() -> { who, text -> Sms(who, text, command.polish) }
            command is WhatsApp && command.text.isEmpty() -> { who, text -> WhatsApp(who, text, command.polish) }
            else -> return emptyList()
        }
        val words = command.who.split(' ').filter { it.isNotEmpty() }
        return (minOf(words.size - 1, 4) downTo 1).map { count ->
            withText(words.take(count).joinToString(" "), words.drop(count).joinToString(" ").replace(joiner, ""))
        }.filterNot { it.who.equals("my", ignoreCase = true) }
    }

    /** What [who] stands for without looking in the contacts: a number, or someone in the user's own list. */
    private fun known(who: String): List<PhoneEntry> =
        phoneNumberIn(who)?.let { listOf(PhoneEntry("", it)) } ?: people.find(who)

    private suspend fun find(who: String): List<PhoneEntry> {
        return known(who).ifEmpty { phone.findContacts(who) }.ifEmpty { phone.findContacts(who.withoutMy()) }
    }
}
