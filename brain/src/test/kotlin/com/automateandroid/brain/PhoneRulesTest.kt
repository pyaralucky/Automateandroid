package com.automateandroid.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneRulesTest {
    private fun who(text: String) = (PhoneRules.understand(text) as Command.Call?)?.who

    @Test fun `call and a name`() = assertEquals("Ravi Kumar", who("call Ravi Kumar"))

    @Test fun `capitals and extra spaces do not matter`() = assertEquals("ravi", who("  CALL   ravi "))

    @Test fun `other words for call`() {
        for (word in listOf("phone", "ring", "dial")) assertEquals("Ravi", who("$word Ravi"))
    }

    @Test fun `polite words and the assistant's name are ignored`() {
        assertEquals("Ravi", who("Hey Jarvis, please call Ravi"))
        assertEquals("Ravi", who("jarvis call Ravi, please."))
    }

    @Test fun `a contact named Jarvis can be called`() = assertEquals("Jarvis", who("call Jarvis"))

    @Test fun `a phone number`() = assertEquals("+91 98765 43210", who("dial +91 98765 43210"))

    @Test fun `text that is not a call`() {
        for (text in listOf("", "call", "call ", "please", "calculator", "caller id", "phone", "recall Ravi")) {
            assertNull(text, PhoneRules.understand(text))
        }
    }
}
