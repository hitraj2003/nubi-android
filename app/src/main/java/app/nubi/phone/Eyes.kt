package app.nubi.phone

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// How Nubi's eyes move, carried over from the mockup. They live in a 40 by 40 box.

enum class Mood(val title: String) {
    IDLE("idle"), LOCKED("locked"), THINKING("thinking"), WORKING("working"), NEEDS_YOU("needs you"), DONE("done"), ERROR("error"), ASLEEP("asleep")
}

/** The numbers are kept in a list, because a spring runs over each of them. */
class Eye(val v: DoubleArray) {
    constructor(x: Double) : this(doubleArrayOf(x, 20.0, 12.8, 23.5, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0))
    var x by At(0); var y by At(1); var w by At(2); var h by At(3)
    var bend by At(4); var cut by At(5); var r by At(6); var px by At(7); var py by At(8)
    var cross by At(9); var tilt by At(10); var spin by At(11)

    private class At(val n: Int) {
        operator fun getValue(eye: Eye, name: Any?) = eye.v[n]
        operator fun setValue(eye: Eye, name: Any?, value: Double) { eye.v[n] = value }
    }
}

fun ease(t: Double) = if (t <= 0) 0.0 else if (t >= 1) 1.0 else t * t * (3 - 2 * t)
private fun out(t: Double) = 1 - (1 - t.coerceIn(0.0, 1.0)).pow(3)
private fun bump(t: Double, at: Double, len: Double) = ((t - at) / len).let { if (it <= 0 || it >= 1) 0.0 else sin(PI * it) }

/** Eyes jump between points and rest on them. Each key is time, x, y. */
private fun look(time: Double, loop: Double, glide: Double, vararg keys: Triple<Double, Double, Double>): Pair<Double, Double> {
    val t = time % loop
    val i = keys.indexOfLast { t >= it.first }.coerceAtLeast(0)
    val q = keys[i]
    val p = keys[if (i > 0) i - 1 else keys.lastIndex]
    val k = ease((t - q.first) / glide)
    return p.second + (q.second - p.second) * k to p.third + (q.third - p.third) * k
}

