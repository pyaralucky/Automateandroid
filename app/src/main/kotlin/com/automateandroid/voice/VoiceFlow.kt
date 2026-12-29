package com.automateandroid.voice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.automateandroid.phone.SpeechEvent
import com.automateandroid.phone.SpeechInput
import com.automateandroid.phone.SpeechProblem
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** When speech may go to the internet. */
enum class OnlineVoice { Never, IfNeeded, First }

/** [tag] is null for the language the phone is set to. */
enum class VoiceLanguage(private val tag: String?) {
    IndianEnglish("en-IN"), AmericanEnglish("en-US"), Phone(null);

    fun tag(): String = tag ?: Locale.getDefault().toLanguageTag()
}

interface VoiceSettings {
    var online: OnlineVoice
    var language: VoiceLanguage
}

/** Why it is listening again, or in another way than the user chose. */
enum class Notice { SayAgain, NoInternet, OtherLanguage }

sealed interface VoiceCard {
    /** [ready] is false until the microphone is on. */
    data class Listening(val heard: String = "", val ready: Boolean = false, val notice: Notice? = null) : VoiceCard

    /** Offline speech cannot be used, and the user has not agreed to online speech yet. */
    data class AskOnline(val canGoOnline: Boolean, val canDownload: Boolean) : VoiceCard
    data class Problem(val problem: SpeechProblem) : VoiceCard
    data object DownloadStarted : VoiceCard
    data object MicrophoneNeeded : VoiceCard
}

/** Listens for one sentence. It goes online only once the user has agreed. */
class VoiceFlow(
    private val speech: SpeechInput,
    private val settings: VoiceSettings,
    private val scope: CoroutineScope,
    private val onHeard: (options: List<String>) -> Unit,
) {
    private data class Way(val offline: Boolean, val language: String)

    var card by mutableStateOf<VoiceCard?>(null)
        private set

    /** How loud the user is, from 0 to 1. */
    var loudness by mutableFloatStateOf(0f)
        private set
    private var listening: Job? = null

    fun start() {
        val language = settings.language.tag()
        val online = listOf(Way(offline = false, language)).filter { speech.onlineAvailable }
        // The chosen language may not be on the phone, but the phone's own language often is.
        val offline = listOf(language, VoiceLanguage.Phone.tag()).distinct().map { Way(offline = true, it) }
            .filter { speech.offlineAvailable }
        listen(
            when (settings.online) {
                OnlineVoice.Never -> offline
                OnlineVoice.IfNeeded -> offline + online
                OnlineVoice.First -> online + offline
            },
        )
    }

    fun allowOnline() {
        settings.online = OnlineVoice.IfNeeded
        listen(listOf(Way(offline = false, settings.language.tag())))
    }

    fun downloadOffline() {
        speech.downloadOffline(settings.language.tag())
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

    /** Tries each of [ways] until one can listen. Silence gets one more chance by itself. */
    private fun listen(ways: List<Way>) {
        listening?.cancel()
        listening = scope.launch {
            var firstProblem: SpeechProblem? = null
            var notice: Notice? = null
            for ((index, way) in ways.withIndex()) {
                var result = hear(way, notice)
                if (result == SpeechEvent.Failed(SpeechProblem.NothingHeard)) result = hear(way, Notice.SayAgain)
                if (result is SpeechEvent.Heard) {
                    card = null
                    onHeard(result.options)
                    return@launch
                }
                val problem = (result as SpeechEvent.Failed).problem
                if (firstProblem == null) firstProblem = problem
                val anotherWayMayWork = if (way.offline) problem == SpeechProblem.OfflineNotReady else problem != SpeechProblem.NothingHeard
                if (!anotherWayMayWork) {
                    card = VoiceCard.Problem(problem)
                    return@launch
                }
                notice = when {
                    !way.offline && problem == SpeechProblem.NoConnection -> Notice.NoInternet
                    way.offline && ways.getOrNull(index + 1)?.offline == true -> Notice.OtherLanguage
                    else -> null
                }
            }
            card = when {
                firstProblem != null && firstProblem != SpeechProblem.OfflineNotReady -> VoiceCard.Problem(firstProblem)
                !speech.onlineAvailable && !speech.canDownloadOffline -> VoiceCard.Problem(SpeechProblem.Unavailable)
                else -> VoiceCard.AskOnline(speech.onlineAvailable, speech.canDownloadOffline)
            }
        }
    }

    /** Listens once. The result is always Heard or Failed. */
    private suspend fun hear(way: Way, notice: Notice?): SpeechEvent {
        var now = VoiceCard.Listening(notice = notice)
        var result: SpeechEvent = SpeechEvent.Failed(SpeechProblem.NothingHeard)
        card = now
        loudness = 0f
        speech.listen(way.offline, way.language).collect { event ->
            when (event) {
                SpeechEvent.Ready -> now = now.copy(ready = true)
                is SpeechEvent.Level -> loudness = event.loudness
                is SpeechEvent.Partial -> now = now.copy(heard = event.text, ready = true)
                is SpeechEvent.Heard, is SpeechEvent.Failed -> result = event
            }
            card = now
        }
        // Some services show the words while listening, then end by saying that they heard nothing.
        val nothing = result == SpeechEvent.Failed(SpeechProblem.NothingHeard)
        return if (nothing && now.heard.isNotBlank()) SpeechEvent.Heard(listOf(now.heard)) else result
    }
}
