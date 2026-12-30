package com.automateandroid.brain

/** What the phone wrote down, and what the user had really said. */
data class Lesson(val heard: String, val meant: String)

private val word = Regex("""[\p{L}\p{M}\p{N}]+""")

private fun String.keys() = word.findAll(this).map { it.value.lowercase() }.toList()

/** The same words, whatever the capitals, commas and dots. */
fun String.sameWords(other: String) = keys() == other.keys()

/** Puts right what the phone keeps hearing wrongly, from examples the user has given. */
object LessonRules {
    // Too common to be swapped inside other sentences.
    private val common = (
        "a an the my me i to at in on of for by and or is are it that this up call phone ring text message sms tell send open start play " +
            "set add show remind reminder alarm timer navigate take what where when turn off am pm"
        ).split(' ').toSet()

    /** A yes or no stays as it was heard, because it can agree to a call or a message. */
    fun mayTeach(lesson: Lesson): Boolean =
        lesson.heard.keys().isNotEmpty() && lesson.meant.keys().isNotEmpty() && !lesson.heard.sameWords(lesson.meant) &&
            !lesson.heard.isAnswer() && !lesson.meant.isAnswer()

    /** [options] are ways a sentence could have been heard, best first. The same comes back, with what the user has taught added. */
    fun correct(options: List<String>, lessons: List<Lesson>): List<String> {
        val best = options.firstOrNull() ?: return options
        val whole = lessons.lastOrNull { it.heard.sameWords(best) }?.meant
        val swaps = lessons.mapNotNull(::swap).filterNot { (from, to) -> from.isAnswer() || to.isAnswer() }
        val corrected = options.map { option -> swaps.fold(option) { text, (from, to) -> text.swapped(from, to) } } - options.toSet()
        // A word that was wrong once may be right in another command, so a clear command goes first as it was heard.
        val clear = PhoneRules.understand(best) != null
        return (listOfNotNull(whole) + if (clear) options + corrected else corrected + options).distinctBy { it.keys() }
    }

    /** Whether Jarvis would do what [wanted] says after hearing [options]. */
    fun understoodAs(wanted: String, options: List<String>): Boolean {
        if (options.firstOrNull()?.sameWords(wanted) == true) return true
        val command = PhoneRules.understand(wanted) ?: return false
        val heard = options.mapNotNull(PhoneRules::understand)
        return command in heard && heard.first()::class == command::class
    }

    /** The part that differs: "pria" and "Priya" for "call pria" and "call Priya". Null if it is of no use in other sentences. */
    private fun swap(lesson: Lesson): Pair<String, String>? {
        val heard = word.findAll(lesson.heard).map { it.value }.toList()
        val meant = word.findAll(lesson.meant).map { it.value }.toList()
        fun same(one: String, other: String) = one.equals(other, ignoreCase = true)
        val start = heard.zip(meant).takeWhile { (one, other) -> same(one, other) }.size
        val end = heard.drop(start).reversed().zip(meant.drop(start).reversed()).takeWhile { (one, other) -> same(one, other) }.size
        val from = heard.subList(start, heard.size - end)
        val to = meant.subList(start, meant.size - end)
        if (to.isEmpty() || from.sumOf { it.length } < 3 || from.all { it.lowercase() in common }) return null
        return from.joinToString(" ") to to.joinToString(" ")
    }

    private fun String.swapped(from: String, to: String): String {
        val wanted = from.keys()
        val found = word.findAll(this).toList()
        val at = found.map { it.value.lowercase() }.windowed(wanted.size).indexOf(wanted)
        return if (at < 0) this else replaceRange(found[at].range.first..found[at + wanted.size - 1].range.last, to)
    }

    private fun String.isAnswer() = Answers.yesOrNo(listOf(this)) != null
}
