package com.automateandroid.daily

import android.Manifest
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.automateandroid.FakeClaude
import com.automateandroid.FakePermissions
import com.automateandroid.FakePhone
import com.automateandroid.FakeSpeech
import com.automateandroid.action.People
import com.automateandroid.brain.ListName
import com.automateandroid.brain.Period
import com.automateandroid.home.HomeScreen
import com.automateandroid.phone.MissedCall
import java.time.LocalDate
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
class DailyTest {
    @get:Rule val compose = createComposeRule()

    private val app = RuntimeEnvironment.getApplication()
    private val phone = FakePhone()
    private val permissions = FakePermissions(allow = true)

    private fun show() = compose.setContent {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissions) {
            MaterialTheme { HomeScreen(phone, FakeSpeech(), FakeClaude(), 0) }
        }
    }

    private fun type(command: String) {
        compose.onNode(hasSetTextAction()).performTextInput(command)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
    }

    private fun shopping() = Items(app, ListName.Shopping).all

    @Test fun `things are added, ticked and removed`() {
        show()
        type("add milk, eggs and bread to my shopping list")
        type("add Milk to my shopping list")
        type("take bread off my shopping list")
        assertEquals(listOf("milk", "eggs"), shopping())
        assertEquals(emptyList<String>(), Items(app, ListName.ToDo).all)
        type("shopping list")
        compose.onNodeWithText("milk").performClick()
        assertEquals("a tick alone removes nothing", 2, shopping().size)
        compose.onNodeWithText("Remove ticked").performClick()
        assertEquals(listOf("eggs"), shopping())
    }

    @Test fun `clearing waits for a tap`() {
        Items(app, ListName.Shopping).add(listOf("milk", "eggs"))
        show()
        type("clear my shopping list")
        assertEquals(2, shopping().size)
        compose.onNodeWithText("Remove ticked").performClick()
        assertEquals(emptyList<String>(), shopping())
    }

    @Test fun `secrets are not kept`() {
        assertFalse(Items(app, ListName.ToDo).add(listOf("change ATM pin 4829")))
        assertFalse(Expenses(app).add(Expense(LocalDate.now(), 100, "patient lunch")))
        assertTrue(Expenses(app).all.isEmpty())
    }

    @Test fun `spending is noted, added up and removed`() {
        show()
        type("I spent 250 on petrol")
        type("I spent 1,000.50 on groceries")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Expenses").performScrollTo().performClick()
        compose.onNodeWithText("₹1,250.50").assertIsDisplayed()
        compose.onNodeWithText("Today").performClick()
        compose.onNodeWithText("groceries").assertIsDisplayed()
        assertEquals(listOf(100_050L, 25_000L), Expenses(app).all.map { it.paise })
    }

    @Test fun `expenses are found by day and by word`() {
        val day = LocalDate.of(2026, 12, 30)
        val petrol = Expense(day, 25_000, "petrol for the car")
        val rent = Expense(day.minusMonths(1), 1_250_000, "rent")
        Expenses(app).run {
            add(rent)
            add(petrol)
            assertEquals(listOf(petrol), find(Period.ThisMonth, "", day))
            assertEquals(listOf(petrol), find(Period.Today, "petrol", day))
            assertEquals(listOf(rent), find(Period.LastMonth, "", day))
            remove(rent)
        }
        assertEquals(listOf(petrol), Expenses(app).all)
    }

    @Test fun `amounts are written the Indian way`() {
        assertEquals(listOf("₹5", "₹250", "₹1,250.05", "₹1,25,000", "₹1,00,00,000"), listOf(500L, 25_000, 125_005, 12_500_000, 1_000_000_000).map(::rupees))
    }

    @Test fun `the last missed caller is called only after a yes`() {
        People(app).save("My Wife - 90000 00001")
        phone.missed = listOf(MissedCall("P", "+919000000001", 1), MissedCall("", "9000000002", 0))
        show()
        type("call back my last missed call")
        assertEquals(Manifest.permission.READ_CALL_LOG, permissions.asked.first())
        compose.onNodeWithText("Call My Wife?").assertIsDisplayed()
        assertEquals(emptyList<String>(), phone.log)
        compose.onNodeWithText("Call").performClick()
        assertEquals(listOf("call +919000000001"), phone.log)
    }

    @Test fun `another missed caller can be picked`() {
        phone.missed = listOf(MissedCall("Priya", "9000000001", 1), MissedCall("", "9000000002", 0))
        show()
        type("missed calls")
        compose.onNodeWithText("9000000002").performClick()
        compose.onNodeWithText("Call this number?").assertIsDisplayed()
        assertEquals(emptyList<String>(), phone.log)
    }

    @Test fun `without the call log the phone app is offered`() {
        permissions.allow = false
        show()
        type("call back")
        compose.onNodeWithText("Open phone app").performClick()
        assertEquals(listOf("call history"), phone.log)
    }
}
