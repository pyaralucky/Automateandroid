package com.automateandroid.phone

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val START_MILLIS = 5_000L
private const val LONGEST_MILLIS = 60_000L

class AndroidSpeaker(context: Context) : Speaker, AutoCloseable {
    private val context = context.applicationContext
    private val audio = this.context.getSystemService(AudioManager::class.java)
    private val asAssistant = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // Music gets quieter while Jarvis speaks.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(asAssistant).build()

    /** Started with the first words, because the phone's speech engine takes memory. */
    private var engine: TextToSpeech? = null
    private var started = CompletableDeferred<Boolean>()

    /** Tells apart the sentences, because the end of one that was stopped can be reported after the next has begun. */
    private var sentences = 0

    override suspend fun speak(text: String, language: String): Boolean = withContext(Dispatchers.Main.immediate) {
        val engine = engine ?: TextToSpeech(context) { started.complete(it == TextToSpeech.SUCCESS) }.also {
            it.setAudioAttributes(asAssistant)
            engine = it
        }
        if (withTimeoutOrNull(START_MILLIS) { started.await() } != true || !engine.useOfflineVoice(language)) return@withContext false
        audio.requestAudioFocus(focus)
        try {
            // Some engines never say that they have finished.
            withTimeoutOrNull(LONGEST_MILLIS) { engine.say(text) } ?: false
        } finally {
            audio.abandonAudioFocusRequest(focus)
        }
    }

    override fun close() {
        engine?.shutdown()
        engine = null
        started = CompletableDeferred()
    }

    /** What is read out can hold names and plans, so a voice that works over the internet is never used. */
    private fun TextToSpeech.useOfflineVoice(language: String): Boolean {
        val wanted = Locale.forLanguageTag(language)
        if (setLanguage(wanted) < TextToSpeech.LANG_AVAILABLE && setLanguage(Locale.getDefault()) < TextToSpeech.LANG_AVAILABLE) return false
        val current = voice ?: return true
        if (!current.isNetworkConnectionRequired) return true
        val offline = voices.orEmpty()
            .filter { !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
            .filter { it.locale.language == wanted.language }
            .maxWithOrNull(compareBy({ it.locale.country == wanted.country }, { it.quality })) ?: return false
        return setVoice(offline) == TextToSpeech.SUCCESS
    }

    private suspend fun TextToSpeech.say(text: String): Boolean = suspendCancellableCoroutine { result ->
        val sentence = "jarvis ${++sentences}"
        fun finished(id: String?, spoken: Boolean) {
            if (id == sentence && result.isActive) result.resume(spoken)
        }
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) = finished(id, true)
            override fun onStop(id: String?, interrupted: Boolean) = finished(id, false)

            @Deprecated("Deprecated in Java")
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onError(id: String?) = finished(id, false)
            override fun onError(id: String?, error: Int) = finished(id, false)
        })
        result.invokeOnCancellation { stop() }
        if (speak(text.take(TextToSpeech.getMaxSpeechInputLength()), TextToSpeech.QUEUE_FLUSH, null, sentence) != TextToSpeech.SUCCESS) finished(sentence, false)
    }
}
