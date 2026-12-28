package com.automateandroid.call

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakePhone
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

    /** Answers permission requests in place of the user. */
    private val answers = object : ActivityResultRegistryOwner {
        val asked = mutableListOf<Any?>()
        var allow = false
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                asked += input
                dispatchResult(requestCode, allow)
            }
        }
    }

    private fun type(command: String, vararg granted: String) {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(*granted)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides answers) {
                MaterialTheme { HomeScreen(phone, homePresses.intValue) }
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
        assertEquals(listOf<Any?>(Manifest.permission.CALL_PHONE), answers.asked)
        assertEquals(listOf("call 111 111"), phone.log)
    }

    @Test fun `the home button closes the card`() {
        type("call priya", *both)
        homePresses.intValue++
        compose.onNodeWithText("Call Priya?").assertDoesNotExist()
        assertEquals(emptyList<String>(), phone.log)
    }
}
