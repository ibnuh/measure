package com.ibnuh.measure.core

import kotlin.math.abs
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = Vec3(x * k, y * k, z * k)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val length get() = sqrt(this dot this)
    fun distanceTo(o: Vec3) = (this - o).length
    fun normalized() = length.let { if (it < 1e-9f) this else this * (1f / it) }

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
    }
}

fun lerp(a: Vec3, b: Vec3, t: Float) = a + (b - a) * t

fun Iterable<Vec3>.centroid(): Vec3 {
    var sum = Vec3.ZERO
    var n = 0
    for (p in this) {
        sum += p
        n++
    }
    return if (n == 0) sum else sum * (1f / n)
}

/** Two unit vectors that span the plane with this [normal]. */
fun planeBasis(normal: Vec3): Pair<Vec3, Vec3> {
    val n = normal.normalized()
    val helper = if (abs(n.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
    val u = (helper cross n).normalized()
    return u to (n cross u)
}
