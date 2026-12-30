package com.automateandroid.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.automateandroid.R
import com.automateandroid.phone.Speaker
import com.automateandroid.phone.SpeechInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Speaks with the user after a spoken command. Everything it asks is also on the screen, so a tap
 * always works too, and after a typed command it stays silent.
 */
class Talk(
    speech: SpeechInput,
    private val speaker: Speaker,
    private val settings: VoiceSettings,
    private val scope: CoroutineScope,
    correct: (options: List<String>) -> List<String> = { it },
) {
    private val ear = Ear(speech, settings, correct)
    private var saying: Job? = null

    /** True from a spoken command until the user types one or leaves the app. */
    var active by mutableStateOf(false)
        private set

    /** Shown on the card that asks. Null while it is not listening. */
    var listening by mutableStateOf<VoiceCard.Listening?>(null)
        private set
    val loudness get() = ear.loudness

    /** What runs the user's words if they are a new command, or null if they are not one. */
    var commandIn: (options: List<String>) -> (() -> Unit)? = { null }

    /** Whether the newest command was spoken, also when replies are not read aloud. */
    var wasSpoken = false
        private set

    fun commandWasSpoken() {
        wasSpoken = true
        active = settings.speakReplies
    }

    fun commandWasTyped() {
        wasSpoken = false
        quiet()
    }

    fun quiet() {
        active = false
        saying?.cancel()
    }

    /** For leaving the app. What it is saying may still be finished. */
    fun leave() {
        active = false
    }

    /** [language] is only needed for text in another language than the user speaks to Jarvis. */
    fun say(text: String, language: String? = null) {
        if (!active) return
        val before = saying
        saying = scope.launch {
            before?.join()
            speaker.speak(text, language ?: settings.language.tag())
        }
    }

    /**
     * Asks [question] and listens. An answer that [understand] does not know is asked for once more.
     * Null when there is no answer. If the user gives a new command instead, [onLeave] closes the
     * question and the command is run.
     */
    suspend fun <T : Any> ask(question: String, again: String, onLeave: () -> Unit, understand: (options: List<String>) -> T?): T? {
        saying?.join()
        for (words in listOf(question, again)) {
            speaker.speak(words, settings.language.tag())
            val outcome = try {
                ear.listen(ear.ways()) { listening = it }
            } finally {
                listening = null
            }
            val options = (outcome as? Outcome.Heard)?.options ?: return null
            understand(options)?.let { return it }
            commandIn(options)?.let { run ->
                // First, because the command may open a card in the same place.
                onLeave()
                run()
                return null
            }
        }
        return null
    }
}

@Composable
fun rememberTalk(
    speech: SpeechInput,
    speaker: Speaker,
    settings: VoiceSettings,
    correct: (options: List<String>) -> List<String>,
): Talk {
    val scope = rememberCoroutineScope()
    val talk = remember(speech, speaker) { Talk(speech, speaker, settings, scope, correct) }
    LifecycleResumeEffect(talk) { onPauseOrDispose { talk.leave() } }
    return talk
}

/** Runs [block] when [card] appears after a spoken command, and stops it when the card changes or the app is left. */
@Composable
fun <C : Any> SpokenCard(talk: Talk, card: C?, block: suspend (C) -> Unit) {
    LaunchedEffect(card, talk.active) { if (card != null && talk.active) block(card) }
}

/** Goes on a card that asks something, and shows that the answer can be spoken. */
@Composable
fun AnswerLine(talk: Talk, hint: Int) {
    val listening = talk.listening ?: return
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(listening.ready) { if (listening.ready) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            listening.heard.ifEmpty { stringResource(if (listening.ready) hint else R.string.getting_ready) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (listening.ready) LinearProgressIndicator(progress = { talk.loudness }, Modifier.fillMaxWidth())
    }
}
