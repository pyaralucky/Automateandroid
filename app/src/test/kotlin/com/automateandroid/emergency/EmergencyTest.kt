package com.automateandroid.emergency

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakePermissions
import com.automateandroid.FakePhone
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.Whereabouts
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class EmergencyTest {
    @get:Rule val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = FakePhone()
    private val permissions = FakePermissions()
    private val family = listOf("Wife", "Mother", "Sister", "Father", "Boss").mapIndexed { place, name -> PhoneEntry(name, "90000 0000$place") }

    private fun show(people: List<PhoneEntry> = family) = compose.setContent {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissions) {
            MaterialTheme { EmergencyScreen(phone, people) {} }
        }
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun allowLocation() = shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

    @Test fun `opening it calls nobody, and 112 is only filled in`() {
        show()
        assertEquals(emptyList<String>(), phone.log)
        tap("Call 112")
        tap("Call Mother")
        assertEquals(listOf("dial 112", "call 90000 00001"), phone.log)
        compose.onNodeWithText("Call Boss").assertDoesNotExist()
    }

    @Test fun `the text has the place and goes to the first four`() {
        allowLocation()
        phone.place = Whereabouts(18.52043, 73.85674, 20f, System.currentTimeMillis())
        show()
        tap("Text my location")
        assertEquals(
            listOf("messages app 9000000000;9000000001;9000000002;9000000003: I need help. Please call me. I am here: https://maps.google.com/?q=18.52043,73.85674"),
            phone.log,
        )
    }

    @Test fun `without a place the text is still written`() {
        show(emptyList())
        tap("Text my location")
        assertEquals(1, permissions.asked.size)
        assertEquals(listOf("messages app : I need help. Please call me."), phone.log)
    }

    @Test fun `an old place says how old it is`() {
        val text = helpText(app, Whereabouts(-1.5, 2.0, 20f, 0), now = 25 * 60_000)
        assertEquals("I need help. Please call me. 25 min ago I was here: https://maps.google.com/?q=-1.50000,2.00000", text)
    }
}
