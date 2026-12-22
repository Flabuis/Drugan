package kz.kana.pomoshnik

import kz.kana.pomoshnik.calc.Calc
import kz.kana.pomoshnik.data.Repeat
import kz.kana.pomoshnik.reminders.TimeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ParserTest {
    // пятница, 18 декабря 2026, 00:50
    private val now = LocalDateTime.of(2026, 12, 18, 0, 50)

    private fun check(input: String, at: String, text: String, repeat: Repeat = Repeat.NONE) {
        val p = TimeParser.parse(input, now)!!
        assertEquals(input, LocalDateTime.parse(at), p.at)
        assertEquals(input, text, p.text)
        assertEquals(input, repeat, p.repeat)
    }

    @Test fun tomorrow() = check("завтра в 8 экзамен", "2026-12-19T08:00", "Экзамен")
    @Test fun dateTime() = check("21.12 10:00 физра", "2026-12-21T10:00", "Физра")
    @Test fun relativeHours() = check("через 2 часа позвонить", "2026-12-18T02:50", "Позвонить")
    @Test fun relativeHalf() = check("через полчаса чай", "2026-12-18T01:20", "Чай")
    @Test fun evening() = check("в 8 вечера кино", "2026-12-18T20:00", "Кино")
    @Test fun colon() = check("в 18:30 тренировка", "2026-12-18T18:30", "Тренировка")
    @Test fun weekday() = check("в понедельник в 10 пары", "2026-12-21T10:00", "Пары")
    @Test fun friday() = check("в пятницу в 7 вечера клуб", "2026-12-18T19:00", "Клуб")
    @Test fun daily() = check("каждый день в 9 зарядка", "2026-12-18T09:00", "Зарядка", Repeat.DAILY)
    @Test fun textDate() = check("5 января день рождения", "2027-01-05T09:00", "День рождения")
    @Test fun remindMe() = check("напомни завтра в 7:30 пополнить депозит", "2026-12-19T07:30", "Пополнить депозит")
    @Test fun dotTime() = check("в 10.30 пара", "2026-12-18T10:30", "Пара")
    @Test fun noTime() = assertNull(TimeParser.parse("купить хлеб", now))

    @Test fun calcGhost() {
        assertEquals(800.0, Calc.ghostFor("обед 500+300")!!, 0.001)
        assertNull(Calc.ghostFor("такси 1000"))
        assertEquals(2300.0, Calc.ghostFor("такси 800 + 1500")!!, 0.001)
        assertEquals(800.0, Calc.amountOf("обед 500+300 =800 "), 0.001)
        assertEquals(1000.0, Calc.amountOf("такси 1000"), 0.001)
        assertEquals("1 234 567", Calc.format(1234567.0))
        // слова — подписи, числа складываются
        assertEquals(1500.0, Calc.amountOf("Такси 500, компы 1000"), 0.001)
        assertEquals(1500.0, Calc.ghostFor("Такси 500, компы 1000")!!, 0.001)
        assertEquals(3000.0, Calc.amountOf("Такси 500 компы 1000 1000+500"), 0.001)
        assertEquals(1300.0, Calc.amountOf("обед 500*2 чай 300"), 0.001)
        // после вставленного "=800" дальше считается от 800
        assertEquals(1000.0, Calc.ghostFor("обед 500+300 =800 такси 200")!!, 0.001)
        assertEquals(150.0, Calc.amountOf("кофе-брейк 150"), 0.001)
        // наличка
        assertEquals(500.0, Calc.amountOf("Донер 500(нал)"), 0.001)
        assertEquals(800.0, Calc.amountOf("обед 500+300 (нал)"), 0.001)
        org.junit.Assert.assertTrue(Calc.isCash("Донер 500(нал)"))
        org.junit.Assert.assertTrue(Calc.isCash("сушняк 100 налом"))
        org.junit.Assert.assertFalse(Calc.isCash("канал 500"))
        org.junit.Assert.assertFalse(Calc.isCash("сигнал 100"))
    }
}
