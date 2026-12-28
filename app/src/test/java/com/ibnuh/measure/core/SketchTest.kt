package com.ibnuh.measure.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SketchTest {
    private fun sketch(vararg points: Long) = points.fold(Sketch()) { s, p -> s.place(p) }

    @Test fun `two points make a segment`() {
        val s = sketch(1, 2)
        assertEquals(listOf(Segment(1, 2)), s.segments)
        assertEquals(null, s.pending)
    }

    @Test fun `third point starts a separate segment`() {
        val s = sketch(1, 2, 3)
        assertEquals(1, s.segments.size)
        assertEquals(3L, s.pending)
        assertEquals(setOf(1L, 2L, 3L), s.points)
    }

    @Test fun `ending where it started is ignored`() {
        assertEquals(sketch(1), sketch(1, 1))
    }

    @Test fun `repeating a segment is ignored`() {
        val s = sketch(1, 2, 2, 1)
        assertEquals(1, s.segments.size)
        assertEquals(2L, s.pending)
    }

    @Test fun `closing a chain records its outline in order`() {
        val s = sketch(1, 2, 2, 3, 3, 4, 4, 1)
        assertEquals(1, s.outlines.size)
        val o = s.outlines.single()
        assertEquals(setOf(1L, 2L, 3L, 4L), o.toSet())
        o.indices.forEach { i -> assertTrue(s.segments.any { it.joins(o[i], o[(i + 1) % 4]) }) }
    }

    @Test fun `undo steps back one point at a time`() {
        val s = sketch(1, 2, 2, 3, 3, 1)
        assertEquals(3L, s.undo().pending)
        assertTrue(s.undo().outlines.isEmpty())
        var all = s
        repeat(6) { all = all.undo() }
        assertTrue(all.isEmpty)
        assertFalse(all.canUndo)
    }
}
