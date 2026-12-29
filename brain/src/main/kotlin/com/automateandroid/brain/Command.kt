package com.automateandroid.brain

/** What the user asked for. The brain only names it; the phone-control part carries it out. */
sealed interface Command

/** A command to one person. [who] is a contact's name as the user wrote it, or a phone number. */
sealed interface PersonCommand : Command {
    val who: String
}

data class Call(override val who: String) : PersonCommand

/** [text] is empty when the user gave no message yet. */
data class Sms(override val who: String, val text: String) : PersonCommand

data class WhatsApp(override val who: String, val text: String) : PersonCommand
