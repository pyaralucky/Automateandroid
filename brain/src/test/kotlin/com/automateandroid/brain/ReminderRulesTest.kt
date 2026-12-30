package com.automateandroid.brain

import java.time.LocalDateTime
import java.time.MonthDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderRulesTest {
    /** A Tuesday. */
    private val now = LocalDateTime.parse("2026-12-29T10:00:00")

    private fun check(text: String, what: String, at: String?) {
        val remind = PhoneRules.understand(text) as? Remind
        assertEquals(text, what, remind?.what)
        assertEquals(text, at, remind?.at?.next(now)?.toString())
    }

    @Test fun `the time can come last or first`() {
        for (text in listOf(
            "remind me to call Ravi at 5 pm", "Hey Jarvis, remind me at 5 p.m. to call Ravi please", "remind me to call Ravi at 5",
            "set a reminder for 5 pm to call Ravi", "remind me today at 5 pm to call Ravi", "remind me to call Ravi at 17:00",
            "Remind me to call Ravi 5:00 PM.", "reminder: call Ravi at five in the evening", "remind me to call Ravi by 5 today",
        )) check(text, "call Ravi", "2026-12-29T17:00")
    }

    @Test fun `waiting times`() {
        check("remind me in 20 minutes to check the oven", "check the oven", "2026-12-29T10:20")
        check("remind me to check the oven in half an hour", "check the oven", "2026-12-29T10:30")
        check("remind me about the oven after an hour", "the oven", "2026-12-29T11:00")
        check("remind me to pay rent in two days", "pay rent", "2026-12-31T10:00")
    }

    @Test fun `other days`() {
        check("remind me tomorrow to buy milk", "buy milk", "2026-12-30T09:00")
        check("remind me to buy milk tomorrow evening", "buy milk", "2026-12-30T18:00")
        check("remind me to buy milk tomorrow at 5", "buy milk", "2026-12-30T17:00")
        check("remind me to buy milk at 8 tomorrow", "buy milk", "2026-12-30T08:00")
        check("remind me to buy milk at 8 tomorrow evening", "buy milk", "2026-12-30T20:00")
        check("remind me to buy milk on Friday at 6:30 pm", "buy milk", "2027-01-01T18:30")
        check("remind me to buy milk on Tuesday at 6 pm", "buy milk", "2026-12-29T18:00")
        check("remind me to buy milk on Tuesday at 6 am", "buy milk", "2027-01-05T06:00")
        check("remind me to buy milk tonight", "buy milk", "2026-12-29T20:00")
        check("remind me to buy milk at 12 tonight", "buy milk", "2026-12-30T00:00")
    }

    @Test fun `dates`() {
        for (day in listOf("5 January", "January 5th", "the 5th of Jan", "the 5th")) check("remind me to pay rent on $day", "pay rent", "2027-01-05T09:00")
        check("remind me to pay rent on 5 January at 6:30 pm", "pay rent", "2027-01-05T18:30")
        check("remind me to pay rent on the 31st at 6 pm", "pay rent", "2026-12-31T18:00")
        assertEquals(MonthDay.of(3, 5), Answers.date("5/3/1990"))
        for (text in listOf("5 March", "5th March 1990", "Mar 5, 1990")) assertEquals(text, MonthDay.of(3, 5), Answers.date(text))
        for (text in listOf("30 February", "31/13", "the 5th", "soon", "5")) assertNull(text, Answers.date(text))
    }

    private fun repeats(text: String, what: String, repeat: Repeat, first: String) {
        check(text, what, first)
        assertEquals(text, repeat, ((PhoneRules.understand(text) as Remind).at as ReminderTime.Every).repeat)
    }

    @Test fun `reminders that repeat`() {
        for (text in listOf(
            "remind me to call my mother every Sunday at 7 pm", "remind me every Sunday at 7 pm to call my mother",
            "remind me to call my mother on Sundays at 7", "remind me to call my mother at 7 pm each Sunday",
        )) repeats(text, "call my mother", Repeat.Weekly, "2027-01-03T19:00".takeUnless { text.endsWith("at 7") } ?: "2027-01-03T07:00")
        repeats("remind me to walk every day at 8", "walk", Repeat.Daily, "2026-12-30T08:00")
        repeats("remind me to walk every evening", "walk", Repeat.Daily, "2026-12-29T18:00")
        repeats("remind me to walk daily", "walk", Repeat.Daily, "2026-12-30T09:00")
        repeats("remind me to walk every weekday at 9 am", "walk", Repeat.Weekdays, "2026-12-30T09:00")
        repeats("remind me to pay rent every month on the 5th", "pay rent", Repeat.Monthly, "2027-01-05T09:00")
        repeats("remind me to renew the policy every year on 12 March", "renew the policy", Repeat.Yearly, "2027-03-12T09:00")
        val friday = LocalDateTime.parse("2027-01-01T10:00:00")
        assertEquals("2027-01-04T09:00", (PhoneRules.understand("remind me to walk every weekday at 9 am") as Remind).at?.next(friday).toString())
    }

    @Test fun `numbers and days inside the reminder stay there`() {
        check("remind me to buy 5 apples at 6 pm", "buy 5 apples", "2026-12-29T18:00")
        check("remind me to buy 5 tomorrow", "buy 5", "2026-12-30T09:00")
        check("remind me to ask about Friday at 4 pm", "ask about Friday", "2026-12-29T16:00")
        check("remind me to meet Ravi at the station at 4 pm", "meet Ravi at the station", "2026-12-29T16:00")
        check("remind me that Ravi is waiting at 4 pm", "Ravi is waiting", "2026-12-29T16:00")
    }

    @Test fun `a missing or unknown time is not guessed`() {
        check("remind me to call Ravi", "call Ravi", null)
        check("remind me to call Ravi on 32 January", "call Ravi on 32 January", null)
        check("remind me to check the oven every 2 hours", "check the oven every 2 hours", null)
        check("remind me to call Ravi at 25:00", "call Ravi at 25:00", null)
        assertNull(PhoneRules.understand("remind me"))
        check("remind me to call Ravi today at 9 am", "call Ravi", null)
    }

    @Test fun `asking for the day's plans`() {
        for (text in listOf(
            "what's on today?", "What’s on my calendar today", "what is my schedule for today", "do I have any meetings today",
            "what do I have today", "show my schedule today", "what's on my calendar",
        )) assertEquals(text, Agenda(0), PhoneRules.understand(text))
        assertEquals(Agenda(1), PhoneRules.understand("what's on tomorrow"))
        assertEquals(OpenApp("calendar"), PhoneRules.understand("open calendar"))
        for (text in listOf("today", "calendar", "", "show", "what's on", "what's the weather today", "what's on TV today")) {
            assertNull(text, PhoneRules.understand(text))
        }
    }
}
