package com.automateandroid.phone

/** One number of one contact. [label] is the kind of number, such as "Mobile", if the phone knows it. */
data class PhoneEntry(val name: String, val number: String, val label: String = "")

/**
 * Entries whose contact name contains every word of [wanted]. Only if there are none, entries where
 * the words begin a word in the name, so "Rav" finds "Ravi". An exact name comes first, but others
 * are kept: "Ravi" matches both "Ravi" and "Ravi Kumar", and the user has to choose.
 */
fun matchContacts(entries: List<PhoneEntry>, wanted: String): List<PhoneEntry> {
    val words = wanted.words()
    if (words.isEmpty()) return emptyList()
    val whole = entries.filter { it.name.words().containsAll(words) }
    val found = whole.ifEmpty {
        entries.filter { entry -> words.all { word -> entry.name.words().any { it.startsWith(word) } } }
    }
    return found
        .distinctBy { it.name.words() to it.number.sameNumberKey() }
        .sortedWith(compareBy({ it.name.words() != words }, { it.name.simplified() }))
}

/** True if every word of [wanted] is a whole word of this contact's name. */
fun PhoneEntry.isCalled(wanted: String): Boolean = wanted.words().let { it.isNotEmpty() && name.words().containsAll(it) }

/** The number in [text] if it is nothing but a phone number, or null. */
fun phoneNumberIn(text: String): String? =
    text.trim().takeIf { it.matches(phoneNumber) && it.count(Char::isDigit) >= 3 }

// No * or #, so a typed command can never run a network code.
private val phoneNumber = Regex("""\+?[0-9 ()\-]+""")

private val wordBreak = Regex("""[^\p{L}\p{M}\p{N}]+""")

internal fun String.words() = simplified().split(wordBreak).filter { it.isNotEmpty() }

/** The same for a number saved with and without its country code. */
internal fun String.sameNumberKey(): String {
    if (any { it == '*' || it == '#' }) return this
    val digits = filter(Char::isDigit)
    return if (digits.length > 10) digits.takeLast(10) else digits
}
