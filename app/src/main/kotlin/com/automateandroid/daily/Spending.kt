package com.automateandroid.daily

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.automateandroid.R
import com.automateandroid.brain.Period
import com.automateandroid.brain.SensitiveCheck
import com.automateandroid.brain.ShowSpending
import com.automateandroid.note.keys
import com.automateandroid.plan.day
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.util.Locale

/** [paise] is the amount in hundredths of a rupee. */
data class Expense(val day: LocalDate, val paise: Long, val what: String)

@get:StringRes
internal val Period.title
    get() = when (this) {
        Period.Today -> R.string.today
        Period.Yesterday -> R.string.yesterday
        Period.ThisWeek -> R.string.this_week
        Period.LastWeek -> R.string.last_week
        Period.ThisMonth -> R.string.this_month
        Period.LastMonth -> R.string.last_month
        Period.ThisYear -> R.string.this_year
        Period.LastYear -> R.string.last_year
    }

/** "₹1,25,000" or "₹1,250.50". */
internal fun rupees(paise: Long): String {
    val whole = (paise / 100).toString()
    // The last three digits are one group and the others go in twos, as is usual in India.
    val grouped = whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed().let { if (it.isEmpty()) whole else "$it,${whole.takeLast(3)}" }
    val rest = paise % 100
    return "₹$grouped" + if (rest == 0L) "" else DecimalFormat(".00", DecimalFormatSymbols(Locale.ROOT)).format(rest / 100.0)
}

/** What the user said they spent. Kept only in this app's private storage, and never sent to Claude. */
class Expenses(context: Context) {
    private val stored = context.getSharedPreferences("expenses", Context.MODE_PRIVATE)

    /** The newest day first, and the last one said first within a day. */
    var all by mutableStateOf(stored.getString("list", "").orEmpty().lines().mapNotNull(::read))
        private set

    /** False if it names a password, bank or patient detail. */
    fun add(expense: Expense): Boolean {
        if (SensitiveCheck.namesSecret(expense.what)) return false
        save((listOf(expense.copy(what = expense.what.replace(Regex("""\s+"""), " ").trim())) + all).sortedByDescending { it.day })
        return true
    }

    fun remove(expense: Expense) = save(all - expense)

    fun find(period: Period, about: String, today: LocalDate = LocalDate.now()): List<Expense> {
        val wanted = about.keys()
        return all.filter { it.day in period.days(today) && it.what.keys().containsAll(wanted) }
    }

    private fun save(expenses: List<Expense>) {
        all = expenses
        stored.edit { putString("list", expenses.joinToString("\n") { "${it.day}\t${it.paise}\t${it.what}" }) }
    }

    private fun read(line: String): Expense? {
        val parts = line.split('\t', limit = 3)
        return if (parts.size == 3) Expense(LocalDate.parse(parts[0]), parts[1].toLong(), parts[2]) else null
    }
}

@Composable
internal fun ExpensesCard(expenses: Expenses, asked: ShowSpending, onClose: () -> Unit) {
    val context = LocalContext.current
    var period by remember(asked) { mutableStateOf(asked.period) }
    val found = expenses.find(period, asked.about)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (asked.about.isEmpty()) stringResource(R.string.expenses) else stringResource(R.string.expenses_on, asked.about)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Period.Today, Period.ThisWeek, Period.ThisMonth, Period.LastMonth).let { if (asked.period in it) it else it + asked.period }.forEach {
                        FilterChip(it == period, { period = it }, { Text(stringResource(it.title)) })
                    }
                }
                Text(rupees(found.sumOf { it.paise }), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                if (found.isEmpty()) Text(stringResource(R.string.no_expenses))
                found.forEach { expense ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).itemPadding()) {
                            Text(expense.what.ifEmpty { stringResource(R.string.other_expense) })
                            Text(
                                stringResource(R.string.amount_and_day, rupees(expense.paise), context.day(expense.day)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton({ expenses.remove(expense) }) { Text(stringResource(R.string.delete)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}
