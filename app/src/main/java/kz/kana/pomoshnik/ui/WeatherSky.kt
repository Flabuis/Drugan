@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package kz.kana.pomoshnik.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kz.kana.pomoshnik.R
import kz.kana.pomoshnik.weather.Condition
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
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

/** Сколько вариантов "дрожания" у каждого рисунка — как кадры в рисованной анимации. */
private const val BOIL = 4

private class Pen(
    val ink: Color,
    val paper: Color,
    val day: Boolean,
    val frame: Int,
    val dp: Float,
) {
    fun rnd(salt: Int) = Random(frame * 7919 + salt * 104729)
}

/** Рисует один раз в картинку; дальше на экране она только двигается. */
private fun sprite(w: Float, h: Float, density: Density, block: DrawScope.() -> Unit): ImageBitmap {
    val iw = ceil(w).toInt().coerceAtLeast(1)
    val ih = ceil(h).toInt().coerceAtLeast(1)
    val img = ImageBitmap(iw, ih)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(img), Size(iw.toFloat(), ih.toFloat())) { block() }
    return img
}

/** Все заготовки для одного состояния погоды и размера карточки. */
private class Sprites(
    val background: ImageBitmap,
    val sunBody: List<ImageBitmap>,
    val sunRays: List<ImageBitmap>,
    val moon: List<ImageBitmap>,
    val clouds: List<List<ImageBitmap>>,   // [размер][вариант]
    val cloudW: List<Float>,
    val drops: List<ImageBitmap>,
    val dropLen: Float,
    val flakes: List<List<ImageBitmap>>,   // [размер][вариант]
    val stars: List<List<ImageBitmap>>,
    val fog: List<List<ImageBitmap>>,      // [линия][вариант]
    val bolt: List<ImageBitmap>,
)

private val FLAKE_SIZES = floatArrayOf(3.2f, 4.6f, 6.0f)
private val STAR_SIZES = floatArrayOf(2.5f, 4.0f, 5.5f)

