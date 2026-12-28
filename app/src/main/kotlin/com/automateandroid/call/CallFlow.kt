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

    /** True if there is a name in [options], so the contacts permission is needed. */
    fun needsContacts(options: List<String>) = options.any { phoneNumberIn(it) == null }

    /** [options] are ways the name could have been heard, best first. The first that matches is used. */
    suspend fun start(options: List<String>) {
        var who = options.first()
        var entries = emptyList<PhoneEntry>()
        for (option in options) {
            entries = find(option)
            if (entries.isNotEmpty()) {
                who = option
                break
            }
        }
        card = when (entries.size) {
            0 -> CallCard.NobodyFound(who)
            1 -> CallCard.Confirm(entries.single())
            else -> CallCard.Choose(who, entries)
        }
    }

    private suspend fun find(who: String): List<PhoneEntry> {
        val number = phoneNumberIn(who) ?: return phone.findContacts(who)
        return listOf(PhoneEntry("", number))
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
