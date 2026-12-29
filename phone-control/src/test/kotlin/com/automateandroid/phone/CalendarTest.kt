package com.automateandroid.phone

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** Plays the phone's calendar. */
class FakeCalendar : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, columns: Array<String>?, where: String?, values: Array<String>?, order: String?) =
        MatrixCursor(columns).apply { rows.forEach(::addRow) }

    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, where: String?, values: Array<String>?) = 0
    override fun update(uri: Uri, new: ContentValues?, where: String?, values: Array<String>?) = 0

    companion object {
        var rows = emptyList<Array<Any?>>()
    }
}

@RunWith(RobolectricTestRunner::class)
class CalendarTest {
    private fun time(text: String) = Instant.parse(text).toEpochMilli()
    private fun allDay(title: String, from: String, to: String) = arrayOf<Any?>(title, time("${from}T00:00:00Z"), time("${to}T00:00:00Z"), 1, null)

    /** [from] and [to] are times in India. */
    private fun event(title: String, from: String, to: String) = arrayOf<Any?>(title, time("$from:00+05:30"), time("$to:00+05:30"), 0, "Pune")

    @Test fun `only the events of that day in India are shown`() {
        Robolectric.buildContentProvider(FakeCalendar::class.java).create(CalendarContract.AUTHORITY)
        FakeCalendar.rows = listOf(
            allDay("Yesterday", "2026-12-28", "2026-12-29"),
            allDay("Today", "2026-12-29", "2026-12-30"),
            allDay("Trip", "2026-12-27", "2027-01-02"),
            allDay("Tomorrow", "2026-12-30", "2026-12-31"),
            event("Over at midnight", "2026-12-28T22:00", "2026-12-29T00:00"),
            event("Late show", "2026-12-28T23:00", "2026-12-29T01:00"),
            event("Early", "2026-12-29T04:00", "2026-12-29T05:00"),
            event("Early", "2026-12-29T04:00", "2026-12-29T05:00"),
            event("Next day", "2026-12-30T00:00", "2026-12-30T01:00"),
        )
        val app = ApplicationProvider.getApplicationContext<Application>()
        val found = loadEvents(app, LocalDate.parse("2026-12-29"), ZoneId.of("Asia/Kolkata"))
        assertEquals(listOf("Today", "Trip", "Late show", "Early"), found.map { it.title })
        assertEquals(listOf(null, null, time("2026-12-28T17:30:00Z"), time("2026-12-28T22:30:00Z")), found.map { it.start })
    }
}
