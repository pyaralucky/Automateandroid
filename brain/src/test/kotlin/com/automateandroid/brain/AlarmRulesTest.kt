package com.automateandroid.brain

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlarmRulesTest {
    private fun alarm(text: String) = PhoneRules.understand(text) as SetAlarm?

    /** What the clock app is given for [text], said at [now]. */
    private fun rings(text: String, now: String) = alarm(text)?.next(LocalTime.parse(now))?.toString()

    @Test fun `the usual ways to say it`() {
        for (text in listOf(
            "alarm at 6:30 am", "set an alarm for 6.30 a.m.", "Hey Jarvis, set alarm for 6 30 AM please", "alarm 630am",
            "wake me up at 6:30 in the morning", "alarm at 06:30", "set an alarm for tomorrow morning at 6:30",
            "set an alarm for 6:30 tomorrow morning", "wake me at 6:30 am tomorrow",
        )) assertEquals(text, "06:30", rings(text, "22:00"))
        assertEquals("07:00", rings("wake me up at seven o'clock", "22:00"))
        assertEquals("19:00", rings("alarm at 7 in the evening", "22:00"))
        assertEquals("18:30", rings("alarm at 18:30", "22:00"))
        assertEquals("21:15", rings("alarm at 9:15 tonight", "20:00"))
    }

    @Test fun `without am or pm it is the next one`() {
        assertEquals("06:30", rings("alarm at 6:30", "22:00"))
        assertEquals("18:30", rings("alarm at 6:30", "07:43"))
        assertEquals("06:30", rings("alarm at 6:30", "05:00"))
        assertEquals("18:30", rings("alarm at 6:30", "06:30"))
    }

    @Test fun `twelve`() {
        assertEquals("12:00", rings("alarm at 12 pm", "08:00"))
        assertEquals("00:00", rings("alarm at 12 am", "08:00"))
        assertEquals("12:00", rings("alarm at 12", "08:00"))
        assertEquals("00:00", rings("alarm at 12 at night", "08:00"))
    }

    @Test fun `tomorrow never becomes today`() {
        assertEquals("06:30", rings("alarm at 6:30 tomorrow", "07:43"))
        assertNull(rings("alarm at 6:30 tomorrow", "05:00"))
        assertNull(rings("alarm at 9 pm tomorrow", "08:00"))
    }

    @Test fun `times it cannot set are not guessed`() {
        for (text in listOf("alarm at 25:00", "alarm at 6:75", "alarm at 14 pm", "alarm on Monday at 6", "alarm", "alarm in 6 minutes", "alarm clock")) {
            assertNull(text, PhoneRules.understand(text))
        }
    }
}
