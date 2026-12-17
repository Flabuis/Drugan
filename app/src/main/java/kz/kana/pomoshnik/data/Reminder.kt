package kz.kana.pomoshnik.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

enum class Repeat(val label: String) {
    NONE("один раз"),
    DAILY("каждый день"),
    WEEKDAYS("по будням"),
    WEEKLY("каждую неделю"),
    MONTHLY("каждый месяц");

    /** Следующий раз после t. */
    fun next(t: LocalDateTime): LocalDateTime = when (this) {
        NONE -> t
        DAILY -> t.plusDays(1)
        WEEKDAYS -> {
            var n = t.plusDays(1)
            while (n.dayOfWeek == DayOfWeek.SATURDAY || n.dayOfWeek == DayOfWeek.SUNDAY) n = n.plusDays(1)
            n
        }
        WEEKLY -> t.plusWeeks(1)
        MONTHLY -> t.plusMonths(1)
    }
}

data class Reminder(
    val id: Long,
    val text: String,
    /** Когда сработает в следующий раз (мс). */
    val at: Long,
    val repeat: Repeat = Repeat.NONE,
    /** За сколько минут предупредить заранее (0 — не надо). */
    val advanceMin: Int = 0,
    val done: Boolean = false,
) {
    val dateTime: LocalDateTime
        get() = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDateTime()
    val date: LocalDate get() = dateTime.toLocalDate()
}

fun LocalDateTime.toMillis(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Хранилище напоминалок. Им пользуются и экран, и уведомления, поэтому оно общее. */
object ReminderStore {
    private val lock = Any()
    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "reminders.json")

    fun load(ctx: Context): List<Reminder> = synchronized(lock) {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Reminder(
                    id = o.getLong("id"),
                    text = o.getString("text"),
                    at = o.getLong("at"),
                    repeat = runCatching { Repeat.valueOf(o.optString("repeat", "NONE")) }.getOrDefault(Repeat.NONE),
                    advanceMin = o.optInt("advance", 0),
                    done = o.optBoolean("done", false),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, list: List<Reminder>) = synchronized(lock) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("text", r.text)
                    .put("at", r.at)
                    .put("repeat", r.repeat.name)
                    .put("advance", r.advanceMin)
                    .put("done", r.done)
            )
        }
        val f = file(ctx)
        val tmp = File(f.parentFile, "reminders.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(f)
    }

    fun update(ctx: Context, transform: (List<Reminder>) -> List<Reminder>) = synchronized(lock) {
        save(ctx, transform(load(ctx)))
    }
}
