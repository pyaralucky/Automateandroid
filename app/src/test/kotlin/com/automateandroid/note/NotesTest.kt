package com.automateandroid.note

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotesTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val notes = Notes(app)

    @Test fun `a newer note about the same thing takes the place of the old one`() {
        for (note in listOf("my car is in B2", "the keys are with Priya", "My car is in C1")) assertTrue(notes.add(note))
        assertEquals(listOf("the keys are with Priya", "My car is in C1"), Notes(app).all)
        assertEquals(listOf("My car is in C1"), notes.find("car"))
        assertEquals(listOf("the keys are with Priya"), notes.find("my key"))
        assertEquals(emptyList<String>(), notes.find("card"))
        assertEquals(emptyList<String>(), notes.find("the"))
    }

    @Test fun `secrets are not kept`() {
        notes.add("my car is in B2")
        assertFalse(notes.add("my ATM pin is 4829"))
        assertEquals(listOf("my car is in B2"), Notes(app).all)
    }
}
