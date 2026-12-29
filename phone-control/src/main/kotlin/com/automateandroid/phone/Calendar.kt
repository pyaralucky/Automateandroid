package com.automateandroid.phone

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Instances
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

/** The events of [day] in the calendars the user has switched on, without the ones they declined. */
internal fun loadEvents(context: Context, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<CalendarEvent> {
    val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val to = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    // All-day events are kept in UTC, so look a day further on both sides and then check each one.
    val range = Instances.CONTENT_URI.buildUpon()
        .also { ContentUris.appendId(it, from - DAY_MILLIS) }
        .also { ContentUris.appendId(it, to + DAY_MILLIS) }
        .build()
    val columns = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.EVENT_LOCATION)
    val status = Instances.SELF_ATTENDEE_STATUS
    val wanted = "${Instances.VISIBLE} = 1 AND ($status IS NULL OR $status != ${Attendees.ATTENDEE_STATUS_DECLINED})"
    val events = context.contentResolver.query(range, columns, wanted, null, "${Instances.BEGIN} ASC")?.use { rows ->
        buildList {
            while (rows.moveToNext()) {
                val begin = rows.getLong(1)
                val end = rows.getLong(2)
                val allDay = rows.getInt(3) != 0
                val isToday = if (allDay) {
                    // The end is the start of the day after the last one.
                    day >= utcDate(begin) && (day < utcDate(end) || day == utcDate(begin))
                } else {
                    begin < to && (end > from || begin >= from)
                }
                if (isToday) add(CalendarEvent(rows.getString(0).orEmpty(), begin.takeUnless { allDay }, rows.getString(4).orEmpty()))
            }
        }
    }.orEmpty()
    // Two calendars often hold the same event.
    return events.distinct().sortedBy { it.start ?: 0 }
}

private fun utcDate(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(ZoneOffset.UTC).toLocalDate()
