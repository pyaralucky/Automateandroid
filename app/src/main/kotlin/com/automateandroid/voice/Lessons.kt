package com.automateandroid.voice

import android.content.Context
import androidx.compose.runtime.Composable
import com.automateandroid.R
import com.automateandroid.action.SavedLines
import com.automateandroid.action.SavedLinesCard
import com.automateandroid.brain.Lesson
import com.automateandroid.brain.LessonRules
import com.automateandroid.brain.SensitiveCheck
import com.automateandroid.brain.sameWords

private const val SIGN = " = "
private const val MOST_KEPT = 200

/** One line such as "call pria = call Priya". Null if it may not be kept. */
internal fun lessonIn(line: String): Lesson? {
    val at = line.indexOf(SIGN)
    if (at < 0) return null
    val lesson = Lesson(line.substring(0, at).trim(), line.substring(at + SIGN.length).trim())
    return lesson.takeIf { LessonRules.mayTeach(it) && !SensitiveCheck.isSensitive(it.heard) && !SensitiveCheck.isSensitive(it.meant) }
}

/** What the user has taught Jarvis about how they speak, the newest last. */
class Lessons(context: Context) : SavedLines<Lesson>(context, "voice_lessons", ::lessonIn) {
    /** False if it is refused, for example because it looks like a password. */
    fun add(heard: String, meant: String): Boolean {
        val lesson = Lesson(heard.onOneLine(), meant.onOneLine())
        // A lesson that led to these wrong words is put right too.
        val kept = all.filterNot { it.heard.sameWords(lesson.heard) }
            .map { if (it.meant.sameWords(lesson.heard)) it.copy(meant = lesson.meant) else it }
            .filter(LessonRules::mayTeach)
        val lines = (kept + lesson).takeLast(MOST_KEPT).map { it.heard + SIGN + it.meant }
        return save(lines.joinToString("\n")).isEmpty()
    }

    fun correct(options: List<String>) = LessonRules.correct(options, all)

    private fun String.onOneLine() = replace(Regex("""[\s=]+"""), " ").trim()
}

@Composable
fun LessonsCard(lessons: Lessons, onClose: () -> Unit) =
    SavedLinesCard(lessons, R.string.lessons, R.string.lessons_detail, R.string.lessons_list, R.string.lessons_unclear, onClose)
