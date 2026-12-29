package com.automateandroid.action

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShortcutsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test fun `a line has a name and a meaning`() {
        val home = Named("Home", "12-A MG Road, Pune 411001")
        for (line in listOf("Home - 12-A MG Road, Pune 411001", "Home: 12-A MG Road, Pune 411001", "Home -12-A MG Road, Pune 411001 ")) {
            assertEquals(line, home, namedIn(line))
        }
        assertEquals(Named("X-ray room", "Block B"), namedIn("X-ray room - Block B"))
        assertEquals(Named("Clinic", "https://maps.app.goo.gl/a-b"), namedIn("Clinic - https://maps.app.goo.gl/a-b"))
        for (line in listOf("Home", "Home -", "- MG Road", "https://maps.app.goo.gl/abc")) assertNull(line, namedIn(line))
    }

    @Test fun `places are found with or without small words`() {
        val places = Places(app)
        assertEquals(listOf("MG Road"), places.save("MG Road"))
        assertEquals(emptyList<String>(), places.save("Home - 1 First Street\nMy clinic - 2 Second Street"))
        assertEquals("1 First Street", Places(app).address("home"))
        assertEquals("2 Second Street", Places(app).address("the clinic"))
        assertEquals("Home Town Mall", Places(app).address("Home Town Mall"))
    }

    @Test fun `ready messages replace only their own short name`() {
        val ready = ReadyMessages(app)
        ready.save("I'm leaving - Leaving now, see you soon\nReached = I have reached safely")
        for (said in listOf("I'm leaving", "I’m leaving", "leaving", "I am leaving", "im leaving")) {
            assertEquals(said, "Leaving now, see you soon", ready.wording(said))
        }
        assertEquals("I have reached safely", ready.wording("reached"))
        for (said in listOf("I'm leaving at 5", "", "I am")) assertEquals(said, ready.wording(said))
    }
}
