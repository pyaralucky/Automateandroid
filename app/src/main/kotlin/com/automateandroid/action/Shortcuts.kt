package com.automateandroid.action

import android.content.Context
import com.automateandroid.phone.isMusicLink
import com.automateandroid.phone.simplified

/** A short name and what it stands for. */
data class Named(val name: String, val meaning: String)

// A hyphen inside a word, as in "x-ray", does not end the name.
private val separator = Regex("""\s*[:=–—]\s*|\s+-\s*|\s*-\s+""")
private val wordBreak = Regex("""[^\p{L}\p{M}\p{N}]+""")

/** One line such as "Home - 12 MG Road, Pune". Null if a part is missing. */
internal fun namedIn(line: String): Named? {
    val text = line.replace('\u00a0', ' ').trim()
    val end = separator.find(text) ?: return null
    val name = text.substring(0, end.range.first)
    val meaning = text.substring(end.range.last + 1).trim()
    // A line that is only a link has no name.
    if (name.none(Char::isLetter) || meaning.none(Char::isLetterOrDigit) || meaning.startsWith("//")) return null
    return Named(name, meaning)
}

/** The words of a name, without those in [skipped] at its start. */
private fun String.key(skipped: Set<String>) = simplified().split(wordBreak).filter { it.isNotEmpty() }.dropWhile { it in skipped }

/** Addresses by a short name, for "navigate home" or "take me to the clinic". */
class Places(context: Context) : SavedLines<Named>(context, "places", ::namedIn) {
    /** The saved address, or [place] itself if there is none. */
    fun address(place: String): String = all.find { it.name.key(small) == place.key(small) }?.meaning ?: place

    private companion object {
        val small = setOf("the", "my")
    }
}

/** Playlists by a short name, for "play my morning songs". */
class Playlists(context: Context) : SavedLines<Named>(context, "playlists", ::playlistIn) {
    /** The saved link or words, or null if there is none. */
    fun find(what: String): String? = key(what).let { wanted -> all.find { wanted.isNotEmpty() && key(it.name) == wanted }?.meaning }

    private fun key(name: String) = name.key(small).let { words -> if (words.size > 1) words.dropLastWhile { it == "playlist" } else words }

    private companion object {
        val small = setOf("the", "my", "some")
    }
}

/** What to play is a link to a music app, or words to search for there. */
internal fun playlistIn(line: String): Named? = namedIn(line)?.takeIf { "://" !in it.meaning || isMusicLink(it.meaning) }

/** Longer wording by a short name, so that "tell my wife I'm leaving" sends what was saved as "leaving". */
class ReadyMessages(context: Context) : SavedLines<Named>(context, "ready_messages", ::namedIn) {
    /** The saved wording, or [text] itself if there is none. */
    fun wording(text: String): String {
        val wanted = text.key(small)
        return all.find { wanted.isNotEmpty() && it.name.key(small) == wanted }?.meaning ?: text
    }

    private companion object {
        val small = setOf("i", "m", "am", "im")
    }
}
