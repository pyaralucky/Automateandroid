package com.automateandroid.brain

import java.time.LocalTime

/** What the user asked for. The brain only names it; the phone-control part carries it out. */
sealed interface Command

/** A command to one person. [who] is a contact's name as the user wrote it, or a phone number. */
sealed interface PersonCommand : Command {
    val who: String
}

data class Call(override val who: String) : PersonCommand

/** [text] is empty when the user gave no message yet. With [polish], it is only a rough version for Claude to word better. */
sealed interface MessageCommand : PersonCommand {
    val text: String
    val polish: Polish?
}

data class Sms(override val who: String, override val text: String, override val polish: Polish? = null) : MessageCommand

data class WhatsApp(override val who: String, override val text: String, override val polish: Polish? = null) : MessageCommand

/** How a message should be worded. Without a [language], it stays in the one the user spoke. */
data class Polish(val language: MessageLanguage? = null, val tone: MessageTone = MessageTone.Polite)

enum class MessageLanguage { English, Hindi, Odia }

enum class MessageTone { Polite, Friendly, Short }

data class OpenApp(val name: String) : Command

/** [place] is what the user said, for the maps app to look up. */
data class Navigate(val place: String) : Command

/**
 * An alarm at [time]. When the user did not say morning or evening, [halfKnown] is false and [time]
 * is in the morning half. [tomorrow] is true only if the user said so.
 * [tooFar] means the date is already known to be over a day away.
 */
data class SetAlarm(val time: LocalTime, val halfKnown: Boolean, val tomorrow: Boolean = false, val tooFar: Boolean = false) : Command {
    /**
     * The time to give the clock app at [now]: the next one that fits. A clock app rings at the next
     * time its alarm comes round, so null means it cannot be set yet: tomorrow, but over a day away.
     */
    fun next(now: LocalTime): LocalTime? {
        if (tooFar) return null
        val times = if (halfKnown) listOf(time) else listOf(time, time.plusHours(12))
        return times.filter { !tomorrow || it <= now }.minByOrNull { (it.toSecondOfDay() - now.toSecondOfDay() - 1).mod(24 * 60 * 60) }
    }
}
