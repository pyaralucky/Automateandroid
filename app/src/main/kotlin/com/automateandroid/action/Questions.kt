package com.automateandroid.action

import android.content.Context
import com.automateandroid.R
import com.automateandroid.brain.Answers
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.matchContacts
import com.automateandroid.voice.Talk

/** More than this is too much to listen to. */
private const val MOST_READ_OUT = 3

internal sealed interface Picked {
    data class Entry(val entry: PhoneEntry) : Picked
    data object Nobody : Picked
}

internal suspend fun Talk.askYesOrNo(context: Context, question: String, onLeave: () -> Unit): Boolean? =
    ask(question, context.getString(R.string.ask_yes_or_no), onLeave, Answers::yesOrNo)

internal suspend fun Talk.askWhich(context: Context, card: ActionCard.Choose, onLeave: () -> Unit): Picked? {
    val entries = card.entries
    val who = card.command.who
    val names = context.spokenNames(entries.take(MOST_READ_OUT)).joinToString(context.getString(R.string.spoken_or))
    val question = when {
        entries.size > MOST_READ_OUT -> context.getString(R.string.ask_which_long, entries.size, who)
        card.guesses -> context.getString(R.string.ask_meant, who, names)
        else -> context.getString(R.string.ask_which, who, names)
    }
    val again = context.getString(if (entries.size == 1) R.string.ask_yes_or_no else R.string.ask_which_again)
    return ask(question, again, onLeave) { pick(entries, it) }
}

/** [options] are ways the answer could have been heard, best first. */
internal fun pick(entries: List<PhoneEntry>, options: List<String>): Picked? {
    val yes = Answers.yesOrNo(options)
    if (yes == false) return Picked.Nobody
    if (yes == true && entries.size == 1) return Picked.Entry(entries.single())
    // A place is only clear if every option was read out in order.
    if (entries.size <= MOST_READ_OUT) Answers.place(options, entries.size)?.let { return Picked.Entry(entries[it]) }
    return options.firstNotNullOfOrNull { option ->
        val named = matchContacts(entries, option).ifEmpty { entries.filter { it.label.isNotEmpty() && it.label.equals(option.trim(), ignoreCase = true) } }
        named.singleOrNull()
    }?.let(Picked::Entry)
}

/** The name alone if that tells them apart, otherwise with the kind of number or its last digits. */
private fun Context.spokenNames(entries: List<PhoneEntry>): List<String> = entries.map { entry ->
    val sameName = entries.filter { it.name == entry.name }
    when {
        sameName.size == 1 -> entry.nameOrNumber()
        entry.label.isNotEmpty() && sameName.count { it.label == entry.label } == 1 -> "${entry.name}, ${entry.label}"
        else -> getString(R.string.spoken_ending, entry.name, entry.number.filter(Char::isDigit).takeLast(3).toList().joinToString(" "))
    }
}
