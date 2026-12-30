package com.automateandroid.plan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.automateandroid.R
import com.automateandroid.brain.Agenda
import com.automateandroid.brain.Answers
import com.automateandroid.brain.Call
import com.automateandroid.brain.Day
import com.automateandroid.brain.PhoneRules
import com.automateandroid.brain.Remind
import com.automateandroid.brain.ReminderTime
import com.automateandroid.brain.Sms
import com.automateandroid.brain.WhatsApp
import com.automateandroid.phone.CalendarEvent
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.Reminder
import com.automateandroid.phone.ReminderButton
import com.automateandroid.phone.ReminderStyle
import com.automateandroid.phone.Repeat
import com.automateandroid.voice.SpokenCard
import com.automateandroid.voice.Talk
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

sealed interface PlanCard {
    /** The user did not say when. */
    data class AskWhen(val what: String) : PlanCard

    /** The reminder is saved, but the phone will not show it. */
    data object NotificationsOff : PlanCard
    data class Reminders(val all: List<Reminder>, val ring: Boolean) : PlanCard

    /** [events] is null without the calendar permission. */
    data class Day(val date: LocalDate, val reminders: List<Reminder>, val events: List<CalendarEvent>?) : PlanCard
}

class Plans(
    val remind: (Remind) -> Unit,
    val show: (Agenda) -> Unit,
    val showReminders: () -> Unit,
    /** Makes a yearly reminder for each of these, in place of those made before. */
    val setBirthdays: (List<Birthday>) -> Unit,
    val setRoutines: (List<Routine>) -> Unit,
    val setBills: (List<Bill>) -> Unit,
)

/** Shows the cards for reminders and the day's plans. [homePresses] going up closes any card. */
@Composable
fun rememberPlans(
    phone: PhoneControl,
    talk: Talk,
    homePresses: Int,
    onAskClaude: (() -> Unit)?,
    onChanged: () -> Unit = {},
): Plans {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var card by remember { mutableStateOf<PlanCard?>(null) }
    var waitingAgenda by remember { mutableStateOf<Agenda?>(null) }

    val askNotifications = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (!granted) card = PlanCard.NotificationsOff
    }

    fun tell(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        talk.say(message)
    }

    fun checkNotifications() {
        when {
            phone.canShowReminders() -> Unit
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> card = PlanCard.NotificationsOff
        }
    }

    fun save(what: String, time: LocalDateTime, repeat: Repeat? = null) {
        phone.addReminder(what, time.millis(), repeat, context.buttonsFor(what), style = styleFor(what, repeat))
        onChanged()
        tell(context.getString(R.string.reminder_set, context.dayAndTime(time, repeat), what))
        checkNotifications()
    }

    fun setBirthdays(birthdays: List<Birthday>) {
        phone.reminders().filter { it.group == BIRTHDAYS }.forEach { phone.deleteReminder(it.id) }
        val now = LocalDateTime.now()
        birthdays.forEach {
            val time = ReminderTime.Clock(LocalTime.of(9, 0), halfKnown = true, Day.Date(it.date)).next(now) ?: return@forEach
            phone.addReminder(it.reminderText(context), time.millis(), Repeat.Yearly, it.buttons(context), BIRTHDAYS)
        }
        onChanged()
        if (birthdays.isNotEmpty()) checkNotifications()
    }

    /** Makes [made] in place of the reminders the list had before. */
    fun setGroup(group: String, made: List<NewReminder>) {
        phone.reminders().filter { it.group == group }.forEach { phone.deleteReminder(it.id) }
        made.forEach { phone.addReminder(it.text, it.time.millis(), it.repeat, group = group, style = it.style) }
        onChanged()
        if (made.isNotEmpty()) checkNotifications()
    }

    fun setRoutines(routines: List<Routine>) = LocalDateTime.now().let { now -> setGroup(HEALTH, routines.flatMap { it.reminders(now) }) }

    fun setBills(bills: List<Bill>) = LocalDateTime.now().let { now -> setGroup(BILLS, bills.flatMap { it.reminders(context, now) }) }

    fun remind(command: Remind) {
        val at = command.at
        if (at == null) {
            card = PlanCard.AskWhen(command.what)
            return
        }
        val time = at.next(LocalDateTime.now())
        if (time == null) {
            tell(context.getString(R.string.reminder_passed))
        } else {
            save(command.what, time, at.repeat())
        }
    }

    fun showDay(agenda: Agenda, calendarAllowed: Boolean) {
        scope.launch {
            val date = LocalDate.now().plusDays(agenda.daysAhead.toLong())
            val reminders = phone.reminders().filter { it.style != ReminderStyle.Quiet }.mapNotNull { reminder -> reminder.timeOn(date)?.let { reminder.copy(time = it) } }
            card = PlanCard.Day(date, reminders, if (calendarAllowed) phone.calendarEvents(date) else null)
        }
    }

    val askCalendar = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        waitingAgenda?.let { showDay(it, granted) }
        onChanged()
        waitingAgenda = null
    }

    fun show(agenda: Agenda) {
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
            showDay(agenda, calendarAllowed = true)
        } else {
            waitingAgenda = agenda
            askCalendar.launch(Manifest.permission.READ_CALENDAR)
        }
    }

    fun showReminders() {
        card = PlanCard.Reminders(phone.reminders().filter { it.style != ReminderStyle.Quiet }, phone.remindersRing)
    }

    LaunchedEffect(homePresses) { card = null }

    SpokenCard(talk, card) { now ->
        when (now) {
            is PlanCard.AskWhen -> {
                val question = context.getString(R.string.remind_when)
                val at = talk.ask(question, context.getString(R.string.ask_when_again), onLeave = { card = null }) { options ->
                    if (Answers.yesOrNo(options) == false) WhenAnswer(null) else Answers.time(options)?.let(::WhenAnswer)
                }
                if (at != null) {
                    card = null
                    if (at.time == null) talk.say(context.getString(R.string.cancelled)) else remind(Remind(now.what, at.time))
                }
            }
            is PlanCard.Day -> talk.say(context.spoken(now))
            PlanCard.NotificationsOff -> talk.say(context.getString(R.string.notifications_off))
            is PlanCard.Reminders -> Unit
        }
    }

    PlanCards(
        card,
        talk,
        onTime = { what, time ->
            card = null
            save(what, time)
        },
        onAskClaude = onAskClaude?.let {
            {
                card = null
                it()
            }
        },
        onDelete = {
            phone.deleteReminder(it.id)
            onChanged()
            showReminders()
        },
        onRing = {
            phone.remindersRing = it
            showReminders()
        },
        onOpenAppInfo = {
            card = null
            phone.openOwnAppInfo()
        },
        onClose = { card = null },
    )
    return Plans(::remind, ::show, ::showReminders, ::setBirthdays, ::setRoutines, ::setBills)
}

