package com.ibnuh.measure.core

import kotlin.math.abs

/** Points may stray this fraction of the perimeter from a common plane, to absorb tracking noise. */
private const val FLATNESS_TOLERANCE = 0.04f

/** Area in square meters, or null when the outline crosses itself or is not roughly flat. */
fun polygonArea(points: List<Vec3>): Float? {
    if (points.size < 3) return null
    val center = points.centroid()

    // Newell's method: half the length of the summed cross products is the area.
    var sum = Vec3.ZERO
    var perimeter = 0f
    points.forEachEdge { a, b ->
        sum += (a - center) cross (b - center)
        perimeter += a.distanceTo(b)
    }
    if (sum.length < 1e-9f) return null

    val normal = sum.normalized()
    if (points.any { abs((it - center) dot normal) > perimeter * FLATNESS_TOLERANCE }) return null

    val (u, v) = planeBasis(normal)
    val flat = points.map { ((it - center) dot u) to ((it - center) dot v) }
    return if (crossesItself(flat)) null else sum.length / 2f
}

private inline fun List<Vec3>.forEachEdge(block: (Vec3, Vec3) -> Unit) {
    for (i in indices) block(this[i], this[(i + 1) % size])
}

private typealias P2 = Pair<Float, Float>

private fun crossesItself(p: List<P2>): Boolean {
    val n = p.size
    for (i in 0 until n) for (j in i + 1 until n) {
        val adjacent = j == i + 1 || (i == 0 && j == n - 1)
        if (!adjacent && intersects(p[i], p[(i + 1) % n], p[j], p[(j + 1) % n])) return true
    }
    return false
}

private fun side(a: P2, b: P2, c: P2) =
    (b.first - a.first) * (c.second - a.second) - (b.second - a.second) * (c.first - a.first)

private fun intersects(a: P2, b: P2, c: P2, d: P2) =
    side(a, b, c) * side(a, b, d) < 0 && side(c, d, a) * side(c, d, b) < 0
