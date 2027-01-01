package app.nubi.phone

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** What stands around the ghost. `NONE`: only a small bright tile, inside a line of text. */
enum class Body { LAPTOP, DESK, NONE }

private class Scene(mood: Mood, lit: Boolean, grey: Boolean) {
    val eyes = EyeBrain(mood)
    var lit = if (lit) 1.0 else 0.0
    var grey = if (grey) 1.0 else 0.0
    var arc = 1.0
    private var turning = 0.0

    fun step(mood: Mood, lit: Boolean, grey: Boolean, dt: Double) {
        eyes.step(mood, dt)
        val k = min(1.0, dt * 3.2)
        this.lit += ((if (lit) 1.0 else 0.0) - this.lit) * k
        this.grey += ((if (grey) 1.0 else 0.0) - this.grey) * k * 1.6
        turning = if (mood == Mood.THINKING) turning + dt else 0.0
        arc += ((if (mood == Mood.THINKING) 0.5 - 0.5 * cos(turning * 3.6) else 1.0) - arc) * min(1.0, dt * 9)
    }

    fun rest(mood: Mood, lit: Boolean, grey: Boolean) {
        eyes.rest(mood)
        this.lit = if (lit) 1.0 else 0.0
        this.grey = if (grey) 1.0 else 0.0
        arc = if (mood == Mood.THINKING) 0.6 else 1.0
    }
}

/** The PC: a screen with the ghost of the logo in it. Locked it is dark, only the eyes show. Awake it is lit. */
@Composable
fun Ghost(mood: Mood, width: Dp, modifier: Modifier = Modifier, lit: Boolean = true, grey: Boolean = false, body: Body = Body.DESK, arc: Color = arcs[0].second) {
    val scene = remember { Scene(mood, lit, grey) }
    var frame by remember { mutableLongStateOf(0L) }
    val resolver = LocalContext.current.contentResolver
    val still = remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val want by rememberUpdatedState(Triple(mood, lit, grey))
    LaunchedEffect(still, if (still) want else Unit) {
        if (still) { scene.rest(mood, lit, grey); frame++; return@LaunchedEffect }
        while (true) withFrameNanos { now ->
            val dt = if (frame == 0L) 0.0 else ((now - frame) / 1e9).coerceIn(0.0, 0.05)
            scene.step(want.first, want.second, want.third, dt)
            frame = now
        }
    }
    val day = !Ink.dark
    Canvas(modifier.width(width).aspectRatio(120f / 88).semantics { contentDescription = "Nubi, ${mood.title}" }) {
        frame // Read here, so a new frame only draws and lays nothing out again.
        scale(size.width / 120, Offset.Zero) { draw(scene, day, body, arc, width.value / 3) }
    }
}

private val dark = Color(0xff0a0908)
private val screen = Path().apply { addRoundRect(RoundRect(13f, 4f, 107f, 74f, CornerRadius(6.5f))) }
private val small = Path().apply { addRoundRect(RoundRect(13f, 4f, 107f, 84f, CornerRadius(18f))) }

private fun DrawScope.box(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) = drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))

