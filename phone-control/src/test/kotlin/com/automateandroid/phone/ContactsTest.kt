package com.automateandroid.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactsTest {
    private fun names(wanted: String, vararg contacts: String) =
        matchContacts(contacts.mapIndexed { i, name -> PhoneEntry(name, "90000 0000$i") }, wanted).map { it.name }

    @Test fun `capitals, accents and punctuation do not matter`() {
        assertEquals(listOf("Dr. José"), names("dr jose", "Dr. José", "Priya"))
    }

    @Test fun `every contact with the name is kept, the exact one first`() {
        assertEquals(listOf("Ravi", "Anil Ravi", "Ravi Kumar"), names("ravi", "Ravi Kumar", "Anil Ravi", "Ravi"))
    }

    @Test fun `a full name narrows it down in any order`() {
        assertEquals(listOf("Ravi Kumar"), names("kumar ravi", "Ravi Kumar", "Ravi Shah"))
    }

    @Test fun `the start of a name is used only when no whole word matches`() {
        assertEquals(listOf("Ravi"), names("rav", "Ravi", "Bharav"))
        assertEquals(listOf("Ann"), names("ann", "Ann", "Anna"))
    }

    @Test fun `names in other scripts match`() = assertEquals(listOf("रवि कुमार"), names("रवि", "रवि कुमार", "राम"))

    @Test fun `no match, or no usable words, finds nobody`() {
        assertEquals(emptyList<String>(), names("zed", "Ravi"))
        assertEquals(emptyList<String>(), names("...", "Ravi"))
    }

    @Test fun `a number saved twice is offered once`() {
        val saved = listOf(PhoneEntry("Ravi", "+91 98765 43210"), PhoneEntry("Ravi", "098765 43210"))
        assertEquals(saved.take(1), matchContacts(saved, "ravi"))
    }

    @Test fun `two people with one number are both offered`() {
        val saved = listOf(PhoneEntry("Ravi", "044 1234"), PhoneEntry("Ravi Home", "044 1234"))
        assertEquals(saved, matchContacts(saved, "ravi"))
    }

    @Test fun `phone numbers are recognised and network codes are not`() {
        assertEquals("+91 98765-43210", phoneNumberIn(" +91 98765-43210 "))
        for (text in listOf("*123#", "Ravi 2", "12", "")) assertNull(text, phoneNumberIn(text))
    }
}
