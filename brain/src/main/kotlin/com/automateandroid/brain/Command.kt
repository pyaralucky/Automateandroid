package com.automateandroid.brain

/** What the user asked for. The brain only names it; the phone-control part carries it out. */
sealed interface Command {
    /** [who] is a contact's name as the user wrote it, or a phone number. */
    data class Call(val who: String) : Command
}
