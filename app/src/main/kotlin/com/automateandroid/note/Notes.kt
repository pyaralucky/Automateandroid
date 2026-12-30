package com.automateandroid.note

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.action.SavedLines
import com.automateandroid.action.SavedLinesCard
import com.automateandroid.brain.SensitiveCheck
import com.automateandroid.phone.simplified

private val wordBreak = Regex("""[^\p{L}\p{M}\p{N}]+""")
private val verb = Regex("""\s+(?:is|are|was|were)\s+""", RegexOption.IGNORE_CASE)
private val small = setOf("my", "the", "a", "an", "is", "are", "in", "of", "for", "to", "at", "on")

/** "Keys" and "key" are the same. */
internal fun String.keys(): Set<String> =
    simplified().split(wordBreak).filter { it.isNotEmpty() && it !in small }.map { if (it.length > 3) it.removeSuffix("s") else it }.toSet()

/** What the user asked Jarvis to remember, the newest last. Lines that name a password, bank or patient detail are refused. */
class Notes(context: Context) : SavedLines<String>(context, "notes", { line -> line.takeUnless(SensitiveCheck::namesSecret) }) {
    /** Replaces an older note about the same thing, such as where the car is. False if it is refused. */
    fun add(note: String): Boolean {
        val line = note.replace('\n', ' ').trim()
        val subject = line.subject()
        val kept = all.filterNot { it.equals(line, ignoreCase = true) || subject != null && it.subject() == subject }
        return save((kept + line).joinToString("\n")).isEmpty()
    }

    /** Notes with every word of [about], the newest first. */
    fun find(about: String): List<String> {
        val wanted = about.keys()
        return if (wanted.isEmpty()) emptyList() else all.filter { it.keys().containsAll(wanted) }.reversed()
    }

    fun forget(note: String) {
        save((all - note).joinToString("\n"))
    }

    private fun String.subject(): Set<String>? = verb.find(this)?.let { substring(0, it.range.first).keys() }?.takeIf { it.isNotEmpty() }
}

@Composable
fun NotesCard(notes: Notes, onClose: () -> Unit) =
    SavedLinesCard(notes, R.string.notes, R.string.notes_detail, R.string.notes_list, R.string.notes_refused, onClose)

/** The newest one is first. */
@Composable
fun FoundNotesCard(found: List<String>, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.notes)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
            found.forEachIndexed { place, note ->
                Text(note, style = if (place == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
            }
        }
    },
    confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
)
