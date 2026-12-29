package com.automateandroid.home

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
import androidx.compose.ui.test.performTextInput
import com.automateandroid.FakeClaude
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment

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
        compose.onNodeWithText("Blocked apps").performClick()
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
