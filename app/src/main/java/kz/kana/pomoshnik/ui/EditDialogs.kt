package kz.kana.pomoshnik.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kz.kana.pomoshnik.calc.Calc
import kz.kana.pomoshnik.data.Entry
import kz.kana.pomoshnik.data.Reminder
import kz.kana.pomoshnik.data.Repeat
import kz.kana.pomoshnik.data.toMillis
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

/** Две кнопки: дата и время, открывают системные выбиралки. */
@Composable
private fun DateTimeRow(value: LocalDateTime, onChange: (LocalDateTime) -> Unit) {
    val ctx = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(
            onClick = {
                DatePickerDialog(ctx, { _, y, m, d ->
                    onChange(LocalDateTime.of(LocalDate.of(y, m + 1, d), value.toLocalTime()))
                }, value.year, value.monthValue - 1, value.dayOfMonth).show()
            },
            modifier = Modifier.weight(1.4f),
        ) { Text(value.format(dateFmt)) }
        FilledTonalButton(
            onClick = {
                TimePickerDialog(ctx, { _, h, min ->
                    onChange(LocalDateTime.of(value.toLocalDate(), LocalTime.of(h, min)))
                }, value.hour, value.minute, true).show()
            },
            modifier = Modifier.weight(1f),
        ) { Text(value.format(timeFmt)) }
    }
}

@Composable
fun EditEntryDialog(entry: Entry, onSave: (Entry) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(TextFieldValue(entry.text)) }
    var at by remember {
        mutableStateOf(Instant.ofEpochMilli(entry.timestamp).atZone(ZoneId.systemDefault()).toLocalDateTime())
    }
    var income by remember { mutableStateOf(entry.income) }
    val amount = Calc.amountOf(text.text)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(32.dp),
        title = { Text(if (income) "Изменить доход" else "Изменить трату") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !income, onClick = { income = false }, label = { Text("Трата") })
                    FilterChip(selected = income, onClick = { income = true }, label = { Text("Доход") })
                }
                GhostCalcField(
                    value = text,
                    onValueChange = { text = it },
                    onSubmit = {},
                    modifier = Modifier.fillMaxWidth(),
                )
                AnimatedContent(targetState = money(amount), label = "sum") { s ->
                    Text(
                        (if (income) "Пришло: " else "Ушло: ") + s,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                DateTimeRow(at) { at = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.text.isNotBlank(),
                onClick = {
                    onSave(entry.copy(text = text.text.trim(), amount = amount, timestamp = at.toMillis(), income = income))
                },
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditReminderDialog(reminder: Reminder, onSave: (Reminder) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(reminder.text) }
    var at by remember { mutableStateOf(reminder.dateTime) }
    var repeat by remember { mutableStateOf(reminder.repeat) }
    var advance by remember { mutableIntStateOf(reminder.advanceMin) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(32.dp),
        title = { Text("Изменить напоминалку") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Что напомнить") },
                )
                DateTimeRow(at) { at = it }
                Text("Повтор", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Repeat.entries.forEach { r ->
                        FilterChip(selected = repeat == r, onClick = { repeat = r }, label = { Text(r.label) })
                    }
                }
                Text("Напомнить заранее", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Нет", 60 to "За час", 1440 to "За день").forEach { (m, label) ->
                        FilterChip(selected = advance == m, onClick = { advance = m }, label = { Text(label) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    val inFuture = at.isAfter(LocalDateTime.now())
                    onSave(
                        reminder.copy(
                            text = text.trim(),
                            at = at.toMillis(),
                            repeat = repeat,
                            advanceMin = advance,
                            // перенёс на будущее — снова активна
                            done = if (inFuture) false else reminder.done,
                        )
                    )
                },
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
