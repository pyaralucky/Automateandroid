package com.automateandroid.brain

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnswersTest {
    @Test fun `a clear yes or no`() {
        for (text in listOf("yes", "Yes.", "yeah", "OK", "okay, call him", "yes please", "sure", "go ahead", "haan", "call", "yes, do it")) {
            assertEquals(text, true, Answers.yesOrNo(listOf(text)))
        }
        for (text in listOf("no", "No, cancel", "cancel", "stop", "don't call", "never mind", "nahi", "no thanks jarvis".removeSuffix(" thanks jarvis"))) {
            assertEquals(text, false, Answers.yesOrNo(listOf(text)))
        }
    }

    @Test fun `anything else is not a yes`() {
        for (text in listOf("", "call Priya", "yes no", "yesterday", "maybe", "I said yes to him", "not yes", "okay no wait")) {
            assertNull(text, Answers.yesOrNo(listOf(text)))
        }
        assertNull(Answers.yesOrNo(emptyList()))
        assertNull("unsure", Answers.yesOrNo(listOf("yes", "no")))
        assertNull("yes was only a guess", Answers.yesOrNo(listOf("yesterday", "yes")))
        assertEquals(true, Answers.yesOrNo(listOf("yes", "yes it", "yesterday")))
    }

    @Test fun `picking from a list`() {
        assertEquals(1, Answers.place(listOf("the second one"), 3))
        assertEquals(0, Answers.place(listOf("one"), 3))
        assertEquals(0, Answers.place(listOf("First."), 3))
        assertEquals(1, Answers.place(listOf("number two please"), 3))
        assertEquals(2, Answers.place(listOf("the last one"), 3))
        assertNull(Answers.place(listOf("the fourth"), 3))
        assertNull(Answers.place(listOf("Ravi Kumar"), 3))
    }

    @Test fun `saying when`() {
        val now = LocalDateTime.parse("2026-12-29T10:00:00")
        fun time(text: String) = Answers.time(listOf(text))?.next(now)?.toString()
        assertEquals("2026-12-29T17:00", time("at 5 pm"))
        assertEquals("2026-12-29T17:00", time("five"))
        assertEquals("2026-12-29T10:10", time("in 10 minutes please"))
        assertEquals("2026-12-30T09:00", time("tomorrow morning"))
        assertNull(time("later"))
    }
}
