package com.automateandroid.home

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.PhoneControl
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeScreenTest {
    @get:Rule val compose = createComposeRule()

    private val phone = FakePhone()
    private val homePresses = mutableIntStateOf(0)

    private fun show() = compose.setContent { MaterialTheme { HomeScreen(phone, homePresses.intValue) } }

    private val searchBox get() = compose.onNode(hasSetTextAction())

    @Test fun `tapping an app opens it`() {
        show()
        compose.onNodeWithText("Maps").performClick()
        assertEquals(listOf("open Maps"), phone.log)
    }

    @Test fun `holding an app opens its info page`() {
        show()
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
        compose.onNodeWithText("Maps").assertIsDisplayed()
    }

    @Test fun `a newly installed app appears`() {
        show()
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
        compose.onNodeWithText("Change home app").performClick()
        assertEquals(listOf("home settings"), phone.log)
    }
}

private class FakePhone : PhoneControl {
    val apps = MutableStateFlow(listOf(app("Camera"), app("Maps")))
    val log = mutableListOf<String>()
    var home = false

    override fun installedApps() = apps
    override fun icon(app: InstalledApp) = ColorDrawable(Color.RED)
    override fun open(app: InstalledApp) = log.add("open ${app.label}")
    override fun openAppInfo(app: InstalledApp) = log.add("info ${app.label}")
    override fun isDefaultHome() = home
    override fun openHomeAppSettings() = log.add("home settings")
}