/** In a box of 120 by 88. `k` is the size of the eyes on the glass, in dp: small ones get fewer details. */
private fun DrawScope.draw(s: Scene, day: Boolean, body: Body, arc: Color, k: Float) {
    val eyes = s.eyes.now
    val lit = ease(s.lit).toFloat()
    val t = s.eyes.t
    val center = ((eyes[0].px + eyes[1].px) / 2).toFloat()
    val rise = if (s.eyes.mood == Mood.NEEDS_YOU || s.eyes.mood == Mood.DONE) min(0.0, (eyes[0].y + eyes[1].y) / 2 - 20).toFloat() else 0f
    val breath = (sin(t * 1.6) * 0.5).toFloat()
    val stand = Color(if (day) 0xffc6bba8 else 0xff4d463d)
    if (body == Body.LAPTOP) {
        drawPath(Path().apply { moveTo(12f, 77f); lineTo(108f, 77f); lineTo(117f, 84f); quadraticTo(117f, 86.5f, 114f, 86.5f); lineTo(6f, 86.5f); quadraticTo(3f, 86.5f, 3f, 84f); close() }, stand)
        box(Color(if (day) 0xffa99e8a else 0xff2f2a24), 50f, 78.5f, 20f, 2.2f, 1.1f)
    } else if (body == Body.DESK) {
        drawPath(Path().apply { moveTo(52f, 76f); lineTo(68f, 76f); lineTo(70f, 84f); lineTo(50f, 84f); close() }, stand)
        box(stand, 40f, 83f, 40f, 3.5f, 1.75f)
    }
    if (body != Body.NONE) {
        box(if (day) Color(0xff1d1b17) else dark, 10f, 1f, 100f, 76f, 9f)
        if (!day) drawRoundRect(Color(0xff5a5248), Offset(10.5f, 1.5f), Size(99f, 75f), CornerRadius(8.5f), Stroke(1f))
    }
    clipPath(if (body == Body.NONE) small else screen) {
        drawRect(lerp(Color(0xff1b1815), Color(0xfffdfbf6), lit), Offset(13f, 4f), Size(94f, 80f))
        // The arc over its head, the notch of the PC. It runs round while the app connects.
        drawArc(lerp(arc, Color(0xff6d665b), s.grey.toFloat()), 180f, 180f * max(0.001, s.arc).toFloat(), false, Offset(25f, 11f), Size(70f, 70f), 0.38f + 0.62f * lit, Stroke(5.4f, cap = StrokeCap.Round))
        val x = 60 + center * 0.35f
        val y = 44 + rise * 0.9f + (1 - lit) * 4
        val wide = 25 + breath * 0.3f
        val wob = (sin(t * 2.1) * 0.7).toFloat()
        drawPath(Path().apply {
            moveTo(x - 31 + wob, 92f); quadraticTo(x - 25, 84f, x - 25, 72f); lineTo(x - wide, y + 3)
            cubicTo(x - wide, y - 13, x - 14, y - 24 - breath, x, y - 24 - breath); cubicTo(x + 14, y - 24 - breath, x + wide, y - 13, x + wide, y + 3)
            lineTo(x + 25, 72f); quadraticTo(x + 25, 84f, x + 31 + wob, 92f); close()
        }, lerp(Color(0xff0d0b0a), dark, lit))
        val ink = lerp(lerp(Color(0xfff5c842), Color.White, lit), Color(0xff8b8375), s.grey.toFloat())
        translate(60 - 17.6f, 46 - 17.6f + (1 - lit) * 3 + rise * 0.25f) { scale(0.88f, Offset.Zero) { eyes(s.eyes, ink, k) } }
        if (body != Body.NONE && lit > 0.02f && lit < 0.98f) drawRect(Color.White, Offset(13f, 4f), Size(94f, 70f), sin(lit * PI).toFloat() * 0.5f)
    }
}

