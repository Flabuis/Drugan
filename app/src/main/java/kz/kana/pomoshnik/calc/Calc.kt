package kz.kana.pomoshnik.calc

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Встроенный калькулятор: ищет выражение в конце текста ("такси 20+60")
 * и считает его. Если выражения нет — возвращает null.
 */
object Calc {

    private const val OPS = "+-*/×÷"

    /** Пометка наличных: "(нал)", "нал", "налом", "наличка"… (не "канал", не "сигнал"). */
    val cashRe = Regex("\\(\\s*нал\\p{L}*\\s*\\)|(?<![\\p{L}])нал(?:ом|ичка|ичкой|ичные|ичными|ик)?(?![\\p{L}])", RegexOption.IGNORE_CASE)

    fun isCash(text: String): Boolean = cashRe.containsMatchIn(text)

    private val numRe = Regex("\\d+(?:[.,]\\d+)?")
    private val acceptedRe = Regex("=\\s*(-?\\d+(?:[.,]\\d+)?)")

    /**
     * Превращает запись в выражение. Слова — просто подписи, числа подряд складываются:
     * "такси 500, компы 1000" -> 500+1000, "обед 500+300" -> 500+300.
     * Уже вставленное "=800" заменяет всё, что было до него.
     */
    fun toExpression(text: String): Pair<String, Int>? {
        var s = cashRe.replace(text, " ")
        acceptedRe.findAll(s).lastOrNull()?.let { m ->
            s = m.groupValues[1] + " " + s.substring(m.range.last + 1)
        }
        val out = StringBuilder()
        var numbers = 0
        var lastOperand = false // последним был число или ')'
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val num = if (c.isDigit()) numRe.matchAt(s, i) else null
            when {
                num != null -> {
                    if (lastOperand) out.append('+')
                    out.append(num.value.replace(',', '.'))
                    numbers++
                    lastOperand = true
                    i += num.value.length
                    continue
                }
                c == '(' -> {
                    if (lastOperand) out.append('+')
                    out.append(c); lastOperand = false
                }
                c == ')' -> { out.append(c); lastOperand = true }
                c in OPS -> {
                    // минус внутри слова ("кофе-брейк") не считаем
                    val prevLetter = i > 0 && s[i - 1].isLetter()
                    val nextLetter = i + 1 < s.length && s[i + 1].isLetter()
                    if (!(prevLetter && nextLetter)) {
                        if (out.isEmpty() && c != '-') { /* пропускаем мусорный оператор в начале */ }
                        else { out.append(c); lastOperand = false }
                    }
                }
            }
            i++
        }
        if (numbers == 0) return null
        return out.toString() to numbers
    }

    /** Результат для серой подсказки или null, если подсказывать нечего. */
    fun ghostFor(text: String): Double? {
        if (text.isEmpty()) return null
        val last = text.last()
        if (!(last.isDigit() || last == ')')) return null
        val (expr, count) = toExpression(text) ?: return null
        if (count < 2) return null
        return evaluate(expr)
    }

    /** Сумма для записи: всё, что посчитал калькулятор, иначе 0. */
    fun amountOf(text: String): Double {
        val (expr, _) = toExpression(text) ?: return 0.0
        return evaluate(expr) ?: numRe.findAll(text).lastOrNull()?.value?.replace(',', '.')?.toDouble() ?: 0.0
    }

    fun evaluate(expr: String): Double? = try {
        val p = Parser(expr.replace(" ", "").replace(',', '.'))
        val v = p.parseExpr()
        if (p.pos != p.s.length || v.isNaN() || v.isInfinite()) null else v
    } catch (e: Exception) {
        null
    }

    /** Красивый вывод: 1000 -> "1 000", 12.5 -> "12,5". */
    fun format(value: Double): String {
        val rounded = (value * 100).roundToLong() / 100.0
        val whole = rounded.toLong()
        val frac = abs(rounded - whole)
        val sign = if (rounded < 0) "-" else ""
        val grouped = abs(whole).toString().reversed().chunked(3).joinToString(" ").reversed()
        return if (frac < 0.005) "$sign$grouped"
        else {
            val cents = (frac * 100).roundToLong()
            val centsStr = if (cents % 10 == 0L) (cents / 10).toString() else cents.toString().padStart(2, '0')
            "$sign$grouped,$centsStr"
        }
    }

    /** Значение для вставки в текст после "=" (без пробелов-разделителей). */
    fun plain(value: Double): String {
        val rounded = (value * 100).roundToLong() / 100.0
        return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString()
        else rounded.toString().trimEnd('0').trimEnd('.')
    }

    private class Parser(val s: String) {
        var pos = 0

        fun parseExpr(): Double {
            var v = parseTerm()
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val r = parseTerm()
                v = if (op == '+') v + r else v - r
            }
            return v
        }

        fun parseTerm(): Double {
            var v = parseFactor()
            while (pos < s.length && s[pos] in "*/×÷") {
                val op = s[pos++]
                val r = parseFactor()
                v = if (op == '*' || op == '×') v * r else v / r
            }
            return v
        }

        fun parseFactor(): Double {
            if (pos < s.length && s[pos] == '-') { pos++; return -parseFactor() }
            if (pos < s.length && s[pos] == '(') {
                pos++
                val v = parseExpr()
                if (pos >= s.length || s[pos] != ')') throw IllegalStateException()
                pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw IllegalStateException()
            return s.substring(start, pos).toDouble()
        }
    }
}
