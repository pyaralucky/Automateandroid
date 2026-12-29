package com.automateandroid

import com.automateandroid.phone.OfflineStatus
import com.automateandroid.phone.SpeechEvent
import com.automateandroid.phone.SpeechInput
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.onCompletion

/** The test plays the speech service: it reads [log] and answers with [say] or [finish]. */
class FakeSpeech(
    override val offlineAvailable: Boolean = true,
    override val onlineAvailable: Boolean = true,
    override val canDownloadOffline: Boolean = true,
) : SpeechInput {
    val log = mutableListOf<String>()
    val languages = mutableListOf<String>()
    val statuses = mutableMapOf<String, OfflineStatus>()
    private var events = Channel<SpeechEvent>(Channel.UNLIMITED)

    override fun listen(offline: Boolean, language: String) = Channel<SpeechEvent>(Channel.UNLIMITED).let {
        log += if (offline) "listen offline" else "listen online"
        languages += language
        events = it
        it.trySend(SpeechEvent.Ready)
        it.consumeAsFlow().onCompletion { log += "stopped" }
    }

    override suspend fun offlineStatus(language: String) = statuses[language] ?: OfflineStatus.NotDownloaded

    override fun downloadOffline(language: String) {
        log += "download"
        languages += language
    }

    fun say(event: SpeechEvent) {
        events.trySend(event)
    }

    fun finish(event: SpeechEvent) {
        say(event)
        events.close()
    }
}
