package com.ibnuh.measure.core

import java.util.Locale
import kotlin.math.roundToInt

private const val INCHES_PER_METER = 39.37008f

enum class Units {
    METRIC, IMPERIAL;

    val other get() = if (this == METRIC) IMPERIAL else METRIC

    fun length(meters: Float): String = when (this) {
        METRIC -> {
            val mm = (meters * 1000).roundToInt()
            if (mm < 1000) String.format(Locale.getDefault(), "%.1f cm", mm / 10f) else decimal(meters, "m")
        }
        IMPERIAL -> {
            val quarters = (meters * INCHES_PER_METER * 4).roundToInt()
            val feet = quarters / 48
            val inches = quarters % 48
            val whole = inches / 4
            val fraction = listOf("", "¼", "½", "¾")[inches % 4]
            val inchText = if (whole == 0 && fraction.isNotEmpty()) "$fraction″" else "$whole$fraction″"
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

    fun format(value: Float, isArea: Boolean): String = if (isArea) area(value) else length(value)

    private fun decimal(value: Float, unit: String) = String.format(Locale.getDefault(), "%.2f %s", value, unit)
}
