package com.ibnuh.measure.core

import kotlin.math.abs
import kotlin.math.sqrt

/** A line of sight. [direction] has length 1. */
class Ray(val origin: Vec3, val direction: Vec3) {
    fun at(distance: Float) = origin + direction * distance
}

/** A flat surface AR has found. [outline] is the part seen so far, usually a bit less than the real thing. */
class Surface(val id: Any, val center: Vec3, val normal: Vec3, val outline: List<Vec3>)

/** Where a line of sight meets the room. [surface] is null for a single measured depth. */
class Hit(val position: Vec3, val normal: Vec3, val surface: Any?)

/** The line of sight through the middle of the screen. Both are column-major 4x4 matrices. */
fun centerRay(view: FloatArray, lens: FloatArray): Ray {
    // The view matrix rotates, then moves. Its rotation is undone by its transpose.
    fun unrotate(x: Float, y: Float, z: Float) = Vec3(
        view[0] * x + view[1] * y + view[2] * z,
        view[4] * x + view[5] * y + view[6] * z,
        view[8] * x + view[9] * y + view[10] * z,
    )
    return Ray(
        origin = unrotate(-view[12], -view[13], -view[14]),
        // The lens is not always centered on the image, which is what [8] and [9] hold.
        direction = unrotate(lens[8] / lens[0], lens[9] / lens[5], -1f).normalized(),
    )
}

/** Without a depth to confirm it, a surface is only trusted this far past its outline. */
private const val EDGE_MARGIN = 0.03f

/** The same, when a depth does confirm it. */
private const val CONFIRMED_EDGE_MARGIN = 0.12f

/** Stands for the height of the other end of a line, where AR has found no surface. */
object SharedHeight

/**
 * The top of a low object that a line starts on: level with the surface it stands on, at the
 * height of [start]. Null when [start] lies on a surface itself or has none close below it.
 */
fun topOfObject(start: Vec3, surfaces: List<Surface>): Surface? {
    fun Surface.heightOf(p: Vec3) = (p - center) dot normal
    val below = surfaces
        .filter { it.normal.y > 0.9f && it.heightOf(start) in -0.005f..0.3f }
        .filter { distanceOutside(start - it.normal * it.heightOf(start), it) <= CONFIRMED_EDGE_MARGIN }
        .minByOrNull { it.heightOf(start) } ?: return null
    if (below.heightOf(start) < 0.005f) return null
    return Surface(SharedHeight, start, below.normal, emptyList())
}

/**
 * Decides what [ray] really hits. A surface averages many measurements, so it beats the single
 * [depth] as long as the two agree. A depth that stands clear of the surface is an object on it.
 * [top] comes from [topOfObject]. Most lines run along one object, so its height counts as a
 * surface too, wherever the depth is closer to it than to a real one.
 */
fun pickHit(ray: Ray, surfaces: List<Surface>, depth: Hit?, top: Surface? = null): Hit? {
    class Candidate(val hit: Hit, val distance: Float, val outside: Float) {
        val height = if (depth == null) 0f else abs((depth.position - hit.position) dot hit.normal)

        fun agreesWithDepth(): Boolean {
            // Depth gets rougher with the square of the distance: 2 cm at 1 m, 10 cm at 3 m.
            return height < 0.01f + 0.01f * distance * distance
        }
    }

    fun meet(surface: Surface): Candidate? {
        val slope = ray.direction dot surface.normal
        if (slope > -0.05f) return null // Seen from behind or edge-on.
        val distance = ((surface.center - ray.origin) dot surface.normal) / slope
        if (distance <= 0f) return null
        val at = ray.at(distance)
        return Candidate(Hit(at, surface.normal, surface.id), distance, distanceOutside(at, surface))
    }

    val candidates = surfaces.mapNotNull(::meet).sortedBy { it.distance }

    if (depth == null) return candidates.firstOrNull { it.outside <= EDGE_MARGIN }?.hit
    val confirmed = candidates.filter { it.outside <= CONFIRMED_EDGE_MARGIN && it.agreesWithDepth() }
    val best = confirmed.firstOrNull { it.outside == 0f } ?: confirmed.minByOrNull { it.outside }
    // Nobody knows where the object ends, and its sides face another way.
    val onTop = top?.let(::meet)?.takeIf { it.agreesWithDepth() && depth.normal dot top.normal > 0.7f }
    if (onTop != null && (best == null || onTop.height < best.height)) return onTop.hit
    return best?.hit
        // A depth behind a surface is noise, a shiny surface, or a blur of an edge and what is below it.
        ?: candidates.firstOrNull {
            it.outside <= EDGE_MARGIN && it.distance < (depth.position - ray.origin).length
        }?.hit
        ?: depth
}

/** Whether [point] lies behind what [ray] hits. A little behind still counts as visible. */
fun isHidden(point: Vec3, ray: Ray, hit: Hit): Boolean {
    val reach = hit.position.distanceTo(ray.origin)
    return point.distanceTo(ray.origin) > reach + 0.03f + 0.03f * reach
}

