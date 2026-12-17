package kz.kana.pomoshnik.calc

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Встроенный калькулятор: ищет выражение в конце текста ("такси 20+60")
 * и считает его. Если выражения нет — возвращает null.
 */
object Calc {

    private const val ALLOWED = "0123456789.,+-*/×÷() "
    private const val OPS = "+-*/×÷"

    /** Результат для серой подсказки или null, если подсказывать нечего. */
    fun ghostFor(text: String): Double? {
        if (text.isEmpty()) return null
        val last = text.last()
        if (!(last.isDigit() || last == ')')) return null
        val expr = trailingExpression(text) ?: return null
        return evaluate(expr)
    }

    /** Достаёт выражение из конца текста, если в нём минимум два числа и оператор. */
    fun trailingExpression(text: String): String? {
        val line = text.substringAfterLast('\n')
        var i = line.length
        while (i > 0 && line[i - 1] in ALLOWED) i--
        var expr = line.substring(i).trim()
        // убираем мусорные операторы в начале, кроме минуса и скобки
        while (expr.isNotEmpty() && expr.first() in "+*/×÷") expr = expr.drop(1).trim()
        if (expr.isEmpty()) return null
        val numbers = Regex("\\d+(?:[.,]\\d+)?").findAll(expr).count()
        val hasOp = expr.drop(1).any { it in OPS }
        if (numbers < 2 || !hasOp) return null
        return expr
    }

    /** Сумма для записи: последний "=N", иначе выражение в конце, иначе последнее число. */
    fun amountOf(text: String): Double {
        Regex("=\\s*(-?\\d+(?:[.,]\\d+)?)").findAll(text).lastOrNull()?.let {
            return it.groupValues[1].replace(',', '.').toDouble()
        }
        trailingExpression(text)?.let { expr -> evaluate(expr)?.let { return it } }
        Regex("\\d+(?:[.,]\\d+)?").findAll(text).lastOrNull()?.let {
            return it.value.replace(',', '.').toDouble()
        }
        return 0.0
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