/** Open eyes are tall ovals; flat ones become round-ended bars around a middle line that can bend. */
private fun outline(e: Eye, turn: Double): Path {
    val r = min(e.w, e.h) / 2
    val soft = ease((e.h - 5) / 5)
    val bend = e.bend * (1 - soft)
    val lid = -e.h / 2 + e.h * max(0.0, e.cut)
    val angle = (turn + e.tilt) * PI / 180
    val points = Array(74) { 0.0 to 0.0 }
    for (i in 0..36) {
        val u = -cos(PI * i / 36)
        val x = u * e.w / 2
        val over = max(0.0, abs(x) - (e.w / 2 - r))
        val bar = max(0.0, e.h / 2 - r + sqrt(max(0.0, r * r - over * over)))
        val oval = e.h / 2 * max(0.0, 1 - abs(u).pow(2.15)).pow(1 / 2.15)
        val half = (1 - soft) * bar + soft * oval
        val middle = bend * (u * u - 0.45)
        val slope = 2 * bend * u / (e.w / 2)
        val dx = slope / hypot(1.0, slope) * half
        val dy = half / hypot(1.0, slope)
        points[i] = x + dx to middle - dy
        points[73 - i] = x - dx to middle + dy
    }
    return Path().apply {
        points.forEachIndexed { i, (x, high) ->
            val y = if (e.cut > 0.01) max(high, min(e.h / 2, lid + e.h * 0.17 * min(1.0, e.cut * 4) * (2 * x / e.w).pow(2))) else high
            val px = (e.x + x * cos(angle) - y * sin(angle)).toFloat()
            val py = (e.y + x * sin(angle) + y * cos(angle)).toFloat()
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
}

private fun DrawScope.eyes(brain: EyeBrain, ink: Color, k: Float) {
    // Asleep: two z's rise, grow and fade, one after the other.
    if (brain.sleep > 0.03) for (o in listOf(0.0, 0.5)) {
        val v = (brain.t / 3.4 + o) % 1
        val q = (1.9 + 3 * v).toFloat()
        val x = (27.5 + 8.5 * v + sin(v * 6) * 0.6).toFloat()
        val y = (19 - 14.5 * v).toFloat()
        val z = Path().apply { moveTo(x - q * 0.6f, y - q * 0.62f); lineTo(x + q * 0.6f, y - q * 0.62f); lineTo(x - q * 0.6f, y + q * 0.62f); lineTo(x + q * 0.6f, y + q * 0.62f) }
        val alpha = (brain.sleep * min(1.0, v * 5) * min(1.0, (1 - v) * 3.2)).toFloat()
        drawPath(z, ink, alpha, Stroke(if (k <= 34) 1.7f else 1.35f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    for (e in brain.now) {
        val open = ease((e.h - 5) / 6)
        val shape = outline(e, e.cross)
        drawPath(shape, ink)
        if (abs(e.cross) > 0.5) drawPath(outline(e, -e.cross), ink)
        if (open < 0.02 || e.r < 0.05) continue
        clipPath(shape) { pupil(e, brain.t, open, ink, k) }
        if (e.cut > 0.05) lid(e, ink, k)
    }
}

/** A big soft pupil: it opens wider when it wants you. The glint is a small moon with a star beside it. */
private fun DrawScope.pupil(e: Eye, t: Double, open: Double, ink: Color, k: Float) {
    val wide = min(1.2, e.r)
    val grown = 0.4 + 0.6 * open
    val rx = min(3.3 + 1.1 * wide, e.w * 0.37) * grown
    val ry = min(5.6 + 1.3 * wide, e.h * 0.34) * grown
    val mx = max(0.0, e.w / 2 - rx - 1)
    val my = max(0.0, e.h / 2 - ry - 1.4)
    val x = e.x + e.px.coerceIn(-mx, mx)
    val y = e.y + e.py.coerceIn(-my, my)
    drawOval(Color(0xff14110e), Offset((x - rx).toFloat(), (y - ry).toFloat()), Size((rx * 2).toFloat(), (ry * 2).toFloat()))
    if (k <= 34 || open <= 0.6) return
    val u = if (e.spin == 0.0) -0.8 else e.spin - 0.8
    val m = (1.35 + 0.35 * wide).toFloat()
    withTransform({
        translate((x + cos(u) * rx * 0.3).toFloat(), (y + sin(u) * ry * 0.44).toFloat())
        rotate(-34.4f, Offset.Zero)
    }) {
        drawPath(Path().apply {
            arcTo(Rect(Offset.Zero, m), -108.9f, 217.7f, true)
            arcTo(Rect(Offset(-m * 0.75f, 0f), m * 1.05f), 64.2f, -128.3f, false)
            close()
        }, ink)
    }
    val q = (0.62 + 0.18 * sin(t * 2.2)) * (0.7 + 0.3 * wide)
    val sx = x - cos(u) * rx * 0.42
    val sy = y - sin(u) * ry * 0.4
    drawPath(Path().apply {
        for (i in 0..7) {
            val l = if (i % 2 == 0) q else q * 0.36
            val at = Offset((sx + sin(i * PI / 4) * l).toFloat(), (sy - cos(i * PI / 4) * l).toFloat())
            if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
        }
        close()
    }, ink)
}

/** The upper lid as a line, so a half-closed eye does not look like a cup. */
private fun DrawScope.lid(e: Eye, ink: Color, k: Float) {
    val lid = -e.h / 2 + e.h * e.cut
    val curve = e.h * 0.17 * min(1.0, e.cut * 4)
    var u = 1.0
    while (u > 0.3 && abs(lid + curve * u * u) > e.h / 2 * sqrt(1 - u * u)) u -= 0.02
    drawPath(Path().apply {
        for (i in 0..16) {
            val v = -u + u * i / 8
            val x = (e.x + v * e.w / 2).toFloat()
            val y = (e.y + lid + curve * v * v).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
    }, ink, 1f, Stroke(if (k <= 80) 2f else 1.7f, cap = StrokeCap.Round))
}
