package kz.kana.pomoshnik.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kz.kana.pomoshnik.data.Reminder
import kz.kana.pomoshnik.data.Repeat
import kz.kana.pomoshnik.reminders.TimeParser
import java.time.format.DateTimeFormatter
import java.util.Locale

private val hm = DateTimeFormatter.ofPattern("HH:mm")
private val previewDate = DateTimeFormatter.ofPattern("EEE, d MMM", Locale("ru"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(vm: AppViewModel, snackbar: SnackbarHostState, onNeedPermission: () -> Unit) {
    var input by remember { mutableStateOf("") }
    var advance by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val parsed = TimeParser.parse(input)

    fun submit() {
        val p = TimeParser.parse(input)
        if (p == null) {
            if (input.isNotBlank()) scope.launch { snackbar.showSnackbar("Не понял когда. Напиши, например: «завтра в 8 экзамен»") }
            return
        }
        onNeedPermission()
        vm.addReminder(p, advance)
        input = ""
        advance = 0
    }

    val now = System.currentTimeMillis()
    val active = vm.reminders.filter { !it.done }
    val upcoming = active.filter { it.at > now || it.repeat != Repeat.NONE }
    val missed = active.filter { it.at <= now && it.repeat == Repeat.NONE }
    val done = vm.reminders.filter { it.done }.sortedByDescending { it.at }.take(20)

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "title") {
                Text(
                    "Напоминалки",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
                )
            }
            if (vm.reminders.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "Пиши как человеку:\n«завтра в 8 экзамен»\n«21.12 10:00 физра»\n«через 2 часа позвонить»\n«в пятницу в 7 вечера клуб»\n«каждый день в 9 зарядка»",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }

            if (missed.isNotEmpty()) {
                item(key = "hmissed") { SectionTitle("Пропущено", Modifier.animateItem()) }
                items(missed, key = { "m${it.id}" }) { r ->
                    SwipeReminder(r, vm, snackbar, Modifier.animateItem())
                }
            }

            upcoming.groupBy { it.date }.forEach { (date, list) ->
                item(key = "h$date") { SectionTitle(dayTitle(date), Modifier.animateItem()) }
                items(list, key = { "u${it.id}" }) { r ->
                    SwipeReminder(r, vm, snackbar, Modifier.animateItem())
                }
            }

            if (done.isNotEmpty()) {
                item(key = "hdone") { SectionTitle("Выполнено", Modifier.animateItem()) }
                items(done, key = { "d${it.id}" }) { r ->
                    SwipeReminder(r, vm, snackbar, Modifier.animateItem().alpha(0.6f))
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                // Превью: что приложение поняло
                AnimatedVisibility(
                    visible = parsed != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(Modifier.padding(bottom = 8.dp)) {
                        parsed?.let { p ->
                            val whenText = buildString {
                                append(dayTitle(p.at.toLocalDate()))
                                if (p.at.toLocalDate() != java.time.LocalDate.now() &&
                                    p.at.toLocalDate() != java.time.LocalDate.now().plusDays(1)
                                ) append(" (").append(p.at.format(previewDate)).append(")")
                                append(", ").append(p.at.format(hm))
                                if (p.repeat != Repeat.NONE) append(" · ").append(p.repeat.label)
                            }
                            Text(
                                "→ $whenText · «${p.text}»",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Без заранее", 60 to "За час", 1440 to "За день").forEach { (min, label) ->
                                FilterChip(
                                    selected = advance == min,
                                    onClick = { advance = min },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("завтра в 8 экзамен") },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                    )
                    FilledIconButton(
                        onClick = { submit() },
                        enabled = parsed != null,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Добавить")
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = 4.dp, top = 12.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeReminder(r: Reminder, vm: AppViewModel, snackbar: SnackbarHostState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                vm.deleteReminder(r)
                scope.launch {
                    val res = snackbar.showSnackbar(
                        "Удалено: ${r.text}",
                        actionLabel = "Вернуть",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) vm.restoreReminder(r)
                }
                true
            } else false
        },
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Filled.Delete, "Удалить", tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        ReminderRow(r, onToggle = { vm.toggleDone(r) })
    }
}

@Composable
fun ReminderRow(r: Reminder, onToggle: (() -> Unit)?, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onToggle != null) {
                Checkbox(checked = r.done, onCheckedChange = { onToggle() })
            } else {
                Box(Modifier.size(12.dp))
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    r.text,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (r.done) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = buildString {
                    if (r.repeat != Repeat.NONE) append(r.repeat.label)
                    if (r.advanceMin > 0) {
                        if (isNotEmpty()) append(" · ")
                        append(if (r.advanceMin >= 1440) "за день" else "за час")
                    }
                }
                if (sub.isNotEmpty()) {
                    Text(
                        sub,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                r.dateTime.format(hm),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
