package com.automateandroid.phone

private val spellings = listOf(
    "x" to "ks", "ck" to "k", "ch" to "C", "ph" to "f", "sh" to "s", "bh" to "b", "dh" to "d", "th" to "t", "gh" to "g",
    "kh" to "k", "jh" to "j", "c" to "k", "q" to "k", "z" to "j", "w" to "v", "v" to "b", "ee" to "i", "y" to "i", "oo" to "u", "ou" to "u",
    "ai" to "e", "ei" to "e", "au" to "o",
)
private val repeated = Regex("""(.)\1+""")

/** How a name roughly sounds, so "Laxman" and "Lakshman", or "Ravi" and "Rabi", come out the same. */
private fun String.sound(): String =
    spellings.fold(simplified().filter(Char::isLetterOrDigit)) { text, (from, to) -> text.replace(from, to) }.replace(repeated, "$1")

/** 0 when two names sound the same, more when they differ a little, and null when they are different names. */
fun soundDistance(one: String, other: String): Int? {
    val a = one.sound()
    val b = other.sound()
    if (a.isEmpty() || b.isEmpty()) return null
    val allowed = when (minOf(a.length, b.length)) {
        in 0..3 -> 0
        in 4..6 -> 1
        else -> 2
    }
    return editDistance(a, b).takeIf { it <= allowed }
}

private val vowels = Regex("[aeiou]")

/** Two names that differ only in their vowels, as "Blinkit" and "blanket" or "Claude" and "cloud" do. Too short names do not count. */
fun sameConsonants(one: String, other: String): Boolean {
    val a = one.sound().replace(vowels, "").replace(repeated, "$1")
    return a.length >= 3 && a == other.sound().replace(vowels, "").replace(repeated, "$1")
}

/** Contacts that sound like [wanted], the closest first. Only guesses, so the user has to pick one. */
fun similarContacts(entries: List<PhoneEntry>, wanted: String): List<PhoneEntry> {
    val words = wanted.words()
    if (words.isEmpty()) return emptyList()
    return entries
        .mapNotNull { entry -> distance(words, entry.name.words())?.let { entry to it } }
        .sortedWith(compareBy({ it.second }, { it.first.name.simplified() }))
        .map { it.first }
        .distinctBy { it.name.words() to it.number.sameNumberKey() }
        .take(8)
}

private fun distance(wanted: List<String>, name: List<String>): Int? {
    val each = wanted.map { word -> name.mapNotNull { soundDistance(word, it) }.minOrNull() }
    if (null !in each) return each.sumOf { it ?: 0 }
    // Speech may split one name into two words, or join two into one.
    val joined = wanted.joinToString("")
    return (name + name.joinToString("")).mapNotNull { soundDistance(joined, it) }.minOrNull()
}

/** The number of letters to add, remove or change to turn [a] into [b]. */
private fun editDistance(a: String, b: String): Int {
    var row = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        val next = IntArray(b.length + 1)
        next[0] = i + 1
        for (j in b.indices) next[j + 1] = minOf(row[j] + if (a[i] == b[j]) 0 else 1, row[j + 1] + 1, next[j] + 1)
        row = next
    }
    return row[b.length]
}
