package com.automateandroid.action

import android.content.Context
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.phoneNumberIn
import com.automateandroid.phone.simplified

private val my = Regex("""^\s*my\s+""", RegexOption.IGNORE_CASE)
private val numberInLine = Regex("""\+?[0-9][0-9 ()\-]*[0-9]""")
private val edges = Regex("""^[^\p{L}\p{M}\p{N}]+|[^\p{L}\p{M}\p{N}.)]+$""")

// Only words that are never someone's name. "Anna" is left out for that reason.
private val sameRelation = listOf(
    setOf("mother", "mom", "mum", "mummy", "mommy", "amma", "maa"),
    setOf("father", "dad", "daddy", "papa", "nanna", "appa"),
    setOf("sister", "sis"),
    setOf("brother", "bro"),
)

/** "wife" for "my wife". */
internal fun String.withoutMy() = replace(my, "")

/** Other words copied along with the list, such as "Remember these numbers for me". */
private fun String.isSentence() = none(Char::isDigit) && split(' ').count { it.isNotEmpty() } > 4

/** One line such as "My Wife - 98765 43210", with the number first or last. Null if a part is missing. */
internal fun personIn(line: String): PhoneEntry? {
    val text = line.replace('\u00a0', ' ')
    val found = numberInLine.findAll(text).lastOrNull { phoneNumberIn(it.value) != null } ?: return null
    // A network code such as *21*98765# must never be dialled.
    if ('*' in text || '#' in text) return null
    val name = text.removeRange(found.range).replace(edges, "")
    return if (name.any(Char::isLetter)) PhoneEntry(name, found.value) else null
}

/** People the user calls by what they are, such as "my wife", with the number to use. */
class People(context: Context) : SavedLines<PhoneEntry>(context, "people", ::personIn) {
    override fun ignores(line: String) = line.isSentence()

    /** Everyone saved as exactly [who], or, if nobody is, as another word for the same relation. */
    fun find(who: String): List<PhoneEntry> {
        val wanted = who.key()
        val words = sameRelation.find { wanted in it }.orEmpty()
        return all.filter { it.name.key() == wanted }.ifEmpty { all.filter { it.name.key() in words } }
    }

    private fun String.key() = simplified().trim().withoutMy().trim()
}
