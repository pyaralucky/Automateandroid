package com.automateandroid.voice

import android.Manifest
import android.app.Application
import android.content.Intent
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
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakePermissions
import com.automateandroid.FakeClaude
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.home.HomeScreen
import com.automateandroid.home.RecentCommands
import com.automateandroid.phone.OfflineStatus
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SpeechEvent.Failed
import com.automateandroid.phone.SpeechEvent.Heard
import com.automateandroid.phone.SpeechEvent.Partial
import com.automateandroid.phone.SpeechProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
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
    private val listenRequests = mutableIntStateOf(0)
    private val settings = StoredVoiceSettings(app)

    /** Spoken replies have their own tests. */
    @Before fun silent() {
        settings.speakReplies = false
    }

    private fun tapMic(speech: FakeSpeech, micAllowed: Boolean = true) {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        if (micAllowed) shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissions) {
                MaterialTheme { HomeScreen(phone, speech, FakeClaude(), homePresses.intValue, listenRequests.intValue) }
            }
        }
        compose.onNodeWithContentDescription("Speak a command").performClick()
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    /** The chosen language is tried first, then the phone's own. */
    private fun offlineNotReady(speech: FakeSpeech) = repeat(2) {
        speech.finish(Failed(SpeechProblem.OfflineNotReady))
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
        offlineNotReady(speech)
        sees("Offline voice isn’t ready")
        assertFalse("listen online" in speech.log)
        tap("Allow online voice")
        assertTrue("listen online" in speech.log)
        assertEquals(OnlineVoice.IfNeeded, StoredVoiceSettings(app).online)
    }

    @Test fun `after agreeing, online speech follows without asking`() {
        settings.online = OnlineVoice.IfNeeded
        val speech = FakeSpeech(offlineAvailable = false)
        tapMic(speech)
        assertEquals(listOf("listen online"), speech.log)
    }

    @Test fun `offline speech can be downloaded instead`() {
        val speech = FakeSpeech()
        tapMic(speech)
        offlineNotReady(speech)
        tap("Get offline voice")
        sees("Offline voice requested")
        assertEquals(OnlineVoice.Never, settings.online)
        assertTrue("download" in speech.log)
    }

    @Test fun `online speech is not offered on a phone without it`() {
        val speech = FakeSpeech(onlineAvailable = false)
        tapMic(speech)
        offlineNotReady(speech)
        sees("Get offline voice")
        compose.onNodeWithText("Allow online voice").assertDoesNotExist()
    }

    @Test fun `silence listens once more, then offers another try`() {
        val speech = FakeSpeech()
        tapMic(speech)
        speech.finish(Failed(SpeechProblem.NothingHeard))
        sees("I didn’t catch that. Please say it again.")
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

    @Test fun `the assistant shortcut listens again, also while a card is open`() {
        val speech = FakeSpeech()
        tapMic(speech)
        speech.finish(Heard(listOf("call Priya")))
        sees("Call Priya?")
        homePresses.intValue++
        listenRequests.intValue++
        sees("Listening…")
        compose.onNodeWithText("Call Priya?").assertDoesNotExist()
        assertEquals(listOf("listen offline", "stopped", "listen offline"), speech.log)
        assertEquals(emptyList<String>(), phone.log)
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

    @Test fun `it listens in Indian English, then in the phone's language if that is missing`() {
        val speech = FakeSpeech()
        tapMic(speech)
        assertEquals(listOf("en-IN"), speech.languages)
        speech.finish(Failed(SpeechProblem.OfflineNotReady))
        sees("Your chosen language isn’t downloaded, so Jarvis is using the phone’s language.")
        assertEquals(listOf("en-IN", "en-US"), speech.languages)
        speech.finish(Heard(listOf("call Priya")))
        sees("Call Priya?")
        assertFalse("listen online" in speech.log)
    }

    @Test fun `words seen while listening are used when the service then says it heard nothing`() {
        val speech = FakeSpeech()
        tapMic(speech)
        speech.say(Partial("call Priya"))
        speech.finish(Failed(SpeechProblem.NothingHeard))
        sees("Call Priya?")
        assertEquals(emptyList<String>(), phone.log)
    }

    @Test fun `online voice first falls back to offline without internet`() {
        settings.online = OnlineVoice.First
        val speech = FakeSpeech()
        tapMic(speech)
        assertEquals(listOf("listen online"), speech.log)
        speech.finish(Failed(SpeechProblem.NoConnection))
        sees("No internet, so this is offline voice. Please say it again.")
        assertEquals(listOf("listen online", "stopped", "listen offline"), speech.log)
    }

    @Test fun `a busy microphone does not go online`() {
        settings.online = OnlineVoice.IfNeeded
        val speech = FakeSpeech()
        tapMic(speech)
        speech.finish(Failed(SpeechProblem.Unavailable))
        sees("Voice isn’t working right now")
        assertFalse("listen online" in speech.log)
    }

    @Test fun `voice settings are kept and used`() {
        val speech = FakeSpeech()
        tapMic(speech)
        tap("Cancel")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Voice").performScrollTo()
        tap("Voice")
        compose.onNodeWithText("American English").performScrollTo()
        tap("American English")
        compose.onNodeWithText("Get offline voice").performScrollTo()
        tap("Get offline voice")
        assertEquals("en-US", speech.languages.last())
        compose.onNodeWithText("Use it first (often more accurate)").performScrollTo()
        tap("Use it first (often more accurate)")
        tap("Close")
        compose.onNodeWithContentDescription("Speak a command").performClick()
        compose.waitForIdle()
        assertEquals("listen online", speech.log.last())
        assertEquals(VoiceLanguage.AmericanEnglish, StoredVoiceSettings(app).language)
    }

    @Test fun `permission to go online from an older version is kept`() {
        app.getSharedPreferences("voice", 0).edit().putBoolean("online_allowed", true).commit()
        assertEquals(OnlineVoice.IfNeeded, settings.online)
    }

    @Test fun `voice settings say whether offline voice is ready`() {
        val speech = FakeSpeech()
        speech.statuses["en-IN"] = OfflineStatus.Ready
        tapMic(speech)
        tap("Cancel")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Voice").performScrollTo()
        tap("Voice")
        compose.onNodeWithText("Offline voice: ready ✓").performScrollTo()
        sees("Offline voice: ready ✓")
        compose.onNodeWithText("Get offline voice").assertDoesNotExist()
        compose.onNodeWithText("American English").performScrollTo()
        tap("American English")
        compose.onNodeWithText("Offline voice: not downloaded").performScrollTo()
        sees("Offline voice: not downloaded")
        speech.statuses["en-US"] = OfflineStatus.Ready
        compose.mainClock.advanceTimeBy(6_000)
        compose.onNodeWithText("Offline voice: ready ✓").performScrollTo()
        sees("Offline voice: ready ✓")
    }

    @Test fun `recent commands show what was heard, and can be shared and cleared`() {
        val speech = FakeSpeech()
        tapMic(speech)
        speech.finish(Heard(listOf("call Rabi", "call Ravi")))
        tap("Cancel")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Recent commands").performScrollTo()
        tap("Recent commands")
        val entry = "Heard: call Rabi\nOr: call Ravi\nJarvis: Call Rabi"
        sees(entry)
        tap("Share")
        val chooser = shadowOf(app).nextStartedActivity
        val sent = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertTrue(entry in sent.getStringExtra(Intent.EXTRA_TEXT)!!)
        assertEquals(1, RecentCommands(app).all.size)
        tap("Clear list")
        sees("Nothing yet. Speak or type a command first.")
        assertEquals(emptyList<Any>(), RecentCommands(app).all)
    }
}
