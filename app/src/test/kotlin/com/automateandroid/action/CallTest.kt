package com.automateandroid.action

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakePermissions
import com.automateandroid.FakeClaude
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.home.HomeScreen
import com.automateandroid.phone.PhoneEntry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Drives the whole home screen, from the typed words to the call. */
@RunWith(RobolectricTestRunner::class)
class CallTest {
    @get:Rule val compose = createComposeRule()

    private val phone = FakePhone(
        listOf(
            PhoneEntry("Priya", "111 111", "Mobile"),
            PhoneEntry("Ravi Kumar", "222 222", "Mobile"),
            PhoneEntry("Ravi Shah", "333 333", "Work"),
            PhoneEntry("Office", "444 444", "Work"),
            PhoneEntry("Office", "555 555", "Mobile"),
        ),
    )
    private val homePresses = mutableIntStateOf(0)

    private val answers = FakePermissions()

    private fun type(command: String, vararg granted: String, family: String = "") {
        People(ApplicationProvider.getApplicationContext()).save(family)
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(*granted)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides answers) {
                MaterialTheme { HomeScreen(phone, FakeSpeech(), FakeClaude(), homePresses.intValue) }
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput(command)
        compose.onNode(hasSetTextAction()).performImeAction()
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun sees(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private val both = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)

    @Test fun `one match is confirmed before the call`() {
        type("call priya", *both)
        sees("Call Priya?")
        sees("111 111 · Mobile")
        assertEquals(emptyList<String>(), phone.log)
        tap("Call")
        assertEquals(listOf("call 111 111"), phone.log)
    }

    @Test fun `cancel makes no call`() {
        type("call priya", *both)
        tap("Cancel")
        compose.onNodeWithText("Call Priya?").assertDoesNotExist()
        assertEquals(emptyList<String>(), phone.log)
    }

    @Test fun `two matching contacts are offered, then confirmed`() {
        type("call ravi", *both)
        sees("Which “ravi”?")
        tap("Ravi Shah")
        sees("Call Ravi Shah?")
        assertEquals(emptyList<String>(), phone.log)
        tap("Call")
        assertEquals(listOf("call 333 333"), phone.log)
    }

    @Test fun `one contact with two numbers is offered both`() {
        type("call office", *both)
        tap("555 555 · Mobile")
        tap("Call")
        assertEquals(listOf("call 555 555"), phone.log)
    }

    @Test fun `an unknown name says so`() {
        type("call zed", *both)
        sees("No contact matches “zed”")
    }

    @Test fun `a typed number is confirmed and needs no contacts access`() {
        type("call 98765 43210", Manifest.permission.CALL_PHONE)
        sees("Call this number?")
        tap("Call")
        assertEquals(listOf("call 98765 43210"), phone.log)
        assertEquals(emptyList<Any?>(), answers.asked)
    }

    @Test fun `someone in the family list is confirmed, and needs no contacts access`() {
        type("call my wife", Manifest.permission.CALL_PHONE, family = "90000 00001 - My Wife\n90000 00002 - My Mother")
        sees("Call My Wife?")
        sees("90000 00001")
        assertEquals(emptyList<String>(), phone.log)
        tap("Call")
        assertEquals(listOf("call 90000 00001"), phone.log)
        assertEquals(emptyList<Any?>(), answers.asked)
    }

    @Test fun `two people saved the same way are both offered`() {
        type("call my sister", *both, family = "Sister - 90000 00001\nmy sister - 90000 00002")
        sees("Which “my sister”?")
    }

    @Test fun `my is not part of a contact's name`() {
        type("call my priya", *both)
        sees("Call Priya?")
    }

    @Test fun `contacts access is asked for once needed, and the command goes on`() {
        answers.allow = true
        type("call priya", Manifest.permission.CALL_PHONE)
        assertEquals(listOf<Any?>(Manifest.permission.READ_CONTACTS), answers.asked)
        sees("Call Priya?")
    }

    @Test fun `without contacts access it explains and offers settings`() {
        type("call priya", Manifest.permission.CALL_PHONE)
        sees("Contacts access is off")
        tap("Open settings")
        assertEquals(listOf("own info"), phone.log)
    }

    @Test fun `without phone access the number is still handed over, once`() {
        type("call priya", Manifest.permission.READ_CONTACTS)
        assertEquals(emptyList<Any?>(), answers.asked)
        tap("Call")
        assertEquals(listOf(Manifest.permission.CALL_PHONE), (answers.asked.single() as Array<*>).toList())
        assertEquals(listOf("call 111 111"), phone.log)
    }

    @Test fun `for a chosen SIM it also asks to see the SIMs, and calls even if refused`() {
        phone.callSim = 1
        type("call priya", *both)
        tap("Call")
        assertEquals(listOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE), (answers.asked.single() as Array<*>).toList())
        assertEquals(listOf("call 111 111"), phone.log)
    }

    @Test fun `the SIM is picked in its card`() {
        phone.callSim = 1
        compose.setContent { MaterialTheme { SimCard(phone) {} } }
        compose.onNodeWithText("SIM 1").assertIsSelected()
        tap("SIM 2")
        compose.onNodeWithText("SIM 2").assertIsSelected()
        assertEquals(2, phone.callSim)
    }

    @Test fun `the home button closes the card`() {
        type("call priya", *both)
        homePresses.intValue++
        compose.onNodeWithText("Call Priya?").assertDoesNotExist()
        assertEquals(emptyList<String>(), phone.log)
    }
}
