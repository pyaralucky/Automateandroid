package com.automateandroid.voice

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakeClaude
import com.automateandroid.FakePermissions
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeaker
import com.automateandroid.FakeSpeech
import com.automateandroid.home.HomeScreen
import com.automateandroid.phone.CalendarEvent
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SpeechEvent.Failed
import com.automateandroid.phone.SpeechEvent.Heard
import com.automateandroid.phone.SpeechProblem
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Whole conversations: what Jarvis says, what the user answers, and what the phone then does. */
@RunWith(RobolectricTestRunner::class)
class TalkTest {
    @get:Rule val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = FakePhone(
        listOf(
            PhoneEntry("Priya", "111"), PhoneEntry("Ravi Kumar", "222"), PhoneEntry("Ravi Shah", "333"),
            PhoneEntry("Amma", "444", "Mobile"), PhoneEntry("Amma", "555", "Home"),
        ),
    )
    private val speech = FakeSpeech()
    private val speaker = FakeSpeaker()
    private val homePresses = mutableIntStateOf(0)

    private fun show() {
        shadowOf(app).grantPermissions(
            Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CALENDAR,
        )
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides FakePermissions()) {
                MaterialTheme { HomeScreen(phone, speech, FakeClaude(), homePresses.intValue, speaker = speaker) }
            }
        }
    }

    private fun command(vararg options: String) {
        show()
        compose.onNodeWithContentDescription("Speak a command").performClick()
        compose.waitForIdle()
        answer(*options)
    }

    private fun answer(vararg options: String) {
        speech.finish(Heard(options.toList()))
        compose.waitForIdle()
    }

    private fun listens() = speech.log.count { it.startsWith("listen") }

    @Test fun `yes makes the call, and nothing before it does`() {
        command("call Priya")
        assertEquals(listOf("Call Priya?"), speaker.said)
        compose.onNodeWithText("Listening… say yes or no").assertIsDisplayed()
        assertTrue(phone.log.isEmpty())
        answer("yes")
        assertEquals(listOf("call 111"), phone.log)
    }

    @Test fun `no cancels it`() {
        command("call Priya")
        answer("no")
        compose.onNodeWithText("Call Priya?").assertDoesNotExist()
        assertEquals("Okay, cancelled.", speaker.said.last())
        assertTrue(phone.log.isEmpty())
    }

    @Test fun `an unclear answer is asked for once more, then the card waits for a tap`() {
        command("call Priya")
        answer("yes", "no")
        assertEquals(listOf("Call Priya?", "Sorry, yes or no?"), speaker.said)
        answer("the weather")
        assertEquals(3, listens())
        assertTrue(phone.log.isEmpty())
        compose.onNodeWithText("Call").performClick()
        assertEquals(listOf("call 111"), phone.log)
    }

    @Test fun `silence never makes the call`() {
        command("call Priya")
        repeat(2) {
            speech.finish(Failed(SpeechProblem.NothingHeard))
            compose.waitForIdle()
        }
        compose.onNodeWithText("Call Priya?").assertIsDisplayed()
        assertTrue(phone.log.isEmpty())
    }

    @Test fun `two matches are read out, and the pick is still confirmed`() {
        command("call Ravi")
        assertEquals("Which Ravi? Ravi Kumar, or Ravi Shah", speaker.said.last())
        answer("the second one")
        assertEquals("Call Ravi Shah?", speaker.said.last())
        assertTrue(phone.log.isEmpty())
        answer("yes")
        assertEquals(listOf("call 333"), phone.log)
    }

    @Test fun `picking by name and by kind of number`() {
        command("call Ravi")
        answer("Kumar")
        assertEquals("Call Ravi Kumar?", speaker.said.last())
        answer("call Amma")
        assertEquals("Which Amma? Amma, Mobile, or Amma, Home", speaker.said.last())
        answer("home")
        answer("yes")
        assertEquals(listOf("call 555"), phone.log)
    }

    @Test fun `another command instead of an answer replaces the question`() {
        command("remind me to buy milk")
        assertEquals("When should I remind you?", speaker.said.last())
        answer("call Priya")
        compose.onNodeWithText("When should I remind you?").assertDoesNotExist()
        assertEquals("Call Priya?", speaker.said.last())
        assertTrue(phone.reminders.isEmpty())
    }

    @Test fun `a reminder's time can be answered`() {
        command("remind me to buy milk")
        answer("tomorrow at 5 pm")
        assertEquals("buy milk", phone.reminders.single().text)
        assertEquals("Reminder set. Tomorrow, 5:00 PM: buy milk", speaker.said.last().replace('\u202f', ' '))
    }

    @Test fun `the day's plans are read out`() {
        phone.events[LocalDate.now()] = listOf(CalendarEvent("Holiday", null))
        command("what's on today")
        assertEquals("Today. All day, Holiday.", speaker.said.single())
    }

    @Test fun `the home button ends the conversation`() {
        command("call Priya")
        homePresses.intValue++
        compose.waitForIdle()
        assertEquals("stopped", speech.log.last())
        assertEquals(listOf("Call Priya?"), speaker.said)
    }

    @Test fun `a typed command stays silent`() {
        show()
        compose.onNode(hasSetTextAction()).performTextInput("call Priya")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Call Priya?").assertIsDisplayed()
        assertTrue(speaker.said.isEmpty())
        assertEquals(0, listens())
    }

    @Test fun `it can be switched off`() {
        StoredVoiceSettings(app).speakReplies = false
        command("call Priya")
        assertTrue(speaker.said.isEmpty())
        assertEquals(1, listens())
    }
}
