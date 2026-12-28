package com.ibnuh.measure.ar

import android.opengl.GLES20
import com.ibnuh.measure.core.ScreenPoint
import java.nio.FloatBuffer
import kotlin.math.hypot

/**
 * Draws smooth-edged lines and dots given in pixels. They go in the same GL frame as the
 * camera image, so they stay glued to it when the phone moves. Create it on the GL thread.
 */
internal class ShapeBatch {
    private val program = linkProgram(VERTEX, FRAGMENT)
    private val position = GLES20.glGetAttribLocation(program, "a_Position")
    private val shape = GLES20.glGetAttribLocation(program, "a_Shape")
    private val color = GLES20.glGetAttribLocation(program, "a_Color")
    private var data = FloatArray(FLOATS_PER_VERTEX * 6 * 128)
    private var buffer: FloatBuffer = floatBuffer(data.size)
    private var used = 0

    fun line(a: ScreenPoint, b: ScreenPoint, width: Float, rgba: FloatArray) {
        val length = hypot(b.x - a.x, b.y - a.y)
        if (length < 0.01f) return
        val half = width / 2
        val nx = -(b.y - a.y) / length * (half + 1)
        val ny = (b.x - a.x) / length * (half + 1)
        quad(
            floatArrayOf(a.x + nx, a.y + ny, b.x + nx, b.y + ny, a.x - nx, a.y - ny, b.x - nx, b.y - ny),
            floatArrayOf(0f, half + 1, 0f, half + 1, 0f, -half - 1, 0f, -half - 1),
            half, rgba,
        )
    }

    fun dot(at: ScreenPoint, radius: Float, rgba: FloatArray) {
        val r = radius + 1
        quad(
            floatArrayOf(at.x - r, at.y - r, at.x + r, at.y - r, at.x - r, at.y + r, at.x + r, at.y + r),
            floatArrayOf(-r, -r, r, -r, -r, r, r, r),
            radius, rgba,
        )
    }

    private fun quad(corners: FloatArray, local: FloatArray, half: Float, rgba: FloatArray) {
        val needed = used + 6 * FLOATS_PER_VERTEX
        if (needed > data.size) data = data.copyOf(data.size * 2)
        for (i in QUAD) {
            data[used++] = corners[i * 2]
            data[used++] = corners[i * 2 + 1]
            data[used++] = local[i * 2]
            data[used++] = local[i * 2 + 1]
            data[used++] = half
            for (c in rgba) data[used++] = c
        }
    }

    /** Draws everything added since the last call. */
    fun flush(width: Int, height: Int) {
        if (used == 0) return
        if (buffer.capacity() < data.size) buffer = floatBuffer(data.size)
        buffer.clear()
        buffer.put(data, 0, used)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(program)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "u_Size"), width.toFloat(), height.toFloat())
        attribute(position, 2, 0)
        attribute(shape, 3, 2)
        attribute(color, 4, 5)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, used / FLOATS_PER_VERTEX)
        for (a in intArrayOf(position, shape, color)) GLES20.glDisableVertexAttribArray(a)
        used = 0
    }

    private fun attribute(location: Int, size: Int, offset: Int) {
        buffer.position(offset)
        GLES20.glVertexAttribPointer(
            location, size, GLES20.GL_FLOAT, false, FLOATS_PER_VERTEX * Float.SIZE_BYTES, buffer,
        )
        GLES20.glEnableVertexAttribArray(location)
    }

    private companion object {
        const val FLOATS_PER_VERTEX = 9
        val QUAD = intArrayOf(0, 1, 2, 2, 1, 3)

        const val VERTEX = """
            uniform vec2 u_Size;
            attribute vec2 a_Position;
            attribute vec3 a_Shape;
            attribute vec4 a_Color;
            varying vec3 v_Shape;
            varying vec4 v_Color;
            void main() {
                vec2 ndc = a_Position / u_Size * 2.0 - 1.0;
                gl_Position = vec4(ndc.x, -ndc.y, 0.0, 1.0);
                v_Shape = a_Shape;
                v_Color = a_Color;
            }
        """
        const val FRAGMENT = """
            precision mediump float;
            varying vec3 v_Shape;
            varying vec4 v_Color;
            void main() {
                float edge = clamp(v_Shape.z + 0.5 - length(v_Shape.xy), 0.0, 1.0);
                gl_FragColor = vec4(v_Color.rgb, v_Color.a * edge);
            }
        """
    }
}
