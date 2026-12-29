package com.ibnuh.measure.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class MathTest {
    @Before fun locale() = Locale.setDefault(Locale.US)

    private fun v(x: Number, y: Number, z: Number) = Vec3(x.toFloat(), y.toFloat(), z.toFloat())

    @Test fun `area of a tilted rectangle`() {
        // 2 by 5: the second side is a 3-4-5 slope.
        assertEquals(10f, polygonArea(listOf(v(0, 0, 0), v(2, 0, 0), v(2, 3, 4), v(0, 3, 4)))!!, 1e-3f)
    }

    @Test fun `area of an L shape`() {
        val l = listOf(v(0, 0, 0), v(2, 0, 0), v(2, 0, 1), v(1, 0, 1), v(1, 0, 2), v(0, 0, 2))
        assertEquals(3f, polygonArea(l)!!, 1e-3f)
    }

    @Test fun `no area for crossed or bent outlines`() {
        assertNull(polygonArea(listOf(v(0, 0, 0), v(2, 0, 2), v(2, 0, 0), v(0, 0, 1))))
        assertNull(polygonArea(listOf(v(0, 0, 0), v(1, 0, 0), v(1, 1, 1), v(0, 0, 1))))
    }

    @Test fun `metric text`() {
        assertEquals("45.2 cm", Units.METRIC.length(0.452f))
        assertEquals("99.6 cm", Units.METRIC.length(0.996f))
        assertEquals("1.00 m", Units.METRIC.length(0.9996f))
        assertEquals("2.35 m", Units.METRIC.length(2.346f))
        assertEquals("600 cm²", Units.METRIC.area(0.06f))
        assertEquals("1.50 m²", Units.METRIC.area(1.5f))
    }

    @Test fun `imperial text`() {
        assertEquals("½″", Units.IMPERIAL.length(0.0127f))
        assertEquals("7¼″", Units.IMPERIAL.length(0.184f))
        assertEquals("7½″", Units.IMPERIAL.length(0.1905f))
        assertEquals("1′", Units.IMPERIAL.length(0.3048f))
        assertEquals("1′", Units.IMPERIAL.length(0.303f))
        assertEquals("5′ 10″", Units.IMPERIAL.length(1.778f))
        assertEquals("10.76 ft²", Units.IMPERIAL.area(1f))
    }

    /** A camera at the origin looking down -z with a 90 degree view: x'=x, y'=y, w=-z. */
    private val projection = Projection(
        floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, -1f, -1f, 0f, 0f, -0.1f, 0f), 100, 200,
    )

    @Test fun `projects to pixels with y down`() {
        assertEquals(ScreenPoint(50f, 100f), projection.toScreen(v(0, 0, -2)))
        assertEquals(ScreenPoint(75f, 50f), projection.toScreen(v(1, 1, -2)))
        assertNull(projection.toScreen(v(0, 0, 2)))
    }

    @Test fun `line running behind the camera is trimmed`() {
        val (a, b) = projection.toScreen(v(0, 0, -2), v(1, 0, 2))!!
        assertEquals(50f, a.x, 1e-3f)
        assertTrue(b.x > 100f)
        assertNull(projection.toScreen(v(0, 0, 1), v(1, 0, 2)))
    }

    @Test fun `label sits on the visible part of a line`() {
        // Spans x = 50..150 on a screen 100 wide, so 50..100 shows.
        val at = projection.visibleMiddle(v(0, 0, -1), v(2, 0, -1))!!
        assertEquals(75f, at.x, 1e-3f)
        assertEquals(100f, at.y, 1e-3f)
        assertNull(projection.visibleMiddle(v(2, 0, -1), v(3, 0, -1)))
    }

    @Test fun `tilt when flat and upright`() {
        val flat = Tilt.from(v(0, 0, 9.81), null) as Tilt.Flat
        assertTrue(flat.isLevel)
        val s = Math.sin(Math.toRadians(10.0))
        val c = Math.cos(Math.toRadians(10.0))
        assertEquals(10f, (Tilt.from(v(s, 0, c), null) as Tilt.Flat).right, 0.01f)
        assertEquals(10f, (Tilt.from(v(s, c, 0), null) as Tilt.Upright).degrees, 0.01f)
        // On its side, ten degrees past.
        val side = Tilt.from(v(c, -s, 0), null) as Tilt.Upright
        assertEquals(10f, side.degrees, 0.01f)
        assertEquals(100f, side.turn, 0.01f)
    }

    @Test fun `zero keeps the edge the phone stands on`() {
        for (edge in listOf(-90f, 0f, 90f, 180f)) {
            val tilt = Tilt.Upright(edge + 7f).relativeTo(Tilt.Upright(3f)) as Tilt.Upright
            assertEquals(4f, tilt.degrees, 0.01f)
            assertEquals(edge, tilt.nearestEdge, 0.01f)
        }
    }

    @Test fun `tilt kind does not flicker and zero applies`() {
        val between = v(0, 0.7, 0.714)
        assertTrue(Tilt.from(between, null) is Tilt.Upright)
        assertTrue(Tilt.from(between, Tilt.Flat(0f, 0f)) is Tilt.Flat)
        assertTrue(Tilt.Upright(12f).relativeTo(Tilt.Upright(12.2f)).isLevel)
        assertNotNull(Tilt.Upright(12f).relativeTo(Tilt.Flat(1f, 1f)))
    }
}
