package kz.kana.pomoshnik.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kz.kana.pomoshnik.weather.Condition
import kz.kana.pomoshnik.weather.Weather
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val ru = Locale.forLanguageTag("ru")
private val hmFmt = DateTimeFormatter.ofPattern("HH:mm")

/** Material "emphasized decelerate" — так в M3 появляются элементы. */
private val Emphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

fun temp(v: Double): String {
    val r = v.roundToInt()
    return if (r < 0) "−${abs(r)}°" else "$r°"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    vm: AppViewModel,
    onOpenExpenses: () -> Unit,
    onOpenReminders: () -> Unit,
    onMessage: (String) -> Unit = {},
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val updateState by kz.kana.pomoshnik.update.Updater.state.collectAsState()
    val checking = updateState is kz.kana.pomoshnik.update.UpdateState.Checking
    PullToRefreshBox(
        isRefreshing = vm.weatherLoading || checking,
        onRefresh = {
            vm.refreshWeather(force = true)
            scope.launch {
                val r = kz.kana.pomoshnik.update.Updater.checkNow()
                if (r is kz.kana.pomoshnik.update.UpdateState.UpToDate) onMessage("Стоит последняя версия")
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Appear(0) {
                    Column(Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp)) {
                        Text(greeting(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            todayLong(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { kz.kana.pomoshnik.update.UpdateBanner() }
            item { Appear(1) { WeatherCard(vm) } }
            item { Appear(2) { RemindersCard(vm, onOpenReminders) } }
            item { Appear(3) { ExpensesCard(vm, onOpenExpenses) } }
        }
    }
}

/** Плавное появление карточек по очереди. */
@Composable
private fun Appear(index: Int, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = state,
        enter = fadeIn(tween(450, delayMillis = index * 70, easing = Emphasized)) +
            slideInVertically(tween(550, delayMillis = index * 70, easing = Emphasized)) { it / 5 },
    ) { content() }
}

/** Карточка чуть проседает при нажатии — пружинисто. */
@Composable
private fun PressCard(
    onClick: () -> Unit,
    shape: RoundedCornerShape,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.965f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
        label = "press",
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = color,
        interactionSource = source,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) { content() }
}

// ------------------------- Погода -------------------------

@Composable
private fun WeatherCard(vm: AppViewModel) {
    val w = vm.weather
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(36.dp)

    PressCard(
        onClick = { expanded = !expanded },
        shape = shape,
        color = Color.Transparent,
    ) {
        Box(Modifier.clip(shape)) {
            WeatherSky(
                condition = w?.condition ?: Condition.CLOUDY,
                isDay = w?.isDay ?: true,
                modifier = Modifier.matchParentSize(),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .animateContentSize(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow))
                    .padding(22.dp)
            ) {
                if (w == null) {
                    Text("Тараз", color = sketchInk(true).copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge.hand())
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (vm.weatherError) "Нет интернета.\nПотяни экран вниз, чтобы обновить." else "Загружаю погоду…",
                        color = sketchInk(true),
                        style = MaterialTheme.typography.titleLarge.hand(),
                    )
                    Spacer(Modifier.height(40.dp))
                } else {
                    WeatherContent(w, expanded, vm.weatherError, vm.weatherModel, vm::changeWeatherModel)
                }
            }
        }
    }
}

@Composable
private fun WeatherContent(
    w: Weather,
    expanded: Boolean,
    offline: Boolean,
    model: kz.kana.pomoshnik.weather.WeatherModel,
    onModel: (kz.kana.pomoshnik.weather.WeatherModel) -> Unit,
) {
    val white = sketchInk(w.isDay)
    Text("Тараз", color = white.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge.hand())
    AnimatedContent(
        targetState = temp(w.temp),
        transitionSpec = {
            (slideInVertically(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) { it / 2 } + fadeIn())
                .togetherWith(slideOutVertically { -it / 2 } + fadeOut())
        },
        label = "temp",
    ) { t ->
        Text(t, color = white, fontSize = 92.sp, fontFamily = Handwritten, fontWeight = FontWeight.SemiBold, lineHeight = 92.sp)
    }
    Text(w.condition.label, color = white, style = MaterialTheme.typography.titleLarge.hand(), fontWeight = FontWeight.Medium)
    Text(
        "Ощущается как ${temp(w.feels)} · ветер ${w.wind.roundToInt()} м/с",
        color = white.copy(alpha = 0.85f),
        style = MaterialTheme.typography.bodyMedium.hand(),
    )

    Spacer(Modifier.height(18.dp))

    // Почасовой прогноз
    val nowHour = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS)
    val hours = w.hours.filter { !it.time.isBefore(nowHour) }.take(24)
    Surface(
        color = white.copy(alpha = 0.07f),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(hours) { h ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (h.time == nowHour) "Сейчас" else h.time.format(hmFmt),
                        color = white.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelMedium.hand(),
                    )
                    Spacer(Modifier.height(6.dp))
                    MiniWeatherIcon(h.condition, h.isDay, ink = white)
                    Spacer(Modifier.height(6.dp))
                    Text(temp(h.temp), color = white, style = MaterialTheme.typography.titleSmall.hand())
                }
            }
        }
    }

    // Прогноз по дням — раскрывается по нажатию
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow)) + fadeIn(tween(300)),
        exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(tween(150)),
    ) {
        val allMin = w.days.minOfOrNull { it.min } ?: 0.0
        val allMax = w.days.maxOfOrNull { it.max } ?: 1.0
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            w.days.forEach { d ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (d.date) {
                            LocalDate.now() -> "Сегодня"
                            LocalDate.now().plusDays(1) -> "Завтра"
                            else -> d.date.dayOfWeek.getDisplayName(TextStyle.FULL, ru).replaceFirstChar { it.uppercase() }
                        },
                        color = white,
                        style = MaterialTheme.typography.bodyLarge.hand(),
                        modifier = Modifier.width(110.dp),
                    )
                    MiniWeatherIcon(d.condition, true, 22.dp, ink = white)
                    Spacer(Modifier.width(12.dp))
                    Text(temp(d.min), color = white.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium.hand(),
                        modifier = Modifier.width(40.dp))
                    TempBar(d.min, d.max, allMin, allMax, white, Modifier.weight(1f))
                    Text(temp(d.max), color = white, style = MaterialTheme.typography.bodyMedium.hand(),
                        modifier = Modifier.padding(start = 8.dp).width(40.dp))
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    val updated = Instant.ofEpochMilli(w.fetchedAt).atZone(ZoneId.systemDefault()).toLocalTime().format(hmFmt)
    Text(
        (if (offline) "Нет связи · " else "") + "обновлено в $updated · " + if (expanded) "свернуть" else "нажми для прогноза",
        color = white.copy(alpha = 0.65f),
        style = MaterialTheme.typography.labelSmall.hand(),
    )
    // выбор источника прогноза
    var menu by remember { mutableStateOf(false) }
    Box {
        Text(
            "источник: ${model.label} ▾",
            color = white.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelMedium.hand(),
            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
            modifier = Modifier
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { menu = true }
                .padding(vertical = 4.dp),
        )
        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            kz.kana.pomoshnik.weather.WeatherModel.entries.forEach { m ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(m.label + if (m == model) "  ✓" else "") },
                    onClick = { menu = false; onModel(m) },
                )
            }
        }
    }
}

