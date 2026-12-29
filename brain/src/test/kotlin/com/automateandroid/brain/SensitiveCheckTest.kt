package com.automateandroid.brain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveCheckTest {
    @Test fun `private commands are stopped`() {
        for (text in listOf(
            "tell Ravi the OTP is on its way", "let mom know my password is mango", "send Ravi my UPI id", "message Ravi 4829",
            "tell Ravi 48 29 17", "tell Ravi 98765 43210", "tell Ravi 9876-5432-10", "tell him four eight two nine",
            "tell Ravi double four eight two nine", "ask the bank to ring me", "remind Ravi about HDFC netbanking", "pay ravi@okhdfc",
            "tell Ravi my ATM pin", "tell the nurse my patient is late", "tell Ravi about the credit card", "tell Ravi my account number",
            "tell Ravi ४८२९", "send the one time code to mom", "tell Ravi the diagnosis",
        )) assertTrue(text, SensitiveCheck.isSensitive(text))
    }

    @Test fun `ordinary commands pass`() {
        for (text in listOf(
            "let Ravi know I'm running ten minutes late", "wake me in 20 minutes", "tell Ravi we meet at 10:30 on 5 January 2027",
            "tell Ravi I'll be there between 6 and 7", "wake me at 6 30", "take me somewhere to eat", "tell mom one or two more days",
            "tell Ravi the company picnic is on", "ask Ravi about the spinning class",
        )) assertFalse(text, SensitiveCheck.isSensitive(text))
    }
}
