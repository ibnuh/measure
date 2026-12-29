package com.ibnuh.measure.ar

import android.opengl.GLES11Ext
import android.opengl.GLES20
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import com.ibnuh.measure.core.ScreenPoint
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin

/** A circle on the screen, in pixels. */
class Circle(val at: ScreenPoint, val radius: Float)

/** Fills the view with the camera image. Create it on the GL thread. */
internal class CameraBackground {
    val textureId: Int = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]

    private val program = linkProgram(VERTEX, FRAGMENT)
    private val position = GLES20.glGetAttribLocation(program, "a_Position")
    private val texCoord = GLES20.glGetAttribLocation(program, "a_TexCoord")
    private val corners = floatBuffer(8).apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); rewind() }
    private val texCoords = floatBuffer(8)
    private val fanCorners = floatBuffer(2 * FAN)
    private val fanTexCoords = floatBuffer(2 * FAN)
    private var needsCoords = true

    init {
        val target = GLES11Ext.GL_TEXTURE_EXTERNAL_OES
        GLES20.glBindTexture(target, textureId)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    }

    fun draw(frame: Frame) {
        if (needsCoords || frame.hasDisplayGeometryChanged()) {
            corners.rewind()
            texCoords.rewind()
            frame.transformCoordinates2d(
                Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, corners,
                Coordinates2d.TEXTURE_NORMALIZED, texCoords,
            )
            needsCoords = false
        }
        // Zero until the camera delivers its first image.
        if (frame.timestamp == 0L) return

        corners.rewind()
        texCoords.rewind()
        drawImage(corners, texCoords, GLES20.GL_TRIANGLE_STRIP, 4)
    }

    private fun drawImage(corners: FloatBuffer, texCoords: FloatBuffer, mode: Int, count: Int) {
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, corners)
        GLES20.glVertexAttribPointer(texCoord, 2, GLES20.GL_FLOAT, false, 0, texCoords)
        GLES20.glEnableVertexAttribArray(position)
        GLES20.glEnableVertexAttribArray(texCoord)
        GLES20.glDrawArrays(mode, 0, count)
        GLES20.glDisableVertexAttribArray(position)
        GLES20.glDisableVertexAttribArray(texCoord)
    }

    /** Draws the middle of the image again, [zoom] times larger, in a circle. Call after [draw]. */
    fun drawMagnified(circle: Circle, zoom: Float, width: Int, height: Int) {
        for (i in 0 until FAN) {
            // The first vertex is the middle of the circle.
            val angle = (i - 1) * 2 * Math.PI.toFloat() / (FAN - 2)
            val dx = if (i == 0) 0f else cos(angle) * circle.radius
            val dy = if (i == 0) 0f else sin(angle) * circle.radius
            fanCorners.put(2 * i, (circle.at.x + dx) / width * 2 - 1)
            fanCorners.put(2 * i + 1, 1 - (circle.at.y + dy) / height * 2)
            // The image lies on the screen without perspective, so its corners give every point.
            val right = 0.5f + dx / zoom / width
            val up = 0.5f - dy / zoom / height
            for (k in 0..1) {
                val start = texCoords.get(k)
                fanTexCoords.put(
                    2 * i + k,
                    start + (texCoords.get(2 + k) - start) * right + (texCoords.get(4 + k) - start) * up,
                )
            }
        }
        drawImage(fanCorners, fanTexCoords, GLES20.GL_TRIANGLE_FAN, FAN)
    }

    private companion object {
        const val FAN = 66

        const val VERTEX = """
            attribute vec4 a_Position;
            attribute vec2 a_TexCoord;
            varying vec2 v_TexCoord;
            void main() {
                gl_Position = a_Position;
                v_TexCoord = a_TexCoord;
            }
        """
        const val FRAGMENT = """#extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform samplerExternalOES u_Texture;
            varying vec2 v_TexCoord;
            void main() { gl_FragColor = texture2D(u_Texture, v_TexCoord); }
        """
    }
}
