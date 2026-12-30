package com.automateandroid.daily

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.automateandroid.R
import com.automateandroid.action.SavedLines
import com.automateandroid.action.SavedLinesCard
import com.automateandroid.brain.ListName
import com.automateandroid.brain.SensitiveCheck
import com.automateandroid.note.keys

@get:StringRes
internal val ListName.title get() = if (this == ListName.Shopping) R.string.shopping_list else R.string.todo_list

/** Things to buy or to do, one on each line. Lines that name a password, bank or patient detail are refused. */
class Items(context: Context, val name: ListName) :
    SavedLines<String>(context, "list_${name.name.lowercase()}", { line -> line.takeUnless(SensitiveCheck::namesSecret) }) {

    /** Leaves out what is there already. False if one is refused, and then none is added. */
    fun add(items: List<String>): Boolean = save((all + items).distinctBy { it.lowercase() }.joinToString("\n")).isEmpty()

    /** What [said] means on this list: the item itself, or every item with all of its words. */
    fun find(said: String): List<String> {
        val wanted = said.keys()
        return all.filter { it.equals(said.trim(), ignoreCase = true) }
            .ifEmpty { if (wanted.isEmpty()) emptyList() else all.filter { it.keys().containsAll(wanted) } }
    }

    fun takeOff(items: Collection<String>) {
        save((all - items.toSet()).joinToString("\n"))
    }
}

/** Ticked items go only when the user taps Remove. [allTicked] is for clearing the whole list. */
@Composable
internal fun ItemsCard(items: Items, allTicked: Boolean, onClose: () -> Unit) {
    var ticked by remember { mutableStateOf(if (allTicked) items.all.toSet() else emptySet()) }
    var editing by remember { mutableStateOf(false) }
    if (editing) {
        SavedLinesCard(items, items.name.title, R.string.list_detail, R.string.list_items, R.string.notes_refused, { editing = false })
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(items.name.title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (items.all.isEmpty()) {
                    Text(stringResource(if (items.name == ListName.Shopping) R.string.shopping_empty else R.string.todo_empty))
                }
                items.all.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().toggleable(item in ticked, role = Role.Checkbox) { ticked = if (it) ticked + item else ticked - item },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(item in ticked, onCheckedChange = null)
                        Text(item, Modifier.itemPadding())
                    }
                }
            }
        },
        confirmButton = {
            if (ticked.isNotEmpty()) {
                Button({
                    items.takeOff(ticked)
                    ticked = emptySet()
                }) { Text(stringResource(R.string.remove_ticked)) }
            }
        },
        dismissButton = {
            TextButton({ editing = true }) { Text(stringResource(R.string.change_list)) }
            TextButton(onClose) { Text(stringResource(R.string.close)) }
        },
    )
}
