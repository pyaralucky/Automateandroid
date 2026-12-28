package com.automateandroid.phone

import kotlinx.coroutines.flow.Flow

/** Turns speech into text using a speech service already on the phone. */
interface SpeechInput {
    /** The phone has a service that never sends audio away. Its language may still need a download. */
    val offlineAvailable: Boolean

    /** The phone has an ordinary service, which may send audio over the internet. */
    val onlineAvailable: Boolean

    val canDownloadOffline: Boolean

    /** Listens for one sentence, starting when collected. Needs the microphone permission. */
    fun listen(offline: Boolean): Flow<SpeechEvent>

    /** Asks the phone to download offline speech for its language. */
    fun downloadOffline()
}

sealed interface SpeechEvent {
    /** What has been heard so far. */
    data class Partial(val text: String) : SpeechEvent

    /** The finished sentence. Other ways it could have been heard follow, best first. */
    data class Heard(val options: List<String>) : SpeechEvent

    data class Failed(val problem: SpeechProblem) : SpeechEvent
}

enum class SpeechProblem { NothingHeard, OfflineNotReady, NoConnection, Unavailable }
