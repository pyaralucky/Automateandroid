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

    /** After a spoken command, questions and results are read aloud and can be answered by voice. */
    var speakReplies: Boolean

    /** The user has agreed that names from the contacts and their own lists go along with online speech. */
    var namesOnline: Boolean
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

/** One way to listen: on the phone or over the internet, in one language. */
data class Way(val offline: Boolean, val language: String)

sealed interface Outcome {
    /** The sentence, then other ways it could have been heard. */
    data class Heard(val options: List<String>) : Outcome

    /** Nothing was heard, and [card] says why. */
    data class Nothing(val card: VoiceCard) : Outcome
}

/** Listens for one sentence. It goes online only once the user has agreed. [correct] adds what the user has taught. */
class Ear(
    private val speech: SpeechInput,
    private val settings: VoiceSettings,
    private val correct: (options: List<String>) -> List<String> = { it },
) {
    /** How loud the user is, from 0 to 1. */
    var loudness by mutableFloatStateOf(0f)
        private set

    fun ways(): List<Way> {
        val online = onlineOnly().filter { speech.onlineAvailable }
        // The chosen language may not be on the phone, but the phone's own language often is.
        val offline = listOf(settings.language.tag(), VoiceLanguage.Phone.tag()).distinct().map { Way(offline = true, it) }
            .filter { speech.offlineAvailable }
        return when (settings.online) {
            OnlineVoice.Never -> offline
            OnlineVoice.IfNeeded -> offline + online
            OnlineVoice.First -> online + offline
        }
    }

    fun onlineOnly() = listOf(Way(offline = false, settings.language.tag()))

    /** Tries each of [ways] until one can listen. Silence gets one more chance by itself. */
    suspend fun listen(ways: List<Way>, onChange: (VoiceCard.Listening) -> Unit): Outcome {
        var firstProblem: SpeechProblem? = null
        var notice: Notice? = null
        for ((index, way) in ways.withIndex()) {
            var result = hear(way, notice, onChange)
            if (result == SpeechEvent.Failed(SpeechProblem.NothingHeard)) result = hear(way, Notice.SayAgain, onChange)
            if (result is SpeechEvent.Heard) return Outcome.Heard(correct(result.options))
            val problem = (result as SpeechEvent.Failed).problem
            if (firstProblem == null) firstProblem = problem
            val anotherWayMayWork = if (way.offline) problem == SpeechProblem.OfflineNotReady else problem != SpeechProblem.NothingHeard
            if (!anotherWayMayWork) return Outcome.Nothing(VoiceCard.Problem(problem))
            notice = when {
                !way.offline && problem == SpeechProblem.NoConnection -> Notice.NoInternet
                way.offline && ways.getOrNull(index + 1)?.offline == true -> Notice.OtherLanguage
                else -> null
            }
        }
        return Outcome.Nothing(
            when {
                firstProblem != null && firstProblem != SpeechProblem.OfflineNotReady -> VoiceCard.Problem(firstProblem)
                !speech.onlineAvailable && !speech.canDownloadOffline -> VoiceCard.Problem(SpeechProblem.Unavailable)
                else -> VoiceCard.AskOnline(speech.onlineAvailable, speech.canDownloadOffline)
            },
        )
    }

    /** Listens once. The result is always Heard or Failed. */
    private suspend fun hear(way: Way, notice: Notice?, onChange: (VoiceCard.Listening) -> Unit): SpeechEvent {
        var now = VoiceCard.Listening(notice = notice)
        var result: SpeechEvent = SpeechEvent.Failed(SpeechProblem.NothingHeard)
        onChange(now)
        loudness = 0f
        speech.listen(way.offline, way.language).collect { event ->
            when (event) {
                SpeechEvent.Ready -> now = now.copy(ready = true)
                is SpeechEvent.Level -> loudness = event.loudness
                is SpeechEvent.Partial -> now = now.copy(heard = event.text, ready = true)
                is SpeechEvent.Heard, is SpeechEvent.Failed -> result = event
            }
            onChange(now)
        }
        // Some services show the words while listening, then end by saying that they heard nothing.
        val nothing = result == SpeechEvent.Failed(SpeechProblem.NothingHeard)
        return if (nothing && now.heard.isNotBlank()) SpeechEvent.Heard(listOf(now.heard)) else result
    }
}

/** Listens for a command and shows how it goes. */
class VoiceFlow(
    private val speech: SpeechInput,
    private val settings: VoiceSettings,
    private val scope: CoroutineScope,
    correct: (options: List<String>) -> List<String> = { it },
    private val onHeard: (options: List<String>) -> Unit,
) {
    private val ear = Ear(speech, settings, correct)
    private var listening: Job? = null

    var card by mutableStateOf<VoiceCard?>(null)
        private set
    val loudness get() = ear.loudness

    fun start() = listen(ear.ways())

    fun allowOnline() {
        settings.online = OnlineVoice.IfNeeded
        listen(ear.onlineOnly())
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

    private fun listen(ways: List<Way>) {
        listening?.cancel()
        listening = scope.launch {
            when (val outcome = ear.listen(ways) { card = it }) {
                is Outcome.Heard -> {
                    card = null
                    onHeard(outcome.options)
                }
                is Outcome.Nothing -> card = outcome.card
            }
        }
    }
}
