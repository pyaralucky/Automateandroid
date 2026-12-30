package com.automateandroid.brain

import java.time.LocalDateTime

/** Understands wording that [PhoneRules] does not. Check [SensitiveCheck] before using it. */
interface LooseBrain {
    /** [now] is the phone's local time, so that "in twenty minutes" can be worked out. */
    suspend fun understand(words: String, now: LocalDateTime, timeZone: String): Answer

    /** Words a [rough] message better. Who it is for is not told. */
    suspend fun reword(rough: String, polish: Polish): Reworded

    /** Null when the key works. Costs nothing. */
    suspend fun problemWithKey(): BrainProblem?
}

sealed interface Answer {
    data class Understood(val command: Command) : Answer

    /** [reason] is one sentence for the user, or empty. */
    data class NotUnderstood(val reason: String) : Answer
    data class Failed(val problem: BrainProblem) : Answer
}

sealed interface Reworded {
    data class Done(val text: String) : Reworded
    data class Failed(val problem: BrainProblem) : Reworded
}

enum class BrainProblem { NoInternet, KeyRefused, NoCredit, Busy, Declined, Other }

enum class ClaudeModel(val id: String, val label: String) {
    Opus("claude-opus-5-6", "Claude Opus 5.6"),
    Sonnet("claude-sonnet-5-6", "Claude Sonnet 5.6"),
    Haiku("claude-haiku-5-5", "Claude Haiku 5.5"),
}
