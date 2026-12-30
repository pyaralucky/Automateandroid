package com.automateandroid.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonRulesTest {
    private val priya = Lesson("call pria", "call Priya")

    private fun correct(vararg heard: String, lessons: List<Lesson> = listOf(priya)) = LessonRules.correct(heard.toList(), lessons)

    @Test fun `a sentence that was taught comes first`() {
        assertEquals(listOf("call Priya", "Call pria.", "call fria"), correct("Call pria.", "call fria"))
    }

    @Test fun `a taught name also works in other sentences, after what was heard`() {
        assertEquals(listOf("text pria I'm late", "text Priya I'm late"), correct("text pria I'm late"))
    }

    @Test fun `what is no command by itself is put right first`() {
        assertEquals(listOf("Priya", "pria"), correct("pria"))
    }

    @Test fun `a part of a longer word stays`() {
        assertEquals(listOf("call Priana"), correct("call Priana"))
    }

    @Test fun `common words are not swapped in other sentences`() {
        assertEquals(listOf("open the camera"), correct("open the camera", lessons = listOf(Lesson("call the", "call Dee"))))
    }

    @Test fun `the newest lesson wins`() {
        assertEquals("call Riya", correct("call pria", lessons = listOf(priya, Lesson("call pria", "call Riya"))).first())
    }

    @Test fun `a yes or no can not be taught, nor made out of other words`() {
        assertFalse(LessonRules.mayTeach(Lesson("es", "yes")))
        assertFalse(LessonRules.mayTeach(Lesson("no", "now")))
        assertEquals(listOf("yess"), correct("yess", lessons = listOf(Lesson("open yess", "open yes"))))
        assertEquals(null, Answers.yesOrNo(correct("yess", lessons = listOf(Lesson("open yess", "open yes")))))
    }

    @Test fun `the same words teach nothing`() = assertFalse(LessonRules.mayTeach(Lesson("Call Priya!", "call priya")))

    @Test fun `understood when the command is the same`() {
        assertTrue(LessonRules.understoodAs("Call Priya", listOf("call Priya.")))
        assertTrue(LessonRules.understoodAs("Call Priya", listOf("call pria", "Call Priya")))
        assertFalse(LessonRules.understoodAs("Call Priya", listOf("call pria")))
        assertFalse(LessonRules.understoodAs("Call Priya", listOf("open pria", "Call Priya")))
    }
}