@Composable
private fun TempBar(min: Double, max: Double, allMin: Double, allMax: Double, ink: Color, modifier: Modifier) {
    val span = (allMax - allMin).takeIf { it > 0.1 } ?: 1.0
    val start = ((min - allMin) / span).toFloat()
    val end = ((max - allMin) / span).toFloat()
    Box(
        modifier
            .height(6.dp)
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.12f))
    ) {
        Row(Modifier.fillMaxWidth()) {
            if (start > 0f) Spacer(Modifier.weight(start))
            Box(
                Modifier
                    .weight((end - start).coerceAtLeast(0.05f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(PencilBar)
            )
            if (1f - end > 0f) Spacer(Modifier.weight(1f - end))
        }
    }
}

private val PencilBar = Color(0xFFE8833A).copy(alpha = 0.8f)

/** Тот же стиль, но рукописным шрифтом (он мельче, поэтому чуть крупнее). */
private fun androidx.compose.ui.text.TextStyle.hand() =
    copy(fontFamily = Handwritten, fontSize = fontSize * 1.3f, lineHeight = lineHeight * 1.2f)

// ------------------------- Напоминалки -------------------------

@Composable
private fun RemindersCard(vm: AppViewModel, onOpen: () -> Unit) {
    val next = vm.upcoming(4)
    PressCard(
        onClick = onOpen,
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier
                .animateContentSize(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Ближайшее",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (next.isNotEmpty()) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                        Text(
                            next.size.toString(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (next.isEmpty()) {
                Text(
                    "Ничего не запланировано. Нажми, чтобы добавить.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                next.forEachIndexed { i, r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (i == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                r.dateTime.format(hmFmt),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (i == 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                r.text,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                dayTitle(r.date) + if (r.repeat != kz.kana.pomoshnik.data.Repeat.NONE) " · ${r.repeat.label}" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------- Траты -------------------------

@Composable
private fun ExpensesCard(vm: AppViewModel, onOpen: () -> Unit) {
    PressCard(
        onClick = onOpen,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomStart = 32.dp, bottomEnd = 12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                "Счёт",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Потрачено сегодня",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
            )
            BouncyAmount(vm.totalFor(LocalDate.now()), MaterialTheme.colorScheme.onPrimaryContainer, big = true)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniStat("За неделю", vm.totalThisWeek(), Modifier.weight(1f))
                MiniStat("За месяц", vm.totalThisMonth(), Modifier.weight(1f))
            }
            vm.budget?.let { b ->
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(Modifier.padding(14.dp)) { BudgetCard(b, vm.spentFor(b.period), compact = true) }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(title: String, value: Double, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BouncyAmount(value, MaterialTheme.colorScheme.onSurface, big = false)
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
            style = if (big) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
        )
    }
}
