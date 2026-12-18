package kz.kana.pomoshnik.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kz.kana.pomoshnik.weather.Condition
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Цвета неба: верх и низ градиента. */
private fun skyColors(c: Condition, day: Boolean): Pair<Color, Color> = if (day) when (c) {
    Condition.CLEAR -> Color(0xFF3F86DA) to Color(0xFF8CC4F4)
    Condition.PARTLY -> Color(0xFF4F86C2) to Color(0xFFA2C3E6)
    Condition.CLOUDY -> Color(0xFF66778A) to Color(0xFF97A6B5)
    Condition.FOG -> Color(0xFF7F8A94) to Color(0xFFB8C0C7)
    Condition.DRIZZLE, Condition.RAIN -> Color(0xFF465769) to Color(0xFF6E8196)
    Condition.SNOW -> Color(0xFF7590B1) to Color(0xFFC4D4E7)
    Condition.THUNDER -> Color(0xFF2C3343) to Color(0xFF4E5668)
} else when (c) {
    Condition.CLEAR, Condition.PARTLY -> Color(0xFF0D1838) to Color(0xFF2C2F6C)
    Condition.CLOUDY, Condition.FOG -> Color(0xFF1C2231) to Color(0xFF3A4256)
    Condition.DRIZZLE, Condition.RAIN -> Color(0xFF121A29) to Color(0xFF2D394E)
    Condition.SNOW -> Color(0xFF1D2842) to Color(0xFF465979)
    Condition.THUNDER -> Color(0xFF0C0E16) to Color(0xFF252938)
}

/**
 * Живое небо под погоду. Рисуется на Canvas каждый кадр, но только пока видно на экране —
 * когда экран закрыт, анимация сама останавливается и батарею не жрёт.
 */
@Composable
fun WeatherSky(condition: Condition, isDay: Boolean, modifier: Modifier = Modifier) {
    val (top0, bottom0) = skyColors(condition, isDay)
    val top by animateColorAsState(top0, tween(1200), label = "skyTop")
    val bottom by animateColorAsState(bottom0, tween(1200), label = "skyBottom")

    val time by produceState(0f) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - start) / 1_000_000_000f }
    }

    // случайные, но стабильные частицы: x, y, размер, фаза
    val seeds = remember(condition) {
        val r = Random(condition.ordinal * 31 + 7)
        List(90) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat() * 2f * PI.toFloat()) }
    }

    Box(modifier.background(Brush.verticalGradient(listOf(top, bottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time
            when (condition) {
                Condition.CLEAR -> if (isDay) sun(t) else { stars(t, seeds); moon() }
                Condition.PARTLY -> {
                    if (isDay) sun(t) else { stars(t, seeds); moon() }
                    clouds(t, count = 2, alpha = 0.55f)
                }
                Condition.CLOUDY -> clouds(t, count = 4, alpha = 0.45f)
                Condition.FOG -> fog(t)
                Condition.DRIZZLE -> { clouds(t, 3, 0.35f); rain(t, seeds, count = 35, len = 10.dp, speed = 0.7f) }
                Condition.RAIN -> { clouds(t, 3, 0.35f); rain(t, seeds, count = 70, len = 20.dp, speed = 1.3f) }
                Condition.SNOW -> { clouds(t, 2, 0.3f); snow(t, seeds) }
                Condition.THUNDER -> { clouds(t, 4, 0.4f); rain(t, seeds, 70, 22.dp, 1.5f); flash(t) }
            }
        }
    }
}

private fun DrawScope.sun(t: Float) {
    val c = Offset(size.width * 0.82f, size.height * 0.2f)
    val pulse = 1f + 0.06f * sin(t * 1.3f)
    val r = size.minDimension * 0.13f
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0x66FFF3C4), Color(0x22FFE9A0), Color.Transparent),
            center = c, radius = r * 4.2f * pulse,
        ),
        radius = r * 4.2f * pulse, center = c,
    )
    rotate(t * 8f, pivot = c) {
        for (i in 0 until 12) {
            val a = i * (2 * PI / 12).toFloat()
            val from = Offset(c.x + kotlin.math.cos(a) * r * 1.5f, c.y + sin(a) * r * 1.5f)
            val to = Offset(c.x + kotlin.math.cos(a) * r * 2.3f, c.y + sin(a) * r * 2.3f)
            drawLine(Color(0x40FFF6D5), from, to, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        }
    }
    drawCircle(Color(0xFFFFE9A6), radius = r, center = c)
    drawCircle(Color(0xFFFFF7DC), radius = r * 0.72f, center = c)
}

private fun DrawScope.moon() {
    val c = Offset(size.width * 0.82f, size.height * 0.2f)
    val r = size.minDimension * 0.11f
    drawCircle(
        Brush.radialGradient(listOf(Color(0x33E8ECFF), Color.Transparent), center = c, radius = r * 3.5f),
        radius = r * 3.5f, center = c,
    )
    drawCircle(Color(0xFFE9ECF7), radius = r, center = c)
    drawCircle(Color(0x22000000), radius = r * 0.22f, center = Offset(c.x - r * 0.3f, c.y - r * 0.2f))
    drawCircle(Color(0x1A000000), radius = r * 0.15f, center = Offset(c.x + r * 0.35f, c.y + r * 0.3f))
}

