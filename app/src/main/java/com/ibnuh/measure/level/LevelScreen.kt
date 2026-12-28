package com.ibnuh.measure.level

import android.content.Context
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ibnuh.measure.R
import com.ibnuh.measure.core.Tilt
import com.ibnuh.measure.core.Vec3
import com.ibnuh.measure.core.lerp
import com.ibnuh.measure.ui.LevelGreen
import com.ibnuh.measure.ui.Pill
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun LevelScreen() {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val sensors = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember {
        sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }
    if (sensor == null) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.Center) {
            Pill(stringResource(R.string.level_no_sensor))
        }
        return
    }

    var raw by remember { mutableStateOf<Tilt?>(null) }
    var zero by remember { mutableStateOf<Tilt?>(null) }
    var displayTurn by remember { mutableFloatStateOf(0f) }

    // The rest of the app stays in portrait. The level follows the phone onto any edge.
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    }

    LifecycleResumeEffect(sensor) {
        var up: Vec3? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                val now = Vec3(x, y, z)
                // Surface.ROTATION_90 is 1 and so on, counting counterclockwise turns.
                displayTurn = (view.display?.rotation ?: 0) * 90f
                val smooth = up?.let { lerp(it, now, 0.2f) } ?: now
                up = smooth
                val tilt = Tilt.from(smooth, raw)
                // A zero set lying flat means nothing once the phone stands up.
                if (zero != null && zero!!::class != tilt::class) zero = null
                raw = tilt
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onPauseOrDispose { sensors.unregisterListener(listener) }
    }

    val tilt = raw?.relativeTo(zero) ?: return
    LaunchedEffect(tilt.isLevel) {
        if (tilt.isLevel) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    val background by animateColorAsState(if (tilt.isLevel) LevelGreen else Color.Black, label = "background")

    Box(
        Modifier
            .fillMaxSize()
            .background(background)
            .keepScreenOn()
            .clickable(interactionSource = null, indication = null) { zero = if (zero == null) raw else null },
        contentAlignment = Alignment.Center,
    ) {
        // Difference blending turns the number black where white is behind it.
        Box(
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // Tilt is in the phone's axes, so undo the display's rotation.
                rotate(-displayTurn) {
                    when (tilt) {
                        is Tilt.Upright -> drawGround(tilt)
                        is Tilt.Flat -> drawBubbles(tilt)
                    }
                }
            }
            val degrees = when (tilt) {
                is Tilt.Upright -> abs(tilt.degrees)
                is Tilt.Flat -> tilt.degrees
            }.roundToInt()
            Text(
                "$degrees°",
                Modifier.graphicsLayer { blendMode = BlendMode.Difference },
                color = Color.White,
                style = TextStyle(fontSize = 88.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum"),
            )
        }
        Pill(
            stringResource(if (zero == null) R.string.level_tap_to_zero else R.string.level_tap_to_reset),
            Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 24.dp),
        )
    }
}

/** White below a line that stays parallel to the ground. */
private fun DrawScope.drawGround(tilt: Tilt.Upright) {
    val reach = hypot(size.width, size.height)
    rotate(if (tilt.isLevel) tilt.nearestEdge else tilt.turn) {
        drawRect(Color.White, Offset(center.x - reach, center.y), Size(reach * 2, reach))
    }
}

/** Two circles that meet when the phone lies level. */
private fun DrawScope.drawBubbles(tilt: Tilt.Flat) {
    val radius = size.minDimension * 0.3f
    val limit = size.minDimension * 0.45f
    var offset = if (tilt.isLevel) Offset.Zero else Offset(tilt.right, -tilt.top) * (radius / 20f)
    offset *= limit / max(limit, offset.getDistance())
    drawCircle(Color.White, radius, center + offset)
    if (!tilt.isLevel) drawCircle(Color.White, radius, center - offset, blendMode = BlendMode.Difference)
}
