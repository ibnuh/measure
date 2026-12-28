package com.ibnuh.measure.core

import java.util.Locale
import kotlin.math.roundToInt

private const val INCHES_PER_METER = 39.37008f

enum class Units {
    METRIC, IMPERIAL;

    val other get() = if (this == METRIC) IMPERIAL else METRIC

    fun length(meters: Float): String = when (this) {
        METRIC -> {
            val cm = (meters * 100).roundToInt()
            if (cm < 100) "$cm cm" else decimal(meters, "m")
        }
        IMPERIAL -> {
            // Half an inch is about as fine as AR tracking can resolve.
            val halves = (meters * INCHES_PER_METER * 2).roundToInt()
            val feet = halves / 24
            val inches = halves % 24
            val whole = inches / 2
            val inchText = when {
                inches % 2 == 0 -> "$whole″"
                whole == 0 -> "½″"
                else -> "$whole½″"
            }
            if (feet == 0) inchText else if (inches == 0) "$feet′" else "$feet′ $inchText"
        }
    }

    fun area(squareMeters: Float): String = when (this) {
        METRIC ->
            if (squareMeters < 1f) "${(squareMeters * 10_000).roundToInt()} cm²" else decimal(squareMeters, "m²")
        IMPERIAL -> {
            val squareInches = squareMeters * INCHES_PER_METER * INCHES_PER_METER
            if (squareInches < 144f) "${squareInches.roundToInt()} in²" else decimal(squareInches / 144f, "ft²")
        }
    }

    private fun decimal(value: Float, unit: String) = String.format(Locale.getDefault(), "%.2f %s", value, unit)
}
