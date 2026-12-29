package com.automateandroid.action

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.automateandroid.brain.Call
import com.automateandroid.brain.PersonCommand
import com.automateandroid.brain.Sms
import com.automateandroid.brain.WhatsApp
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SmsResult
import com.automateandroid.phone.WhatsAppResult
import com.automateandroid.phone.phoneNumberIn

/** What the user sees between giving a command and it being carried out. */
sealed interface ActionCard {
    data class Choose(val command: PersonCommand, val entries: List<PhoneEntry>) : ActionCard
    data class ConfirmCall(val entry: PhoneEntry) : ActionCard
    data class ConfirmSms(val entry: PhoneEntry, val text: String) : ActionCard
    data class SmsNotAllowed(val entry: PhoneEntry, val text: String) : ActionCard
    data class SmsFailed(val entry: PhoneEntry, val text: String) : ActionCard
    data class WhatsAppProblem(val entry: PhoneEntry, val problem: WhatsAppResult) : ActionCard
    data class NobodyFound(val who: String) : ActionCard
    data object NoMessagesApp : ActionCard
    data object ContactsNeeded : ActionCard
}

/**
 * Turns a command about a person into one number the user has agreed to. Calls and SMS stop at a
 * confirm card. WhatsApp and the messages app open at once, because nothing is sent until the
 * user taps send there.
 */
class ActionFlow(private val phone: PhoneControl) {
    var card by mutableStateOf<ActionCard?>(null)
        private set

    /** True if there is a name in [options], so the contacts permission is needed. */
    fun needsContacts(options: List<PersonCommand>) = options.any { phoneNumberIn(it.who) == null }

    /** [options] are ways the command could have been heard, best first. The first that matches is used. */
    suspend fun start(options: List<PersonCommand>) {
        for (command in options) {
            val entries = find(command.who)
            if (entries.isEmpty()) continue
            if (entries.size == 1) choose(command, entries.single()) else card = ActionCard.Choose(command, entries)
            return
        }
        card = ActionCard.NobodyFound(options.first().who)
    }

    fun choose(command: PersonCommand, entry: PhoneEntry) {
        card = when (command) {
            is Call -> ActionCard.ConfirmCall(entry)
            is Sms -> when {
                phone.canSendSms -> ActionCard.ConfirmSms(entry, command.text)
                phone.openSms(entry.number, command.text) -> null
                else -> ActionCard.NoMessagesApp
            }
            is WhatsApp -> when (val result = phone.openWhatsApp(entry.number, command.text)) {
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

    fun smsRefused(entry: PhoneEntry, text: String) {
        card = ActionCard.SmsNotAllowed(entry, text)
    }

    fun contactsRefused() {
        card = ActionCard.ContactsNeeded
    }

    fun close() {
        card = null
    }

    private suspend fun find(who: String): List<PhoneEntry> {
        val number = phoneNumberIn(who) ?: return phone.findContacts(who)
        return listOf(PhoneEntry("", number))
    }
}
