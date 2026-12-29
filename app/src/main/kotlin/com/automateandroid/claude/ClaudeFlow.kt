package com.automateandroid.claude

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.automateandroid.brain.Answer
import com.automateandroid.brain.BrainProblem
import com.automateandroid.brain.Command
import com.automateandroid.brain.SensitiveCheck
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface ClaudeCard {
    data object Thinking : ClaudeCard

    /** Stopped on the phone. Nothing was sent. */
    data object Sensitive : ClaudeCard
    data class NotUnderstood(val reason: String) : ClaudeCard
    data class Failed(val problem: BrainProblem) : ClaudeCard
}

/** The only way a command goes online: checked on the phone first, then sent to Claude by itself. */
class ClaudeFlow(
    private val settings: ClaudeSettings,
    private val scope: CoroutineScope,
    private val onNoKey: () -> Unit,
    private val onCommand: (Command) -> Unit,
) {
    var card by mutableStateOf<ClaudeCard?>(null)
        private set
    private var asking: Job? = null

    fun ask(words: String) {
        close()
        if (SensitiveCheck.isSensitive(words)) {
            card = ClaudeCard.Sensitive
            return
        }
        val brain = settings.brain() ?: return onNoKey()
        card = ClaudeCard.Thinking
        asking = scope.launch {
            when (val answer = brain.understand(words, LocalDateTime.now(), ZoneId.systemDefault().id)) {
                is Answer.Understood -> {
                    card = null
                    onCommand(answer.command)
                }
                is Answer.NotUnderstood -> card = ClaudeCard.NotUnderstood(answer.reason)
                is Answer.Failed -> card = ClaudeCard.Failed(answer.problem)
            }
        }
    }

    fun close() {
        asking?.cancel()
        card = null
    }
}
