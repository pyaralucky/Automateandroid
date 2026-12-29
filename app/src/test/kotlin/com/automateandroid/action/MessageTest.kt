package com.automateandroid.action

import android.Manifest.permission.READ_CONTACTS
import android.Manifest.permission.SEND_SMS
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakePermissions
import com.automateandroid.FakeClaude
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.home.HomeScreen
import com.automateandroid.home.app
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.SmsResult
import com.automateandroid.phone.WhatsAppResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Drives the whole home screen, from the typed words to the message. */
@RunWith(RobolectricTestRunner::class)
class MessageTest {
    @get:Rule val compose = createComposeRule()

    private val phone = FakePhone(
        listOf(PhoneEntry("Priya", "111"), PhoneEntry("Ravi Kumar", "222"), PhoneEntry("Ravi Shah", "333")),
    )
    private val permissions = FakePermissions()

    private fun type(command: String, smsAllowed: Boolean = true) {
        val app = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        app.grantPermissions(READ_CONTACTS)
        if (smsAllowed) app.grantPermissions(SEND_SMS)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissions) {
                MaterialTheme { HomeScreen(phone, FakeSpeech(), FakeClaude(), 0) }
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput(command)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
    }

    private val messageBox get() = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun sees(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun did(vararg actions: String) = assertEquals(actions.toList(), phone.log)

    @Test fun `an SMS is shown in full and sent only after Send`() {
        type("text priya saying Running late, sorry!")
        sees("Send SMS to Priya?")
        sees("Running late, sorry!")
        did()
        tap("Send")
        did("sms 111: Running late, sorry!")
    }

    @Test fun `a message to someone in the family list needs no saying`() {
        People(ApplicationProvider.getApplicationContext()).save("9000000002 - My Mother")
        type("text my mom I'm late")
        sees("Send SMS to My Mother?")
        tap("Send")
        did("sms 9000000002: I'm late")
    }

    @Test fun `telling someone uses the ready message`() {
        People(ApplicationProvider.getApplicationContext()).save("My Wife - 9000000001")
        ReadyMessages(ApplicationProvider.getApplicationContext()).save("Leaving - I'm leaving now, home in 30 minutes")
        type("tell my wife that I'm leaving")
        did("whatsapp 9000000001: I'm leaving now, home in 30 minutes")
    }

    @Test fun `telling someone anything else keeps the words`() {
        type("tell priya to call me")
        did("whatsapp 111: call me")
    }

    @Test fun `a misheard name is offered with the message kept`() {
        type("tell Prya I'm late")
        tap("Priya")
        did("whatsapp 111: I'm late")
    }

    @Test fun `cancel sends nothing`() {
        type("text priya saying hi")
        tap("Cancel")
        did()
    }

    @Test fun `the message can be corrected first`() {
        type("text priya saying hu")
        messageBox.performTextReplacement("hi")
        tap("Send")
        did("sms 111: hi")
    }

    @Test fun `with no message, Send waits until one is written`() {
        type("text priya")
        compose.onNodeWithText("Send").assertIsNotEnabled()
        messageBox.performTextInput("hi")
        tap("Send")
        did("sms 111: hi")
    }

    @Test fun `two matches are offered and the message is kept`() {
        type("text ravi saying hi")
        tap("Ravi Shah")
        sees("Send SMS to Ravi Shah?")
        did()
        tap("Send")
        did("sms 333: hi")
    }

    @Test fun `without SMS access nothing is sent, and the messages app is offered`() {
        type("text priya saying hi", smsAllowed = false)
        tap("Send")
        assertEquals(listOf<Any?>(SEND_SMS), permissions.asked)
        sees("Jarvis isn’t allowed to send SMS")
        did()
        tap("Use messages app")
        did("messages app 111: hi")
    }

    @Test fun `allowing SMS sends the agreed message once`() {
        permissions.allow = true
        type("text priya saying hi", smsAllowed = false)
        tap("Send")
        did("sms 111: hi")
    }

    @Test fun `a refused SMS says so and is not sent again`() {
        phone.smsResult = SmsResult.Failed
        type("text priya saying hi")
        tap("Send")
        sees("The SMS was not sent")
        did("sms 111: hi")
    }

    @Test fun `a build that cannot send SMS opens the messages app instead`() {
        phone.canSendSms = false
        type("text ravi saying hi")
        did()
        tap("Ravi Shah")
        did("messages app 333: hi")
    }

    @Test fun `WhatsApp opens with the message`() {
        type("whatsapp priya saying hi")
        did("whatsapp 111: hi")
    }

    @Test fun `WhatsApp asks which contact first`() {
        type("whatsapp ravi saying hi")
        did()
        tap("Ravi Kumar")
        did("whatsapp 222: hi")
    }

    @Test fun `WhatsApp problems are explained`() {
        phone.whatsAppResult = WhatsAppResult.NumberNotComplete
        type("whatsapp priya saying hi")
        sees("WhatsApp can’t use this number")
    }

    @Test fun `an app whose name looks like a command still opens`() {
        phone.apps.value += app("WhatsApp Business")
        type("whatsapp bus")
        did("open WhatsApp Business")
    }

    @Test fun `a message without saying is split after the name`() {
        type("text Ravi Kumar I'm running late")
        sees("Send SMS to Ravi Kumar?")
        sees("I'm running late")
        did()
    }

    @Test fun `a word that only begins like a name is not taken for one`() {
        type("text pri something")
        sees("No contact matches “pri something”")
    }

    @Test fun `a name that sounds alike is offered but never used by itself`() {
        type("whatsapp preeya saying hi")
        sees("No “preeya”. Did you mean one of these?")
        did()
        tap("Priya")
        did("whatsapp 111: hi")
    }
}
