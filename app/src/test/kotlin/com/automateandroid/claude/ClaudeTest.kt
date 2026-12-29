package com.automateandroid.claude

import android.Manifest.permission.READ_CONTACTS
import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.automateandroid.brain.Answer
import com.automateandroid.brain.BrainProblem
import com.automateandroid.brain.Call
import com.automateandroid.brain.ClaudeModel
import com.automateandroid.brain.OpenApp
import com.automateandroid.home.HomeScreen
import com.automateandroid.home.app
import com.automateandroid.phone.PhoneEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ClaudeTest {
    @get:Rule val compose = createComposeRule()

    private val phone = FakePhone(listOf(PhoneEntry("Ravi", "222")))
    private val claude = FakeClaude(key = "sk-ant-old")

    private fun show() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(READ_CONTACTS)
        compose.setContent { MaterialTheme { HomeScreen(phone, FakeSpeech(), claude, 0) } }
    }

    private fun type(command: String, go: Boolean = true) {
        compose.onNode(hasSetTextAction()).performTextInput(command)
        if (go) compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun sees(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    @Test fun `loose wording goes to Claude and still needs a yes`() {
        claude.answer = Answer.Understood(Call("Ravi"))
        show()
        type("get Ravi on the line")
        assertEquals(listOf("get Ravi on the line"), claude.sent)
        sees("Call Ravi?")
        assertTrue(phone.log.isEmpty())
    }

    @Test fun `typing alone sends nothing`() {
        show()
        type("get Ravi on the line", go = false)
        assertTrue(claude.sent.isEmpty())
        tap("Ask Claude")
        assertEquals(1, claude.sent.size)
    }

    @Test fun `commands the phone knows never go online`() {
        show()
        type("call Ravi")
        tap("Cancel")
        type("cam")
        assertTrue(claude.sent.isEmpty())
    }

    @Test fun `an OTP is stopped before it goes online`() {
        show()
        type("let Ravi know the OTP is 4829")
        sees("Stopped before going online")
        assertTrue(claude.sent.isEmpty())
    }

    @Test fun `Claude cannot open a blocked app`() {
        phone.apps.value += app("HDFC Bank")
        claude.answer = Answer.Understood(OpenApp("HDFC Bank"))
        show()
        type("show me the money")
        sees("HDFC Bank is on your blocked list")
        assertTrue(phone.log.isEmpty())
    }

    @Test fun `a name that is not a contact can be passed on to Claude`() {
        claude.answer = Answer.Understood(Call("Ravi"))
        show()
        type("call my friend Ravi please now")
        assertTrue(claude.sent.isEmpty())
        tap("Ask Claude")
        assertEquals(listOf("call my friend Ravi please now"), claude.sent)
        sees("Call Ravi?")
    }

    @Test fun `Claude is not asked again about its own answer`() {
        claude.answer = Answer.Understood(Call("Zoe"))
        show()
        type("get Zoe on the line")
        sees("No contact matches “Zoe”")
        compose.onNodeWithText("Ask Claude").assertDoesNotExist()
    }

    @Test fun `problems and questions are shown`() {
        claude.answer = Answer.NotUnderstood("Who should I call?")
        show()
        type("get them on the line")
        sees("Who should I call?")
        tap("Close")
        claude.answer = Answer.Failed(BrainProblem.NoInternet)
        tap("Ask Claude")
        sees("Claude needs the internet")
    }

    @Test fun `without a key nothing is sent and the key can be added`() {
        claude.key = null
        show()
        type("get Ravi on the line")
        assertTrue(claude.sent.isEmpty())
        tap("Set up Claude")
        val box = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        box.performTextInput("hello")
        tap("Save key")
        sees("That doesn’t look like a Claude API key. It starts with “sk-ant-”.")
        assertNull(claude.key)
    }

    @Test fun `a refused key is not saved, and a working one is`() {
        claude.key = null
        claude.keyProblem = BrainProblem.KeyRefused
        show()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Claude").performScrollTo()
        tap("Claude")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput(" sk-ant-new ")
        tap("Save key")
        sees("Claude refused the API key")
        assertNull(claude.key)
        claude.keyProblem = null
        // The keyboard's Done key saves as well.
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performImeAction()
        compose.waitForIdle()
        sees("The key works and is saved.")
        assertEquals("sk-ant-new", claude.key)
    }

    @Test fun `the model can be changed and the key removed`() {
        show()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Claude").performScrollTo()
        tap("Claude")
        compose.onNodeWithText("Claude Opus 5.6").assertIsSelected()
        compose.onNodeWithText("Claude Haiku 5.5").performScrollTo()
        tap("Claude Haiku 5.5")
        assertEquals(ClaudeModel.Haiku, claude.model)
        compose.onNodeWithText("Remove key").performScrollTo()
        tap("Remove key")
        assertNull(claude.key)
    }
}
