package com.automateandroid.brain

import com.automateandroid.brain.MessageLanguage.English
import com.automateandroid.brain.MessageLanguage.Hindi
import com.automateandroid.brain.MessageLanguage.Odia
import com.automateandroid.brain.MessageTone.Friendly
import com.automateandroid.brain.MessageTone.Short
import org.junit.Assert.assertEquals
import org.junit.Test

class PolishRulesTest {
    private fun check(wanted: Command?, vararg said: String) = said.forEach { assertEquals(it, wanted, PhoneRules.understand(it)) }

    @Test fun `asking for a better wording`() {
        check(
            WhatsApp("Ravi", "I can't come", Polish()),
            "write a message to Ravi that I can't come", "draft a polite message to Ravi saying I can't come", "Jarvis, write a nice WhatsApp message to Ravi that I can't come",
            "write to Ravi that I can't come", "let Ravi know politely that I can't come",
        )
        check(Sms("Ravi", "I can't come", Polish()), "write a polite text to Ravi that I can't come", "send a polite message to Ravi saying I can't come")
        check(WhatsApp("Ravi", "hi", Polish(tone = Friendly)), "write a friendly message to Ravi saying hi")
        check(WhatsApp("Ravi", "hi", Polish(tone = Short)), "write a short message to Ravi saying hi")
        check(WhatsApp("Ravi", "", Polish()), "write a message to Ravi")
    }

    @Test fun `in another language`() {
        check(WhatsApp("Ravi", "I'm late", Polish(Hindi)), "whatsapp Ravi in Hindi saying I'm late", "write a message in Hindi to Ravi saying I'm late")
        check(WhatsApp("Ravi", "I'm late", Polish(Odia)), "write a message to Ravi in Odia that I'm late", "write a polite message to Ravi in Oriya saying I'm late")
        check(WhatsApp("my wife I'm late", "", Polish(Odia)), "tell my wife in Odia I'm late", "tell my wife I'm late in Odia")
        check(WhatsApp("Ravi that I'm late", "", Polish(English)), "tell Ravi politely in English that I'm late")
    }

    @Test fun `ordinary messages stay as they are`() {
        check(Sms("Ravi the book is in Hindi", ""), "text Ravi the book is in Hindi")
        check(WhatsApp("Ravi I'm late", ""), "tell Ravi I'm late")
        assertEquals("write a message to Ravi in Hindi", (PhoneRules.understand("remind me to write a message to Ravi in Hindi at 5 pm") as Remind).what)
        check(OpenApp("camera"), "open camera")
    }
}
