package com.ibnuh.measure.core

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.round

/** How the phone is held, in degrees. */
sealed interface Tilt {
    /** Off by less than this counts as level. */
    val isLevel: Boolean

    /** Lying on a surface. Positive [right] and [top] mean that edge is raised. */
    data class Flat(val right: Float, val top: Float) : Tilt {
        val degrees get() = hypot(right, top)
        override val isLevel get() = degrees < LEVEL_TOLERANCE
    }

    /** Standing on an edge. Positive [degrees] means turned counterclockwise. */
    data class Upright(val degrees: Float) : Tilt {
        override val isLevel get() = abs(degrees) < LEVEL_TOLERANCE
    }

    /** This tilt measured from [zero], if both are the same kind. */
    fun relativeTo(zero: Tilt?): Tilt = when {
        this is Flat && zero is Flat -> Flat(right - zero.right, top - zero.top)
        this is Upright && zero is Upright -> Upright(nearestRightAngle(degrees - zero.degrees))
        else -> this
    }

    companion object {
        const val LEVEL_TOLERANCE = 0.5f

        /**
         * [up] is the direction away from the ground, in screen axes: x right, y to the top
         * edge, z out of the screen. [last] keeps the kind from flickering near the switch.
         */
        fun from(up: Vec3, last: Tilt?): Tilt {
            val n = up.normalized()
            val flat = abs(n.z) > if (last is Flat) 0.65f else 0.8f
            return if (flat) Flat(right = degrees(asin(n.x)), top = degrees(asin(n.y)))
            else Upright(nearestRightAngle(degrees(atan2(n.x, n.y))))
        }

        private fun degrees(radians: Float) = Math.toDegrees(radians.toDouble()).toFloat()

        /** Offset from the closest multiple of 90, so any edge can be the level one. */
        private fun nearestRightAngle(degrees: Float) = degrees - round(degrees / 90f) * 90f
    }
}
