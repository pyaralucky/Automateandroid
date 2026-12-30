package com.automateandroid.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteRulesTest {
    private fun check(wanted: Command?, vararg said: String) = said.forEach { assertEquals(it, wanted, PhoneRules.understand(it)) }

    @Test fun `things to remember`() {
        check(
            Remember("my car is in B2"),
            "remember my car is in B2", "Jarvis, remember that my car is in B2.", "note down my car is in B2", "note: my car is in B2", "make a note that my car is in B2",
        )
        check(Remember("Ravi said that the keys are with Priya"), "remember Ravi said that the keys are with Priya")
        check(null, "remember", "remember me", "note")
    }

    @Test fun `remember to do something is a reminder`() {
        assertEquals("call Ravi", (PhoneRules.understand("remember to call Ravi at 5 pm") as Remind).what)
        assertEquals("buy milk", (PhoneRules.understand("don't forget to buy milk") as Remind).what)
    }

    @Test fun `questions about notes`() {
        check(Recall("car"), "where is my car?", "where's my car", "where did I park my car", "do you remember where my car is", "what do you remember about my car")
        check(Recall("locker number"), "what is my locker number", "what's my locker number")
        check(Forget("car"), "forget my car", "forget about my car", "forget where my car is")
        check(ShowNotes, "show my notes", "open my notes", "what are my notes")
    }

    @Test fun `questions the phone already answers are not about notes`() {
        check(Battery, "what's my battery level")
        check(Agenda(0), "what is my schedule for today")
        check(null, "what's the weather today", "who won the match")
    }

    @Test fun `car mode`() {
        check(CarMode, "car mode", "start car mode", "Open car mode please", "driving mode", "switch on driving mode", "I'm driving")
        assertFalse(PhoneRules.understand("tell Ravi I'm driving") == CarMode)
        assertFalse(PhoneRules.understand("remind me to check the car mode at 5 pm") == CarMode)
    }

    @Test fun `asking for help`() {
        check(Emergency, "emergency", "Emergency!", "SOS", "help me", "Jarvis, help!", "I need help", "call an ambulance", "call the police", "it's an emergency", "call for help")
        check(Call("Emma"), "call Emma")
        check(Call("112"), "call 112")
        check(Call("police station"), "call police station")
        assertFalse(PhoneRules.understand("help me send a message") == Emergency)
    }

    @Test fun `secrets are recognised by name, not by number`() {
        assertTrue(SensitiveCheck.namesSecret("my ATM pin is 4829"))
        assertFalse(SensitiveCheck.namesSecret("my room is 4829"))
    }
}
