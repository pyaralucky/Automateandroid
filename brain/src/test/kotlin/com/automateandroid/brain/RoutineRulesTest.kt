package com.automateandroid.brain

import java.time.LocalTime
import java.time.MonthDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineRulesTest {
    private fun check(wanted: Command?, vararg said: String) = said.forEach { assertEquals(it, wanted, PhoneRules.understand(it)) }

    @Test fun `water through the day`() {
        check(DrinkWater(2, LocalTime.of(8, 0), LocalTime.of(20, 0)), "remind me to drink water every 2 hours", "drink water every two hours")
        check(DrinkWater(1, LocalTime.of(9, 0), LocalTime.of(18, 0)), "remind me to drink water every hour from 9 am to 6 pm")
        assertTrue(PhoneRules.understand("remind me to drink water at 5 pm") is Remind)
    }

    @Test fun `bills and renewals`() {
        check(AddBill("electricity bill", Day.OfMonth(10)), "my electricity bill is due on the 10th of every month", "electricity bill is due on the 10th", "my electricity bill is due every month on the 10th")
        check(AddBill("car insurance", Day.Date(MonthDay.of(3, 15))), "my car insurance expires on 15 March", "the car insurance is due on March 15th every year")
        // It would come back every year, which is not what was meant.
        check(null, "my passport expires on 5 March 2031")
        assertTrue(PhoneRules.understand("remind me that the homework is due on 5 January") is Remind)
    }

    @Test fun `times that can only mean one thing`() {
        assertEquals(LocalTime.of(21, 0), Answers.clock("9 pm"))
        assertEquals(LocalTime.of(8, 30), Answers.clock("8:30 am every day"))
        assertEquals(LocalTime.of(9, 0), Answers.clock("morning"))
        for (unclear in listOf("9", "9 every day", "tomorrow at 9 am", "in 2 hours", "soon")) assertEquals(unclear, null, Answers.clock(unclear))
    }

    @Test fun `due days`() {
        for (text in listOf("10", "10th", "the 10th", "on the 10th of every month", "10 monthly")) assertEquals(text, Day.OfMonth(10), Answers.due(text))
        for (text in listOf("32", "soon", "5 March 2031", "")) assertEquals(text, null, Answers.due(text))
    }
}
