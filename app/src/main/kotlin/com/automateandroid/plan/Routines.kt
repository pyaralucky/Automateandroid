package com.automateandroid.plan

import android.content.Context
import androidx.compose.runtime.Composable
import com.automateandroid.R
import com.automateandroid.action.SavedLines
import com.automateandroid.action.SavedLinesCard
import com.automateandroid.action.namedIn
import com.automateandroid.brain.Answers
import com.automateandroid.brain.Day
import com.automateandroid.brain.DrinkWater
import com.automateandroid.brain.ReminderTime
import com.automateandroid.brain.SensitiveCheck
import com.automateandroid.phone.ReminderStyle
import com.automateandroid.phone.Repeat
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The groups of the reminders made from these lists. */
internal const val HEALTH = "health"
internal const val BILLS = "bills"

private const val DAYS_BEFORE_MONTHLY = 3L
private const val DAYS_BEFORE_YEARLY = 7L

private val interval = Regex("""every\s+(?:(\d{1,2})\s+)?hours?(?:[\s,]+(?:from\s+)?(.+?)\s*(?:\bto\b|\btill\b|\buntil\b|-|–)\s*(.+))?""", RegexOption.IGNORE_CASE)
private val between = Regex("""\s*(?:,|&|;|\band\b)\s*""", RegexOption.IGNORE_CASE)
private val gentle = Regex("""\b(?:water|drink|stretch\w*|walk|breaks?|rest|eyes?)\b""", RegexOption.IGNORE_CASE)
private val medicine = Regex("""\b(?:medicines?|medications?|tablets?|pills?|capsules?|vitamins?|insulin|syrup|drops|inhaler|dose)\b""", RegexOption.IGNORE_CASE)

/** [quiet] is for water and the like. The others come back until the user taps Done. */
data class Routine(val name: String, val times: List<LocalTime>, val quiet: Boolean)

/** One line such as "BP tablet - 8 am, 8 pm" or "Water - every 2 hours, 8 am to 8 pm". Null if it is not clear. */
internal fun routineIn(line: String): Routine? {
    if (SensitiveCheck.namesSecret(line)) return null
    val (name, meaning) = namedIn(line) ?: return null
    val quiet = gentle.containsMatchIn(name) && !medicine.containsMatchIn(name)
    val steps = interval.matchEntire(meaning)
    if (steps == null) {
        val times = meaning.split(between).filter { it.isNotEmpty() }.map { Answers.clock(it) ?: return null }
        return Routine(name, times.distinct().sorted(), quiet).takeIf { times.isNotEmpty() }
    }
    val (count, from, to) = steps.destructured
    val hours = if (count.isEmpty()) 1 else count.toInt()
    // For a medicine the user has to say from when until when.
    if (from.isEmpty() && !quiet) return null
    val first = if (from.isEmpty()) LocalTime.of(8, 0) else Answers.clock(from) ?: return null
    val last = if (to.isEmpty()) LocalTime.of(20, 0) else Answers.clock(to) ?: return null
    if (hours !in 1..12 || first >= last) return null
    val minutes = first.toSecondOfDay() / 60..last.toSecondOfDay() / 60 step hours * 60
    return Routine(name, minutes.map { LocalTime.of(it / 60, it % 60) }, quiet)
}

/** The user's own medicines, water and the like, one a line. */
class Routines(context: Context) : SavedLines<Routine>(context, "routines", ::routineIn) {
    /** Takes the place of the water that was there. */
    fun setWater(water: DrinkWater, name: String) {
        val others = text.lines().filter { line -> line.isNotBlank() && namedIn(line)?.name?.contains("water", ignoreCase = true) != true }
        val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
        save((others + "$name - every ${water.hours} hours, ${water.from.format(clock)} to ${water.to.format(clock)}").joinToString("\n"))
    }
}

/** [day] is a day of the month, or a date in the year. */
data class Bill(val name: String, val day: Day)

/** One line such as "Electricity - 10" or "Car insurance - 15 March". */
internal fun billIn(line: String): Bill? {
    if (SensitiveCheck.namesSecret(line)) return null
    val (name, day) = namedIn(line) ?: return null
    return Answers.due(day)?.let { Bill(name, it) }
}

class Bills(context: Context) : SavedLines<Bill>(context, "bills", ::billIn) {
    /** False if it names a bank, card or other private detail. */
    fun add(name: String, day: Day): Boolean {
        val others = text.lines().filter { line -> line.isNotBlank() && !namedIn(line)?.name.equals(name, ignoreCase = true) }
        return save((others + "$name - ${day.words()}").joinToString("\n")).isEmpty()
    }
}

/** A reminder that is still to be made. */
internal data class NewReminder(val text: String, val time: LocalDateTime, val repeat: Repeat, val style: ReminderStyle = ReminderStyle.Normal)

internal fun Routine.reminders(now: LocalDateTime): List<NewReminder> = times.map { time ->
    val today = now.toLocalDate().atTime(time)
    NewReminder(name, if (today > now) today else today.plusDays(1), Repeat.Daily, if (quiet) ReminderStyle.Quiet else ReminderStyle.UntilDone)
}

/** One some days before, and one on the day itself, both at 9 in the morning. */
internal fun Bill.reminders(context: Context, now: LocalDateTime): List<NewReminder> {
    val monthly = day is Day.OfMonth
    val repeat = if (monthly) Repeat.Monthly else Repeat.Yearly
    val due = ReminderTime.Clock(LocalTime.of(9, 0), halfKnown = true, day)
    val next = due.next(now) ?: return emptyList()
    val before = if (monthly) DAYS_BEFORE_MONTHLY else DAYS_BEFORE_YEARLY
    val early = next.minusDays(before).takeIf { it > now } ?: due.next(next)?.minusDays(before)
    return listOfNotNull(
        early?.let { NewReminder(context.getString(R.string.bill_soon, day.words(), name), it, repeat) },
        NewReminder(context.getString(R.string.bill_today, name), next, repeat),
    )
}

/** "10th" or "15 March". */
internal fun Day.words(): String = when (this) {
    is Day.OfMonth -> day.toString() + when {
        day in 11..13 -> "th"
        day % 10 == 1 -> "st"
        day % 10 == 2 -> "nd"
        day % 10 == 3 -> "rd"
        else -> "th"
    }
    is Day.Date -> date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH))
    else -> ""
}

/** "Take my BP tablet" every day is kept up until it is done, however the reminder was made. */
internal fun styleFor(what: String, repeat: Repeat?) =
    if (repeat == Repeat.Daily && medicine.containsMatchIn(what)) ReminderStyle.UntilDone else ReminderStyle.Normal

@Composable
fun RoutinesCard(routines: Routines, onSaved: () -> Unit, onClose: () -> Unit) = SavedLinesCard(
    routines, R.string.routines, R.string.routines_detail, R.string.routines_list, R.string.routines_unclear, onClose, onSaved,
)

@Composable
fun BillsCard(bills: Bills, onSaved: () -> Unit, onClose: () -> Unit) = SavedLinesCard(
    bills, R.string.bills, R.string.bills_detail, R.string.bills_list, R.string.bills_unclear, onClose, onSaved,
)
