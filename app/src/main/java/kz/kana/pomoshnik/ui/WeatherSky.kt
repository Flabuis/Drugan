@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package kz.kana.pomoshnik.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kz.kana.pomoshnik.R
import kz.kana.pomoshnik.weather.Condition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Рукописный шрифт Caveat (с кириллицей). */
val Handwritten = FontFamily(
    Font(R.font.caveat, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(450))),
    Font(R.font.caveat, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.caveat, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

/** Цвет "грифеля": днём тёмный карандаш, ночью белый мелок по тёмной бумаге. */
fun sketchInk(isDay: Boolean): Color = if (isDay) Color(0xFF2E2B27) else Color(0xFFEDEAE0)

private fun paperColor(c: Condition, day: Boolean): Color = if (day) when (c) {
    Condition.CLEAR, Condition.PARTLY -> Color(0xFFF5EEDA)
    Condition.CLOUDY, Condition.FOG -> Color(0xFFEAE6DC)
    Condition.DRIZZLE, Condition.RAIN, Condition.THUNDER -> Color(0xFFE3E3DD)
    Condition.SNOW -> Color(0xFFEFF1F2)
} else when (c) {
    Condition.CLEAR, Condition.PARTLY -> Color(0xFF1E2336)
    Condition.SNOW -> Color(0xFF242B3B)
    else -> Color(0xFF22252E)
}

private val PencilYellow = Color(0xFFF0B429)
private val PencilBlue = Color(0xFF3D6FB8)
private val PencilOrange = Color(0xFFE8833A)

/** Всё, что нужно функциям рисования на один кадр. */
private class Pen(
    val ink: Color,
    val paper: Color,
    val day: Boolean,
    val frame: Int,     // кадр "дрожания" линий (как в рисованной анимации, ~7 раз в секунду)
    val dp: Float,
) {
    fun rnd(salt: Int) = Random(frame * 7919 + salt * 104729)
}

@Composable
fun WeatherSky(condition: Condition, isDay: Boolean, modifier: Modifier = Modifier) {
    val paper by animateColorAsState(paperColor(condition, isDay), tween(1200), label = "paper")
    val ink by animateColorAsState(sketchInk(isDay), tween(1200), label = "ink")

    val time by produceState(0f) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - start) / 1_000_000_000f }
    }
    val seeds = remember(condition) {
        val r = Random(condition.ordinal * 31 + 7)
        List(80) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat() * 2f * PI.toFloat()) }
    }
    val grain = remember {
        val r = Random(42)
        List(160) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat()) }
    }

    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time
            val pen = Pen(ink, paper, isDay, (t * 7f).toInt(), 1.dp.toPx())

            // бумага: цвет, зерно и линейки тетради
            drawRect(paper)
            grain.forEach { g ->
                drawCircle(ink.copy(alpha = 0.05f), radius = (0.4f + g[2]) * pen.dp, center = Offset(g[0] * size.width, g[1] * size.height))
            }
            val step = 26.dp.toPx()
            var y = step * 1.6f
            val ruled = if (isDay) Color(0xFF7FA3D4).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f)
            while (y < size.height) {
                drawLine(ruled, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                y += step
            }

            when (condition) {
                Condition.CLEAR -> if (isDay) pen.sun(this, t) else { pen.stars(this, t, seeds); pen.moon(this) }
                Condition.PARTLY -> {
                    if (isDay) pen.sun(this, t) else { pen.stars(this, t, seeds); pen.moon(this) }
                    pen.clouds(this, t, 2)
                }
                Condition.CLOUDY -> pen.clouds(this, t, 3)
                Condition.FOG -> { pen.clouds(this, t, 1); pen.fog(this, t) }
                Condition.DRIZZLE -> { pen.rain(this, t, seeds, 22, 9.dp, 0.55f); pen.clouds(this, t, 2) }
                Condition.RAIN -> { pen.rain(this, t, seeds, 45, 15.dp, 1.0f); pen.clouds(this, t, 3) }
                Condition.SNOW -> { pen.snow(this, t, seeds); pen.clouds(this, t, 2) }
                Condition.THUNDER -> { pen.rain(this, t, seeds, 45, 16.dp, 1.2f); pen.clouds(this, t, 3); pen.bolt(this, t) }
            }
        }
    }
}

// ---------------- базовые "карандашные" штрихи ----------------