/** How far [p], a point on [surface], lies past its outline. 0 when inside. */
internal fun distanceOutside(p: Vec3, surface: Surface): Float {
    val (u, v) = planeBasis(surface.normal)
    val xs = surface.outline.map { (it - p) dot u }
    val ys = surface.outline.map { (it - p) dot v }
    var inside = false
    var nearest = Float.MAX_VALUE
    var j = xs.lastIndex
    for (i in xs.indices) {
        val dx = xs[j] - xs[i]
        val dy = ys[j] - ys[i]
        if ((ys[i] > 0) != (ys[j] > 0) && 0 < dx * -ys[i] / dy + xs[i]) inside = !inside
        val along = (dx * dx + dy * dy).let { if (it == 0f) 0f else ((-xs[i] * dx - ys[i] * dy) / it).coerceIn(0f, 1f) }
        val x = xs[i] + dx * along
        val y = ys[i] + dy * along
        nearest = minOf(nearest, sqrt(x * x + y * y))
        j = i
    }
    return if (inside) 0f else nearest
}

/** Steadies the aim over the last moments, without trailing behind when the phone really moves. */
class AimFilter {
    private class Sample(val time: Long, val hit: Hit)

    private val samples = ArrayDeque<Sample>()

    fun clear() = samples.clear()

    /** Takes this frame's [hit] and returns the steadied one. [time] is in nanoseconds. */
    fun add(time: Long, ray: Ray, hit: Hit?): Hit? {
        samples.removeAll { time - it.time > WINDOW || it.hit.isAwayFrom(ray) }
        if (hit != null) samples += Sample(time, hit)

        // One surface wins, because a mix of two would float between them. Newest first settles ties.
        val best = samples.asReversed().map { it.hit }.groupBy { it.surface }.values.maxByOrNull { it.size } ?: return null
        val newest = best.first()
        val position = if (newest.surface != null) {
            best.map { it.position }.centroid()
        } else {
            // Single depths jump along the line of sight, so take the median there.
            val sight = best.map { (it.position - ray.origin).normalized() }.centroid().normalized()
            Ray(ray.origin, sight).at(best.map { it.position.distanceTo(ray.origin) }.sorted()[best.size / 2])
        }
        return Hit(position, best.map { it.normal }.centroid().normalized(), newest.surface)
    }

    private fun Hit.isAwayFrom(ray: Ray) =
        ((position - ray.origin).normalized() cross ray.direction).length > MAX_ANGLE

    private companion object {
        const val WINDOW = 300_000_000L

        /** 0.6 degrees: more than a hand shakes, less than aiming somewhere else. */
        const val MAX_ANGLE = 0.0105f
    }
}

/**
 * Knows when positions can be trusted. AR works out distances by watching the room from
 * different places, so surfaces still shift during the first moments.
 */
class SettleCheck {
    private class Past(val time: Long, val surface: Surface)

    private var start: Vec3? = null
    private var hasMoved = false
    private val history = mutableMapOf<Any, ArrayDeque<Past>>()
    private val firstSeen = mutableMapOf<Any, Long>()
    private val settled = mutableSetOf<Any>()

    fun reset() {
        start = null
        hasMoved = false
        history.clear()
        firstSeen.clear()
        settled.clear()
    }

    fun update(time: Long, camera: Vec3, surfaces: List<Surface>) {
        val from = start ?: camera.also { start = it }
        if (camera.distanceTo(from) > MIN_MOVE) hasMoved = true

        val ids = surfaces.mapTo(mutableSetOf()) { it.id }
        history.keys.retainAll(ids)
        firstSeen.keys.retainAll(ids)
        settled.retainAll(ids)
        for (surface in surfaces) {
            firstSeen.putIfAbsent(surface.id, time)
            val past = history.getOrPut(surface.id) { ArrayDeque() }
            past += Past(time, surface)
            // Keep one that is just older than the window, so the window is always covered.
            while (past.size > 1 && time - past[1].time >= WINDOW) past.removeFirst()
        }
    }

    /** Whether a point placed at [hit] would stay put. Once a surface has settled it stays so. */
    fun isSettled(time: Long, hit: Hit): Boolean {
        if (!hasMoved) return false
        val id = hit.surface?.takeIf { it != SharedHeight } ?: return true
        if (id in settled) return true
        val past = history[id] ?: return false
        val steady = time - past.first().time >= WINDOW &&
            past.all { abs((hit.position - it.surface.center) dot it.surface.normal) < MAX_SHIFT }
        val waitedEnough = time - firstSeen.getValue(id) > MAX_WAIT
        return (steady || waitedEnough).also { if (it) settled += id }
    }

    private companion object {
        const val MIN_MOVE = 0.1f
        const val MAX_SHIFT = 0.005f
        const val WINDOW = 500_000_000L
        const val MAX_WAIT = 3_000_000_000L
    }
}
