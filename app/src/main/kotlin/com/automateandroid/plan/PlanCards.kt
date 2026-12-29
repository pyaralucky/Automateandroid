package com.automateandroid.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.phone.Reminder
import java.time.LocalDateTime

@Composable
internal fun PlanCards(
    card: PlanCard?,
    onTime: (what: String, time: LocalDateTime) -> Unit,
    onAskClaude: (() -> Unit)?,
    onDelete: (Reminder) -> Unit,
    onRing: (Boolean) -> Unit,
    onOpenAppInfo: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    when (card) {
        null -> Unit
        is PlanCard.AskWhen -> Card(
            stringResource(R.string.remind_when),
            onClose,
            closeLabel = R.string.cancel,
            action = { if (onAskClaude != null) TextButton(onAskClaude) { Text(stringResource(R.string.ask_claude)) } },
        ) {
            Text(card.what, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.remind_when_detail))
            val now = LocalDateTime.now()
            listOf(
                R.string.in_half_an_hour to now.plusMinutes(30),
                R.string.in_two_hours to now.plusHours(2),
                R.string.tomorrow_at_nine to now.toLocalDate().plusDays(1).atTime(9, 0),
            ).forEach { (label, time) ->
                OutlinedButton({ onTime(card.what, time) }, Modifier.fillMaxWidth()) { Text(stringResource(label)) }
            }
        }
        PlanCard.NotificationsOff -> Card(
            stringResource(R.string.notifications_off),
            onClose,
            action = { Button(onOpenAppInfo) { Text(stringResource(R.string.open_settings)) } },
        ) { Text(stringResource(R.string.notifications_off_detail)) }
        is PlanCard.Reminders -> Card(stringResource(R.string.reminders), onClose) {
            Row(
                Modifier.fillMaxWidth().toggleable(card.ring, role = Role.Switch, onValueChange = onRing),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ring_aloud))
                    Text(stringResource(R.string.ring_aloud_detail), style = MaterialTheme.typography.bodySmall)
                }
                Switch(card.ring, onCheckedChange = null)
            }
            if (card.all.isEmpty()) Text(stringResource(R.string.no_reminders))
            card.all.forEach { reminder ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Item(context.dayAndTime(reminder.time.local()), reminder.text, Modifier.weight(1f))
                    TextButton({ onDelete(reminder) }) { Text(stringResource(R.string.delete)) }
                }
            }
        }
        is PlanCard.Day -> Card(context.day(card.date), onClose) {
            val events = card.events.orEmpty()
            val allDay = events.filter { it.start == null }.map { it.title to it.place }
            allDay.forEach { (title, place) -> Item(stringResource(R.string.all_day), title.orNoTitle(), place = place) }
            val timed = events.mapNotNull { event -> event.start?.let { Triple(it, event.title.orNoTitle(), event.place) } } +
                card.reminders.map { Triple(it.time, stringResource(R.string.reminder_item, it.text), "") }
            timed.sortedBy { it.first }.forEach { (time, title, place) ->
                // An event from the day before can still be going on.
                val start = if (time.local().toLocalDate() == card.date) context.clock(time) else context.dayAndTime(time.local())
                Item(start, title, place = place)
            }
            when {
                card.events == null -> Text(stringResource(R.string.calendar_not_allowed))
                allDay.isEmpty() && timed.isEmpty() -> Text(stringResource(R.string.nothing_planned))
            }
        }
    }
}

@Composable
private fun String.orNoTitle() = ifBlank { stringResource(R.string.no_title) }

@Composable
private fun Item(time: String, title: String, modifier: Modifier = Modifier, place: String = "") = Column(modifier) {
    Text(time, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Text(title)
    if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Card(
    title: String,
    onClose: () -> Unit,
    closeLabel: Int = R.string.close,
    action: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = { Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) { content() } },
    confirmButton = action,
    dismissButton = { TextButton(onClose) { Text(stringResource(closeLabel)) } },
)
