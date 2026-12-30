package com.automateandroid.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.automateandroid.FakeClaude
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.phone.Reminder
import com.automateandroid.plan.millis
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h890dp")
class HomeScreenTest {
    @get:Rule val compose = createComposeRule()

    private val phone = FakePhone()
    private val homePresses = mutableIntStateOf(0)

    @Test fun `the settings say how to open it from any app`() {
        show()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Open from any app").performScrollTo().performClick()
        compose.onNodeWithText("Choose the assistant app").performClick()
        assertEquals(listOf("assistant settings"), phone.log)
    }

    private fun show() = compose.setContent { MaterialTheme { HomeScreen(phone, FakeSpeech(), FakeClaude(), homePresses.intValue) } }

    private fun showAllApps() {
        show()
        compose.onNodeWithContentDescription("All apps").performClick()
    }

    private val searchBox get() = compose.onNode(hasSetTextAction())

    @Test fun `tapping an app opens it`() {
        showAllApps()
        compose.onNodeWithText("Maps").performClick()
        assertEquals(listOf("open Maps"), phone.log)
    }

    @Test fun `holding an app opens its info page`() {
        showAllApps()
        compose.onNodeWithText("Maps").performTouchInput { longClick() }
        assertEquals(listOf("info Maps"), phone.log)
    }

    @Test fun `searching hides other apps and Go opens the first match`() {
        show()
        searchBox.performTextInput("cam")
        compose.onNodeWithText("Maps").assertDoesNotExist()
        searchBox.performImeAction()
        assertEquals(listOf("open Camera"), phone.log)
    }

    @Test fun `a search with no match says so`() {
        show()
        searchBox.performTextInput("zzz")
        compose.onNodeWithText("No app matches “zzz”").assertIsDisplayed()
    }

    @Test fun `the home button clears the search`() {
        show()
        searchBox.performTextInput("cam")
        homePresses.intValue++
        compose.onNodeWithText("Tap the sphere to talk", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Maps").assertIsDisplayed()
    }

    @Test fun `a newly installed app appears`() {
        showAllApps()
        phone.apps.value += app("Notes")
        compose.onNodeWithText("Notes").assertIsDisplayed()
    }

    @Test fun `the home app can be set and changed`() {
        show()
        compose.onNodeWithText("Make this your home screen").performClick()
        assertEquals(listOf("home settings"), phone.log)
    }

    @Test fun `once it is the home app the button offers a way back`() {
        phone.home = true
        show()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Change home app").performScrollTo().performClick()
        assertEquals(listOf("home settings"), phone.log)
    }

    @Test fun `the home button leaves the app list`() {
        showAllApps()
        homePresses.intValue++
        compose.onNodeWithContentDescription("All apps").assertIsDisplayed()
    }

    @Test fun `the apps opened most are on the home screen`() {
        phone.apps.value = listOf("Bank", "Camera", "Maps", "Notes", "Phone", "Zoom").map(::app)
        show()
        compose.onNodeWithContentDescription("Zoom").assertDoesNotExist()
        compose.onNodeWithContentDescription("All apps").performClick()
        compose.onNodeWithText("Zoom").performClick()
        compose.onNodeWithContentDescription("Zoom").performClick()
        assertEquals(listOf("open Zoom", "open Zoom"), phone.log)
    }

    @Test fun `the home screen shows what comes next today`() {
        phone.reminders += Reminder(1, "Already over", System.currentTimeMillis() - 60_000)
        phone.reminders += Reminder(2, "Call Ravi", LocalDate.now().atTime(23, 59, 59).millis())
        show()
        compose.onNodeWithText("Call Ravi", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Already over", substring = true).assertDoesNotExist()
    }
}
