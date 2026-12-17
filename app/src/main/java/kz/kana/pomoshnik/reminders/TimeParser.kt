package kz.kana.pomoshnik.reminders

import kz.kana.pomoshnik.data.Repeat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

data class Parsed(val at: LocalDateTime, val text: String, val repeat: Repeat)

/**
 * Понимает напоминалки обычным языком:
 * "завтра в 8 экзамен", "21.12 10:00 физра", "через 2 часа позвонить",
 * "в пятницу в 7 вечера клуб", "каждый день в 9 зарядка".
 * Возвращает null, если не нашёл, когда напоминать.
 */
object TimeParser {
    private const val L = "(?<![\\p{L}\\d])"
    private const val R = "(?![\\p{L}\\d])"
    private const val PERIOD = "(?:\\s*(утра|дня|вечера|ночи))?"

    private val repeats = listOf(
        Regex("${L}(каждый день|ежедневно)$R") to Repeat.DAILY,
        Regex("${L}(по будням)$R") to Repeat.WEEKDAYS,
        Regex("${L}(каждую неделю|еженедельно)$R") to Repeat.WEEKLY,
        Regex("${L}(каждый месяц|ежемесячно)$R") to Repeat.MONTHLY,
    )
    private val relative = Regex("${L}через\\s+(полчаса|час|(\\d+)\\s*(минуты|минуту|минут|мин|часа|часов|час|дней|дня|день))$R")
    private val timeColon = Regex("$L(?:в\\s+)?(\\d{1,2}):(\\d{2})$R$PERIOD")
    private val dateNum = Regex("$L(?<!в\\s)(\\d{1,2})[./](\\d{1,2})(?:[./](\\d{4}|\\d{2}))?$R")
    private val dateText = Regex("$L(\\d{1,2})\\s+(января|февраля|марта|апреля|мая|июня|июля|августа|сентября|октября|ноября|декабря)$R")
    private val timeDot = Regex("${L}в\\s+(\\d{1,2})\\.(\\d{2})$R$PERIOD")
    private val timeHour = Regex("${L}в\\s+(\\d{1,2})$R$PERIOD")
    private val dayWord = Regex("$L(сегодня|послезавтра|завтра)$R")
    private val weekday = Regex("${L}(?:в|во)\\s+(понедельник|вторник|среду|четверг|пятницу|субботу|воскресенье)$R")
    private val filler = Regex("^\\s*(напомни(?:ть)?(?:\\s+мне)?)\\s+", RegexOption.IGNORE_CASE)

