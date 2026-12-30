package com.automateandroid.daily

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.automateandroid.R
import com.automateandroid.action.People
import com.automateandroid.action.nameOrNumber
import com.automateandroid.brain.AddBill
import com.automateandroid.brain.AddToList
import com.automateandroid.brain.CallBack
import com.automateandroid.brain.ClearList
import com.automateandroid.brain.DailyCommand
import com.automateandroid.brain.DrinkWater
import com.automateandroid.brain.ListName
import com.automateandroid.brain.ShowList
import com.automateandroid.brain.ShowMissedCalls
import com.automateandroid.brain.ShowSpending
import com.automateandroid.brain.Spend
import com.automateandroid.brain.TakeOffList
import com.automateandroid.phone.PhoneControl
import com.automateandroid.phone.PhoneEntry
import com.automateandroid.phone.isSameNumber
import com.automateandroid.plan.dayAndTime
import com.automateandroid.plan.local
import com.automateandroid.plan.words
import com.automateandroid.voice.Talk
import java.time.LocalDate
import kotlinx.coroutines.launch

internal fun Modifier.itemPadding() = padding(vertical = 8.dp, horizontal = 8.dp)

private sealed interface DailyCard {
    data class OfList(val list: ListName, val allTicked: Boolean) : DailyCard
    data class OfExpenses(val asked: ShowSpending) : DailyCard
    data class OfCalls(val callers: List<PhoneEntry>) : DailyCard
    data object CallsNotAllowed : DailyCard
}

/**
 * Shows the cards for lists, expenses and missed calls, and returns the function that carries out a
 * command. [onCall] has to ask the user before it calls.
 */
@Composable
fun rememberDaily(
    phone: PhoneControl,
    people: People,
    talk: Talk,
    homePresses: Int,
    onCall: (PhoneEntry) -> Unit,
    onWater: (DrinkWater) -> Unit,
    onBill: (AddBill) -> Unit,
): (DailyCommand) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lists = remember { ListName.entries.associateWith { Items(context, it) } }
    val expenses = remember { Expenses(context) }
    var card by remember { mutableStateOf<DailyCard?>(null) }
    var waiting by remember { mutableStateOf<DailyCommand?>(null) }

    fun tell(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        talk.say(message)
    }

    fun missedCalls(command: DailyCommand) {
        scope.launch {
            val callers = phone.missedCalls().map { call ->
                // The user's own word for someone comes before the name in the contacts.
                val name = people.all.find { isSameNumber(it.number, call.number) }?.name ?: call.name
                PhoneEntry(name, call.number, context.getString(R.string.missed_at, context.dayAndTime(call.time.local())))
            }
            when {
                callers.isEmpty() -> tell(context.getString(R.string.no_missed_calls))
                command == CallBack -> onCall(callers.first())
                else -> {
                    card = DailyCard.OfCalls(callers)
                    talk.say(context.getString(R.string.last_missed_call, callers.first().nameOrNumber(), callers.first().label))
                }
            }
        }
    }

    val askCallLog = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        val command = waiting
        waiting = null
        if (!granted) {
            card = DailyCard.CallsNotAllowed
            talk.say(context.getString(R.string.calls_not_allowed))
        } else if (command != null) {
            missedCalls(command)
        }
    }

    LaunchedEffect(homePresses) { card = null }

    val close = { card = null }
    when (val open = card) {
        null -> Unit
        is DailyCard.OfList -> ItemsCard(lists.getValue(open.list), open.allTicked, close)
        is DailyCard.OfExpenses -> ExpensesCard(expenses, open.asked, close)
        is DailyCard.OfCalls -> MissedCallsCard(open.callers, close) {
            close()
            onCall(it)
        }
        DailyCard.CallsNotAllowed -> AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.calls_not_allowed)) },
            text = { Text(stringResource(R.string.calls_not_allowed_detail)) },
            confirmButton = {
                Button({
                    close()
                    if (!phone.openCallHistory()) tell(context.getString(R.string.cannot_open_calls))
                }) { Text(stringResource(R.string.open_calls)) }
            },
            dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
        )
    }

    return { command ->
        when (command) {
            is AddToList -> {
                val added = lists.getValue(command.list).add(command.items)
                tell(
                    if (added) context.getString(R.string.added_to_list, context.getString(command.list.title), command.items.joinToString(", "))
                    else context.getString(R.string.note_refused),
                )
            }
            is TakeOffList -> {
                val list = lists.getValue(command.list)
                val found = list.find(command.item)
                when (found.size) {
                    0 -> tell(context.getString(R.string.not_on_list, context.getString(command.list.title), command.item))
                    1 -> {
                        list.takeOff(found)
                        tell(context.getString(R.string.taken_off_list, context.getString(command.list.title), found.single()))
                    }
                    // The user picks which ones.
                    else -> card = DailyCard.OfList(command.list, allTicked = false)
                }
            }
            is ShowList -> {
                val items = lists.getValue(command.list).all
                card = DailyCard.OfList(command.list, allTicked = false)
                val name = context.getString(command.list.title)
                talk.say(if (items.isEmpty()) context.getString(R.string.list_is_empty, name) else context.getString(R.string.list_has, name, items.joinToString(", ")))
            }
            is ClearList -> {
                card = DailyCard.OfList(command.list, allTicked = true)
                talk.say(context.getString(R.string.tap_remove))
            }
            is Spend -> {
                val expense = Expense(LocalDate.now().minusDays(command.daysAgo.toLong()), command.paise, command.what)
                tell(if (expenses.add(expense)) command.label(context) else context.getString(R.string.note_refused))
            }
            is ShowSpending -> {
                card = DailyCard.OfExpenses(command)
                val total = rupees(expenses.find(command.period, command.about).sumOf { it.paise })
                talk.say(context.getString(R.string.spent_in, command.label(context), total))
            }
            is DrinkWater -> onWater(command)
            is AddBill -> onBill(command)
            CallBack, ShowMissedCalls -> if (context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
                missedCalls(command)
            } else {
                waiting = command
                askCallLog.launch(Manifest.permission.READ_CALL_LOG)
            }
        }
    }
}

@Composable
private fun MissedCallsCard(callers: List<PhoneEntry>, onClose: () -> Unit, onPick: (PhoneEntry) -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.missed_calls)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            callers.forEach { caller ->
                Column(Modifier.fillMaxWidth().clickable { onPick(caller) }.itemPadding()) {
                    Text(caller.nameOrNumber(), style = MaterialTheme.typography.titleMedium)
                    Text(caller.label)
                }
            }
        }
    },
    confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
)

internal fun DailyCommand.label(context: Context): String = when (this) {
    is AddToList -> context.getString(R.string.suggest_add, context.getString(list.title), items.joinToString(", "))
    is TakeOffList -> context.getString(R.string.suggest_take_off, context.getString(list.title), item)
    is ShowList -> context.getString(list.title)
    is ClearList -> context.getString(R.string.suggest_clear, context.getString(list.title))
    is Spend -> if (what.isEmpty()) context.getString(R.string.spent, rupees(paise)) else context.getString(R.string.spent_on, rupees(paise), what)
    is ShowSpending -> {
        val time = context.getString(period.title)
        if (about.isEmpty()) context.getString(R.string.expenses_in, time) else context.getString(R.string.expenses_on_in, about, time)
    }
    is DrinkWater -> context.resources.getQuantityString(R.plurals.suggest_water, hours, hours)
    is AddBill -> context.getString(R.string.suggest_bill, name, day.words())
    CallBack -> context.getString(R.string.suggest_call_back)
    ShowMissedCalls -> context.getString(R.string.missed_calls)
}
