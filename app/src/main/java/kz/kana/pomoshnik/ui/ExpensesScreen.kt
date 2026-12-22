package kz.kana.pomoshnik.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kz.kana.pomoshnik.data.Entry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(vm: AppViewModel, snackbar: SnackbarHostState) {
    var input by remember { mutableStateOf(TextFieldValue("")) }
    var incomeMode by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun submit() {
        if (input.text.isBlank()) return
        vm.add(input.text, incomeMode)
        input = TextFieldValue("")
        incomeMode = false
        scope.launch { listState.animateScrollToItem(0) }
    }

    val groups = vm.entries.groupBy { it.date }
    var editing by remember { mutableStateOf<Entry?>(null) }
    var budgetDialog by remember { mutableStateOf(false) }
    if (budgetDialog) {
        BudgetDialog(vm.budget, onSave = { vm.setBudgetValue(it); budgetDialog = false }, onDismiss = { budgetDialog = false })
    }
    editing?.let { e ->
        EditEntryDialog(e, onSave = { vm.updateEntry(it); editing = null }, onDismiss = { editing = null })
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "title") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
                ) {
                    Text(
                        "Счёт",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.FilledTonalButton(onClick = { budgetDialog = true }) {
                        Text(if (vm.budget == null) "Бюджет" else "Изменить бюджет")
                    }
                }
            }
            item(key = "balance") {
                Box(Modifier.animateItem()) { BalanceCard(vm) }
            }
            vm.budget?.let { b ->
                item(key = "budget") {
                    Box(Modifier.animateItem()) {
                        BudgetCard(b, vm.spentFor(b.period), onClick = { budgetDialog = true })
                    }
                }
            }
            if (groups.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "Пока пусто. Напиши внизу «такси 1000» — это трата. Нажми ± или начни с плюса, «+5000 за тесты», — это доход. Дата и время запишутся сами.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
            groups.forEach { (date, list) ->
                item(key = "h$date") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, top = 12.dp)
                            .animateItem(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            dayTitle(date),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        val inc = list.filter { it.income }.sumOf { it.amount }
                        val out = list.filter { !it.income }.sumOf { it.amount }
                        if (inc > 0) Text(
                            "+" + money(inc) + if (out > 0) "  " else "",
                            style = MaterialTheme.typography.titleMedium,
                            color = incomeColor(),
                        )
                        if (out > 0) Text(
                            "−" + money(out),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(list, key = { it.id }) { entry ->
                    SwipeEntry(
                        entry = entry,
                        modifier = Modifier.animateItem(),
                        onEdit = { editing = entry },
                        onDelete = {
                            vm.delete(entry)
                            scope.launch {
                                val r = snackbar.showSnackbar(
                                    "Удалено: ${entry.text}",
                                    actionLabel = "Вернуть",
                                    duration = SnackbarDuration.Short,
                                )
                                if (r == SnackbarResult.ActionPerformed) vm.restore(entry)
                            }
                        },
                    )
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IncomeToggle(incomeMode) { incomeMode = !incomeMode }
                GhostCalcField(
                    value = input,
                    onValueChange = {
                        // начал с плюса — значит доход
                        if (it.text.startsWith("+") && !incomeMode) incomeMode = true
                        input = it
                    },
                    onSubmit = { submit() },
                    modifier = Modifier.weight(1f),
                    placeholder = if (incomeMode) "+5000 за тесты" else "такси 1000",
                )
                FilledIconButton(onClick = { submit() }, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Записать")
                }
            }
        }
    }
}

@Composable
private fun SwipeEntry(entry: Entry, modifier: Modifier, onEdit: () -> Unit, onDelete: () -> Unit) {
    SwipeDelete(modifier = modifier, onDelete = onDelete, onEdit = onEdit) {
        EntryRow(entry)
    }
}

/** Переключатель трата/доход: кружок с минусом или плюсом, пружинисто крутится. */
@Composable
fun IncomeToggle(income: Boolean, onToggle: () -> Unit) {
    val rotation by androidx.compose.animation.core.animateFloatAsState(
        if (income) 180f else 0f,
        androidx.compose.animation.core.spring(
            androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            androidx.compose.animation.core.Spring.StiffnessLow,
        ),
        label = "toggle",
    )
    val bg by androidx.compose.animation.animateColorAsState(
        if (income) incomeColor() else MaterialTheme.colorScheme.secondaryContainer, label = "toggleBg",
    )
    val fg = if (income) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSecondaryContainer
    androidx.compose.material3.FilledIconButton(
        onClick = onToggle,
        colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = bg, contentColor = fg),
        modifier = Modifier.size(44.dp),
    ) {
        Text(
            if (income) "+" else "−",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.graphicsLayer { rotationZ = rotation },
        )
    }
}

/** Баланс: сколько у тебя сейчас, и сколько пришло/ушло за месяц. */
@Composable
private fun BalanceCard(vm: AppViewModel) {
    val inc = vm.incomeThisMonth()
    val out = vm.totalThisMonth()
    var dialog by remember { mutableStateOf(false) }
    if (dialog) BalanceDialog(vm.balanceSet, onSave = { a, f -> vm.setBalance(a, f); dialog = false }, onDismiss = { dialog = false })

    Surface(
        onClick = { dialog = true },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("Баланс", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
            val b = vm.balance()
            if (b == null) {
                Text(
                    "Нажми и укажи стартовую сумму — дальше посчитаю сам",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                androidx.compose.animation.AnimatedContent(targetState = b, label = "balance") { v ->
                    Text(
                        (if (v < 0) "−" else "") + money(kotlin.math.abs(v)),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (v < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowStat("Пришло\nза месяц", "+" + money(inc), incomeColor(), Modifier.weight(1f))
                FlowStat("Ушло\nза месяц", "−" + money(out), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BalanceDialog(isSet: Boolean, onSave: (Double?, Boolean) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var fromStart by remember { mutableStateOf(true) }
    val amount = kz.kana.pomoshnik.calc.Calc.amountOf(text)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
        title = { Text("Стартовая сумма") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    label = { Text("Наличка + карта, ₸") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Это сумма…", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    androidx.compose.material3.FilterChip(
                        selected = fromStart, onClick = { fromStart = true },
                        label = { Text("до всех записей — вычесть уже записанное") },
                    )
                    androidx.compose.material3.FilterChip(
                        selected = !fromStart, onClick = { fromStart = false },
                        label = { Text("на сейчас — записанное уже учтено") },
                    )
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = text.isNotBlank(), onClick = { onSave(amount, fromStart) }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (isSet) androidx.compose.material3.TextButton(onClick = { onSave(null, true) }) {
                    Text("Сбросить", color = MaterialTheme.colorScheme.error)
                }
                androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

@Composable
private fun FlowStat(title: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        }
    }
}
