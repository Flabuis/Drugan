package kz.kana.pomoshnik.weather

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime

/** Тип погоды по коду WMO, который отдаёт Open-Meteo. */
enum class Condition(val label: String) {
    CLEAR("Ясно"),
    PARTLY("Переменная облачность"),
    CLOUDY("Пасмурно"),
    FOG("Туман"),
    DRIZZLE("Морось"),
    RAIN("Дождь"),
    SNOW("Снег"),
    THUNDER("Гроза");

    companion object {
        fun fromCode(code: Int): Condition = when (code) {
            0, 1 -> CLEAR
            2 -> PARTLY
            3 -> CLOUDY
            45, 48 -> FOG
            in 51..57 -> DRIZZLE
            in 61..67, in 80..82 -> RAIN
            in 71..77, 85, 86 -> SNOW
            in 95..99 -> THUNDER
            else -> CLOUDY
        }
    }
}

data class HourPoint(val time: LocalDateTime, val temp: Double, val condition: Condition, val isDay: Boolean)
data class DayPoint(val date: LocalDate, val min: Double, val max: Double, val condition: Condition)

data class Weather(
    val temp: Double,
    val feels: Double,
    val wind: Double,
    val condition: Condition,
    val isDay: Boolean,
    val hours: List<HourPoint>,
    val days: List<DayPoint>,
    /** Когда скачали (мс). */
    val fetchedAt: Long,
)

/** Погода для Тараза. Бесплатно, без ключа: Open-Meteo. Последний ответ хранится на телефоне. */
object WeatherRepo {
    private const val LAT = 42.90
    private const val LON = 71.37
    private const val URL_STR =
        "https://api.open-meteo.com/v1/forecast?latitude=$LAT&longitude=$LON" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
            "&hourly=temperature_2m,weather_code,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
            "&timezone=auto&forecast_days=6&wind_speed_unit=ms"

    private fun cacheFile(ctx: Context) = File(ctx.applicationContext.filesDir, "weather.json")

    fun cached(ctx: Context): Weather? {
        val f = cacheFile(ctx)
        if (!f.exists()) return null
        return runCatching {
            val o = JSONObject(f.readText())
            parse(o.getJSONObject("data"), o.getLong("fetchedAt"))
        }.getOrNull()
    }

    /** Блокирующий запрос — вызывать не из главного потока. */
    fun fetch(ctx: Context): Weather {
        val conn = URL(URL_STR).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val now = System.currentTimeMillis()
            val data = JSONObject(body)
            val w = parse(data, now)
            cacheFile(ctx).writeText(JSONObject().put("fetchedAt", now).put("data", data).toString())
            return w
        } finally {
            conn.disconnect()
        }
    }

    fun parse(o: JSONObject, fetchedAt: Long): Weather {
        val cur = o.getJSONObject("current")
        val h = o.getJSONObject("hourly")
        val ht = h.getJSONArray("time")
        val htemp = h.getJSONArray("temperature_2m")
        val hcode = h.getJSONArray("weather_code")
        val hday = h.getJSONArray("is_day")
        val hours = (0 until ht.length()).map { i ->
            HourPoint(
                time = LocalDateTime.parse(ht.getString(i)),
                temp = htemp.getDouble(i),
                condition = Condition.fromCode(hcode.getInt(i)),
                isDay = hday.getInt(i) == 1,
            )
        }
        val d = o.getJSONObject("daily")
        val dt = d.getJSONArray("time")
        val dmax = d.getJSONArray("temperature_2m_max")
        val dmin = d.getJSONArray("temperature_2m_min")
        val dcode = d.getJSONArray("weather_code")
        val days = (0 until dt.length()).map { i ->
            DayPoint(
                date = LocalDate.parse(dt.getString(i)),
                min = dmin.getDouble(i),
                max = dmax.getDouble(i),
                condition = Condition.fromCode(dcode.getInt(i)),
            )
        }
        return Weather(
            temp = cur.getDouble("temperature_2m"),
            feels = cur.getDouble("apparent_temperature"),
            wind = cur.getDouble("wind_speed_10m"),
            condition = Condition.fromCode(cur.getInt("weather_code")),
            isDay = cur.getInt("is_day") == 1,
            hours = hours,
            days = days,
            fetchedAt = fetchedAt,
        )
    }
}
