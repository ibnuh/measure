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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ibnuh.measure.R
import com.ibnuh.measure.ar.ArMeasurer
import com.ibnuh.measure.ar.Circle
import com.ibnuh.measure.ar.Hint
import com.ibnuh.measure.ar.Reading
import com.ibnuh.measure.core.ScreenPoint
import com.ibnuh.measure.core.Units
import com.ibnuh.measure.saved.NameDialog
import com.ibnuh.measure.saved.SavedStore
import com.ibnuh.measure.ui.Notice
import com.ibnuh.measure.ui.Pill
import com.ibnuh.measure.ui.RoundButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MeasureScreen(model: MeasureViewModel, onOpenSaved: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val setup by model.setup.collectAsStateWithLifecycle()

    fun cameraAllowed() =
        ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    var allowed by remember { mutableStateOf(cameraAllowed()) }
    fun refusedOnce() = activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
    var refusedBefore by rememberSaveable { mutableStateOf(false) }
    val askForCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        when {
            granted -> model.settings.cameraRefused = false
            refusedOnce() -> model.settings.cameraRefused = true
            // Refused for good earlier, so Android showed no dialog; settings is the only way left.
            model.settings.cameraRefused && !refusedBefore -> activity.startActivity(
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
        !allowed -> Notice(R.string.permission_title, R.string.permission_body, R.string.permission_action, footer = R.string.arcore_notice) {
            refusedBefore = refusedOnce()
            askForCamera.launch(Manifest.permission.CAMERA)
        }
        setup == Setup.NEEDS_ARCORE -> Notice(R.string.install_title, R.string.install_body, R.string.install_action, footer = R.string.arcore_notice) {
            model.installArCore(activity)
        }
        setup == Setup.FAILED -> Notice(R.string.error_title, R.string.error_body, R.string.error_action, onAction = model::retry)
        setup == Setup.READY -> ArView(model, onOpenSaved)
    }
}

@Composable
private fun ArView(model: MeasureViewModel, onOpenSaved: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val measurer = model.measurer
    val status by measurer.status.collectAsStateWithLifecycle()
    val settings by model.settings.settings.collectAsStateWithLifecycle()
    val saved by model.saved.items.collectAsStateWithLifecycle()
    val units = settings.units
    val painter = remember(density) { LabelPainter(density.density, density.fontScale) }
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

    // Stays a moment longer, because tapping it can shake the aim off the point.
    var movable by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(status.movable, status.hint == Hint.NONE) {
        if (status.movable == null && status.hint == Hint.NONE) delay(1500)
        movable = status.movable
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
        val openSaved = @Composable {
            if (saved.isNotEmpty()) RoundButton(R.drawable.ic_saved, R.string.saved, onOpenSaved)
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
                    // In the model's scope, so leaving the screen does not lose the photo.
                    model.viewModelScope.launch {
                        val saved = measurer.withoutAim {
                            val readings = measurer.readings.value
                            savePhoto(context.applicationContext, glView) { painter.draw(it, readings, units) }
                        }
                        val message = if (saved) R.string.photo_saved else R.string.photo_failed
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }

        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            if (settings.magnifier) {
                MagnifierSpace(measurer, Modifier.align(if (landscape) Alignment.BottomStart else Alignment.TopCenter))
            }
            hintText(status.hint)?.let {
                // Below the buttons in the corners, and the magnifier when it is on.
                val top = if (landscape) 0.dp else MAGNIFIER_SIZE + 16.dp
                Pill(it, Modifier.align(Alignment.TopCenter).padding(top = top).semantics { liveRegion = LiveRegionMode.Polite })
            }
            movable?.let { point ->
                Button(
                    onClick = {
                        measurer.movePoint(point)
                        movable = null
                    },
                    Modifier.align(Alignment.BottomCenter).padding(bottom = if (landscape) 64.dp else 164.dp),
                ) { Text(stringResource(R.string.move_point)) }
            }
            if (landscape) {
                // Along the sides: under the middle, the add button would cover the reticle.
                Column(Modifier.align(Alignment.TopStart), Arrangement.spacedBy(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        undo()
                        openSaved()
                    }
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
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        undo()
                        openSaved()
                    }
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

    selected?.let { ReadingDialog(it, units, model.saved, onClose = { selected = null }) }
}

private val MAGNIFIER_SIZE = 120.dp

/** Keeps a place free for the magnifier, which [measurer] draws together with the camera image. */
@Composable
private fun MagnifierSpace(measurer: ArMeasurer, modifier: Modifier) {
    DisposableEffect(measurer) { onDispose { measurer.magnifier = null } }
    Spacer(
        modifier.size(MAGNIFIER_SIZE).onGloballyPositioned {
            val box = it.boundsInRoot()
            measurer.magnifier = Circle(ScreenPoint(box.center.x, box.center.y), box.width / 2)
        },
    )
}

@Composable
private fun Labels(model: MeasureViewModel, painter: LabelPainter, units: Units, onTap: (Reading) -> Unit) {
    val readings = model.measurer.readings.collectAsStateWithLifecycle()
    val currentUnits by rememberUpdatedState(units)
    val slop = with(LocalDensity.current) { 8.dp.toPx() }

    // The labels are only a drawing, so tell screen readers what is on it.
    val finished by remember {
        derivedStateOf { readings.value.filter { it.kind != Reading.Kind.LIVE_LENGTH } }
    }
    val spoken by remember { derivedStateOf { finished.map { currentUnits.format(it) } } }
    var news by remember { mutableStateOf("") }
    LaunchedEffect(model) { model.measurer.finished.collect { news = currentUnits.length(it) } }
    Spacer(Modifier.size(1.dp).semantics { contentDescription = news; liveRegion = LiveRegionMode.Polite })
    val description = stringResource(R.string.measurements, spoken.joinToString())
    val openLabel = stringResource(R.string.open_measurement)
    val spokenModifier = if (spoken.isEmpty()) Modifier else Modifier.semantics {
        contentDescription = description
        customActions = spoken.mapIndexed { i, value ->
            CustomAccessibilityAction("$openLabel $value") { finished.getOrNull(i)?.let(onTap) != null }
        }
    }

    Canvas(
        Modifier.fillMaxSize().then(spokenModifier).pointerInput(painter) {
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
private fun ReadingDialog(reading: Reading, units: Units, store: SavedStore, onClose: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val value = units.format(reading)
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        NameDialog(
            R.string.save_title, "",
            onSave = { store.add(reading.value, reading.isArea, it) },
            onClose = onClose,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(stringResource(if (reading.isArea) R.string.area else R.string.length))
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
            TextButton({ naming = true }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.done)) } },
    )
}

@Composable
private fun hintText(hint: Hint): String? = when (hint) {
    Hint.STARTING -> R.string.hint_starting
    Hint.FIND_SURFACE -> R.string.hint_find_surface
    Hint.SETTLING -> R.string.hint_settling
    Hint.MOVING -> R.string.hint_moving
    Hint.LOST_START -> R.string.hint_lost_start
    Hint.FIRST_POINT -> R.string.hint_first_point
    Hint.DARK -> R.string.hint_dark
    Hint.FAST -> R.string.hint_fast
    Hint.PLAIN -> R.string.hint_plain
    Hint.CAMERA_BUSY -> R.string.hint_camera_busy
    Hint.NONE -> null
}?.let { stringResource(it) }
