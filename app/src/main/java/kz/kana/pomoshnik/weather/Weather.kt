package kz.kana.pomoshnik.weather

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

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

/** Модели прогноза: у каждой своя точность, можно выбрать ту, что ближе к реальности. */
enum class WeatherModel(val id: String, val label: String) {
    BEST("best_match", "Авто (Open-Meteo)"),
    ECMWF("ecmwf_ifs025", "ECMWF (Европа)"),
    ICON("icon_seamless", "ICON (Германия)"),
    GFS("gfs_seamless", "GFS (США)"),
}

/** Погода для Тараза. Бесплатно, без ключа: Open-Meteo. Последний ответ хранится на телефоне. */
object WeatherRepo {
    private const val LAT = 42.90
    private const val LON = 71.37

    // Время берём в UTC и сами переводим во время телефона:
    // так часы не съедут, даже если у сервиса устаревшие данные о часовых поясах Казахстана.
    private fun url(model: WeatherModel) =
        "https://api.open-meteo.com/v1/forecast?latitude=$LAT&longitude=$LON" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
            "&hourly=temperature_2m,weather_code,is_day" +
            "&timezone=GMT&forecast_days=7&wind_speed_unit=ms" +
            if (model == WeatherModel.BEST) "" else "&models=${model.id}"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("weather", Context.MODE_PRIVATE)

    fun model(ctx: Context): WeatherModel =
        runCatching { WeatherModel.valueOf(prefs(ctx).getString("model", "BEST")!!) }.getOrDefault(WeatherModel.BEST)

    fun setModel(ctx: Context, m: WeatherModel) {
        prefs(ctx).edit().putString("model", m.name).apply()
    }

    private fun cacheFile(ctx: Context) = File(ctx.applicationContext.filesDir, "weather2.json")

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
        val conn = URL(url(model(ctx))).openConnection() as HttpURLConnection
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

    private fun utcToLocal(s: String): LocalDateTime =
        LocalDateTime.parse(s).atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()

    /** Какая погода "главная" за день: самая заметная из часов. */
    private fun severity(c: Condition) = when (c) {
        Condition.CLEAR -> 0
        Condition.PARTLY -> 1
        Condition.CLOUDY -> 2
        Condition.FOG -> 3
        Condition.DRIZZLE -> 4
        Condition.SNOW -> 5
        Condition.RAIN -> 5
        Condition.THUNDER -> 6
    }

    fun parse(o: JSONObject, fetchedAt: Long): Weather {
        val cur = o.getJSONObject("current")
        val h = o.getJSONObject("hourly")
        val ht = h.getJSONArray("time")
        val htemp = h.getJSONArray("temperature_2m")
        val hcode = h.getJSONArray("weather_code")
        val hday = h.getJSONArray("is_day")
        val hours = (0 until ht.length()).mapNotNull { i ->
            if (htemp.isNull(i) || hcode.isNull(i)) return@mapNotNull null
            HourPoint(
                time = utcToLocal(ht.getString(i)),
                temp = htemp.getDouble(i),
                condition = Condition.fromCode(hcode.getInt(i)),
                isDay = hday.optInt(i, 1) == 1,
            )
        }
        // дни считаем сами из часов, уже по местному времени
        val today = LocalDate.now()
        val days = hours.groupBy { it.time.toLocalDate() }
            .filterKeys { !it.isBefore(today) }
            .toSortedMap()
            .filterValues { it.size >= 12 || it.first().time.toLocalDate() == today }
            .map { (date, list) ->
                val dayHours = list.filter { it.time.hour in 8..20 }.ifEmpty { list }
                DayPoint(
                    date = date,
                    min = list.minOf { it.temp },
                    max = list.maxOf { it.temp },
                    condition = dayHours.groupingBy { it.condition }.eachCount()
                        .maxWith(compareBy<Map.Entry<Condition, Int>> { it.value }.thenBy { severity(it.key) }).key,
                )
            }
            .take(6)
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
