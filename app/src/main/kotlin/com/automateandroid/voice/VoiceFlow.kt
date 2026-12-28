package com.automateandroid.voice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.automateandroid.phone.SpeechEvent
import com.automateandroid.phone.SpeechInput
import com.automateandroid.phone.SpeechProblem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Remembers whether the user agreed to speech that may go online. */
interface VoiceSettings {
    var onlineAllowed: Boolean
}

sealed interface VoiceCard {
    data class Listening(val heard: String) : VoiceCard

    /** Offline speech cannot be used, and the user has not agreed to online speech yet. */
    data class AskOnline(val canGoOnline: Boolean, val canDownload: Boolean) : VoiceCard
    data class Problem(val problem: SpeechProblem) : VoiceCard
    data object DownloadStarted : VoiceCard
    data object MicrophoneNeeded : VoiceCard
}

/** Listens for one sentence: offline if the phone can, and online only once the user has agreed. */
class VoiceFlow(
    private val speech: SpeechInput,
    private val settings: VoiceSettings,
    private val scope: CoroutineScope,
    private val onHeard: (options: List<String>) -> Unit,
) {
    var card by mutableStateOf<VoiceCard?>(null)
        private set
    private var listening: Job? = null

    fun start() = if (speech.offlineAvailable) listen(offline = true) else goOnline()

    fun allowOnline() {
        settings.onlineAllowed = true
        listen(offline = false)
    }

    fun downloadOffline() {
        speech.downloadOffline()
        card = VoiceCard.DownloadStarted
    }

    fun microphoneRefused() {
        card = VoiceCard.MicrophoneNeeded
    }

    fun close() {
        listening?.cancel()
        card = null
    }

    /** For when the app is left: stops the microphone but keeps any other card. */
    fun stopListening() {
        if (card is VoiceCard.Listening) close()
    }

    private fun goOnline() = when {
        !speech.onlineAvailable && !speech.canDownloadOffline -> card = VoiceCard.Problem(SpeechProblem.Unavailable)
        speech.onlineAvailable && settings.onlineAllowed -> listen(offline = false)
        else -> card = VoiceCard.AskOnline(speech.onlineAvailable, speech.canDownloadOffline)
    }

    private fun listen(offline: Boolean) {
        listening?.cancel()
        card = VoiceCard.Listening("")
        listening = scope.launch {
            var last: SpeechEvent? = null
            speech.listen(offline).collect { event ->
                last = event
                if (event is SpeechEvent.Partial) card = VoiceCard.Listening(event.text)
            }
            finish(last)
        }
    }

    private fun finish(last: SpeechEvent?) {
        when {
            last is SpeechEvent.Heard -> {
                card = null
                onHeard(last.options)
            }
            last is SpeechEvent.Failed && last.problem == SpeechProblem.OfflineNotReady -> goOnline()
            last is SpeechEvent.Failed -> card = VoiceCard.Problem(last.problem)
            else -> card = VoiceCard.Problem(SpeechProblem.NothingHeard)
        }
    }
}