    private val monthNames = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    )
    private val weekdayNames = mapOf(
        "понедельник" to DayOfWeek.MONDAY, "вторник" to DayOfWeek.TUESDAY,
        "среду" to DayOfWeek.WEDNESDAY, "четверг" to DayOfWeek.THURSDAY,
        "пятницу" to DayOfWeek.FRIDAY, "субботу" to DayOfWeek.SATURDAY,
        "воскресенье" to DayOfWeek.SUNDAY,
    )

    fun parse(input: String, now: LocalDateTime = LocalDateTime.now()): Parsed? {
        if (input.isBlank()) return null
        var work = input.lowercase(Locale("ru"))
        val removed = BooleanArray(input.length)

        fun cut(m: MatchResult) {
            for (i in m.range) removed[i] = true
            work = work.replaceRange(m.range, " ".repeat(m.range.last - m.range.first + 1))
        }

        // первый подходящий матч (valid решает, годится ли)
        fun take(re: Regex, valid: (MatchResult) -> Boolean = { true }): MatchResult? {
            val m = re.findAll(work).firstOrNull(valid) ?: return null
            cut(m)
            return m
        }

        var repeat = Repeat.NONE
        for ((re, r) in repeats) {
            if (take(re) != null) { repeat = r; break }
        }

        val today = now.toLocalDate()
        var at: LocalDateTime? = null

        val rel = take(relative)
        if (rel != null) {
            val base = now.withSecond(0).withNano(0)
            at = when {
                rel.groupValues[1] == "полчаса" -> base.plusMinutes(30)
                rel.groupValues[1] == "час" -> base.plusHours(1)
                else -> {
                    val n = rel.groupValues[2].toLong()
                    val unit = rel.groupValues[3]
                    when {
                        unit.startsWith("мин") -> base.plusMinutes(n)
                        unit.startsWith("час") -> base.plusHours(n)
                        else -> base.plusDays(n)
                    }
                }
            }
        } else {
            var time: LocalTime? = null
            take(timeColon) { validTime(it.groupValues[1], it.groupValues[2]) }?.let {
                time = makeTime(it.groupValues[1], it.groupValues[2], it.groupValues[3])
            }

            var date: LocalDate? = null
            var explicitDate = false
            take(dateNum) { validDate(it.groupValues[1], it.groupValues[2], it.groupValues[3], today) }?.let {
                val d = it.groupValues[1].toInt()
                val mo = it.groupValues[2].toInt()
                val y = it.groupValues[3].takeIf { s -> s.isNotEmpty() }?.toInt()
                    ?.let { yy -> if (yy < 100) 2000 + yy else yy }
                date = LocalDate.of(y ?: today.year, mo, d)
                explicitDate = y == null
            }
            if (date == null) {
                take(dateText) { validDate(it.groupValues[1], (monthNames.indexOf(it.groupValues[2]) + 1).toString(), "", today) }?.let {
                    date = LocalDate.of(today.year, monthNames.indexOf(it.groupValues[2]) + 1, it.groupValues[1].toInt())
                    explicitDate = true
                }
            }

            if (time == null) {
                take(timeDot) { validTime(it.groupValues[1], it.groupValues[2]) }?.let {
                    time = makeTime(it.groupValues[1], it.groupValues[2], it.groupValues[3])
                }
            }
            if (time == null) {
                take(timeHour) { validTime(it.groupValues[1], "0") }?.let {
                    time = makeTime(it.groupValues[1], "0", it.groupValues[2])
                }
            }

            var weekdayTarget: DayOfWeek? = null
            if (date == null) {
                take(dayWord)?.let {
                    date = when (it.groupValues[1]) {
                        "сегодня" -> today
                        "завтра" -> today.plusDays(1)
                        else -> today.plusDays(2)
                    }
                }
            }
            if (date == null) {
                take(weekday)?.let { weekdayTarget = weekdayNames[it.groupValues[1]] }
            }

            if (date == null && time == null && weekdayTarget == null && repeat == Repeat.NONE) return null

            val t = time ?: LocalTime.of(9, 0)
            at = when {
                date != null -> {
                    var x = date!!.atTime(t)
                    if (explicitDate && x.isBefore(now)) x = x.plusYears(1)
                    x
                }
                weekdayTarget != null -> {
                    var diff = (weekdayTarget!!.value - today.dayOfWeek.value + 7) % 7
                    if (diff == 0 && !today.atTime(t).isAfter(now)) diff = 7
                    today.plusDays(diff.toLong()).atTime(t)
                }
                else -> {
                    val x = today.atTime(t)
                    if (x.isAfter(now)) x else x.plusDays(1)
                }
            }
            if (repeat == Repeat.WEEKDAYS) {
                while (at!!.dayOfWeek == DayOfWeek.SATURDAY || at!!.dayOfWeek == DayOfWeek.SUNDAY) at = at!!.plusDays(1)
            }
        }

        val rest = buildString {
            input.forEachIndexed { i, c -> if (!removed[i]) append(c) }
        }
        var text = rest.replace(Regex("\\s+"), " ").trim().trim(',', '.', '-', '—', ' ')
        text = text.replace(filler, "").trim()
        if (text.isEmpty()) text = "Напоминание"
        text = text.replaceFirstChar { it.uppercase() }
        return Parsed(at!!, text, repeat)
    }

    private fun validTime(h: String, m: String): Boolean {
        val hh = h.toIntOrNull() ?: return false
        val mm = m.toIntOrNull() ?: return false
        return hh in 0..23 && mm in 0..59
    }

    private fun makeTime(h: String, m: String, period: String): LocalTime {
        var hh = h.toInt()
        when (period) {
            "дня", "вечера" -> if (hh < 12) hh += 12
            "ночи" -> if (hh == 12) hh = 0
            "утра" -> if (hh == 12) hh = 0
        }
        return LocalTime.of(hh.coerceIn(0, 23), m.toInt())
    }

    private fun validDate(d: String, m: String, y: String, today: LocalDate): Boolean {
        val dd = d.toIntOrNull() ?: return false
        val mm = m.toIntOrNull() ?: return false
        if (mm !in 1..12 || dd !in 1..31) return false
        val yy = y.toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: today.year
        return runCatching { LocalDate.of(yy, mm, dd) }.isSuccess
    }
}