private fun DrawScope.stars(t: Float, seeds: List<FloatArray>) {
    for (i in 0 until 40) {
        val s = seeds[i]
        val tw = 0.35f + 0.65f * ((sin(t * (0.8f + s[2] * 1.5f) + s[3]) + 1f) / 2f)
        drawCircle(
            Color.White.copy(alpha = 0.75f * tw),
            radius = (0.8f + s[2] * 1.4f).dp.toPx(),
            center = Offset(s[0] * size.width, s[1] * size.height * 0.75f),
        )
    }
}

private fun DrawScope.cloud(cx: Float, cy: Float, w: Float, color: Color) {
    val h = w * 0.32f
    drawCircle(color, radius = h * 0.9f, center = Offset(cx - w * 0.22f, cy))
    drawCircle(color, radius = h * 1.25f, center = Offset(cx + w * 0.05f, cy - h * 0.35f))
    drawCircle(color, radius = h * 0.85f, center = Offset(cx + w * 0.3f, cy + h * 0.05f))
    drawRoundRect(
        color,
        topLeft = Offset(cx - w * 0.42f, cy),
        size = Size(w * 0.84f, h * 0.85f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.45f),
    )
}

private fun DrawScope.clouds(t: Float, count: Int, alpha: Float) {
    val w = size.width
    for (i in 0 until count) {
        val cw = w * (0.42f + 0.12f * (i % 3))
        val speed = 6f + i * 3.5f
        val span = w + cw
        val x = ((i * 0.37f * span + t * speed) % span) - cw / 2f
        val y = size.height * (0.14f + 0.13f * i)
        cloud(x, y, cw, Color.White.copy(alpha = alpha * (1f - i * 0.12f)))
    }
}

private fun DrawScope.rain(t: Float, seeds: List<FloatArray>, count: Int, len: Dp, speed: Float) {
    val l = len.toPx()
    val h = size.height + l
    val slant = 0.22f
    for (i in 0 until count) {
        val s = seeds[i % seeds.size]
        val v = (0.6f + s[2] * 0.6f) * speed * size.height
        val y = (s[1] * h + t * v) % h - l
        var x = s[0] * size.width + y * slant
        x = ((x % size.width) + size.width) % size.width
        drawLine(
            Color.White.copy(alpha = 0.25f + s[2] * 0.3f),
            Offset(x, y), Offset(x - l * slant, y - l),
            strokeWidth = (1f + s[2]).dp.toPx(), cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.snow(t: Float, seeds: List<FloatArray>) {
    val h = size.height + 10f
    for (i in 0 until 60) {
        val s = seeds[i]
        val r = (1.5f + s[2] * 2.8f).dp.toPx()
        val v = (0.06f + s[2] * 0.1f) * size.height
        val y = (s[1] * h + t * v) % h - 5f
        val x = s[0] * size.width + sin(t * (0.6f + s[2]) + s[3]) * 14.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.55f + s[2] * 0.4f), radius = r, center = Offset(x, y))
    }
}

private fun DrawScope.fog(t: Float) {
    for (i in 0 until 4) {
        val bw = size.width * 1.4f
        val x = sin(t * (0.12f + i * 0.05f) + i) * size.width * 0.15f - size.width * 0.2f
        val y = size.height * (0.2f + i * 0.2f)
        drawRoundRect(
            Color.White.copy(alpha = 0.10f + i * 0.02f),
            topLeft = Offset(x, y),
            size = Size(bw, size.height * 0.09f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.05f),
        )
    }
}

private fun DrawScope.flash(t: Float) {
    val f = t % 7f
    val a = when {
        f < 0.08f -> 0.45f
        f in 0.16f..0.24f -> 0.3f
        else -> 0f
    }
    if (a > 0f) drawRect(Color.White.copy(alpha = a))
}

/** Маленькая иконка погоды для почасового прогноза. */
@Composable
fun MiniWeatherIcon(condition: Condition, isDay: Boolean, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sunC = Offset(w * 0.4f, w * 0.4f)
        val cloudColor = Color.White.copy(alpha = 0.95f)
        fun sunOrMoon(r: Float) {
            if (isDay) drawCircle(Color(0xFFFFE08A), radius = r, center = sunC)
            else drawCircle(Color(0xFFE3E7F5), radius = r * 0.85f, center = sunC)
        }
        when (condition) {
            Condition.CLEAR -> {
                if (isDay) drawCircle(Color(0xFFFFE08A), radius = w * 0.3f, center = Offset(w / 2, w / 2))
                else drawCircle(Color(0xFFE3E7F5), radius = w * 0.28f, center = Offset(w / 2, w / 2))
            }
            Condition.PARTLY -> { sunOrMoon(w * 0.24f); cloud(w * 0.58f, w * 0.62f, w * 0.62f, cloudColor) }
            Condition.CLOUDY, Condition.FOG -> cloud(w * 0.5f, w * 0.5f, w * 0.85f, cloudColor)
            Condition.DRIZZLE, Condition.RAIN, Condition.THUNDER -> {
                cloud(w * 0.5f, w * 0.38f, w * 0.8f, cloudColor)
                for (k in 0 until 3) {
                    val x = w * (0.3f + k * 0.2f)
                    drawLine(Color(0xFF9CC8FF), Offset(x, w * 0.72f), Offset(x - w * 0.06f, w * 0.92f),
                        strokeWidth = w * 0.07f, cap = StrokeCap.Round)
                }
            }
            Condition.SNOW -> {
                cloud(w * 0.5f, w * 0.38f, w * 0.8f, cloudColor)
                for (k in 0 until 3) drawCircle(Color.White, radius = w * 0.06f, center = Offset(w * (0.3f + k * 0.2f), w * 0.82f))
            }
        }
    }
}