/** Ломаная превращается в дрожащую линию, как от руки. */
private fun wobblyPath(points: List<Offset>, rnd: Random, amp: Float, closed: Boolean): Path {
    val pts = ArrayList<Offset>()
    for (i in points.indices) {
        val a = points[i]
        val b = if (i + 1 < points.size) points[i + 1] else if (closed) points[0] else break
        val len = hypot(b.x - a.x, b.y - a.y)
        val n = (len / (amp * 6f)).toInt().coerceIn(1, 30)
        val nx = -(b.y - a.y) / (len + 0.001f)
        val ny = (b.x - a.x) / (len + 0.001f)
        for (k in 0 until n) {
            val f = k / n.toFloat()
            val j = if (k == 0) rnd.nextFloat() * amp * 0.4f else (rnd.nextFloat() - 0.5f) * 2f * amp
            pts.add(Offset(a.x + (b.x - a.x) * f + nx * j, a.y + (b.y - a.y) * f + ny * j))
        }
    }
    if (!closed) pts.add(points.last())
    val p = Path()
    if (pts.isEmpty()) return p
    p.moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size - 1) {
        val mid = Offset((pts[i].x + pts[i + 1].x) / 2f, (pts[i].y + pts[i + 1].y) / 2f)
        p.quadraticTo(pts[i].x, pts[i].y, mid.x, mid.y)
    }
    if (pts.size > 1) p.lineTo(pts.last().x, pts.last().y)
    if (closed) p.close()
    return p
}

