package kz.kana.pomoshnik.ui

import android.app.Application
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kz.kana.pomoshnik.weather.Weather
import kz.kana.pomoshnik.weather.WeatherRepo
import kz.kana.pomoshnik.calc.Calc
import kz.kana.pomoshnik.data.Entry
import kz.kana.pomoshnik.data.Reminder
import kz.kana.pomoshnik.data.ReminderStore
import kz.kana.pomoshnik.data.Repository
import kz.kana.pomoshnik.data.toMillis
import kz.kana.pomoshnik.reminders.Notifier
import kz.kana.pomoshnik.reminders.Parsed
import kz.kana.pomoshnik.reminders.Scheduler
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    // ---------- Траты ----------

    /** Новые сверху. */
    val entries = mutableStateListOf<Entry>().apply {
        addAll(repo.load().sortedByDescending { it.timestamp })
    }

    /** "+5000 квиз" — тоже доход, плюс в начале убирается. */
    fun add(text: String, income: Boolean) {
        var clean = text.trim()
        var isIncome = income
        if (clean.startsWith("+")) { isIncome = true; clean = clean.drop(1).trim() }
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        entries.add(0, Entry(id = now, text = clean, amount = Calc.amountOf(clean), timestamp = now, income = isIncome))
        repo.save(entries)
    }

    private val spending get() = entries.filter { !it.income }

    fun incomeThisMonth(): Double {
        val start = LocalDate.now().withDayOfMonth(1)
        return entries.filter { it.income && !it.date.isBefore(start) }.sumOf { it.amount }
    }

    val hasIncome: Boolean get() = entries.any { it.income }

    // Стартовая точка: "сейчас у меня столько-то". Дальше считаются только записи после неё.
    private val balancePrefs = app.getSharedPreferences("balance", android.content.Context.MODE_PRIVATE)
    var balanceSet by mutableStateOf(balancePrefs.contains("base"))
        private set

    /** Баланс: стартовая сумма + доходы − траты после неё. null, если старт не указан. */
    fun balance(): Double? {
        balanceVersion
        if (!balanceSet) return null
        val base = balancePrefs.getFloat("base", 0f).toDouble()
        val since = balancePrefs.getLong("since", 0L)
        return base + entries.filter { it.timestamp > since && !it.cash }.sumOf { if (it.income) it.amount else -it.amount }
    }

    /** "Сейчас у меня на руках столько" — с этого момента баланс и считается. */
    /** fromStart = true: сумма была ДО всех записей, и все записи из неё вычитаются. */
    fun setBalance(amount: Double?, fromStart: Boolean = true) {
        if (amount == null) {
            balancePrefs.edit().clear().apply()
            balanceSet = false
        } else {
            val since = if (fromStart) 0L else System.currentTimeMillis()
            balancePrefs.edit().putFloat("base", amount.toFloat()).putLong("since", since).apply()
            balanceSet = true
        }
        balanceVersion++
    }

    /** Чтобы карточка пересчиталась сразу после смены стартовой суммы. */
    var balanceVersion by mutableStateOf(0)
        private set

    fun delete(entry: Entry) {
        entries.remove(entry)
        repo.save(entries)
    }

    fun restore(entry: Entry) {
        entries.add(entry)
        entries.sortByDescending { it.timestamp }
        repo.save(entries)
    }

    fun updateEntry(e: Entry) {
        val i = entries.indexOfFirst { it.id == e.id }
        if (i < 0) return
        entries[i] = e
        entries.sortByDescending { it.timestamp }
        repo.save(entries)
    }

    // ---------- Бюджет ----------

    var budget by mutableStateOf(BudgetStore.load(app))
        private set

    fun setBudgetValue(b: Budget?) {
        BudgetStore.save(app, b)
        budget = b
    }

    /** Сколько потрачено за период бюджета. */
    fun spentFor(p: BudgetPeriod): Double = when (p) {
        BudgetPeriod.DAY -> totalFor(LocalDate.now())
        BudgetPeriod.WEEK -> totalThisWeek()
        BudgetPeriod.MONTH -> totalThisMonth()
    }

    fun totalFor(day: LocalDate): Double = spending.filter { it.date == day }.sumOf { it.amount }

    fun totalThisWeek(): Double {
        val start = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return spending.filter { !it.date.isBefore(start) }.sumOf { it.amount }
    }

    fun totalThisMonth(): Double {
        val start = LocalDate.now().withDayOfMonth(1)
        return spending.filter { !it.date.isBefore(start) }.sumOf { it.amount }
    }

    // ---------- Напоминалки ----------

    val reminders = mutableStateListOf<Reminder>()

    // ---------- Погода ----------

    var weather by mutableStateOf<Weather?>(null)
        private set
    var weatherLoading by mutableStateOf(false)
        private set
    var weatherError by mutableStateOf(false)
        private set

    var weatherModel by mutableStateOf(WeatherRepo.model(app))
        private set

    fun changeWeatherModel(m: kz.kana.pomoshnik.weather.WeatherModel) {
        WeatherRepo.setModel(app, m)
        weatherModel = m
        refreshWeather(force = true)
    }

    /** Обновляет погоду, если она старше 30 минут (или принудительно). */
    fun refreshWeather(force: Boolean) {
        if (weatherLoading) return
        val w = weather
        if (!force && w != null && System.currentTimeMillis() - w.fetchedAt < 30 * 60_000L) return
        weatherLoading = true
        viewModelScope.launch {
            try {
                weather = withContext(Dispatchers.IO) { WeatherRepo.fetch(app) }
                weatherError = false
            } catch (e: Exception) {
                weatherError = true
            } finally {
                weatherLoading = false
            }
        }
    }

    init {
        reloadReminders()
        // тяжёлое — в фоне, чтобы экран открылся сразу
        viewModelScope.launch {
            val cachedWeather = withContext(Dispatchers.IO) {
                Notifier.ensureChannel(app)
                Scheduler.rescheduleAll(app)
                WeatherRepo.cached(app)
            }
            if (weather == null) weather = cachedWeather
            reloadReminders()
            refreshWeather(force = false)
        }
    }

    /** Уведомления могли поменять файл (кнопка "Готово"), поэтому перечитываем. */
    fun reloadReminders() {
        val fresh = ReminderStore.load(app).sortedBy { it.at }
        reminders.clear()
        reminders.addAll(fresh)
    }

    private fun saveReminders() {
        ReminderStore.save(app, reminders.toList())
    }

    fun addReminder(p: Parsed, advanceMin: Int) {
        val r = Reminder(
            id = System.currentTimeMillis(),
            text = p.text,
            at = p.at.toMillis(),
            repeat = p.repeat,
            advanceMin = advanceMin,
        )
        reminders.add(r)
        reminders.sortBy { it.at }
        saveReminders()
        Scheduler.schedule(app, r)
    }

    fun toggleDone(r: Reminder) {
        val i = reminders.indexOfFirst { it.id == r.id }
        if (i < 0) return
        val updated = r.copy(done = !r.done)
        reminders[i] = updated
        saveReminders()
        if (updated.done) {
            Scheduler.cancel(app, r.id)
            Notifier.cancel(app, r.id)
        } else Scheduler.schedule(app, updated)
    }

    fun updateReminder(r: Reminder) {
        val i = reminders.indexOfFirst { it.id == r.id }
        if (i < 0) return
        reminders[i] = r
        reminders.sortBy { it.at }
        saveReminders()
        Notifier.cancel(app, r.id)
        Scheduler.schedule(app, r)
    }

    fun deleteReminder(r: Reminder) {
        reminders.removeAll { it.id == r.id }
        saveReminders()
        Scheduler.cancel(app, r.id)
        Notifier.cancel(app, r.id)
    }

    fun restoreReminder(r: Reminder) {
        reminders.add(r)
        reminders.sortBy { it.at }
        saveReminders()
        Scheduler.schedule(app, r)
    }

    fun upcoming(limit: Int): List<Reminder> {
        val now = System.currentTimeMillis()
        return reminders.filter { !it.done && it.at > now }.take(limit)
    }
}
