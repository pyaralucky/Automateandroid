package com.automateandroid

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.automateandroid.brain.Answer
import com.automateandroid.brain.BrainProblem
import com.automateandroid.brain.ClaudeModel
import com.automateandroid.brain.LooseBrain
import com.automateandroid.brain.Polish
import com.automateandroid.brain.Reworded
import com.automateandroid.claude.ClaudeSettings
import java.time.LocalDateTime

/** Records what would have gone online in [sent]. */
class FakeClaude(key: String? = null, var answer: Answer = Answer.NotUnderstood("")) : ClaudeSettings {
    var key by mutableStateOf(key)
    val sent = mutableListOf<String>()
    var reworded: Reworded = Reworded.Done("better")
    var keyProblem: BrainProblem? = null

    override val hasKey get() = key != null
    override var model by mutableStateOf(ClaudeModel.Opus)
    override suspend fun check(key: String) = keyProblem
    override fun save(key: String) {
        this.key = key
    }

    override fun removeKey() {
        key = null
    }

    override fun brain(): LooseBrain? = if (key == null) null else object : LooseBrain {
        override suspend fun understand(words: String, now: LocalDateTime, timeZone: String): Answer {
            sent += words
            return answer
        }

        override suspend fun reword(rough: String, polish: Polish): Reworded {
            sent += "$rough / ${polish.language} / ${polish.tone}"
            return reworded
        }

        override suspend fun problemWithKey() = keyProblem
    }
}
