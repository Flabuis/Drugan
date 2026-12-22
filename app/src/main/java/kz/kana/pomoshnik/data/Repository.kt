package kz.kana.pomoshnik.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Одна запись траты: текст как написал, сумма и время записи (ставится само). */
data class Entry(
    val id: Long,
    val text: String,
    val amount: Double,
    val timestamp: Long,
    /** true — деньги пришли, false — трата. */
    val income: Boolean = false,
) {
    /** Наличка: в записи есть "(нал)". Баланс карты её не трогает. Считается один раз. */
    val cash: Boolean = kz.kana.pomoshnik.calc.Calc.isCash(text)

    val date: LocalDate = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
}

/** Хранит всё в одном JSON-файле на телефоне. Интернет не нужен. */
class Repository(context: Context) {
    private val file = File(context.filesDir, "entries.json")

    fun load(): List<Entry> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Entry(
                    id = o.getLong("id"),
                    text = o.getString("text"),
                    amount = o.getDouble("amount"),
                    timestamp = o.getLong("ts"),
                    income = o.optBoolean("income", false),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(entries: List<Entry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("text", e.text)
                    .put("amount", e.amount)
                    .put("ts", e.timestamp)
                    .put("income", e.income)
            )
        }
        val tmp = File(file.parentFile, "entries.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }
}
