package com.automateandroid.call

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.phoneNumberIn

/** What the user sees between asking for a call and the call starting. */
sealed interface CallCard {
    data class Choose(val who: String, val entries: List<PhoneEntry>) : CallCard
    data class Confirm(val entry: PhoneEntry) : CallCard
    data class NobodyFound(val who: String) : CallCard
    data object ContactsNeeded : CallCard
}

/** Turns a name into one number the user has agreed to. It never starts a call itself. */
class CallFlow(private val phone: PhoneControl) {
    var card by mutableStateOf<CallCard?>(null)
        private set

    /** True if [who] is a name, so the contacts permission is needed. */
    fun needsContacts(who: String) = phoneNumberIn(who) == null

    suspend fun start(who: String) {
        val number = phoneNumberIn(who)
        val entries = if (number != null) listOf(PhoneEntry("", number)) else phone.findContacts(who)
        card = when (entries.size) {
            0 -> CallCard.NobodyFound(who)
            1 -> CallCard.Confirm(entries.single())
            else -> CallCard.Choose(who, entries)
        }
    }

    fun choose(entry: PhoneEntry) {
        card = CallCard.Confirm(entry)
    }

    fun contactsRefused() {
        card = CallCard.ContactsNeeded
    }

    fun close() {
        card = null
    }
}
