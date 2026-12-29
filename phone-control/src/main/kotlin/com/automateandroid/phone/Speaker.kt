package com.automateandroid.phone

/** Reads text aloud with a voice that is on the phone. */
interface Speaker {
    /**
     * Returns when [text] has been spoken, and stops speaking if it is cancelled. [language] is a tag
     * such as "en-IN". False if the phone could not say it.
     */
    suspend fun speak(text: String, language: String): Boolean

    object Silent : Speaker {
        override suspend fun speak(text: String, language: String) = false
    }
}
