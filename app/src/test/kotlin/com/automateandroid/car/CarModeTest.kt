package com.automateandroid.car

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakeClaude
import com.automateandroid.FakePermissions
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.action.Places
import com.automateandroid.home.HomeScreen
import com.automateandroid.phone.PairedDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h890dp")
class CarModeTest {
    @get:Rule val compose = createComposeRule()

    private val phone = FakePhone()
    private var homePresses by mutableIntStateOf(0)
    private var carRequests by mutableIntStateOf(0)

    private fun show() = compose.setContent {
        MaterialTheme { HomeScreen(phone, FakeSpeech(), FakeClaude(), homePresses, carRequests = carRequests) }
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    @Test fun `the notification opens large buttons that stay when home is pressed`() {
        Places(ApplicationProvider.getApplicationContext()).save("Home - 12 MG Road, Pune")
        show()
        compose.onNodeWithText("Leave car mode").assertDoesNotExist()
        carRequests++
        compose.waitForIdle()
        tap("Directions to Home")
        homePresses++
        compose.waitForIdle()
        tap("Play music")
        tap("Next song")
        assertEquals(listOf("navigate 12 MG Road, Pune", "music Play", "music Next"), phone.log)
        tap("Leave car mode")
        compose.onNodeWithText("Leave car mode").assertDoesNotExist()
    }

    @Test fun `it also opens by a command`() {
        show()
        compose.onNode(hasSetTextAction()).performTextInput("start car mode")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
        compose.onNodeWithText("Talk").assertExists()
    }

    @Test fun `the user picks the car from the paired devices`() {
        phone.paired = listOf(PairedDevice("Headphones", "1"), PairedDevice("Swift", "2"))
        compose.setContent { MaterialTheme { CarCard(phone, {}, {}) } }
        compose.onNodeWithText("Swift").performScrollTo().performClick()
        assertEquals("Swift", phone.car()?.device?.name)
        compose.onNodeWithText("Swift").assertIsSelected()
        compose.onNodeWithText("Jarvis hasn’t noticed this car yet").assertExists()
        compose.onNodeWithText("None").performScrollTo().performClick()
        assertNull(phone.car())
    }

    @Test fun `without the permission it asks, and says where to allow it`() {
        val permissions = FakePermissions(allow = false)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissions) { MaterialTheme { CarCard(phone, {}, {}) } }
        }
        compose.onNodeWithText("Which one is your car?").assertDoesNotExist()
        compose.onNodeWithText("Let Jarvis notice your car").performScrollTo().performClick()
        assertEquals(1, permissions.asked.size)
        compose.onNodeWithText("Open settings").assertExists()
    }
}
