package com.automateandroid.voice

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakePermissions
import com.automateandroid.FakeClaude
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.home.HomeScreen
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SpeechEvent.Failed
import com.automateandroid.phone.SpeechEvent.Heard
import com.automateandroid.phone.SpeechEvent.Partial
import com.automateandroid.phone.SpeechProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Drives the home screen from the mic button. */
@RunWith(RobolectricTestRunner::class)
class VoiceTest {
    @get:Rule val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = FakePhone(listOf(PhoneEntry("Priya", "111"), PhoneEntry("Ravi", "222")))
    private val permissions = FakePermissions()
    private val homePresses = mutableIntStateOf(0)
    private val settings = StoredVoiceSettings(app)

    private fun tapMic(speech: FakeSpeech, micAllowed: Boolean = true) {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        if (micAllowed) shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissions) {
                MaterialTheme { HomeScreen(phone, speech, FakeClaude(), homePresses.intValue) }
            }
        }
        compose.onNodeWithContentDescription("Speak a command").performClick()
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun sees(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    @Test fun `a spoken call is shown, then still needs a tap to confirm`() {
        val speech = FakeSpeech()
        tapMic(speech)
        sees("Listening…")
        speech.say(Partial("call pri"))
        sees("call pri")
        speech.finish(Heard(listOf("call Priya")))
        sees("Call Priya?")
        assertEquals(emptyList<String>(), phone.log)
        tap("Call")
        assertEquals(listOf("call 111"), phone.log)
        assertEquals(listOf("listen offline", "stopped"), speech.log)
    }

    @Test fun `another way of hearing the name is used when the first matches nobody`() {
        val speech = FakeSpeech()
        tapMic(speech)
        speech.finish(Heard(listOf("call Rabi", "call Ravi")))
        sees("Call Ravi?")
    }

    @Test fun `other words become a search`() {
        val speech = FakeSpeech()
        tapMic(speech)
        speech.finish(Heard(listOf("camera")))
        compose.onNode(hasSetTextAction()).assertTextContains("camera")
        compose.onNodeWithText("Maps").assertDoesNotExist()
        assertEquals(emptyList<String>(), phone.log)
    }

    @Test fun `online speech is not used until the user agrees, and the answer is kept`() {
        val speech = FakeSpeech()
        tapMic(speech)
        speech.finish(Failed(SpeechProblem.OfflineNotReady))
        sees("Offline voice isn’t ready")
        assertFalse("listen online" in speech.log)
        tap("Allow online voice")
        assertTrue("listen online" in speech.log)
        assertTrue(StoredVoiceSettings(app).onlineAllowed)
    }

    @Test fun `after agreeing, online speech follows without asking`() {
        settings.onlineAllowed = true
        val speech = FakeSpeech(offlineAvailable = false)
        tapMic(speech)
        assertEquals(listOf("listen online"), speech.log)
    }

    @Test fun `offline speech can be downloaded instead`() {
        val speech = FakeSpeech()
        tapMic(speech)
        speech.finish(Failed(SpeechProblem.OfflineNotReady))
        tap("Get offline voice")
        sees("Offline voice requested")
        assertFalse(settings.onlineAllowed)
        assertTrue("download" in speech.log)
    }

    @Test fun `online speech is not offered on a phone without it`() {
        val speech = FakeSpeech(onlineAvailable = false)
        tapMic(speech)
        speech.finish(Failed(SpeechProblem.OfflineNotReady))
        sees("Get offline voice")
        compose.onNodeWithText("Allow online voice").assertDoesNotExist()
    }

    @Test fun `silence offers another try`() {
        val speech = FakeSpeech()
        tapMic(speech)
        speech.finish(Failed(SpeechProblem.NothingHeard))
        sees("I didn’t catch that")
        tap("Try again")
        sees("Listening…")
    }

    @Test fun `cancel and the home button both stop the microphone`() {
        val speech = FakeSpeech()
        tapMic(speech)
        tap("Cancel")
        assertEquals(listOf("listen offline", "stopped"), speech.log)
        compose.onNodeWithContentDescription("Speak a command").performClick()
        sees("Listening…")
        homePresses.intValue++
        compose.onNodeWithText("Listening…").assertDoesNotExist()
        assertEquals(listOf("listen offline", "stopped", "listen offline", "stopped"), speech.log)
    }

    @Test fun `without the microphone it explains and does not listen`() {
        val speech = FakeSpeech()
        tapMic(speech, micAllowed = false)
        assertEquals(listOf<Any?>(Manifest.permission.RECORD_AUDIO), permissions.asked)
        sees("Microphone access is off")
        assertEquals(emptyList<String>(), speech.log)
    }

    @Test fun `a phone with no speech service says so`() {
        tapMic(FakeSpeech(offlineAvailable = false, onlineAvailable = false, canDownloadOffline = false))
        sees("Voice isn’t working right now")
    }
}
