package com.ibnuh.measure.measure

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.RectF
import android.net.Uri
import android.opengl.GLSurfaceView
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ibnuh.measure.R
import com.ibnuh.measure.ar.Hint
import com.ibnuh.measure.ar.Reading
import com.ibnuh.measure.core.Units
import com.ibnuh.measure.ui.Notice
import com.ibnuh.measure.ui.Pill
import com.ibnuh.measure.ui.RoundButton
import kotlinx.coroutines.launch

@Composable
fun MeasureScreen(model: MeasureViewModel) {
    val activity = LocalActivity.current ?: return
    val setup by model.setup.collectAsStateWithLifecycle()

    fun cameraAllowed() =
        ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    var allowed by remember { mutableStateOf(cameraAllowed()) }
    val askForCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        // Android stops showing the dialog after repeated refusals; settings is the only way left.
        if (!granted && !activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)),
            )
        }
    }

    // Permission and ARCore can both change while the app is in the background.
    LifecycleResumeEffect(model) {
        allowed = cameraAllowed()
        model.checkArCore()
        onPauseOrDispose { }
    }

    when {
        setup == Setup.UNSUPPORTED -> Notice(R.string.unsupported_title, R.string.unsupported_body)
        !allowed -> Notice(R.string.permission_title, R.string.permission_body, R.string.permission_action) {
            askForCamera.launch(Manifest.permission.CAMERA)
        }
        setup == Setup.NEEDS_ARCORE -> Notice(R.string.install_title, R.string.install_body, R.string.install_action) {
            model.installArCore(activity)
        }
        setup == Setup.FAILED -> Notice(R.string.error_title, R.string.error_body, R.string.error_action, model::retry)
        setup == Setup.READY -> ArView(model)
    }
}

@Composable
private fun ArView(model: MeasureViewModel) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val measurer = model.measurer
    val status by measurer.status.collectAsStateWithLifecycle()
    val settings by model.settings.settings.collectAsStateWithLifecycle()
    val units = settings.units
    val painter = remember(density) { LabelPainter(density) }
    var selected by remember { mutableStateOf<Reading?>(null) }

    val glView = remember {
        GLSurfaceView(context).apply {
            preserveEGLContextOnPause = true
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8, 8, 8, 8, 0, 0)
            setRenderer(measurer)
            keepScreenOn = true
        }
    }
    LifecycleResumeEffect(glView) {
        val running = model.resumeMeasuring()
        if (running) glView.onResume()
        onPauseOrDispose {
            // The view first: it waits for the frame being drawn.
            glView.onPause()
            if (running) measurer.pause()
        }
    }

    LaunchedEffect(status.snapped) {
        if (status.snapped) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView({ glView }, Modifier.fillMaxSize())
        Labels(model, painter, units) { selected = it }

        val undo = @Composable {
            RoundButton(R.drawable.ic_undo, R.string.undo, measurer::undo, enabled = status.canUndo)
        }
        val clear = @Composable {
            RoundButton(
                R.drawable.ic_clear, R.string.clear, measurer::clear, enabled = !status.isEmpty && status.canUndo,
            )
        }
        val switchUnits = @Composable {
            RoundButton(
                R.drawable.ic_ruler, R.string.switch_units,
                onClick = { model.settings.update { copy(units = units.other) } },
            )
        }
        val addPoint = @Composable {
            RoundButton(
                R.drawable.ic_add, R.string.add_point,
                onClick = {
                    measurer.placePoint()
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                },
                onPress = measurer::pressPoint,
                enabled = status.canPlace, prominent = true, size = 76.dp,
            )
        }
        val takePhoto = @Composable {
            RoundButton(
                R.drawable.ic_photo, R.string.take_photo,
                onClick = {
                    val readings = measurer.readings.value
                    scope.launch {
                        val saved = savePhoto(context.applicationContext, glView) { painter.draw(it, readings, units) }
                        val message = if (saved) R.string.photo_saved else R.string.photo_failed
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }

        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            hintText(status.hint)?.let {
                Pill(it, Modifier.align(Alignment.TopCenter).padding(top = if (landscape) 0.dp else 72.dp))
            }
            if (landscape) {
                // Along the sides: under the middle, the add button would cover the reticle.
                Column(Modifier.align(Alignment.TopStart), Arrangement.spacedBy(16.dp)) {
                    undo()
                    clear()
                }
                Column(
                    Modifier.align(Alignment.CenterEnd),
                    Arrangement.spacedBy(20.dp),
                    Alignment.CenterHorizontally,
                ) {
                    switchUnits()
                    addPoint()
                    takePhoto()
                }
            } else {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    undo()
                    clear()
                }
                // Leaves room for the tab bar underneath.
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 72.dp),
                    Arrangement.SpaceBetween,
                    Alignment.CenterVertically,
                ) {
                    switchUnits()
                    addPoint()
                    takePhoto()
                }
            }
        }
    }

    selected?.let { ReadingDialog(it, units, onClose = { selected = null }) }
}

@Composable
private fun Labels(model: MeasureViewModel, painter: LabelPainter, units: Units, onTap: (Reading) -> Unit) {
    val readings = model.measurer.readings.collectAsStateWithLifecycle()
    val currentUnits by rememberUpdatedState(units)
    val slop = with(LocalDensity.current) { 8.dp.toPx() }
    Canvas(
        Modifier.fillMaxSize().pointerInput(painter) {
            detectTapGestures { tap ->
                readings.value.lastOrNull {
                    it.kind != Reading.Kind.LIVE_LENGTH &&
                        RectF(painter.bounds(it, currentUnits, size.width)).apply { inset(-slop, -slop) }.contains(tap.x, tap.y)
                }?.let(onTap)
            }
        },
    ) {
        // Reading the state here means a new frame redraws without recomposing.
        drawIntoCanvas { painter.draw(it.nativeCanvas, readings.value, units) }
    }
}

@Composable
private fun ReadingDialog(reading: Reading, units: Units, onClose: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val value = units.format(reading)
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(stringResource(if (reading.kind == Reading.Kind.AREA) R.string.area else R.string.length))
        },
        text = {
            Text("$value\n${units.other.format(reading)}", style = MaterialTheme.typography.headlineSmall)
        },
        confirmButton = {
            TextButton({
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(value, value)))
                    onClose()
                }
            }) { Text(stringResource(R.string.copy)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.done)) } },
    )
}

@Composable
private fun hintText(hint: Hint): String? = when (hint) {
    Hint.STARTING -> R.string.hint_starting
    Hint.FIND_SURFACE -> R.string.hint_find_surface
    Hint.SETTLING -> R.string.hint_settling
    Hint.LOST_START -> R.string.hint_lost_start
    Hint.FIRST_POINT -> R.string.hint_first_point
    Hint.DARK -> R.string.hint_dark
    Hint.FAST -> R.string.hint_fast
    Hint.PLAIN -> R.string.hint_plain
    Hint.CAMERA_BUSY -> R.string.hint_camera_busy
    Hint.NONE -> null
}?.let { stringResource(it) }