private fun buildSprites(size: Size, density: Density, c: Condition, day: Boolean): Sprites {
    val dp = density.density
    val ink = sketchInk(day)
    val paper = paperColor(c, day)
    val pad = 4f * dp
    val w = size.width
    val h = size.height
    fun pen(v: Int) = Pen(ink, paper, day, v, dp)

    // бумага: цвет, зерно и линейки тетради — один раз
    val background = sprite(w, h, density) {
        drawRect(paper)
        val r = Random(42)
        repeat(160) {
            drawCircle(ink.copy(alpha = 0.05f), radius = (0.4f + r.nextFloat()) * dp,
                center = Offset(r.nextFloat() * w, r.nextFloat() * h))
        }
        val step = 26f * dp
        var y = step * 1.6f
        val ruled = if (day) Color(0xFF7FA3D4).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f)
        while (y < h) {
            drawLine(ruled, Offset(0f, y), Offset(w, y), strokeWidth = dp)
            y += step
        }
    }

    val needSun = day && (c == Condition.CLEAR || c == Condition.PARTLY)
    val needMoon = !day && (c == Condition.CLEAR || c == Condition.PARTLY)
    val cloudCount = when (c) {
        Condition.CLEAR -> 0
        Condition.PARTLY, Condition.DRIZZLE, Condition.SNOW -> 2
        Condition.FOG -> 1
        else -> 3
    }
    val minDim = minOf(w, h)

    // солнце: тело и лучи отдельно — лучи потом крутятся
    val sunR = minDim * 0.12f
    val sunBody = if (!needSun) emptyList() else List(BOIL) { v ->
        val s = 2 * sunR + 2 * pad
        sprite(s, s, density) {
            val p = pen(v)
            val ctr = Offset(s / 2, s / 2)
            p.hatch(this, smoothPath(circlePoints(ctr, sunR, p.rnd(1), 1.0f)), PencilYellow.copy(alpha = 0.75f), 4.5f * dp, 2)
            p.hatch(this, smoothPath(circlePoints(ctr, sunR * 0.65f, p.rnd(3), 1.0f)), PencilOrange.copy(alpha = 0.45f), 5f * dp, 4, angle = -0.7f)
            p.stroke(this, circlePoints(ctr, sunR, p.rnd(5)), 6)
        }
    }
    val sunRays = if (!needSun) emptyList() else List(BOIL) { v ->
        val s = 2 * sunR * 2.2f + 2 * pad
        sprite(s, s, density) {
            val p = pen(v)
            val ctr = Offset(s / 2, s / 2)
            for (i in 0 until 10) {
                val a = i * (2 * PI / 10).toFloat()
                val len = if (i % 2 == 0) 2.0f else 2.12f
                p.stroke(this, listOf(
                    Offset(ctr.x + cos(a) * sunR * 1.35f, ctr.y + sin(a) * sunR * 1.35f),
                    Offset(ctr.x + cos(a) * sunR * len, ctr.y + sin(a) * sunR * len),
                ), 10 + i, width = 1.9f)
            }
        }
    }

    // луна-полумесяц
    val moonR = minDim * 0.11f
    val moon = if (!needMoon) emptyList() else List(BOIL) { v ->
        val s = 2 * moonR + 2 * pad
        sprite(s, s, density) {
            val p = pen(v)
            val ctr = Offset(s / 2, s / 2)
            val inC = Offset(ctr.x + moonR * 0.45f, ctr.y - moonR * 0.2f)
            val outer = Path().apply { addOval(androidx.compose.ui.geometry.Rect(ctr, moonR)) }
            val inner = Path().apply { addOval(androidx.compose.ui.geometry.Rect(inC, moonR * 0.85f)) }
            val crescent = Path().apply { op(outer, inner, PathOperation.Difference) }
            p.hatch(this, crescent, Color(0xFFF3E7B0).copy(alpha = 0.8f), 4f * dp, 30)
            p.stroke(this, circlePoints(ctr, moonR, p.rnd(31)).filter { hypot(it.x - inC.x, it.y - inC.y) > moonR * 0.8f }, 32)
            val arc = circlePoints(inC, moonR * 0.85f, p.rnd(33), 1.0f).filter { hypot(it.x - ctr.x, it.y - ctr.y) < moonR }
            if (arc.size > 1) p.stroke(this, arc, 34)
        }
    }

    // облака двух размеров
    val cloudW = listOf(w * 0.30f, w * 0.36f)
    val clouds = if (cloudCount == 0) emptyList() else cloudW.mapIndexed { si, cw ->
        List(BOIL) { v ->
            sprite(cw * 0.92f + 2 * pad, cw * 0.62f + 2 * pad, density) {
                val p = pen(v)
                val pts = cloudPoints(pad + cw * 0.46f, pad + cw * 0.45f, cw)
                val shape = smoothPath(pts)
                drawPath(shape, paper)
                p.hatch(this, shape, ink.copy(alpha = if (day) 0.12f else 0.18f), 6f * dp, 201 + si, angle = 2.4f)
                p.stroke(this, pts, 200 + si * 10, closed = true)
            }
        }
    }

    // капли дождя
    val dropLen = when (c) {
        Condition.DRIZZLE -> 9f
        Condition.THUNDER -> 16f
        else -> 15f
    } * dp
    val rainy = c == Condition.RAIN || c == Condition.DRIZZLE || c == Condition.THUNDER
    val dropColor = if (day) PencilBlue.copy(alpha = 0.75f) else Color(0xFF9CC4FF).copy(alpha = 0.8f)
    val drops = if (!rainy) emptyList() else List(BOIL) { v ->
        sprite(dropLen * 0.18f + 2 * pad, dropLen + 2 * pad, density) {
            pen(v).stroke(this, listOf(Offset(pad + dropLen * 0.18f, pad), Offset(pad, pad + dropLen)), 300, dropColor, width = 1.5f)
        }
    }

    // снежинки и звёзды — по три размера
    fun asterisks(sizes: FloatArray, salt: Int) = sizes.mapIndexed { si, sz ->
        val r = sz * dp
        List(BOIL) { v ->
            sprite(2 * r + 2 * pad, 2 * r + 2 * pad, density) {
                pen(v).star(this, Offset(r + pad, r + pad), r, salt + si)
            }
        }
    }
    val flakes = if (c == Condition.SNOW) asterisks(FLAKE_SIZES, 400) else emptyList()
    val stars = if (needMoon) asterisks(STAR_SIZES, 100) else emptyList()

    // туман: волнистые каракули
    val fog = if (c != Condition.FOG) emptyList() else List(5) { i ->
        List(BOIL) { v ->
            val amp = 4f * dp
            sprite(w * 1.1f + 2 * pad, 2 * amp + 2 * pad, density) {
                val pts = List(14) { k ->
                    Offset(pad + w * (k / 13f * 1.1f), pad + amp + sin(k * 1.3f + i) * amp)
                }
                pen(v).stroke(this, pts, 500 + i, ink.copy(alpha = 0.45f), width = 1.4f)
            }
        }
    }

    // молния
    val bolt = if (c != Condition.THUNDER) emptyList() else List(BOIL) { v ->
        val x0 = w * 0.50f
        val y0 = h * 0.26f
        sprite(w * 0.2f, h * 0.46f, density) {
            val pts = listOf(
                Offset(w * 0.62f, h * 0.28f), Offset(w * 0.55f, h * 0.48f), Offset(w * 0.6f, h * 0.48f),
                Offset(w * 0.52f, h * 0.7f), Offset(w * 0.66f, h * 0.43f), Offset(w * 0.61f, h * 0.43f),
                Offset(w * 0.68f, h * 0.28f),
            ).map { Offset(it.x - x0, it.y - y0) }
            val p = pen(v)
            p.hatch(this, smoothPath(pts), PencilYellow, 3.5f * dp, 600)
            p.stroke(this, pts, 601, closed = true, width = 2f)
        }
    }

    return Sprites(background, sunBody, sunRays, moon, clouds, cloudW, drops, dropLen, flakes, stars, fog, bolt)
}

