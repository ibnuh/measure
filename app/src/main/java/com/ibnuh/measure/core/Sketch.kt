package com.ibnuh.measure.core

data class Segment(val from: Long, val to: Long) {
    fun joins(a: Long, b: Long) = (from == a && to == b) || (from == b && to == a)
}

/**
 * What has been measured so far. It holds point ids only, because AR tracking keeps
 * refining where each point is.
 */
data class Sketch(
    val segments: List<Segment> = emptyList(),
    /** Closed outlines, each as its corners in order. */
    val outlines: List<List<Long>> = emptyList(),
    /** Start of the segment being measured. */
    val pending: Long? = null,
    private val previous: Sketch? = null,
) {
    val points: Set<Long>
        get() = buildSet {
            segments.forEach { add(it.from); add(it.to) }
            pending?.let(::add)
        }

    val isEmpty get() = segments.isEmpty() && pending == null
    val canUndo get() = previous != null

    /** Starts a segment at [point], or ends the current one there. */
    fun place(point: Long): Sketch {
        val start = pending ?: return copy(pending = point, previous = this)
        if (point == start || segments.any { it.joins(start, point) }) return this
        val outline = pathBetween(start, point)
        return Sketch(
            segments = segments + Segment(start, point),
            outlines = if (outline != null) outlines.plusElement(outline) else outlines,
            previous = this,
        )
    }

    fun undo(): Sketch = previous ?: this

    /** Shortest chain of existing segments from [start] to [end], if they are connected. */
    private fun pathBetween(start: Long, end: Long): List<Long>? {
        val cameFrom = mutableMapOf(start to start)
        val queue = ArrayDeque(listOf(start))
        while (queue.isNotEmpty()) {
            val at = queue.removeFirst()
            if (at == end) return generateSequence(end) { p -> cameFrom.getValue(p).takeIf { it != p } }.toList()
            for (s in segments) {
                val next = when (at) {
                    s.from -> s.to
                    s.to -> s.from
                    else -> continue
                }
                if (next !in cameFrom) {
                    cameFrom[next] = at
                    queue.addLast(next)
                }
            }
        }
        return null
    }
}
