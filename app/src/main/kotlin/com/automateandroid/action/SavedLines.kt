package com.automateandroid.action

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.automateandroid.R

/**
 * A list the user writes as plain text, one item a line. It is kept only in this app's private
 * storage, which is left out of backups, and is never sent to Claude.
 */
abstract class SavedLines<T : Any>(context: Context, file: String, private val read: (line: String) -> T?) {
    private val stored = context.getSharedPreferences(file, Context.MODE_PRIVATE)

    /** The list as the user wrote it. */
    var text by mutableStateOf(stored.getString("list", "").orEmpty())
        private set

    val all: List<T> get() = text.lines().filter(String::isNotBlank).mapNotNull(read)

    /** True for a line that was only copied along with the list. */
    protected open fun ignores(line: String) = false

    /** Saves the list, or saves nothing and returns the lines that are not complete. */
    fun save(list: String): List<String> {
        val lines = list.lines().map(String::trim).filter { it.isNotEmpty() && !ignores(it) }
        val unclear = lines.filter { read(it) == null }
        if (unclear.isEmpty()) {
            text = lines.joinToString("\n")
            stored.edit { putString("list", text) }
        }
        return unclear
    }
}

/** [problem] is shown above the lines that are not complete. */
@Composable
fun SavedLinesCard(
    lines: SavedLines<*>,
    @StringRes title: Int,
    @StringRes detail: Int,
    @StringRes example: Int,
    @StringRes problem: Int,
    onClose: () -> Unit,
    onSaved: () -> Unit = {},
) {
    var list by remember { mutableStateOf(lines.text) }
    var unclear by remember { mutableStateOf(emptyList<String>()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(detail))
                OutlinedTextField(
                    value = list,
                    onValueChange = {
                        list = it
                        unclear = emptyList()
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text(stringResource(example)) },
                    isError = unclear.isNotEmpty(),
                    supportingText = if (unclear.isEmpty()) null else {
                        { Text(stringResource(problem, unclear.joinToString("\n"))) }
                    },
                    minLines = 4,
                    maxLines = 10,
                )
            }
        },
        confirmButton = {
            Button({
                unclear = lines.save(list)
                if (unclear.isEmpty()) {
                    onClose()
                    onSaved()
                }
            }) { Text(stringResource(R.string.save_list)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun PeopleCard(people: People, onClose: () -> Unit) =
    SavedLinesCard(people, R.string.family, R.string.family_detail, R.string.family_list, R.string.family_unclear, onClose)

@Composable
fun PlacesCard(places: Places, onClose: () -> Unit) =
    SavedLinesCard(places, R.string.places, R.string.places_detail, R.string.places_list, R.string.places_unclear, onClose)

@Composable
fun ReadyMessagesCard(messages: ReadyMessages, onClose: () -> Unit) =
    SavedLinesCard(messages, R.string.ready, R.string.ready_detail, R.string.ready_list, R.string.ready_unclear, onClose)

@Composable
fun PlaylistsCard(playlists: Playlists, onClose: () -> Unit) =
    SavedLinesCard(playlists, R.string.playlists, R.string.playlists_detail, R.string.playlists_list, R.string.playlists_unclear, onClose)
