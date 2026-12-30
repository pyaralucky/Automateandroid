package com.automateandroid.plan

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.brain.Day
import com.automateandroid.brain.DrinkWater
import com.automateandroid.phone.ReminderStyle
import com.automateandroid.phone.Repeat
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoutinesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun hours(line: String) = routineIn(line)?.times?.map { it.hour }

    @Test fun `medicine lines`() {
        assertEquals(Routine("BP tablet", listOf(LocalTime.of(8, 0), LocalTime.of(20, 30)), quiet = false), routineIn("BP tablet - 8 am, 8:30 pm"))
        assertEquals(listOf(9, 20), hours("Vitamin D: morning and night"))
        assertEquals(listOf(6, 14, 22), hours("Antibiotic - every 8 hours, 6 am to 10 pm"))
        for (unclear in listOf("Vitamin D", "Vitamin D - 9", "Vitamin D - soon", "Antibiotic - every 8 hours", "Patient Ravi tablet - 9 am")) {
            assertEquals(unclear, null, routineIn(unclear))
        }
    }

    @Test fun `water is quiet and can be set again`() {
        assertEquals(listOf(8, 10, 12, 14, 16, 18, 20), hours("Water - every 2 hours"))
        assertTrue(routineIn("Drink water - 9 am")!!.quiet)
        assertFalse(routineIn("Tablet with water - 9 am")!!.quiet)
        val routines = Routines(context)
        routines.save("Vitamin D - 9 am\nWater - every hour")
        routines.setWater(DrinkWater(3, LocalTime.of(9, 0), LocalTime.of(18, 0)), "Water")
        assertEquals(listOf("Vitamin D", "Water"), Routines(context).all.map { it.name })
        assertEquals(listOf(9, 12, 15, 18), routines.all.last().times.map { it.hour })
    }

    @Test fun `the first time is the next one that comes`() {
        val now = LocalDateTime.parse("2026-12-30T10:00")
        val made = routineIn("BP tablet - 8 am, 8 pm")!!.reminders(now)
        assertEquals(listOf("2026-12-31T08:00", "2026-12-30T20:00"), made.map { it.time.toString() })
        assertTrue(made.all { it.repeat == Repeat.Daily && it.style == ReminderStyle.UntilDone })
    }

    @Test fun `bills remind before and on the day`() {
        fun made(line: String, now: String) = billIn(line)!!.reminders(context, LocalDateTime.parse(now)).map { "${it.time} ${it.repeat} ${it.text}" }
        assertEquals(
            listOf("2027-01-07T09:00 Monthly Due on 10th: Electricity", "2027-01-10T09:00 Monthly Due today: Electricity"),
            made("Electricity - 10", "2026-12-30T10:00"),
        )
        // The early one of this month has passed.
        assertEquals("2027-01-28T09:00 Monthly Due on 31st: Rent", made("Rent - 31st", "2026-12-30T10:00").first())
        assertEquals(
            listOf("2027-03-08T09:00 Yearly Due on 15 March: Car insurance", "2027-03-15T09:00 Yearly Due today: Car insurance"),
            made("Car insurance - 15 March", "2026-12-30T10:00"),
        )
    }

    @Test fun `a bill said again is changed, and card details are refused`() {
        val bills = Bills(context)
        assertTrue(bills.add("rent", Day.OfMonth(5)))
        assertTrue(bills.add("car insurance", Day.Date(MonthDay.of(3, 15))))
        assertTrue(bills.add("Rent", Day.OfMonth(7)))
        assertEquals(listOf(Bill("car insurance", Day.Date(MonthDay.of(3, 15))), Bill("Rent", Day.OfMonth(7))), Bills(context).all)
        assertFalse(bills.add("credit card 4829", Day.OfMonth(7)))
    }
}