/** Две проводки карандашом: основная и полупрозрачная, чуть мимо — как живой штрих. */
private fun Pen.stroke(ds: DrawScope, points: List<Offset>, salt: Int, color: Color = ink, width: Float = 1.7f, closed: Boolean = false) {
    val r = rnd(salt)
    ds.drawPath(
        wobblyPath(points, r, 1.3f * dp, closed), color.copy(alpha = color.alpha * 0.9f),
        style = Stroke(width * dp, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    ds.drawPath(
        wobblyPath(points, r, 1.8f * dp, closed), color.copy(alpha = color.alpha * 0.35f),
        style = Stroke(width * 0.7f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun circlePoints(c: Offset, r: Float, rnd: Random, overshoot: Float = 1.07f): List<Offset> {
    val a0 = rnd.nextFloat() * 2f * PI.toFloat()
    val n = 26
    return List(n + 1) { i ->
        val a = a0 + i / n.toFloat() * 2f * PI.toFloat() * overshoot
        val rr = r * (1f + (rnd.nextFloat() - 0.5f) * 0.05f)
        Offset(c.x + cos(a) * rr, c.y + sin(a) * rr)
    }
}

/** Штриховка цветным карандашом внутри фигуры. */
private fun Pen.hatch(ds: DrawScope, shape: Path, color: Color, spacing: Float, salt: Int, angle: Float = 0.8f) {
    val b = shape.getBounds()
    val r = rnd(salt)
    ds.clipPath(shape) {
        val diag = hypot(b.width, b.height)
        val cx = b.center.x
        val cy = b.center.y
        val dx = cos(angle)
        val dy = sin(angle)
        var o = -diag
        while (o < diag) {
            val px = cx - dy * o
            val py = cy + dx * o
            val j = (r.nextFloat() - 0.5f) * spacing * 0.5f
            drawLine(
                color,
                Offset(px - dx * diag + j, py - dy * diag),
                Offset(px + dx * diag + j, py + dy * diag),
                strokeWidth = 1.4f * dp, cap = StrokeCap.Round,
            )
            o += spacing
        }
    }
}

private fun smoothPath(points: List<Offset>): Path = Path().apply {
    moveTo(points[0].x, points[0].y)
    points.drop(1).forEach { lineTo(it.x, it.y) }
    close()
}

// ---------------- рисунки ----------------

private fun Pen.sun(ds: DrawScope, t: Float) {
    val c = Offset(ds.size.width * 0.8f, ds.size.height * 0.2f)
    val r = ds.size.minDimension * 0.12f
    val body = circlePoints(c, r, rnd(1), 1.0f)
    hatch(ds, smoothPath(body), PencilYellow.copy(alpha = 0.75f), 4.5f * dp, 2)
    hatch(ds, smoothPath(circlePoints(c, r * 0.65f, rnd(3), 1.0f)), PencilOrange.copy(alpha = 0.45f), 5f * dp, 4, angle = -0.7f)
    stroke(ds, circlePoints(c, r, rnd(5)), 6)
    // лучи медленно крутятся
    val rot = t * 0.15f
    for (i in 0 until 10) {
        val a = rot + i * (2 * PI / 10).toFloat()
        val wob = 1f + 0.08f * sin(t * 2f + i)
        stroke(
            ds,
            listOf(
                Offset(c.x + cos(a) * r * 1.35f, c.y + sin(a) * r * 1.35f),
                Offset(c.x + cos(a) * r * 2.0f * wob, c.y + sin(a) * r * 2.0f * wob),
            ),
            10 + i, width = 1.9f,
        )
    }
}

private fun Pen.moon(ds: DrawScope) {
    val c = Offset(ds.size.width * 0.8f, ds.size.height * 0.2f)
    val r = ds.size.minDimension * 0.11f
    val outer = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    val inner = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + r * 0.45f, c.y - r * 0.2f), r * 0.85f)) }
    val crescent = Path().apply { op(outer, inner, PathOperation.Difference) }
    hatch(ds, crescent, Color(0xFFF3E7B0).copy(alpha = 0.8f), 4f * dp, 30)
    stroke(ds, circlePoints(c, r, rnd(31)).filter { p ->
        hypot(p.x - (c.x + r * 0.45f), p.y - (c.y - r * 0.2f)) > r * 0.8f
    }, 32)
    val arc = circlePoints(Offset(c.x + r * 0.45f, c.y - r * 0.2f), r * 0.85f, rnd(33), 1.0f).filter { p ->
        hypot(p.x - c.x, p.y - c.y) < r
    }
    if (arc.size > 1) stroke(ds, arc, 34)
}

private fun Pen.star(ds: DrawScope, c: Offset, size: Float, salt: Int) {
    for (k in 0 until 3) {
        val a = k * (PI / 3).toFloat() + 0.3f
        stroke(ds, listOf(Offset(c.x - cos(a) * size, c.y - sin(a) * size), Offset(c.x + cos(a) * size, c.y + sin(a) * size)), salt * 3 + k, width = 1.2f)
    }
}

private fun Pen.stars(ds: DrawScope, t: Float, seeds: List<FloatArray>) {
    for (i in 0 until 14) {
        val s = seeds[i]
        val tw = 0.55f + 0.45f * ((sin(t * (0.9f + s[2]) + s[3]) + 1f) / 2f)
        star(ds, Offset(s[0] * ds.size.width * 0.95f, s[1] * ds.size.height * 0.55f), (2.5f + s[2] * 3f) * dp * tw, 100 + i)
    }
}

/** Пухлое облако: верх — огибающая нескольких "кочек", без лишних дуг внутри; дно ровное. */
private fun cloudPoints(cx: Float, cy: Float, w: Float): List<Offset> {
    val h = w * 0.34f
    val bottom = cy + h * 0.5f
    val bumps = listOf(
        Triple(-0.28f, 0.10f, 0.20f),
        Triple(-0.02f, -0.16f, 0.29f),
        Triple(0.27f, 0.04f, 0.21f),
    )
    val left = cx - w * 0.46f
    val right = cx + w * 0.46f
    val n = 36
    val pts = ArrayList<Offset>()
    pts.add(Offset(left, bottom))
    for (k in 0..n) {
        val x = left + (right - left) * k / n
        var top = bottom
        bumps.forEach { (bx, by, br) ->
            val ccx = cx + bx * w
            val ccy = cy + by * w
            val rr = br * w
            val dx = x - ccx
            if (kotlin.math.abs(dx) < rr) {
                val yy = ccy - kotlin.math.sqrt(rr * rr - dx * dx)
                if (yy < top) top = yy
            }
        }
        pts.add(Offset(x, top))
    }
    pts.add(Offset(right, bottom))
    return pts
}

private fun Pen.cloud(ds: DrawScope, cx: Float, cy: Float, w: Float, salt: Int, alpha: Float = 1f) {
    val pts = cloudPoints(cx, cy, w)
    val shape = smoothPath(pts)
    ds.drawPath(shape, paper.copy(alpha = alpha))
    hatch(ds, shape, ink.copy(alpha = (if (day) 0.12f else 0.18f) * alpha), 6f * dp, salt + 1, angle = 2.4f)
    stroke(ds, pts, salt, ink.copy(alpha = alpha), closed = true)
}

private fun Pen.clouds(ds: DrawScope, t: Float, count: Int) {
    val w = ds.size.width
    // облака плывут в правой части карточки, слева место для температуры
    val bandL = w * 0.42f
    val bandR = w * 1.05f
    for (i in 0 until count) {
        val cw = w * (0.30f + 0.06f * (i % 2))
        val speed = 4f + i * 2.5f
        val span = bandR - bandL
        val x = bandL + ((i * 0.37f * span + t * speed) % span)
        val y = ds.size.height * (0.10f + 0.09f * i)
        // у краёв полосы облако плавно появляется и тает
        val edge = minOf(x - bandL, bandR - x) / (w * 0.12f)
        val fade = edge.coerceIn(0f, 1f)
        if (fade > 0.02f) cloud(ds, x, y, cw, 200 + i * 10, fade)
    }
}

private fun Pen.rain(ds: DrawScope, t: Float, seeds: List<FloatArray>, count: Int, len: Dp, speed: Float) {
    val l = with(ds) { len.toPx() }
    val h = ds.size.height + l
    val color = if (day) PencilBlue.copy(alpha = 0.75f) else Color(0xFF9CC4FF).copy(alpha = 0.8f)
    for (i in 0 until count) {
        val s = seeds[i % seeds.size]
        val v = (0.5f + s[2] * 0.5f) * speed * ds.size.height
        val y = (s[1] * h + t * v) % h
        var x = s[0] * ds.size.width + y * 0.18f
        x = ((x % ds.size.width) + ds.size.width) % ds.size.width
        stroke(ds, listOf(Offset(x, y - l), Offset(x - l * 0.18f, y)), 300 + i, color, width = 1.5f)
    }
}

private fun Pen.snow(ds: DrawScope, t: Float, seeds: List<FloatArray>) {
    val h = ds.size.height + 10f
    for (i in 0 until 34) {
        val s = seeds[i]
        val v = (0.05f + s[2] * 0.08f) * ds.size.height
        val y = (s[1] * h + t * v) % h - 5f
        val x = s[0] * ds.size.width + sin(t * (0.6f + s[2]) + s[3]) * 12f * dp
        star(ds, Offset(x, y), (2.5f + s[2] * 3.5f) * dp, 400 + i)
    }
}

private fun Pen.fog(ds: DrawScope, t: Float) {
    for (i in 0 until 5) {
        val y = ds.size.height * (0.3f + i * 0.13f)
        val shift = sin(t * (0.15f + i * 0.05f) + i) * ds.size.width * 0.08f
        val pts = List(14) { k ->
            val x = ds.size.width * (-0.05f + k / 13f * 1.1f) + shift
            Offset(x, y + sin(k * 1.3f + i) * 4f * dp)
        }
        stroke(ds, pts, 500 + i, ink.copy(alpha = 0.45f), width = 1.4f)
    }
}

private fun Pen.bolt(ds: DrawScope, t: Float) {
    val f = t % 6f
    if (f > 0.45f) return
    val w = ds.size.width
    val hgt = ds.size.height
    val pts = listOf(
        Offset(w * 0.62f, hgt * 0.28f), Offset(w * 0.55f, hgt * 0.48f), Offset(w * 0.6f, hgt * 0.48f),
        Offset(w * 0.52f, hgt * 0.7f), Offset(w * 0.66f, hgt * 0.43f), Offset(w * 0.61f, hgt * 0.43f),
        Offset(w * 0.68f, hgt * 0.28f),
    )
    val shape = smoothPath(pts)
    hatch(ds, shape, PencilYellow, 3.5f * dp, 600)
    stroke(ds, pts, 601, closed = true, width = 2f)
}

// ---------------- маленькая иконка для прогноза ----------------

@Composable
fun MiniWeatherIcon(condition: Condition, isDay: Boolean, size: Dp = 24.dp, ink: Color = sketchInk(true)) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val pen = Pen(ink, Color.Transparent, isDay, condition.ordinal, w / 24f * 0.6f)
        fun body(c: Offset, r: Float) {
            if (isDay) {
                pen.hatch(this, smoothPath(circlePoints(c, r, pen.rnd(1), 1f)), PencilYellow.copy(alpha = 0.85f), w * 0.09f, 2)
            } else {
                pen.hatch(this, smoothPath(circlePoints(c, r, pen.rnd(1), 1f)), Color(0xFFF3E7B0), w * 0.09f, 2)
            }
            pen.stroke(this, circlePoints(c, r, pen.rnd(3)), 4, width = 1.3f)
        }
        fun miniCloud(cx: Float, cy: Float, cw: Float) {
            val pts = cloudPoints(cx, cy, cw)
            pen.stroke(this, pts, 9, closed = true, width = 1.3f)
        }
        when (condition) {
            Condition.CLEAR -> body(Offset(w / 2, w / 2), w * 0.28f)
            Condition.PARTLY -> { body(Offset(w * 0.38f, w * 0.36f), w * 0.22f); miniCloud(w * 0.58f, w * 0.62f, w * 0.66f) }
            Condition.CLOUDY, Condition.FOG -> miniCloud(w * 0.5f, w * 0.52f, w * 0.9f)
            Condition.DRIZZLE, Condition.RAIN, Condition.THUNDER -> {
                miniCloud(w * 0.5f, w * 0.38f, w * 0.86f)
                for (k in 0 until 3) {
                    val x = w * (0.32f + k * 0.18f)
                    pen.stroke(this, listOf(Offset(x, w * 0.7f), Offset(x - w * 0.06f, w * 0.92f)), 20 + k, PencilBlue, width = 1.3f)
                }
            }
            Condition.SNOW -> {
                miniCloud(w * 0.5f, w * 0.38f, w * 0.86f)
                for (k in 0 until 3) pen.star(this, Offset(w * (0.3f + k * 0.2f), w * 0.82f), w * 0.06f, 30 + k)
            }
        }
    }
}