private fun DrawScope.blit(img: ImageBitmap, x: Float, y: Float, alpha: Float = 1f, scale: Float = 1f) {
    val dw = (img.width * scale).roundToInt()
    val dh = (img.height * scale).roundToInt()
    drawImage(
        img,
        dstOffset = IntOffset((x - dw / 2f).roundToInt(), (y - dh / 2f).roundToInt()),
        dstSize = IntSize(dw, dh),
        alpha = alpha.coerceIn(0f, 1f),
    )
}

/**
 * Живое карандашное небо. Все рисунки готовятся один раз (в 4 вариантах дрожания линий),
 * а каждый кадр только двигаются и сменяют друг друга — как в покадровой анимации.
 */
@Composable
fun WeatherSky(condition: Condition, isDay: Boolean, modifier: Modifier = Modifier) {
    val time by produceState(0f) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - start) / 1_000_000_000f }
    }
    val seeds = remember(condition) {
        val r = Random(condition.ordinal * 31 + 7)
        List(80) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat() * 2f * PI.toFloat()) }
    }

    Box(
        modifier.drawWithCache {
            val sp = buildSprites(size, this, condition, isDay)
            val w = size.width
            val h = size.height
            val dp = density
            onDrawBehind {
                val t = time
                val v = (t * 7f).toInt() % BOIL
                drawImage(sp.background)

                // звёзды и луна
                if (sp.stars.isNotEmpty()) {
                    for (i in 0 until 14) {
                        val s = seeds[i]
                        val tw = 0.55f + 0.45f * ((sin(t * (0.9f + s[2]) + s[3]) + 1f) / 2f)
                        val bucket = (s[2] * 2.99f).toInt()
                        blit(sp.stars[bucket][(v + i) % BOIL], s[0] * w * 0.95f, s[1] * h * 0.55f, alpha = tw, scale = 0.7f + 0.3f * tw)
                    }
                }
                if (sp.moon.isNotEmpty()) blit(sp.moon[v], w * 0.8f, h * 0.2f)

                // солнце: лучи медленно крутятся и чуть "дышат"
                if (sp.sunBody.isNotEmpty()) {
                    val ctr = Offset(w * 0.8f, h * 0.2f)
                    rotate(t * 0.15f * 180f / PI.toFloat(), pivot = ctr) {
                        blit(sp.sunRays[v], ctr.x, ctr.y, scale = 1f + 0.04f * sin(t * 2f))
                    }
                    blit(sp.sunBody[v], ctr.x, ctr.y)
                }

                // дождь
                if (sp.drops.isNotEmpty()) {
                    val count = when (condition) { Condition.DRIZZLE -> 22; else -> 45 }
                    val speed = when (condition) { Condition.DRIZZLE -> 0.55f; Condition.THUNDER -> 1.2f; else -> 1.0f }
                    val l = sp.dropLen
                    val hh = h + l
                    for (i in 0 until count) {
                        val s = seeds[i % seeds.size]
                        val vel = (0.5f + s[2] * 0.5f) * speed * h
                        val y = (s[1] * hh + t * vel) % hh
                        var x = s[0] * w + y * 0.18f
                        x = ((x % w) + w) % w
                        val img = sp.drops[(v + i) % BOIL]
                        // центр картинки капли
                        blit(img, x - l * 0.09f, y - l / 2f)
                    }
                }

                // снег
                if (sp.flakes.isNotEmpty()) {
                    val hh = h + 10f
                    for (i in 0 until 34) {
                        val s = seeds[i]
                        val vel = (0.05f + s[2] * 0.08f) * h
                        val y = (s[1] * hh + t * vel) % hh - 5f
                        val x = s[0] * w + sin(t * (0.6f + s[2]) + s[3]) * 12f * dp
                        val bucket = (s[2] * 2.99f).toInt()
                        blit(sp.flakes[bucket][(v + i) % BOIL], x, y)
                    }
                }

                // облака плывут в правой части, слева место для температуры
                if (sp.clouds.isNotEmpty()) {
                    val count = when (condition) {
                        Condition.PARTLY, Condition.DRIZZLE, Condition.SNOW -> 2
                        Condition.FOG -> 1
                        else -> 3
                    }
                    val bandL = w * 0.42f
                    val bandR = w * 1.05f
                    for (i in 0 until count) {
                        val si = i % 2
                        val cw = sp.cloudW[si]
                        val span = bandR - bandL
                        val x = bandL + ((i * 0.37f * span + t * (4f + i * 2.5f)) % span)
                        val y = h * (0.10f + 0.09f * i)
                        val edge = minOf(x - bandL, bandR - x) / (w * 0.12f)
                        val fade = edge.coerceIn(0f, 1f)
                        if (fade > 0.02f) {
                            val img = sp.clouds[si][(v + i) % BOIL]
                            // центр облака в картинке: смещён относительно (x, y)
                            blit(img, x, y - cw * 0.45f + img.height / 2f - 4f * dp, alpha = fade)
                        }
                    }
                }

                // туман
                for (i in sp.fog.indices) {
                    val img = sp.fog[i][v]
                    val shift = sin(t * (0.15f + i * 0.05f) + i) * w * 0.08f
                    drawImage(img, topLeft = Offset(-w * 0.05f + shift - 4f * dp, h * (0.3f + i * 0.13f) - img.height / 2f))
                }

                // молния вспыхивает
                if (sp.bolt.isNotEmpty() && t % 6f <= 0.45f) {
                    drawImage(sp.bolt[v], topLeft = Offset(w * 0.50f, h * 0.26f))
                }
            }
        }
    )
}

