package com.automateandroid.action

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.phone.PhoneEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PeopleTest {
    @get:Rule val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()

    // The same shape as a list copied from a chat, with uneven spaces.
    private val pasted = "9000000001 - My Wife\n9000000002 -  My Mother\n\n9000000003 - My Sister\n9000000004 -My Father\n\nRemember these numbers for me please"

    private fun number(who: String) = People(app).find(who).map { it.number }

    @Test fun `a pasted list is kept and everyone in it is found`() {
        assertEquals(emptyList<String>(), People(app).save(pasted))
        assertEquals(4, People(app).text.lines().size)
        assertEquals(listOf("9000000001"), number("my wife"))
        assertEquals(listOf("9000000002"), number("Mother"))
        assertEquals(listOf("9000000002"), number("my mom"))
        assertEquals(listOf("9000000003"), number("my sister"))
        assertEquals(listOf("9000000004"), number("dad"))
        for (who in listOf("my mother in law", "my brother", "wi", "my", "")) assertEquals(who, emptyList<String>(), number(who))
    }

    @Test fun `a line can have the name or the number first`() {
        val wife = PhoneEntry("Wife", "+91 90000 00001")
        for (line in listOf("Wife: +91 90000 00001", "+91 90000 00001, Wife", " Wife\u00a0+91 90000 00001 ")) assertEquals(line, wife, personIn(line))
        for (line in listOf("Wife", "9000000001", "Wife 12", "Wife *21*9000000001#")) assertNull(line, personIn(line))
    }

    @Test fun `a line that is not clear is shown, and nothing is saved until it is right`() {
        val people = People(app)
        var closed = 0
        compose.setContent { MaterialTheme { PeopleCard(people) { closed++ } } }
        val box = compose.onNode(hasSetTextAction())
        box.performTextReplacement("Wife - 9000000001\nMother")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("These lines need both a name and a number:\nMother").assertExists()
        assertEquals("", People(app).text)
        assertEquals(0, closed)
        box.performTextReplacement(pasted)
        compose.onNodeWithText("Save").performClick()
        assertEquals(1, closed)
        assertEquals(4, People(app).all.size)
    }
}
