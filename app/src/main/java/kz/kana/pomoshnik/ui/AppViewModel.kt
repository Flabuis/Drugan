package kz.kana.pomoshnik.ui

import android.app.Application
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.AndroidViewModel
import kz.kana.pomoshnik.calc.Calc
import kz.kana.pomoshnik.data.Entry
import kz.kana.pomoshnik.data.Repository
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    /** Новые сверху. */
    val entries = mutableStateListOf<Entry>().apply {
        addAll(repo.load().sortedByDescending { it.timestamp })
    }

    fun add(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        entries.add(0, Entry(id = now, text = clean, amount = Calc.amountOf(clean), timestamp = now))
        repo.save(entries)
    }

    fun delete(entry: Entry) {
        entries.remove(entry)
        repo.save(entries)
    }

    fun restore(entry: Entry) {
        entries.add(entry)
        entries.sortByDescending { it.timestamp }
        repo.save(entries)
    }

    fun totalFor(day: LocalDate): Double = entries.filter { it.date == day }.sumOf { it.amount }

    fun totalThisWeek(): Double {
        val start = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return entries.filter { !it.date.isBefore(start) }.sumOf { it.amount }
    }

    fun totalThisMonth(): Double {
        val start = LocalDate.now().withDayOfMonth(1)
        return entries.filter { !it.date.isBefore(start) }.sumOf { it.amount }
    }
}
