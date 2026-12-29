package com.automateandroid.phone

import kotlinx.coroutines.flow.Flow

/** Turns speech into text using a speech service already on the phone. */
interface SpeechInput {
    /** The phone has a service that never sends audio away. Its language may still need a download. */
    val offlineAvailable: Boolean

    /** The phone has an ordinary service, which may send audio over the internet. */
    val onlineAvailable: Boolean

    val canDownloadOffline: Boolean

    /**
     * Listens for one sentence, starting when collected. [language] is a tag such as "en-IN".
     * Needs the microphone permission.
     */
    fun listen(offline: Boolean, language: String): Flow<SpeechEvent>

    /** Whether offline speech for [language] is on this phone, as far as the phone says. */
    suspend fun offlineStatus(language: String): OfflineStatus

    /** Asks the phone to download offline speech for [language]. */
    fun downloadOffline(language: String)
}

enum class OfflineStatus { Ready, Downloading, NotDownloaded, NotOffered, Unknown }

sealed interface SpeechEvent {
    /** The microphone is on. Words said before this are lost. */
    data object Ready : SpeechEvent

    /** How loud the sound is, from 0 to 1. */
    data class Level(val loudness: Float) : SpeechEvent

    /** What has been heard so far. */
    data class Partial(val text: String) : SpeechEvent

    /** The finished sentence. Other ways it could have been heard follow, best first. */
    data class Heard(val options: List<String>) : SpeechEvent

    data class Failed(val problem: SpeechProblem) : SpeechEvent
}

enum class SpeechProblem { NothingHeard, OfflineNotReady, NoConnection, Unavailable }
