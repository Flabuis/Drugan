package kz.kana.pomoshnik.ui

import kz.kana.pomoshnik.calc.Calc
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ru = Locale("ru")
private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", ru)
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMMM yyyy", ru)
private val weekdayFull = DateTimeFormatter.ofPattern("EEEE, d MMMM", ru)
private val hm = DateTimeFormatter.ofPattern("HH:mm")

fun money(v: Double): String = Calc.format(v) + " ₸"

fun dayTitle(date: LocalDate): String {
    val today = LocalDate.now()
    return when {
        date == today -> "Сегодня"
        date == today.minusDays(1) -> "Вчера"
        date.year == today.year -> date.format(dayMonth)
        else -> date.format(dayMonthYear)
    }
}

fun todayLong(): String =
    LocalDate.now().format(weekdayFull).replaceFirstChar { it.uppercase() }

fun timeOf(ts: Long): String =
    Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalTime().format(hm)

fun greeting(): String {
    val h = LocalTime.now().hour
    return when (h) {
        in 5..11 -> "Доброе утро"
        in 12..17 -> "Добрый день"
        in 18..22 -> "Добрый вечер"
        else -> "Доброй ночи"
    }
}

/** Зелёный для денег, которые пришли. */
@androidx.compose.runtime.Composable
fun incomeColor(): androidx.compose.ui.graphics.Color =
    if (androidx.compose.foundation.isSystemInDarkTheme()) androidx.compose.ui.graphics.Color(0xFF7BD88F)
    else androidx.compose.ui.graphics.Color(0xFF1E8E4E)

fun signedMoney(v: Double, income: Boolean): String = (if (income) "+" else "−") + money(v)
