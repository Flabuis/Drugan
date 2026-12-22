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
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun submit() {
        if (input.text.isBlank()) return
        vm.add(input.text)
        input = TextFieldValue("")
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
                        "Траты",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.FilledTonalButton(onClick = { budgetDialog = true }) {
                        Text(if (vm.budget == null) "Бюджет" else "Изменить бюджет")
                    }
                }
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
                        "Пока пусто. Напиши внизу что-нибудь вроде «такси 1000» — дата и время запишутся сами.",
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
                        Text(
                            money(list.sumOf { it.amount }),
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
                GhostCalcField(
                    value = input,
                    onValueChange = { input = it },
                    onSubmit = { submit() },
                    modifier = Modifier.weight(1f),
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
