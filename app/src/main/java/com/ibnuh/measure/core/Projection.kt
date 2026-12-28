package com.ibnuh.measure.core

import kotlin.math.hypot

data class ScreenPoint(val x: Float, val y: Float) {
    fun distanceTo(o: ScreenPoint) = hypot(x - o.x, y - o.y)
}

private const val NEAR_W = 0.02f

/** Maps world positions to pixels, y down. [viewProjection] is a column-major 4x4 matrix. */
class Projection(private val viewProjection: FloatArray, val width: Int, val height: Int) {

    private class Clip(val x: Float, val y: Float, val w: Float)

    val center get() = ScreenPoint(width / 2f, height / 2f)

    /** Null when [p] is behind the camera. */
    fun toScreen(p: Vec3): ScreenPoint? = clip(p).takeIf { it.w > NEAR_W }?.let(::screen)

    /** Projects a line, trimming the part behind the camera. */
    fun toScreen(a: Vec3, b: Vec3): Pair<ScreenPoint, ScreenPoint>? {
        val ca = clip(a)
        val cb = clip(b)
        if (ca.w <= NEAR_W && cb.w <= NEAR_W) return null
        return screen(trim(ca, cb)) to screen(trim(cb, ca))
    }

    /** Middle of the part of a line that is on screen, or null when none of it is. */
    fun visibleMiddle(a: Vec3, b: Vec3): ScreenPoint? {
        val (p, q) = toScreen(a, b) ?: return null
        val dx = q.x - p.x
        val dy = q.y - p.y
        // Liang-Barsky: narrow the visible range [from, to] of the line against each edge.
        var from = 0f
        var to = 1f
        for ((step, room) in listOf(-dx to p.x, dx to width - p.x, -dy to p.y, dy to height - p.y)) {
            when {
                step == 0f -> if (room < 0) return null
                step < 0 -> from = maxOf(from, room / step)
                else -> to = minOf(to, room / step)
            }
        }
        if (from > to) return null
        val middle = (from + to) / 2
        return ScreenPoint(p.x + dx * middle, p.y + dy * middle)
    }

    private fun trim(p: Clip, towards: Clip): Clip {
        if (p.w > NEAR_W) return p
        val t = (NEAR_W - p.w) / (towards.w - p.w)
        return Clip(p.x + (towards.x - p.x) * t, p.y + (towards.y - p.y) * t, NEAR_W)
    }

    private fun clip(p: Vec3): Clip {
        val m = viewProjection
        return Clip(
            m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12],
            m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13],
            m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15],
        )
    }

    private fun screen(c: Clip) =
        ScreenPoint((c.x / c.w + 1f) / 2f * width, (1f - c.y / c.w) / 2f * height)
}
