package com.automateandroid.home

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RecentCommandsTest {
    private val recent = RecentCommands(RuntimeEnvironment.getApplication())

    private fun add(words: String, others: List<String> = emptyList()) = recent.add(RecentCommand(words, true, others, "result"))

    @Test fun `only the last 20 are kept, newest first, also after a restart`() {
        repeat(25) { add("command $it") }
        assertEquals((24 downTo 5).map { "command $it" }, recent.all.map { it.words })
        assertEquals(recent.all, RecentCommands(RuntimeEnvironment.getApplication()).all)
    }

    @Test fun `private details are left out, and a late answer does not land on an older command`() {
        add("open camera")
        add("text Ravi my otp is 4821")
        recent.changeNewestResult("wrong")
        add("tell Ravi", others = listOf("tell Ravi the password"))
        assertEquals(listOf(RecentCommand("open camera", true, emptyList(), "result")), recent.all)
    }

    @Test fun `a later answer changes the newest command`() {
        add("open camera")
        add("wake me early")
        recent.changeNewestResult("Set alarm")
        assertEquals(listOf("Set alarm", "result"), recent.all.map { it.result })
    }
}
