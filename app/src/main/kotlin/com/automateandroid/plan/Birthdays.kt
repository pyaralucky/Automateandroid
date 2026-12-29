package com.automateandroid.plan

import android.content.Context
import androidx.compose.runtime.Composable
import com.automateandroid.R
import com.automateandroid.action.SavedLines
import com.automateandroid.action.SavedLinesCard
import com.automateandroid.action.namedIn
import com.automateandroid.brain.Answers
import com.automateandroid.phone.ReminderButton
import java.time.MonthDay

/** The group of the reminders made from the list of birthdays. */
internal const val BIRTHDAYS = "birthdays"

private val occasion = Regex("""(['’]s?)?\s+(birthday|anniversary)\s*$""", RegexOption.IGNORE_CASE)

/** [person] is who to call or wish, or empty for a day such as "Wedding anniversary". */
data class Birthday(val name: String, val person: String, val isAnniversary: Boolean, val date: MonthDay)

/** One line such as "My Wife - 5 March" or "Ravi's anniversary - 12/6/2010". Null if a part is missing. */
internal fun birthdayIn(line: String): Birthday? {
    val (name, day) = namedIn(line) ?: return null
    val date = Answers.date(day) ?: return null
    val found = occasion.find(name)
    val person = when {
        found == null -> if (name.equals("anniversary", ignoreCase = true)) "" else name
        // "Wedding anniversary" names nobody.
        found.groupValues[1].isEmpty() && found.groupValues[2].equals("anniversary", ignoreCase = true) -> ""
        else -> name.removeRange(found.range)
    }
    return Birthday(name, person, name.endsWith("anniversary", ignoreCase = true), date)
}

/** Birthdays and anniversaries, one a line. Each has a yearly reminder. */
class Birthdays(context: Context) : SavedLines<Birthday>(context, "birthdays", ::birthdayIn)

internal fun Birthday.reminderText(context: Context): String = when {
    occasion.containsMatchIn(name) || person.isEmpty() -> context.getString(R.string.day_today, name)
    else -> context.getString(R.string.birthday_today, name)
}

internal fun Birthday.buttons(context: Context): List<ReminderButton> {
    if (person.isEmpty()) return emptyList()
    val wish = context.getString(if (isAnniversary) R.string.happy_anniversary else R.string.happy_birthday)
    return listOf(
        ReminderButton(context.getString(R.string.call_now), "call $person"),
        ReminderButton(context.getString(R.string.send_wish), "whatsapp $person: $wish"),
    )
}

@Composable
fun BirthdaysCard(birthdays: Birthdays, onSaved: () -> Unit, onClose: () -> Unit) = SavedLinesCard(
    birthdays, R.string.birthdays, R.string.birthdays_detail, R.string.birthdays_list, R.string.birthdays_unclear, onClose, onSaved,
)
