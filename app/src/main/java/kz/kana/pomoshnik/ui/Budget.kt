package kz.kana.pomoshnik.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kz.kana.pomoshnik.calc.Calc
import java.time.LocalDate

enum class BudgetPeriod(val label: String, val title: String) {
    DAY("День", "на сегодня"),
    WEEK("Неделя", "на неделю"),
    MONTH("Месяц", "на месяц");

    /** Сколько дней осталось в периоде, включая сегодня. */
    fun daysLeft(today: LocalDate = LocalDate.now()): Int = when (this) {
        DAY -> 1
        WEEK -> 8 - today.dayOfWeek.value
        MONTH -> today.lengthOfMonth() - today.dayOfMonth + 1
    }
}

data class Budget(val amount: Double, val period: BudgetPeriod)

object BudgetStore {
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("budget", Context.MODE_PRIVATE)

    fun load(ctx: Context): Budget? {
        val p = prefs(ctx)
        val amount = p.getFloat("amount", 0f).toDouble()
        if (amount <= 0) return null
        val period = runCatching { BudgetPeriod.valueOf(p.getString("period", "WEEK")!!) }.getOrDefault(BudgetPeriod.WEEK)
        return Budget(amount, period)
    }

    fun save(ctx: Context, b: Budget?) {
        prefs(ctx).edit().apply {
            if (b == null) clear() else putFloat("amount", b.amount.toFloat()).putString("period", b.period.name)
        }.apply()
    }
}

private val Warning = Color(0xFFE8833A)

/** Карточка бюджета: сколько осталось, волнистая полоска, сколько можно в день. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BudgetCard(budget: Budget, spent: Double, compact: Boolean = false, onClick: (() -> Unit)? = null) {
    val left = budget.amount - spent
    val ratio = (spent / budget.amount).toFloat().coerceAtLeast(0f)
    val progress by animateFloatAsState(
        ratio.coerceIn(0f, 1f),
        spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow),
        label = "budget",
    )
    val barColor by animateColorAsState(
        when {
            ratio >= 1f -> MaterialTheme.colorScheme.error
            ratio >= 0.75f -> Warning
            else -> MaterialTheme.colorScheme.primary
        },
        label = "budgetColor",
    )

    val content: @Composable () -> Unit = {
        Column(Modifier.padding(if (compact) 0.dp else 20.dp)) {
            Text(
                "Бюджет ${budget.period.title}",
                style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AnimatedContent(
                targetState = left,
                transitionSpec = {
                    (slideInVertically(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) { it } + fadeIn())
                        .togetherWith(slideOutVertically { -it } + fadeOut())
                },
                label = "left",
            ) { l ->
                Text(
                    if (l >= 0) "Осталось ${money(l)}" else "Перерасход ${money(-l)}",
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (l >= 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearWavyProgressIndicator(
                progress = { progress },
                color = barColor,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "потрачено ${money(spent)} из ${money(budget.amount)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (left > 0 && budget.period != BudgetPeriod.DAY) {
                    Text(
                        "≈ ${money(kotlin.math.floor(left / budget.period.daysLeft()))} в день",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = barColor,
                    )
                }
            }
        }
    }

    if (compact) content()
    else if (onClick != null) Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) { content() }
    else Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) { content() }
}

@Composable
fun BudgetDialog(current: Budget?, onSave: (Budget?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current?.amount?.let { Calc.plain(it) } ?: "") }
    var period by remember { mutableStateOf(current?.period ?: BudgetPeriod.WEEK) }
    val amount = Calc.amountOf(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(32.dp),
        title = { Text("Бюджет") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    label = { Text("Сколько можно потратить, ₸") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("За какой срок", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BudgetPeriod.entries.forEach { p ->
                        FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
                    }
                }
                Text(
                    "Траты за этот срок будут вычитаться из бюджета сами.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = amount > 0, onClick = { onSave(Budget(amount, period)) }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (current != null) TextButton(onClick = { onSave(null) }) {
                    Text("Убрать", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
