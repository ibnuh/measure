package com.ibnuh.measure.core

/** A measurement someone chose to keep. [value] is in meters, or square meters for an area. */
data class Saved(val time: Long, val value: Float, val isArea: Boolean, val name: String)

/** One line each, with the name last because it can hold spaces. */
fun List<Saved>.toText() = joinToString("\n") { "${it.time} ${it.value} ${it.isArea} ${it.name.replace('\n', ' ')}" }

/** Reads what [toText] wrote and skips lines it cannot read. */
fun savedFromText(text: String): List<Saved> = text.lines().mapNotNull { line ->
    val parts = line.split(' ', limit = 4)
    if (parts.size < 4) return@mapNotNull null
    Saved(
        time = parts[0].toLongOrNull() ?: return@mapNotNull null,
        value = parts[1].toFloatOrNull() ?: return@mapNotNull null,
        isArea = parts[2].toBoolean(),
        name = parts[3],
    )
}
