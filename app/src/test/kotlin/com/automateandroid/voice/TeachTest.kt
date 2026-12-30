package com.automateandroid.voice

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakePermissions
import com.automateandroid.FakeClaude
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.home.HomeScreen
import com.automateandroid.home.app
import com.automateandroid.brain.Lesson
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SpeechEvent.Heard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Teaching Jarvis how the phone hears the user. */
@RunWith(RobolectricTestRunner::class)
class TeachTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val phone = FakePhone(listOf(PhoneEntry("Priya", "111"), PhoneEntry("Ravi", "222")))
    private val speech = FakeSpeech()
    private val lessons = Lessons(context)

    @Before fun open() {
        StoredVoiceSettings(context).speakReplies = false
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.RECORD_AUDIO)
    }

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides FakePermissions()) {
                MaterialTheme { HomeScreen(phone, speech, FakeClaude(), homePresses = 0) }
            }
        }
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun openSetting(text: String) {
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun command(vararg heard: String) {
        compose.onNodeWithContentDescription("Speak a command").performClick()
        compose.waitForIdle()
        speech.finish(Heard(heard.toList()))
        compose.waitForIdle()
    }

    private fun sees(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun saved() = Lessons(context).all

    @Test fun `a practice sentence that is heard wrongly is remembered on request`() {
        show()
        openSetting("Teach Jarvis my voice")
        sees("Say “Open Camera”")
        tap("Speak")
        speech.finish(Heard(listOf("open gamma rays")))
        sees("Heard: open gamma rays")
        assertEquals(emptyList<Lesson>(), saved())
        tap("Remember this")
        sees("Jarvis will remember this ✓")
        assertEquals(listOf(Lesson("open gamma rays", "Open Camera")), saved())
        tap("Next sentence")
        sees("Say “Open Maps”")
        assertEquals(emptyList<String>(), phone.log)
    }

    @Test fun `a sentence that is heard well needs no lesson`() {
        show()
        openSetting("Teach Jarvis my voice")
        tap("Speak")
        speech.finish(Heard(listOf("open camera")))
        sees("Jarvis understands this ✓")
        compose.onNodeWithText("Remember this").assertDoesNotExist()
    }

    @Test fun `the user can practise a sentence of their own`() {
        show()
        openSetting("Teach Jarvis my voice")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("Call Priya")
        tap("Speak")
        speech.finish(Heard(listOf("call free ya")))
        compose.waitForIdle()
        tap("Remember this")
        assertEquals(listOf(Lesson("call free ya", "Call Priya")), saved())
    }

    @Test fun `a taught sentence still needs the user to confirm the call`() {
        lessons.add("cold free ya", "call Priya")
        show()
        command("cold free ya")
        sees("Call Priya?")
        assertEquals(emptyList<String>(), phone.log)
        tap("Call")
        assertEquals(listOf("call 111"), phone.log)
    }

    @Test fun `a wrong command is put right from the recent commands`() {
        show()
        command("call free ya", "call freya")
        tap("Cancel")
        openSetting("Recent commands")
        tap("Heard wrongly? Teach Jarvis")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("call Priya")
        tap("Remember this")
        assertEquals(listOf(Lesson("call free ya", "call Priya")), saved())
    }

    @Test fun `picking the person who was meant teaches the name`() {
        show()
        command("call Prria")
        tap("Priya")
        sees("Call Priya?")
        assertEquals(listOf(Lesson("Prria", "Priya")), saved())
    }

    @Test fun `secrets and answers are not kept, and a wrong lesson is put right`() {
        assertFalse(lessons.add("my pass word is tiger", "my password is tiger"))
        assertFalse(lessons.add("es", "yes"))
        assertTrue(lessons.add("call pria", "call Riya"))
        assertTrue(lessons.add("call Riya", "call Priya"))
        assertEquals(listOf(Lesson("call pria", "call Priya"), Lesson("call Riya", "call Priya")), saved())
    }

    @Test fun `an app heard with other vowels opens`() {
        phone.apps.value += app("Blinkit")
        show()
        command("open blanket")
        assertEquals(listOf("open Blinkit"), phone.log)
    }

    @Test fun `an app name heard with other vowels is found when said alone`() {
        phone.apps.value += app("Blinkit")
        show()
        command("blanket")
        compose.onNode(hasSetTextAction()).assertTextContains("Blinkit")
    }

    @Test fun `two apps that sound alike are asked about once`() {
        phone.apps.value += listOf(app("Claude"), app("Cloud"))
        show()
        command("open cloud")
        sees("Which app did you mean?")
        assertEquals(emptyList<String>(), phone.log)
        compose.onNode(hasText("Claude") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        command("open cloud")
        assertEquals(listOf("open Claude", "open Claude"), phone.log)
    }

    @Test fun `an app that sounds alike is offered next to several that match`() {
        phone.apps.value += listOf(app("Claude"), app("My Cloud"), app("Cloud Files"))
        show()
        command("open cloud")
        compose.onNode(hasText("Claude") and hasAnyAncestor(isDialog())).assertIsDisplayed()
    }

    @Test fun `names go to online speech only once the user agrees`() = assertFalse(StoredVoiceSettings(context).namesOnline)
}
