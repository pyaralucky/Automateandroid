package com.automateandroid.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.automateandroid.R
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.ReminderStyle
import com.automateandroid.plan.clock
import com.automateandroid.plan.local
import java.time.LocalDate

class NextPlan(val at: Long, val time: String, val title: String)

/** The next [count] reminders and events of today. [calendarAllowed] is false when only reminders can be shown. */
class NextPlans(val plans: List<NextPlan>, val calendarAllowed: Boolean)

suspend fun nextPlans(context: Context, phone: PhoneControl, count: Int): NextPlans {
    val now = System.currentTimeMillis()
    val today = LocalDate.now()
    val calendarAllowed = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    val reminders = phone.reminders().filter { it.style != ReminderStyle.Quiet }.map { it.time to it.text }
    val events = if (calendarAllowed) phone.calendarEvents(today) else emptyList()
    val timed = events.mapNotNull { event ->
        event.start?.let { it to event.title.ifBlank { context.getString(R.string.no_title) } }
    }
    val next = (reminders + timed)
        .filter { (time, _) -> time >= now && time.local().toLocalDate() == today }
        .sortedBy { it.first }
        .take(count)
    return NextPlans(next.map { (time, title) -> NextPlan(time, context.clock(time), title) }, calendarAllowed)
}
