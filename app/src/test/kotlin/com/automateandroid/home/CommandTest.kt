package com.automateandroid.home

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakeClaude
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.action.Places
import com.automateandroid.action.Playlists
import com.automateandroid.note.Notes
import com.automateandroid.phone.Screenshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h890dp")
class CommandTest {
    @get:Rule val compose = createComposeRule()

    private val phone = FakePhone().apply {
        apps.value = listOf("Camera", "HDFC Bank", "Maps", "WhatsApp", "WhatsApp Business", "YouTube").map(::app)
    }

    private fun show() = compose.setContent { MaterialTheme { HomeScreen(phone, FakeSpeech(), FakeClaude(), 0) } }

    private fun type(command: String) {
        compose.onNode(hasSetTextAction()).performTextInput(command)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
    }

    private fun did(vararg actions: String) = assertEquals(actions.toList(), phone.log)

    @Test fun `open starts the app at once`() {
        show()
        type("open you tube")
        type("open WhatsApp")
        type("open Google Maps")
        did("open YouTube", "open WhatsApp", "open Maps")
    }

    @Test fun `open with several matches shows them to pick from`() {
        show()
        type("open whats")
        did()
        compose.onNodeWithText("Camera").assertDoesNotExist()
        compose.onNodeWithText("WhatsApp Business").performClick()
        did("open WhatsApp Business")
    }

    @Test fun `quick controls`() {
        show()
        type("timer for 10 minutes")
        type("torch on")
        type("next song")
        type("turn on wifi")
        did("timer 600", "torch true", "music Next", "page Wifi")
        type("volume up")
        assertEquals(55, phone.volume)
        type("brightness to 0")
        assertEquals("still readable", 5, phone.brightness)
    }

    @Test fun `a screenshot is shown and can be shared`() {
        phone.screenshot = Screenshot.Saved(Uri.parse("content://pictures/1"), Bitmap.createBitmap(9, 20, Bitmap.Config.ARGB_8888))
        show()
        type("take a screenshot")
        compose.onNodeWithText("Screenshot saved in your gallery").assertIsDisplayed()
        compose.onNodeWithText("Share").performClick()
        did("share content://pictures/1")
    }

    @Test fun `screenshots need Jarvis to be the assistant`() {
        phone.screenshot = Screenshot.NotAssistant
        show()
        type("take a screenshot")
        compose.onNodeWithText("Choose the assistant app").assertExists()
        did()
    }

    @Test fun `without timers in the clock app it becomes a reminder`() {
        phone.hasTimers = false
        show()
        type("timer for 10 minutes")
        assertEquals("Timer finished", phone.reminders.single().text)
    }

    @Test fun `brightness asks for its permission first`() {
        phone.brightnessAllowed = false
        show()
        type("brightness to 80")
        assertEquals(40, phone.brightness)
        compose.onNodeWithText("Open settings").performClick()
        did("brightness permission")
    }

    @Test fun `play finds the app that was named`() {
        phone.apps.value += app("Play Store")
        show()
        type("play Arijit Singh")
        type("play Kesariya on you tube")
        type("play Kesariya on Spotify")
        did("play Arijit Singh in null", "play Kesariya in ${app("YouTube").packageName}")
        type("play store")
        assertEquals("open Play Store", phone.log.last())
    }

    @Test fun `music plays in Spotify unless another app is named`() {
        phone.apps.value += app("Spotify").copy(packageName = "com.spotify.music")
        show()
        type("play Arijit Singh")
        type("play Kesariya on YouTube")
        did("play Arijit Singh in com.spotify.music", "play Kesariya in test.YouTube")
    }

    @Test fun `a saved place is looked up by its short name`() {
        Places(ApplicationProvider.getApplicationContext()).save("Home - 12 MG Road, Pune")
        show()
        type("take me home")
        type("navigate to Pune Station")
        did("navigate 12 MG Road, Pune", "navigate Pune Station")
    }

    @Test fun `a saved playlist is opened by its short name`() {
        val link = "https://open.spotify.com/playlist/abc?si=1"
        val playlists = Playlists(ApplicationProvider.getApplicationContext())
        assertEquals(listOf("Evening - https://example.com/x", link), playlists.save("Evening - https://example.com/x\n$link"))
        playlists.save("Morning songs - $link\nFocus: Weightless Marconi Union")
        show()
        type("play my morning songs")
        type("play focus playlist")
        type("play Kesariya")
        did("link $link", "play Weightless Marconi Union in null", "play Kesariya in null")
    }

    @Test fun `a note is kept and found again`() {
        show()
        type("remember my car is in B2")
        type("where is my car?")
        compose.onNodeWithText("my car is in B2").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        type("forget my car")
        assertEquals("", Notes(ApplicationProvider.getApplicationContext()).text)
        did()
    }

    @Test fun `emergency opens its screen and does nothing else`() {
        show()
        type("emergency")
        compose.onNodeWithText("Call 112").assertIsDisplayed()
        did()
    }

    @Test fun `an unknown app says so`() {
        show()
        type("open zzz")
        compose.onNodeWithText("No app matches “zzz”").assertIsDisplayed()
        did()
    }

    @Test fun `a bank app is not opened by a command, but its icon works`() {
        show()
        type("open hdfc bank")
        compose.onNodeWithText("HDFC Bank is on your blocked list").assertIsDisplayed()
        did()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithContentDescription("All apps").performClick()
        compose.onNodeWithText("HDFC Bank").performClick()
        did("open HDFC Bank")
    }

    @Test fun `the blocked list can be changed and is remembered`() {
        show()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Blocked apps").performScrollTo().performClick()
        val bank = compose.onNode(isToggleable() and hasText("HDFC Bank"))
        val camera = compose.onNode(isToggleable() and hasText("Camera"))
        bank.assertIsOn().performClick().assertIsOff()
        camera.assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText("Close").performClick()
        type("open hdfc bank")
        type("open camera")
        did("open HDFC Bank")
        val again = BlockedApps(RuntimeEnvironment.getApplication())
        assertTrue(app("Camera") in again)
        assertFalse(app("HDFC Bank") in again)
    }

    @Test fun `ordinary apps are not blocked by default`() {
        val blocked = BlockedApps(RuntimeEnvironment.getApplication())
        for (name in listOf("Google Pay", "PhonePe", "Paytm", "BHIM", "YONO SBI", "CRED", "Authenticator")) assertTrue(name, app(name) in blocked)
        for (name in listOf("Maps", "Spotify", "Display", "Player", "Incredible", "Gmail")) assertFalse(name, app(name) in blocked)
    }

    @Test fun `alarms and directions`() {
        show()
        type("alarm at 6:30 am")
        type("navigate to MG Road, Pune")
        did("alarm 6:30", "navigate MG Road, Pune")
    }

    @Test fun `an app that sounds alike is shown but not opened`() {
        show()
        type("open kamera")
        did()
        compose.onNodeWithText("YouTube").assertDoesNotExist()
        compose.onAllNodesWithText("Camera").onFirst().performClick()
        did("open Camera")
    }
}
