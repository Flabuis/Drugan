package kz.kana.pomoshnik.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun TodayScreen(vm: AppViewModel, onOpenExpenses: () -> Unit, onOpenReminders: () -> Unit) {
    val today = LocalDate.now()
    val todayEntries = vm.entries.filter { it.date == today }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)) {
                Text(
                    greeting(),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    todayLong(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Большая карточка — потрачено сегодня
        item {
            Surface(
                onClick = onOpenExpenses,
                shape = RoundedCornerShape(topStart = 36.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 36.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(24.dp)) {
                    Text(
                        "Потрачено сегодня",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(8.dp))
                    BouncyAmount(
                        vm.totalFor(today),
                        MaterialTheme.colorScheme.onPrimaryContainer,
                        big = true,
                    )
                    Text(
                        "${todayEntries.size} ${plural(todayEntries.size)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    )
                }
            }
        }

        // Неделя и месяц
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallStat(
                    "За неделю", vm.totalThisWeek(),
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                    RoundedCornerShape(28.dp),
                    Modifier.weight(1f),
                )
                SmallStat(
                    "За месяц", vm.totalThisMonth(),
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                    RoundedCornerShape(topStart = 12.dp, topEnd = 28.dp, bottomStart = 28.dp, bottomEnd = 12.dp),
                    Modifier.weight(1f),
                )
            }
        }

        // Ближайшие напоминалки
        item {
            val next = vm.upcoming(3)
            Surface(
                onClick = onOpenReminders,
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ближайшее", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (next.isEmpty()) {
                        Text(
                            "Ничего не запланировано",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        next.forEach { r ->
                            Row {
                                Text(
                                    r.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                )
                                Text(
                                    dayTitle(r.date).let { d -> if (d == "Сегодня") "" else "$d, " } +
                                        r.dateTime.toLocalTime().toString().take(5),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Заглушка следующего этапа
        item {
            SoonCard("Погода", "Этап 3", Modifier.fillMaxWidth())
        }

        if (todayEntries.isNotEmpty()) {
            item {
                Text(
                    "Сегодня записано",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
            items(todayEntries, key = { it.id }) { entry ->
                EntryRow(entry, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun BouncyAmount(value: Double, color: Color, big: Boolean) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            (slideInVertically(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) { it } + fadeIn())
                .togetherWith(slideOutVertically { -it } + fadeOut())
        },
        label = "amount",
    ) { v ->
        Text(
            money(v),
            style = if (big) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}

@Composable
private fun SmallStat(
    title: String,
    value: Double,
    bg: Color,
    fg: Color,
    shape: RoundedCornerShape,
    modifier: Modifier,
) {
    Surface(shape = shape, color = bg, modifier = modifier) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = fg.copy(alpha = 0.8f))
            Spacer(Modifier.height(4.dp))
            BouncyAmount(value, fg, big = false)
        }
    }
}

@Composable
private fun SoonCard(title: String, subtitle: String, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                "скоро · $subtitle",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun plural(n: Int): String {
    val m10 = n % 10
    val m100 = n % 100
    return when {
        m10 == 1 && m100 != 11 -> "запись"
        m10 in 2..4 && m100 !in 12..14 -> "записи"
        else -> "записей"
    }
}
