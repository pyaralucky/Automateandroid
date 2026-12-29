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
import com.automateandroid.brain.Remind
import com.automateandroid.phone.CalendarEvent
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.Reminder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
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

class Plans(val remind: (Remind) -> Unit, val show: (Agenda) -> Unit, val showReminders: () -> Unit)

/** Shows the cards for reminders and the day's plans. [homePresses] going up closes any card. */
@Composable
fun rememberPlans(phone: PhoneControl, homePresses: Int, onAskClaude: (() -> Unit)?, onChanged: () -> Unit = {}): Plans {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var card by remember { mutableStateOf<PlanCard?>(null) }
    var waitingAgenda by remember { mutableStateOf<Agenda?>(null) }

    val askNotifications = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (!granted) card = PlanCard.NotificationsOff
    }

    fun save(what: String, time: LocalDateTime) {
        phone.addReminder(what, time.millis())
        onChanged()
        Toast.makeText(context, context.getString(R.string.reminder_set, context.dayAndTime(time), what), Toast.LENGTH_LONG).show()
        when {
            phone.canShowReminders() -> Unit
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> card = PlanCard.NotificationsOff
        }
    }

    fun remind(command: Remind) {
        val at = command.at
        if (at == null) {
            card = PlanCard.AskWhen(command.what)
            return
        }
        val time = at.next(LocalDateTime.now())
        if (time == null) {
            Toast.makeText(context, R.string.reminder_passed, Toast.LENGTH_LONG).show()
        } else {
            save(command.what, time)
        }
    }

    fun showDay(agenda: Agenda, calendarAllowed: Boolean) {
        scope.launch {
            val date = LocalDate.now().plusDays(agenda.daysAhead.toLong())
            val reminders = phone.reminders().filter { it.time.local().toLocalDate() == date }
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
        card = PlanCard.Reminders(phone.reminders(), phone.remindersRing)
    }

    LaunchedEffect(homePresses) { card = null }

    PlanCards(
        card,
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
    return Plans(::remind, ::show, ::showReminders)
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
