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

    /** Every point that undoing could bring back, and the current ones. */
    val pointsWithHistory: Set<Long>
        get() = generateSequence(this) { it.previous }.flatMapTo(mutableSetOf()) { it.points }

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

    /** Puts [new] wherever [old] was. */
    fun move(old: Long, new: Long): Sketch {
        fun swap(id: Long) = if (id == old) new else id
        return Sketch(
            segments = segments.map { Segment(swap(it.from), swap(it.to)) },
            outlines = outlines.map { it.map(::swap) },
            pending = pending?.let(::swap),
            previous = this,
        )
    }

    fun clear(): Sketch = if (isEmpty) this else Sketch(previous = this)

    /** The other end of a line at [point]. */
    fun neighborOf(point: Long): Long? =
        segments.firstNotNullOfOrNull { if (it.from == point) it.to else if (it.to == point) it.from else null }

    /** Forgets all but the last [steps] steps, so old points can be let go. */
    fun keepHistory(steps: Int): Sketch =
        copy(previous = if (steps == 0) null else previous?.keepHistory(steps - 1))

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
