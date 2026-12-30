package com.automateandroid.message

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakeClaude
import com.automateandroid.FakePermissions
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeaker
import com.automateandroid.FakeSpeech
import com.automateandroid.brain.BrainProblem
import com.automateandroid.brain.Reworded
import com.automateandroid.home.HomeScreen
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SpeechEvent.Heard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BetterMessageTest {
    @get:Rule val compose = createComposeRule()

    private val phone = FakePhone(listOf(PhoneEntry("Ravi", "222"))).apply { canSendSms = false }
    private val claude = FakeClaude(key = "sk-ant-old")
    private val speech = FakeSpeech()
    private val speaker = FakeSpeaker()

    private fun show() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.RECORD_AUDIO)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides FakePermissions()) {
                MaterialTheme { HomeScreen(phone, speech, claude, 0, speaker = speaker) }
            }
        }
    }

    private fun type(command: String) {
        compose.onNode(hasSetTextAction()).performTextInput(command)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
    }

    private fun field() = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    /** The test screen is small, so what is lower on the card may need scrolling. */
    private fun sees(text: String) = compose.onNodeWithText(text).assertExists()

    @Test fun `the better wording is checked before WhatsApp opens, and Claude is not told who it is for`() {
        claude.reworded = Reworded.Done("मुझे देर होगी")
        show()
        type("tell Ravi politely in Hindi that I'm late")
        assertEquals(listOf("I'm late / Hindi / Polite"), claude.sent)
        sees("Message to Ravi")
        sees("मुझे देर होगी")
        assertEquals(emptyList<String>(), phone.log)
        field().performTextReplacement("मुझे थोड़ी देर होगी")
        tap("Open WhatsApp")
        assertEquals(listOf("whatsapp 222: मुझे थोड़ी देर होगी"), phone.log)
    }

    @Test fun `another language or tone asks again with the same rough words`() {
        show()
        type("write a message to Ravi that I can't come")
        tap("Odia")
        tap("Friendly")
        assertEquals(listOf("I can't come / null / Polite", "I can't come / Odia / Polite", "I can't come / Odia / Friendly"), claude.sent)
        tap("Open SMS")
        assertEquals(listOf("messages app 222: better"), phone.log)
    }

    @Test fun `without words the card asks for them first`() {
        show()
        type("write a polite message to Ravi")
        assertEquals(emptyList<String>(), claude.sent)
        field().performTextInput("coming tomorrow")
        tap("Make it better")
        sees("better")
    }

    @Test fun `private words are not sent`() {
        show()
        type("write a message to Ravi that the patient is stable")
        assertEquals(emptyList<String>(), claude.sent)
        assertEquals(emptyList<String>(), phone.log)
    }

    @Test fun `a problem is shown and the words are kept`() {
        claude.reworded = Reworded.Failed(BrainProblem.NoInternet)
        show()
        type("tell Ravi politely I'm late")
        sees("I'm late")
        sees("Make it better")
    }

    @Test fun `without a key the Claude settings open`() {
        claude.key = null
        show()
        type("tell Ravi politely I'm late")
        compose.onNodeWithText("Message to Ravi").assertDoesNotExist()
        sees("API key")
    }

    @Test fun `by voice it is read out and opened after a yes`() {
        show()
        compose.onNodeWithContentDescription("Speak a command").performClick()
        compose.waitForIdle()
        speech.finish(Heard(listOf("tell Ravi politely I'm late")))
        compose.waitForIdle()
        assertEquals(listOf("better", "Shall I open it in WhatsApp?"), speaker.said)
        assertEquals(emptyList<String>(), phone.log)
        speech.finish(Heard(listOf("yes")))
        compose.waitForIdle()
        assertEquals(listOf("whatsapp 222: better"), phone.log)
    }

    @Test fun `each script gets its own voice`() {
        assertEquals("hi-IN", spokenLanguage("मैं"))
        assertEquals("or-IN", spokenLanguage("ମୁଁ"))
        assertNull(spokenLanguage("I'm late"))
    }
}