fun pose(mood: Mood, t: Double): List<Eye> {
    val a = Eye(11.4)
    val b = Eye(28.6)
    var blink = 0.0
    var hop = 0.0
    var squash = 0.0
    fun both(change: Eye.() -> Unit) { a.change(); b.change() }
    fun to(at: Pair<Double, Double>) {
        val (p, q) = at
        for ((e, side) in listOf(a to -1, b to 1)) {
            e.x += p * 0.42; e.y += q * 0.6; e.px += p * 0.62; e.py += q * 0.75
            val near = side * p / 6
            e.w *= 1 - 0.16 * max(0.0, near)
            e.h *= 1 - 0.13 * max(0.0, near) + 0.05 * max(0.0, -near)
        }
    }

    when (mood) {
        Mood.IDLE -> {
            to(look(t, 8.0, 0.7, Triple(0.0, 0.0, 0.0), Triple(2.6, -4.4, 0.4), Triple(3.7, 4.4, 0.4), Triple(4.9, 0.0, 0.0)))
            both { r = 0.5 + 0.16 * sin(t * 1.1) }
            blink = max(bump(t % 8, 1.3, 0.42), bump(t % 8, 6.4, 0.5))
        }
        // Closed lids; now and then one eye opens for a moment.
        Mood.LOCKED -> {
            val n = sin(t * 1.3)
            val u = t % 9
            val o = ease((u - 4.6) / 0.35) - ease((u - 6.9) / 0.3)
            a.x = 10.4; b.x = 29.6
            both { r = 0.0; w = 12.6; h = 2.9; bend = -3.9 - n * 0.25; y += 3.5 + n * 0.5 }
            b.h = 2.9 + 15.1 * o; b.y -= 1.5 * o; b.r = 0.75 * o; b.px = if (u > 5.7) -2.2 else 1.8
        }
        Mood.THINKING -> {
            val u = t % 3.6
            val s = ease(u / 0.3) - ease((u - 1.8) / 0.3)
            a.h *= 1 - 0.36 * s; b.h *= 0.64 + 0.36 * s
            to(look(t, 3.6, 0.4, Triple(0.0, -4.4, -4.6), Triple(0.8, -2.0, -5.8), Triple(1.8, 4.4, -4.6), Triple(2.7, 2.0, -5.8)))
            both { r = 0.62; spin = t * 2.6 }
            a.tilt = -5 * (1 - s); b.tilt = 5 * s
            blink = bump(u, 1.72, 0.18)
        }
        Mood.WORKING -> {
            val u = t % 1.7
            val line = (t / 1.7).toInt() % 3
            val step = min(4.0, floor(u / 0.27))
            val k = out((u - step * 0.27) / 0.09)
            val across = if (u < 1.35) -5 + 2.5 * max(0.0, step - 1 + k) else 5 - 10 * ease((u - 1.35) / 0.28)
            both { cut = 0.3; y -= 1.6; py = 2.4; r = 0.55 }
            to(across to line * 0.9 - 0.6)
            blink = if (line == 2) bump(u, 1.4, 0.18) else 0.0
        }
        Mood.NEEDS_YOU -> {
            val u = t % 2.2
            fun jump(at: Double, len: Double, n: Double) = ((u - at) / len).let { if (it > 0 && it < 1) n * 4 * it * (1 - it) else 0.0 }
            hop = jump(0.12, 0.36, 4.4) + jump(0.54, 0.28, 2.2)
            squash = bump(u, 0.0, 0.16) * 0.24 + bump(u, 0.46, 0.12) * 0.22 + bump(u, 0.8, 0.16) * 0.15 - hop / 5 * 0.12
            both { y += 2.2; w = 14.2; h = 28.5; r = 1.15 }
        }
        Mood.DONE -> {
            val k = exp(-t * 3.2) * sin(t * 15) * 2.4
            val n = bump(t % 5, 2.4, 0.5)
            a.x = 10.6; b.x = 29.4
            both { r = 0.0; w = 13.6; h = 5.0; bend = 7 + n * 2; y += 1 - k - 2.2 * n }
        }
        Mood.ERROR -> {
            val s = ease(t / 0.15) * exp(-t * 3.4) * sin(t * 34) * 2.8
            a.x = 10.8; b.x = 29.2
            both { r = 0.0; w = 16.0; h = 4.8; cross = 45.0; x += s }
        }
        Mood.ASLEEP -> {
            val z = sin(t * 1.35)
            a.x = 9.4; b.x = 24.6
            both { r = 0.0; w = 12.6; h = 2.9; bend = -3.9 - z * 0.3; y += 6.5 + z * 0.9 }
        }
    }
    both {
        h = max(3.4, h * (1 - 0.9 * blink)); w *= 1 + 0.14 * blink; y -= hop
        val full = h
        h *= 1 - squash; w *= 1 + squash * 0.8; y += (full - h) / 2
    }
    return listOf(a, b)
}

/** The pose already moves. A spring carries only the change from one mood to the next. */
class EyeBrain(var mood: Mood) {
    // Of the first eleven numbers of an eye: how hard it pulls, how much it slows down.
    private val pull = DoubleArray(11) { if (it == 9) 260.0 else if (it == 5 || it == 6) 420.0 else 330.0 }
    private val slow = DoubleArray(11) { if (it == 9) 22.0 else if (it == 5 || it == 6) 38.0 else 20.0 }
    private val gap = List(2) { DoubleArray(11) }
    private val speed = List(2) { DoubleArray(11) }
    var t = 0.0; private set
    var sleep = if (mood == Mood.ASLEEP) 1.0 else 0.0; private set
    var now = pose(mood, 0.0); private set

    fun step(next: Mood, dt: Double) {
        if (next != mood) {
            pose(next, 0.0).forEachIndexed { i, start -> for (n in 0..10) { gap[i][n] = now[i].v[n] - start.v[n]; speed[i][n] = 0.0 } }
            mood = next
            t = 0.0
        }
        t += dt
        sleep += ((if (mood == Mood.ASLEEP) 1.0 else 0.0) - sleep) * min(1.0, dt * 5)
        repeat(4) {
            for (i in 0..1) for (n in 0..10) {
                speed[i][n] += (-pull[n] * gap[i][n] - slow[n] * speed[i][n]) * dt / 4
                gap[i][n] += speed[i][n] * dt / 4
            }
        }
        now = pose(mood, t).onEachIndexed { i, e ->
            for (n in 0..10) e.v[n] += gap[i][n]
            e.r = max(0.0, e.r); e.h = max(2.5, e.h); e.w = max(4.0, e.w)
        }
    }

    /** For people who turned movement off. */
    fun rest(at: Mood) {
        mood = at; t = 0.75; now = pose(at, t); sleep = if (at == Mood.ASLEEP) 1.0 else 0.0
    }
}
