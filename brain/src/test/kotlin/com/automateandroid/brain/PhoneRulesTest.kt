package com.automateandroid.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneRulesTest {
    private fun who(text: String) = (PhoneRules.understand(text) as Call?)?.who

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
        for (text in listOf("", "call", "call ", "please", "calculator", "caller id", "phone", "recall Ravi", "text", "WhatsApp", "messages", "send", "context")) {
            assertNull(text, PhoneRules.understand(text))
        }
    }

    @Test fun `text messages`() {
        val wanted = Sms("Ravi Kumar", "I'm late")
        for (text in listOf(
            "text Ravi Kumar saying I'm late",
            "SMS Ravi Kumar: I'm late",
            "message Ravi Kumar that I'm late",
            "send a text to Ravi Kumar saying I'm late",
            "Hey Jarvis, please send message to Ravi Kumar saying, I'm late",
        )) assertEquals(text, wanted, PhoneRules.understand(text))
    }

    @Test fun `WhatsApp messages`() {
        val wanted = WhatsApp("Ravi", "I'm late")
        for (text in listOf(
            "WhatsApp Ravi saying I'm late",
            "what's app Ravi: I'm late",
            "send a WhatsApp message to Ravi saying I'm late",
            "message Ravi on WhatsApp saying I'm late",
            "send a message to Ravi on whatsapp that I'm late",
        )) assertEquals(text, wanted, PhoneRules.understand(text))
    }

    @Test fun `the message is kept exactly as written`() {
        assertEquals(Sms("Ravi", "Call me at 6:30, please?"), PhoneRules.understand("text Ravi saying Call me at 6:30, please?"))
        assertEquals(Sms("Ravi", "she is saying that it's on WhatsApp!"), PhoneRules.understand("text Ravi: she is saying that it's on WhatsApp!"))
    }

    @Test fun `the message can be left out`() {
        assertEquals(Sms("Ravi", ""), PhoneRules.understand("text Ravi, please"))
        assertEquals(WhatsApp("Ravi", ""), PhoneRules.understand("whatsapp Ravi"))
    }

    @Test fun `opening apps`() {
        for (text in listOf("open Maps", "Launch the Maps app", "Hey Jarvis, please open maps.")) {
            assertEquals(text, "maps", (PhoneRules.understand(text) as OpenApp).name.lowercase())
        }
        assertEquals(OpenApp("Phone"), PhoneRules.understand("open Phone"))
        assertNull(PhoneRules.understand("open"))
    }

    @Test fun `navigation`() {
        for (text in listOf("navigate to MG Road, Pune", "directions to MG Road, Pune", "take me to MG Road, Pune please", "start navigation to MG Road, Pune")) {
            assertEquals(text, Navigate("MG Road, Pune"), PhoneRules.understand(text))
        }
    }

    @Test fun `going home needs no to`() {
        for (text in listOf("navigate home", "take me home", "directions home", "navigate to home")) {
            assertEquals(text, Navigate("home"), PhoneRules.understand(text))
        }
    }

    @Test fun `telling someone goes by WhatsApp unless SMS is named`() {
        assertEquals(WhatsApp("my wife I'm leaving", ""), PhoneRules.understand("tell my wife I'm leaving"))
        assertEquals(WhatsApp("my wife I think that we can go", ""), PhoneRules.understand("Jarvis, tell my wife I think that we can go"))
        assertEquals(WhatsApp("Ravi I'm late", ""), PhoneRules.understand("tell Ravi I'm late on WhatsApp"))
        assertEquals(Sms("Ravi I'm late", ""), PhoneRules.understand("tell Ravi I'm late by SMS"))
        assertEquals(WhatsApp("Ravi", "I'm late"), PhoneRules.understand("let Ravi know that I'm late"))
        for (text in listOf("tell me a joke", "tell him I'm late", "let me know the time", "tell the time", "tell", "tell Ravi the OTP is 4829")) {
            assertNull(text, PhoneRules.understand(text))
        }
    }

    @Test fun `other ways to say call`() {
        for (text in listOf("please ring up Ravi", "call to Ravi", "make a call to Ravi", "make a phone call to Ravi", "give a call to Ravi")) {
            assertEquals(text, Call("Ravi"), PhoneRules.understand(text))
        }
        assertEquals(Call("Tony"), PhoneRules.understand("call Tony"))
        assertEquals(Call("Upasana"), PhoneRules.understand("call Upasana"))
    }
}