// ---------------- маленькая иконка для прогноза ----------------

@Composable
fun MiniWeatherIcon(condition: Condition, isDay: Boolean, size: Dp = 24.dp, ink: Color = sketchInk(true)) {
    Box(
        Modifier
            .size(size)
            .drawWithCache {
                val img = sprite(this.size.width, this.size.height, this) { miniIcon(condition, isDay, ink) }
                onDrawBehind { drawImage(img) }
            }
    )
}

private fun DrawScope.miniIcon(condition: Condition, isDay: Boolean, ink: Color) {
    val w = size.width
    val pen = Pen(ink, Color.Transparent, isDay, condition.ordinal, w / 24f * 0.6f)
    fun body(c: Offset, r: Float) {
        pen.hatch(this, smoothPath(circlePoints(c, r, pen.rnd(1), 1f)), if (isDay) PencilYellow.copy(alpha = 0.85f) else Color(0xFFF3E7B0), w * 0.09f, 2)
        pen.stroke(this, circlePoints(c, r, pen.rnd(3)), 4, width = 1.3f)
    }
    fun miniCloud(cx: Float, cy: Float, cw: Float) {
        pen.stroke(this, cloudPoints(cx, cy, cw), 9, closed = true, width = 1.3f)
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


private fun Pen.star(ds: DrawScope, c: Offset, size: Float, salt: Int) {
    for (k in 0 until 3) {
        val a = k * (PI / 3).toFloat() + 0.3f
        stroke(ds, listOf(Offset(c.x - cos(a) * size, c.y - sin(a) * size), Offset(c.x + cos(a) * size, c.y + sin(a) * size)), salt * 3 + k, width = 1.2f)
    }
}

