package com.automateandroid.plan

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakeClaude
import com.automateandroid.FakePermissions
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.home.HomeScreen
import com.automateandroid.home.ReminderRequest
import com.automateandroid.phone.CalendarEvent
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.ReminderButton
import com.automateandroid.phone.ReminderStyle
import com.automateandroid.phone.Repeat
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PlanTest {
    @get:Rule val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = FakePhone()
    private val permissions = FakePermissions()

    private fun type(command: String) {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissions) {
                MaterialTheme { HomeScreen(phone, FakeSpeech(), FakeClaude(), 0) }
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput(command)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun sees(text: String) = compose.onNodeWithText(text, substring = true).assertIsDisplayed()

    private fun minutesAway() = Duration.between(LocalDateTime.now(), phone.reminders.single().time.local()).toMinutes()

    @Test fun `a reminder with a time is saved at once, then listed and deleted`() {
        type("remind me to check the oven in 20 minutes")
        assertEquals("check the oven", phone.reminders.single().text)
        assertTrue(minutesAway() in 19..20)
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Reminders").performScrollTo()
        tap("Reminders")
        // Also on the home screen behind the card.
        compose.onAllNodesWithText("check the oven").assertCountEquals(2)
        tap("Delete")
        sees("No reminders.")
        assertTrue(phone.reminders.isEmpty())
    }

    @Test fun `a repeating reminder to call gets a call button`() {
        type("remind me to call my mother every Sunday at 7 pm")
        val reminder = phone.reminders.single()
        assertEquals(Repeat.Weekly, reminder.repeat)
        assertEquals(DayOfWeek.SUNDAY, reminder.time.local().dayOfWeek)
        assertEquals(listOf(ReminderButton("Call", "call my mother")), reminder.buttons)
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Reminders").performScrollTo()
        tap("Reminders")
        sees("Every Sunday, 7:00")
    }

    @Test fun `birthdays become yearly reminders, once each`() {
        phone.addReminder("pay rent", LocalDateTime.now().plusDays(1).millis())
        type("")
        repeat(2) {
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Birthdays and anniversaries").performScrollTo()
            tap("Birthdays and anniversaries")
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("My Wife - 5 March\nWedding anniversary - 12/6/2010")
            tap("Save")
        }
        val made = phone.reminders.filter { it.group == BIRTHDAYS }
        assertEquals(3, phone.reminders.size)
        assertEquals(listOf("Today is My Wife’s birthday", "Today: Wedding anniversary"), made.map { it.text })
        assertTrue(made.all { it.repeat == Repeat.Yearly && it.time.local().hour == 9 })
        assertEquals(listOf("call My Wife", "whatsapp My Wife: Happy birthday! Wishing you a wonderful day."), made[0].buttons.map { it.command })
        assertEquals(MonthDay.of(6, 12), MonthDay.from(made[1].time.local()))
        assertTrue(made[1].buttons.isEmpty())
    }

    @Test fun `water, medicine and bills by command`() {
        type("remind me to drink water every 2 hours")
        assertEquals(7, phone.reminders.size)
        assertTrue(phone.reminders.all { it.style == ReminderStyle.Quiet && it.group == HEALTH })
        compose.onNode(hasSetTextAction()).performTextInput("my rent is due on the 5th of every month")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
        assertEquals(2, phone.reminders.count { it.group == BILLS })
        compose.onNode(hasSetTextAction()).performTextInput("remind me to take my vitamin tablet every day at 9 am")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
        assertEquals(ReminderStyle.UntilDone, phone.reminders.single { it.group.isEmpty() }.style)
    }

    @Test fun `who to wish is worked out from the line`() {
        for ((line, person) in listOf(
            "Ravi - 5 March" to "Ravi", "Ravi's birthday - 5 March" to "Ravi", "Boss birthday: 5 March" to "Boss",
            "Ravi’s anniversary - 5 March" to "Ravi", "Our wedding anniversary - 5 March" to "", "Anniversary - 5 March" to "",
        )) assertEquals(line, person, birthdayIn(line)?.person)
        for (line in listOf("Ravi", "Ravi - soon", "5 March")) assertEquals(line, null, birthdayIn(line))
    }

    @Test fun `a button on a reminder still asks before calling`() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        val caller = FakePhone(listOf(PhoneEntry("Ravi", "222")))
        var request by mutableStateOf(ReminderRequest(7, "call Ravi"))
        compose.setContent { MaterialTheme { HomeScreen(caller, FakeSpeech(), FakeClaude(), 0, fromReminder = request) } }
        sees("Call Ravi?")
        assertEquals(listOf("close reminder 7"), caller.log)
        tap("Call")
        assertEquals("call 222", caller.log.last())
        // Nothing but a call or a message can be started this way.
        request = ReminderRequest(8, "open Camera")
        compose.waitForIdle()
        assertEquals("close reminder 8", caller.log.last())
    }

    @Test fun `ringing can be switched off`() {
        type("remind me to call Ravi in an hour")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Reminders").performScrollTo()
        tap("Reminders")
        tap("Ring like an alarm")
        assertEquals(false, phone.remindersRing)
        compose.onAllNodesWithText("call Ravi").onLast().assertIsDisplayed()
    }

    @Test fun `without a time it asks`() {
        type("remind me to call Ravi")
        sees("When should I remind you?")
        assertTrue(phone.reminders.isEmpty())
        tap("In 30 minutes")
        assertTrue(minutesAway() in 29..30)
    }

    @Test fun `notifications are asked for with the first reminder, and refusing is explained`() {
        phone.showsReminders = false
        type("remind me to call Ravi in an hour")
        assertEquals(listOf<Any?>(Manifest.permission.POST_NOTIFICATIONS), permissions.asked)
        sees("Jarvis can’t show reminders yet")
        assertEquals(1, phone.reminders.size)
        tap("Open settings")
        assertEquals(listOf("own info"), phone.log)
    }

    @Test fun `today shows events and reminders`() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        val today = LocalDate.now()
        // Over already, so that it is not on the home screen as well.
        phone.events[today] = listOf(CalendarEvent("Holiday", null), CalendarEvent("Team lunch", today.atStartOfDay().millis(), "MG Road"))
        phone.addReminder("call Ravi", today.atTime(17, 0).millis())
        phone.addReminder("pay rent", today.plusDays(1).atTime(9, 0).millis())
        type("what's on today")
        for (text in listOf("All day", "Holiday", "Team lunch", "MG Road", "Reminder: call Ravi")) sees(text)
        compose.onNodeWithText("Reminder: pay rent").assertDoesNotExist()
    }

    @Test fun `without calendar access it still shows reminders`() {
        phone.addReminder("pay rent", LocalDate.now().plusDays(1).atTime(9, 0).millis())
        type("what's on tomorrow")
        assertEquals(listOf<Any?>(Manifest.permission.READ_CALENDAR), permissions.asked)
        sees("Reminder: pay rent")
        sees("Jarvis can’t read your calendar")
    }
}