internal fun ReminderTime.repeat(): Repeat? = (this as? ReminderTime.Every)?.let { Repeat.valueOf(it.repeat.name) }

/** "Call my mother" gets a button that does it. The user still confirms the call or taps send. */
private fun Context.buttonsFor(what: String): List<ReminderButton> = when (PhoneRules.understand(what)) {
    is Call -> listOf(ReminderButton(getString(R.string.call_now), what))
    is Sms, is WhatsApp -> listOf(ReminderButton(getString(R.string.message), what))
    else -> emptyList()
}

/** [time] is null when the user no longer wants the reminder. */
private data class WhenAnswer(val time: ReminderTime?)

private const val MOST_READ_OUT = 5

private fun Context.spoken(day: PlanCard.Day): String {
    val items = day.items(this).map { (time, title) -> "$time, $title." }
    val plans = when {
        items.isNotEmpty() -> items.take(MOST_READ_OUT).joinToString(" ")
        day.events == null -> ""
        else -> getString(R.string.nothing_planned)
    }
    val more = (items.size - MOST_READ_OUT).takeIf { it > 0 }?.let { getString(R.string.spoken_more, it) }
    val noCalendar = if (day.events == null) getString(R.string.spoken_no_calendar) else null
    return getString(R.string.spoken_day, day(day.date), listOfNotNull(plans.ifEmpty { null }, more, noCalendar).joinToString(" "))
}

internal data class PlanItem(val time: String, val title: String, val place: String)

/** All-day events first, then events and reminders by time. */
internal fun PlanCard.Day.items(context: Context): List<PlanItem> {
    fun title(event: CalendarEvent) = event.title.ifBlank { context.getString(R.string.no_title) }
    val allDay = events.orEmpty().filter { it.start == null }.map { PlanItem(context.getString(R.string.all_day), title(it), it.place) }
    val timed = events.orEmpty().mapNotNull { event -> event.start?.let { Triple(it, title(event), event.place) } } +
        reminders.map { Triple(it.time, context.getString(R.string.reminder_item, it.text), "") }
    return allDay + timed.sortedBy { it.first }.map { (time, title, place) ->
        // An event from the day before can still be going on.
        val start = if (time.local().toLocalDate() == date) context.clock(time) else context.dayAndTime(time.local())
        PlanItem(start, title, place)
    }
}

internal fun LocalDateTime.millis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

internal fun Long.local(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), ZoneId.systemDefault())

internal fun Context.clock(time: Long): String = DateFormat.getTimeFormat(this).format(Date(time))

internal fun Context.day(date: LocalDate): String = when (date) {
    LocalDate.now() -> getString(R.string.today)
    LocalDate.now().plusDays(1) -> getString(R.string.tomorrow)
    else -> date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM")))
}

internal fun Context.dayAndTime(time: LocalDateTime) = getString(R.string.day_and_time, day(time.toLocalDate()), clock(time.millis()))

/** "Every Sunday, 7:00 pm" for one that repeats. */
internal fun Context.dayAndTime(time: LocalDateTime, repeat: Repeat?): String {
    fun date(pattern: String) = time.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), pattern)))
    val day = when (repeat) {
        null -> return dayAndTime(time)
        Repeat.Daily -> getString(R.string.every_day)
        Repeat.Weekdays -> getString(R.string.every_weekday)
        Repeat.Weekly -> getString(R.string.every, date("EEEE"))
        Repeat.Monthly -> getString(R.string.every_month, time.dayOfMonth)
        Repeat.Yearly -> getString(R.string.every, date("dMMMM"))
    }
    return getString(R.string.day_and_time, day, clock(time.millis()))
}
