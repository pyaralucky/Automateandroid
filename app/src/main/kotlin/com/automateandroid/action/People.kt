package com.automateandroid.action

import android.content.Context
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

/**
 * People the user calls by what they are, such as "my wife", with the number to use. It is kept only
 * in this app's private storage, which is left out of backups, and is never sent to Claude.
 */
class People(context: Context) {
    private val stored = context.getSharedPreferences("people", Context.MODE_PRIVATE)

    /** The list as the user wrote it, one person a line. */
    var text by mutableStateOf(stored.getString("list", "").orEmpty())
        private set

    val all: List<PhoneEntry> get() = text.lines().mapNotNull(::personIn)

    /** Everyone saved as exactly [who], or, if nobody is, as another word for the same relation. */
    fun find(who: String): List<PhoneEntry> {
        val wanted = who.key()
        val words = sameRelation.find { wanted in it }.orEmpty()
        return all.filter { it.name.key() == wanted }.ifEmpty { all.filter { it.name.key() in words } }
    }

    /** Saves the list, or saves nothing and returns the lines that have no name or no number. */
    fun save(list: String): List<String> {
        val lines = list.lines().map(String::trim).filter { it.isNotEmpty() && !it.isSentence() }
        val unclear = lines.filter { personIn(it) == null }
        if (unclear.isEmpty()) {
            text = lines.joinToString("\n")
            stored.edit { putString("list", text) }
        }
        return unclear
    }

    private fun String.key() = simplified().trim().withoutMy().trim()
}

@Composable
fun PeopleCard(people: People, onClose: () -> Unit) {
    var list by remember { mutableStateOf(people.text) }
    var unclear by remember { mutableStateOf(emptyList<String>()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.family)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.family_detail))
                OutlinedTextField(
                    value = list,
                    onValueChange = {
                        list = it
                        unclear = emptyList()
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text(stringResource(R.string.family_list)) },
                    isError = unclear.isNotEmpty(),
                    supportingText = if (unclear.isEmpty()) null else {
                        { Text(stringResource(R.string.family_unclear, unclear.joinToString("\n"))) }
                    },
                    minLines = 4,
                    maxLines = 10,
                )
            }
        },
        confirmButton = {
            Button({
                unclear = people.save(list)
                if (unclear.isEmpty()) onClose()
            }) { Text(stringResource(R.string.save_list)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
