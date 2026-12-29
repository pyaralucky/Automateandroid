package com.automateandroid.home

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.look.FullScreen
import com.automateandroid.look.HeaderHeight
import com.automateandroid.look.WideButton
import com.automateandroid.phone.InstalledApp
import com.automateandroid.phone.PhoneControl
import kotlinx.coroutines.launch

/** The room the box for commands takes at the bottom of the home screen. */
internal val CommandBoxSpace = 82.dp

@Composable
fun AppsHeader(onClose: () -> Unit) =
    Row(Modifier.fillMaxWidth().height(HeaderHeight), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(R.string.all_apps), style = MaterialTheme.typography.headlineSmall)
        IconTile(R.drawable.ic_close, stringResource(R.string.back_to_home), onClose)
    }

/** [showLetters] adds the first letters, on the left to read and on the right to jump to. */
@Composable
fun AppList(
    apps: List<InstalledApp>,
    phone: PhoneControl,
    state: LazyListState,
    showLetters: Boolean,
    onOpen: (InstalledApp) -> Unit,
    modifier: Modifier = Modifier,
) = Row(modifier.padding(top = 8.dp)) {
    LazyColumn(Modifier.weight(1f).fillMaxHeight(), state) {
        itemsIndexed(apps, key = { _, app -> app.key }) { index, app ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onLongClickLabel = stringResource(R.string.app_info, app.label),
                        onLongClick = { phone.openAppInfo(app) },
                        onClick = { onOpen(app) },
                    )
                    .heightIn(min = 56.dp),
                Arrangement.spacedBy(16.dp),
                Alignment.CenterVertically,
            ) {
                if (showLetters) {
                    val startsLetter = index == 0 || apps[index - 1].letter != app.letter
                    Text(
                        if (startsLetter) app.letter else "",
                        Modifier.width(18.dp).clearAndSetSemantics {},
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                AppGlyph(app, phone, 32.dp)
                Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    if (showLetters) LetterRail(apps, state)
}

/** Touching or sliding along the letters jumps through the list. Screen readers can search instead. */
@Composable
private fun LetterRail(apps: List<InstalledApp>, state: LazyListState) {
    val scope = rememberCoroutineScope()
    val starts = remember(apps) { apps.withIndex().distinctBy { it.value.letter }.map { it.value.letter to it.index } }
    if (starts.size < 2) return
    Column(
        Modifier
            .fillMaxHeight()
            .width(32.dp)
            .pointerInput(starts) {
                awaitEachGesture {
                    fun jump(y: Float) {
                        val place = (y / size.height * starts.size).toInt().coerceIn(starts.indices)
                        scope.launch { state.scrollToItem(starts[place].second) }
                    }
                    jump(awaitFirstDown().position.y)
                    do {
                        val change = awaitPointerEvent().changes.first()
                        change.consume()
                        jump(change.position.y)
                    } while (change.pressed)
                }
            }
            .clearAndSetSemantics {},
    ) {
        starts.forEach { (letter, _) ->
            Text(
                letter,
                Modifier.weight(1f).fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private val InstalledApp.letter get() = label.trim().firstOrNull()?.takeIf(Char::isLetter)?.uppercase() ?: "#"

/** Finds an app or takes a typed command. */
@Composable
fun CommandBox(query: String, onChange: (String) -> Unit, onGo: () -> Unit) = TextField(
    value = query,
    onValueChange = onChange,
    modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp).heightIn(min = 56.dp),
    placeholder = { Text(stringResource(R.string.command_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    trailingIcon = {
        if (query.isNotEmpty()) TextButton({ onChange("") }) { Text(stringResource(R.string.clear_search)) }
    },
    singleLine = true,
    shape = TileShape,
    colors = TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    ),
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
    keyboardActions = KeyboardActions(onGo = { onGo() }),
)

/** Each of [items] is a label and what it opens. */
@Composable
fun SettingsScreen(items: List<Pair<Int, () -> Unit>>, onClose: () -> Unit) = FullScreen(onClose) {
    Column(Modifier.padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(HeaderHeight), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineSmall)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp), Arrangement.spacedBy(10.dp)) {
            items.forEach { (label, open) ->
                WideButton(stringResource(label), {
                    onClose()
                    open()
                })
            }
        }
        WideButton(stringResource(R.string.close), onClose)
    }
}
