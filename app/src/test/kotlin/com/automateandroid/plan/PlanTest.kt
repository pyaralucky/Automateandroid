package com.automateandroid.plan

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakeClaude
import com.automateandroid.FakePermissions
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.home.HomeScreen
import com.automateandroid.phone.CalendarEvent
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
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
        tap("Reminders")
        // Also on the home screen behind the card.
        compose.onAllNodesWithText("check the oven").assertCountEquals(2)
        tap("Delete")
        sees("No reminders.")
        assertTrue(phone.reminders.isEmpty())
    }

    @Test fun `ringing can be switched off`() {
        type("remind me to call Ravi in an hour")
        compose.onNodeWithContentDescription("Settings").performClick()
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
        phone.events[today] = listOf(CalendarEvent("Holiday", null), CalendarEvent("Team lunch", today.atTime(13, 0).millis(), "MG Road"))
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
