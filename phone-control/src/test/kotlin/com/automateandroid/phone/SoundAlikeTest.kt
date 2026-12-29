package com.automateandroid.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SoundAlikeTest {
    private fun similar(wanted: String, vararg names: String) =
        similarContacts(names.mapIndexed { i, name -> PhoneEntry(name, "555010$i") }, wanted).map { it.name }

    @Test fun `spellings of the same name match`() {
        for ((one, other) in listOf(
            "Laxman" to "Lakshman", "Ravi" to "Rabi", "Priya" to "Preeya", "Vikas" to "Bikash", "Suresh" to "Sooresh",
            "Deepak" to "Dipak", "Mohammed" to "Mohamed", "Ajay" to "Ajai", "Chandra" to "Chandara", "Sunita" to "Suneeta", "Philip" to "Filip",
        )) assertNotNull("$one, $other", soundDistance(one, other))
    }

    @Test fun `different names do not`() {
        for ((one, other) in listOf("Ravi" to "Priya", "Anu" to "Ani", "Raj" to "Ram", "Suresh" to "Mahesh", "Amit" to "Sunita")) {
            assertNull("$one, $other", soundDistance(one, other))
        }
    }

    @Test fun `every word has to sound alike, the closest first`() {
        assertEquals(listOf("Lakshman Kumar"), similar("laxman kumaar", "Lakshman Kumar", "Lakshman Shah"))
        assertEquals(listOf("Ravi", "Ravin"), similar("rabi", "Ravin", "Ravi"))
        assertEquals(emptyList<String>(), similar("my friend rabi", "Ravi"))
    }

    @Test fun `a name split or joined by speech is found`() {
        assertEquals(listOf("Lakshman"), similar("lax man", "Lakshman", "Ravi"))
        assertEquals(listOf("Ravi Kumar"), similar("ravikumaar", "Ravi Kumar", "Ravi Shah"))
    }
}
