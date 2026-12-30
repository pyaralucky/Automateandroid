package com.automateandroid.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.brain.LessonRules

/** Practice: the user says a sentence that Jarvis knows, so that it learns how the phone hears them. */
class Teaching(private val sentences: List<String>) {
    private var place by mutableIntStateOf(0)

    /** The user's own sentence, used instead of the ready ones while it is not empty. */
    var own by mutableStateOf("")
        private set

    val sentence get() = own.trim().ifEmpty { sentences[place] }

    /** What the phone heard, with other ways it could have been. Null until the user has spoken. */
    var heard by mutableStateOf<List<String>?>(null)

    fun write(text: String) {
        own = text
        heard = null
    }

    fun next() {
        if (own.isBlank()) place = (place + 1) % sentences.size
        write("")
    }
}

@Composable
fun TeachCard(teaching: Teaching, lessons: Lessons, onSpeak: () -> Unit, onShowLessons: () -> Unit, onClose: () -> Unit) {
    val heard = teaching.heard
    val right = heard != null && LessonRules.understoodAs(teaching.sentence, lessons.correct(heard))
    // Shown until the next sentence is tried.
    var saved by remember(heard) { mutableStateOf(false) }
    var refused by remember(heard) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.teach)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.teach_detail), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.teach_say, teaching.sentence), style = MaterialTheme.typography.titleLarge)
                if (heard != null) {
                    Text(stringResource(R.string.recent_heard, heard.first()))
                    Text(
                        stringResource(
                            when {
                                saved -> R.string.teach_saved
                                refused -> R.string.teach_refused
                                right -> R.string.teach_right
                                else -> R.string.teach_wrong
                            },
                        ),
                    )
                    TextButton(onSpeak) { Text(stringResource(R.string.teach_again)) }
                }
                OutlinedTextField(
                    value = teaching.own,
                    onValueChange = teaching::write,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.teach_own)) },
                )
                if (lessons.all.isNotEmpty()) {
                    TextButton(onShowLessons) { Text(stringResource(R.string.teach_show, lessons.all.size)) }
                }
            }
        },
        confirmButton = {
            when {
                heard == null -> Button(onSpeak) { Text(stringResource(R.string.teach_speak)) }
                right || saved || refused -> Button(teaching::next) { Text(stringResource(R.string.teach_next)) }
                else -> Button({ if (lessons.add(heard.first(), teaching.sentence)) saved = true else refused = true }) {
                    Text(stringResource(R.string.teach_remember))
                }
            }
        },
        dismissButton = {
            if (heard == null || !(right || saved || refused)) TextButton(teaching::next) { Text(stringResource(R.string.teach_skip)) }
            TextButton(onClose) { Text(stringResource(R.string.close)) }
        },
    )
}
