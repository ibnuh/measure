package com.ibnuh.measure.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class AimTest {
    private val up = Vec3(0f, 1f, 0f)
    private val eye = Vec3(0f, 0.7f, 0.7f)

    private fun square(id: String, height: Float, half: Float) = Surface(
        id, Vec3(0f, height, 0f), up,
        listOf(Vec3(-half, height, -half), Vec3(half, height, -half), Vec3(half, height, half), Vec3(-half, height, half)),
    )

    private fun rayTo(p: Vec3, from: Vec3 = eye) = Ray(from, (p - from).normalized())
    private fun depthAt(p: Vec3) = Hit(p, up, null)

    private val table = square("table", 0f, 0.5f)
    private val floor = square("floor", -0.75f, 3f)

    @Test fun `center ray matches the projection`() {
        // Turned 30 degrees about y, moved, and with an off-center lens.
        val c = cos(0.5236f)
        val s = sin(0.5236f)
        val view = floatArrayOf(c, 0f, s, 0f, 0f, 1f, 0f, 0f, -s, 0f, c, 0f, 0.3f, -1.2f, 0.4f, 1f)
        val lens = floatArrayOf(1.5f, 0f, 0f, 0f, 0f, 0.8f, 0f, 0f, 0.04f, -0.06f, -1f, -1f, 0f, 0f, -0.1f, 0f)
        val both = FloatArray(16)
        for (col in 0..3) for (row in 0..3) for (k in 0..3) both[col * 4 + row] += lens[k * 4 + row] * view[col * 4 + k]
        val at = Projection(both, 1080, 2280).toScreen(centerRay(view, lens).at(1.7f))!!
        assertEquals(540f, at.x, 0.05f)
        assertEquals(1140f, at.y, 0.05f)
    }

    @Test fun `a noisy depth does not beat the surface`() {
        val aim = Vec3(0.1f, 0f, 0f)
        val ray = rayTo(aim)
        for (error in listOf(-0.015f, 0.015f)) {
            val hit = pickHit(ray, listOf(floor, table), depthAt(ray.at(aim.distanceTo(eye) + error)))!!
            assertEquals("table", hit.surface)
            assertEquals(0f, hit.position.distanceTo(aim), 1e-4f)
        }
    }

    @Test fun `an object on the table is measured on the object`() {
        val top = Vec3(0f, 0.03f, 0f)
        val hit = pickHit(rayTo(top), listOf(floor, table), depthAt(top))!!
        assertNull(hit.surface)
        assertEquals(0f, hit.position.distanceTo(top), 1e-4f)
    }

    @Test fun `the table reaches past its outline up to the real edge`() {
        val seen = square("table", 0f, 0.42f)
        val edge = Vec3(0f, 0f, -0.49f)
        assertEquals("table", pickHit(rayTo(edge), listOf(floor, seen), depthAt(edge + Vec3(0f, 0.006f, 0f)))!!.surface)
        // Past the real edge the depth is on the floor.
        val ray = rayTo(edge)
        val onFloor = ray.at((eye.y + 0.75f) / -ray.direction.y)
        assertEquals("floor", pickHit(ray, listOf(floor, seen), depthAt(onFloor))!!.surface)
    }

    @Test fun `a far wall beats a depth that reads two percent short`() {
        val wall = Surface(
            "wall", Vec3(0f, 0f, -3f), Vec3(0f, 0f, 1f),
            listOf(Vec3(-2f, -2f, -3f), Vec3(2f, -2f, -3f), Vec3(2f, 2f, -3f), Vec3(-2f, 2f, -3f)),
        )
        val ray = Ray(Vec3.ZERO, Vec3(0f, 0f, -1f))
        assertEquals("wall", pickHit(ray, listOf(wall), depthAt(ray.at(2.94f)))!!.surface)
        assertNull("a box in front", pickHit(ray, listOf(wall), depthAt(ray.at(2.7f)))!!.surface)
    }

    @Test fun `depth blurred between table and floor stays on the table`() {
        val edge = Vec3(0f, 0f, -0.52f)
        val ray = rayTo(edge)
        val hit = pickHit(ray, listOf(floor, table), depthAt(ray.at(edge.distanceTo(eye) + 0.4f)))!!
        assertEquals(0f, hit.position.distanceTo(edge), 1e-4f)
    }

    @Test fun `a corner can be snapped to from the floor behind it but not through a wall`() {
        val corner = Vec3(0.5f, 0f, 0.5f)
        val ray = rayTo(corner)
        assertFalse(isHidden(corner, ray, depthAt(ray.at(1.6f))))
        assertTrue(isHidden(corner, ray, depthAt(ray.at(0.4f))))
    }

    @Test fun `a slow pan trails by less than the shake limit`() {
        val filter = AimFilter()
        var lag = 0f
        for (i in 0..60) {
            val at = Vec3(i * 0.002f, 0f, 0f) // 6 cm per second
            lag = filter.add(i * FRAME, rayTo(at), Hit(at, up, "table"))!!.position.distanceTo(at)
        }
        assertTrue("lag $lag", lag < 0.0105f)
    }

    @Test fun `a surface that never holds still is accepted after three seconds`() {
        val check = SettleCheck()
        val hit = Hit(Vec3.ZERO, up, "table")
        for (i in 0..100) {
            check.update(i * FRAME, Vec3(i * 0.01f, 0.7f, 0.7f), listOf(square("table", if (i % 2 == 0) 0f else 0.02f, 0.5f)))
            if (i == 80) assertFalse(check.isSettled(i * FRAME, hit))
        }
        assertTrue(check.isSettled(100 * FRAME, hit))
    }

    @Test fun `without depth only a little past the outline`() {
        assertEquals("table", pickHit(rayTo(Vec3(0f, 0f, -0.52f)), listOf(floor, table), null)!!.surface)
        assertEquals("floor", pickHit(rayTo(Vec3(0f, 0f, -0.6f)), listOf(floor, table), null)!!.surface)
        assertNull(pickHit(rayTo(Vec3(0f, 0f, -0.6f)), listOf(table), null))
        assertNull(pickHit(Ray(eye, up), listOf(table), null))
    }

    @Test fun `distance outside an outline`() {
        assertEquals(0f, distanceOutside(Vec3(0.2f, 0f, 0.3f), table), 0f)
        assertEquals(0.1f, distanceOutside(Vec3(0.6f, 0f, 0f), table), 1e-5f)
        assertEquals(0.5f, distanceOutside(Vec3(0.8f, 0f, -0.9f), table), 1e-5f)
    }

    @Test fun `aim follows a real move at once and ignores a stray surface`() {
        val filter = AimFilter()
        val a = Vec3(0f, 0f, 0f)
        repeat(10) { filter.add(it * FRAME, rayTo(a), Hit(a, up, "table")) }
        val stray = filter.add(10 * FRAME, rayTo(a), depthAt(rayTo(a).at(0.8f)))!!
        assertEquals("table", stray.surface)
        assertEquals(0f, stray.position.distanceTo(a), 1e-4f)

        val b = Vec3(0.2f, 0f, 0f)
        assertEquals(0f, filter.add(11 * FRAME, rayTo(b), Hit(b, up, "table"))!!.position.distanceTo(b), 1e-4f)
        assertNull(filter.add(40 * FRAME, rayTo(b), null))
    }

    /** Aims at both ends of a 30 cm book, with a shaking hand and rough depth. */
    @Test fun `measures a book on a table`() {
        val random = Random(1)
        fun noise(size: Float) = random.nextGaussian().toFloat() * size
        fun place(end: Vec3): Vec3 {
            val filter = AimFilter()
            var hit: Hit? = null
            repeat(10) { i ->
                // 0.1 degrees of shake at a meter, and 1 cm of depth noise.
                val ray = rayTo(end + Vec3(noise(0.0017f), 0f, noise(0.0017f)))
                val true_ = (eye.y - end.y) / -ray.direction.y
                hit = filter.add(i * FRAME, ray, pickHit(ray, listOf(floor, table), depthAt(ray.at(true_ + noise(0.01f)))))
            }
            return hit!!.position
        }
        val errors = List(200) {
            abs(place(Vec3(-0.15f, 0.045f, 0f)).distanceTo(place(Vec3(0.15f, 0.045f, 0f))) - 0.3f)
        }.sorted()
        assertTrue("median error ${errors[100]}", errors[100] < 0.003f)
        assertTrue("95% error ${errors[190]}", errors[190] < 0.01f)
    }

    @Test fun `a line along a thin laptop stays on its lid`() {
        val start = Vec3(-0.15f, 0.0155f, 0f)
        val end = Vec3(0.15f, 0.0155f, 0f)
        val top = topOfObject(start, listOf(floor, table))!!
        val ray = rayTo(end)
        // A depth 6 mm too low is close enough to the table to be mistaken for it.
        val low = depthAt(end - Vec3(0f, 0.006f, 0f))
        assertEquals("table", pickHit(ray, listOf(floor, table), low)!!.surface)
        val hit = pickHit(ray, listOf(floor, table), low, top)!!
        assertEquals(0.3f, hit.position.distanceTo(start), 1e-4f)
        val check = SettleCheck()
        check.update(0, eye, listOf(table))
        assertFalse(check.isSettled(0, hit))
        check.update(FRAME, eye + Vec3(0.2f, 0f, 0f), listOf(table))
        assertTrue(check.isSettled(FRAME, hit))
    }

    @Test fun `a line from an object down to the floor or table is not held at its height`() {
        val top = topOfObject(Vec3(0f, 0.05f, 0f), listOf(floor, table))!!
        val onTable = Vec3(0.3f, 0f, 0f)
        assertEquals("table", pickHit(rayTo(onTable), listOf(floor, table), depthAt(onTable), top)!!.surface)
        val onFloor = Vec3(0f, -0.75f, -1.5f)
        assertEquals("floor", pickHit(rayTo(onFloor), listOf(floor, table), depthAt(onFloor), top)!!.surface)
        assertEquals("table", pickHit(rayTo(onTable), listOf(floor, table), null, top)!!.surface)
    }

    @Test fun `next to a thin object the table wins`() {
        val top = topOfObject(Vec3(0f, 0.0155f, 0f), listOf(floor, table))!!
        val beside = Vec3(0.3f, 0f, 0f)
        assertEquals("table", pickHit(rayTo(beside), listOf(floor, table), depthAt(beside), top)!!.surface)
        // The side of a box is not its top, even at the same height.
        val side = Hit(Vec3(0f, 0.02f, 0f), Vec3(0f, 0f, 1f), null)
        val hit = pickHit(rayTo(side.position), listOf(floor), side, top)!!
        assertNull(hit.surface)
    }

    @Test fun `only a start close above a surface has a shared height`() {
        assertNull("on the table", topOfObject(Vec3(0f, 0.002f, 0f), listOf(floor, table)))
        assertNull("too high", topOfObject(Vec3(0f, 0.5f, 0f), listOf(floor, table)))
        assertNull("beside the table", topOfObject(Vec3(0.8f, 0.03f, 0f), listOf(table)))
    }

    @Test fun `waits for movement and a steady surface`() {
        val check = SettleCheck()
        val hit = Hit(Vec3(0.1f, 0f, 0f), up, "table")
        fun frames(range: IntRange, x: (Int) -> Float, height: (Int) -> Float) = range.forEach {
            check.update(it * FRAME, Vec3(x(it), 0.7f, 0.7f), listOf(square("table", height(it), 0.5f)))
        }
        frames(0..30, { 0f }, { 0f })
        assertFalse("has not moved", check.isSettled(30 * FRAME, hit))
        frames(31..40, { 0.2f }, { if (it < 38) 0.02f else 0f })
        assertFalse("still shifting", check.isSettled(40 * FRAME, hit))
        frames(41..60, { 0.2f }, { 0f })
        assertTrue(check.isSettled(60 * FRAME, hit))
        frames(61..62, { 0.2f }, { 0.01f })
        assertTrue("stays settled", check.isSettled(62 * FRAME, hit))
        check.reset()
        assertFalse(check.isSettled(63 * FRAME, hit))
    }

    private companion object {
        const val FRAME = 33_000_000L
    }
}
