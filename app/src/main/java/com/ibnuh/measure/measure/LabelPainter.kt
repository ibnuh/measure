package com.ibnuh.measure.measure

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.ibnuh.measure.ar.Reading
import com.ibnuh.measure.core.Units

fun Units.format(reading: Reading) =
    if (reading.kind == Reading.Kind.AREA) area(reading.value) else length(reading.value)

/** Draws the value pills. The screen and saved photos share it, so both look the same. */
class LabelPainter(screenDensity: Float, fontScale: Float) {
    // Pills grow with the text, up to where they would hide what is being measured.
    private val density = screenDensity * fontScale.coerceIn(1f, 1.6f)
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 16 * density
        fontFeatureSettings = "tnum"
    }

    /** Where the pill goes: on the reading, or beside it if it would cross the screen's side. */
    fun bounds(reading: Reading, units: Units, screenWidth: Int): RectF {
        val halfWidth = text.measureText(units.format(reading)) / 2 + 12 * density
        val halfHeight = 16 * density
        val margin = halfWidth + 8 * density
        val x = reading.at.x.let { if (it in 0f..screenWidth.toFloat()) it.coerceIn(margin, screenWidth - margin) else it }
        val y = reading.at.y
        return RectF(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight)
    }

    fun draw(canvas: Canvas, readings: List<Reading>, units: Units) {
        for (reading in readings) {
            val dark = reading.kind == Reading.Kind.AREA
            pill.color = if (dark) Color.argb(200, 22, 24, 29) else Color.WHITE
            text.color = if (dark) Color.WHITE else Color.rgb(22, 24, 29)
            val box = bounds(reading, units, canvas.width)
            canvas.drawRoundRect(box, box.height() / 2, box.height() / 2, pill)
            canvas.drawText(
                units.format(reading), box.centerX(), box.centerY() - (text.ascent() + text.descent()) / 2, text,
            )
        }
    }
}
