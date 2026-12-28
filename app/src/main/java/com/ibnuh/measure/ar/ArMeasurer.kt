package com.ibnuh.measure.ar

import android.content.Context
import android.hardware.display.DisplayManager
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import android.view.Display
import com.google.ar.core.Anchor
import com.google.ar.core.Camera
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.NotTrackingException
import com.google.ar.core.exceptions.ResourceExhaustedException
import com.google.ar.core.exceptions.SessionPausedException
import com.ibnuh.measure.core.Projection
import com.ibnuh.measure.core.ScreenPoint
import com.ibnuh.measure.core.Sketch
import com.ibnuh.measure.core.Vec3
import com.ibnuh.measure.core.centroid
import com.ibnuh.measure.core.lerp
import com.ibnuh.measure.core.planeBasis
import com.ibnuh.measure.core.polygonArea
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

enum class Hint { STARTING, FIND_SURFACE, FIRST_POINT, DARK, FAST, PLAIN, CAMERA_BUSY, NONE }

/** A measured value and where its label belongs on screen. */
data class Reading(val at: ScreenPoint, val value: Float, val kind: Kind) {
    enum class Kind { LENGTH, LIVE_LENGTH, AREA }
}

data class MeasureStatus(
    val hint: Hint = Hint.STARTING,
    val canPlace: Boolean = false,
    val canUndo: Boolean = false,
    val isEmpty: Boolean = true,
    val snapped: Boolean = false,
)

/**
 * Runs the AR session: draws the camera image and the sketch over it, and turns the middle
 * of the screen into a point in the room. [resume], [pause] and [close] belong on the main
 * thread; everything else about the session happens on the GL thread.
 */
class ArMeasurer(private val context: Context) : GLSurfaceView.Renderer {

    private val _status = MutableStateFlow(MeasureStatus())
    val status: StateFlow<MeasureStatus> = _status.asStateFlow()

    private val _readings = MutableStateFlow<List<Reading>>(emptyList())
    /** Updated every frame. */
    val readings: StateFlow<List<Reading>> = _readings.asStateFlow()

    @Volatile private var session: Session? = null
    @Volatile private var running = false
    private val actions = ConcurrentLinkedQueue<() -> Unit>()
    private val density = context.resources.displayMetrics.density

    // Only touched on the GL thread.
    private var background: CameraBackground? = null
    private var shapes: ShapeBatch? = null
    private var width = 0
    private var height = 0
    private var rotation = -1
    private var sketch = Sketch()
    private var nextId = 0L
    private val anchors = mutableMapOf<Long, Anchor>()
    private val positions = mutableMapOf<Long, Vec3>()
    private var target: Target? = null

    /** Where a new point would go. */
    private class Target(
        val position: Vec3,
        val normal: Vec3,
        /** Set when the target is a point that is already in the sketch. */
        val existing: Long? = null,
        val hit: HitResult? = null,
    )

    /** Starts the session, creating it the first time. ARCore must already be installed. */
    fun resume() {
        val s = session ?: Session(context).also { created ->
            created.configure(
                Config(created).apply {
                    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    focusMode = Config.FocusMode.AUTO
                    planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                    lightEstimationMode = Config.LightEstimationMode.DISABLED
                    if (created.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                        depthMode = Config.DepthMode.AUTOMATIC
                    }
                },
            )
            session = created
        }
        s.resume()
        running = true
    }

    /** Call after the GL view has paused, so no frame is being drawn. */
    fun pause() {
        running = false
        session?.pause()
        _readings.value = emptyList()
        _status.value = MeasureStatus()
    }

    fun close() {
        running = false
        session?.close()
        session = null
    }

    fun placePoint() {
        actions += ::placeAtTarget
    }

    fun undo() {
        actions += { sketch = sketch.undo(); dropUnusedAnchors() }
    }

    fun clear() {
        actions += { sketch = Sketch(); dropUnusedAnchors() }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Also runs after the GL context was lost, so always start over.
        background = CameraBackground()
        shapes = ShapeBatch()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h)
        width = w
        height = h
        rotation = -1
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val session = session ?: return
        val background = background ?: return
        if (!running) return

        val frame = try {
            updateDisplayGeometry(session)
            session.setCameraTextureName(background.textureId)
            session.update()
        } catch (_: SessionPausedException) {
            return
        } catch (_: CameraNotAvailableException) {
            show(Hint.CAMERA_BUSY)
            return
        }
        background.draw(frame)

        val camera = frame.camera
        if (camera.trackingState != TrackingState.TRACKING) {
            actions.clear()
            target = null
            show(hintFor(camera.trackingFailureReason))
            return
        }

        updatePositions()
        val projection = projectionOf(camera)
        target = findTarget(frame, projection)
        while (true) (actions.poll() ?: break)()

        drawSketch(projection, camera)
        _readings.value = readings(projection)
        _status.value = MeasureStatus(
            hint = when {
                target == null -> Hint.FIND_SURFACE
                sketch.isEmpty -> Hint.FIRST_POINT
                else -> Hint.NONE
            },
            canPlace = target != null,
            canUndo = sketch.canUndo,
            isEmpty = sketch.isEmpty,
            snapped = target?.existing != null,
        )
    }

    private fun show(hint: Hint) {
        _readings.value = emptyList()
        _status.value = MeasureStatus(hint, isEmpty = sketch.isEmpty)
    }

    private fun hintFor(reason: TrackingFailureReason) = when (reason) {
        TrackingFailureReason.INSUFFICIENT_LIGHT -> Hint.DARK
        TrackingFailureReason.EXCESSIVE_MOTION -> Hint.FAST
        TrackingFailureReason.INSUFFICIENT_FEATURES -> Hint.PLAIN
        TrackingFailureReason.CAMERA_UNAVAILABLE -> Hint.CAMERA_BUSY
        else -> Hint.FIND_SURFACE
    }

    private fun updateDisplayGeometry(session: Session) {
        val now = context.getSystemService(DisplayManager::class.java)
            .getDisplay(Display.DEFAULT_DISPLAY).rotation
        if (now != rotation) {
            rotation = now
            session.setDisplayGeometry(now, width, height)
        }
    }

    private fun projectionOf(camera: Camera): Projection {
        val view = FloatArray(16)
        val lens = FloatArray(16)
        val both = FloatArray(16)
        camera.getViewMatrix(view, 0)
        camera.getProjectionMatrix(lens, 0, 0.05f, 50f)
        Matrix.multiplyMM(both, 0, lens, 0, view, 0)
        return Projection(both, width, height)
    }

    /** ARCore keeps correcting anchors as it learns the room, so read them every frame. */
    private fun updatePositions() {
        for ((id, anchor) in anchors) {
            if (anchor.trackingState == TrackingState.TRACKING) positions[id] = anchor.pose.position()
        }
    }

    private fun findTarget(frame: Frame, projection: Projection): Target? {
        val center = projection.center
        val hit = findHit(frame, center)

        val nearest = sketch.points
            .filter { it != sketch.pending }
            .mapNotNull { id -> projection.toScreen(positions.getValue(id))?.let { id to it.distanceTo(center) } }
            .minByOrNull { it.second }
        if (nearest != null && nearest.second < SNAP_DP * density) {
            val normal = hit?.hitPose?.up() ?: Vec3(0f, 1f, 0f)
            return Target(positions.getValue(nearest.first), normal, existing = nearest.first)
        }

        if (hit == null) return null
        val raw = Target(hit.hitPose.position(), hit.hitPose.up(), hit = hit)
        // Steady the reticle against hand shake, but jump at once when it moves to another surface.
        val last = target?.takeIf { it.existing == null } ?: return raw
        if (last.position.distanceTo(raw.position) > STEADY_RANGE) return raw
        return Target(
            lerp(last.position, raw.position, STEADY_RATE),
            lerp(last.normal, raw.normal, STEADY_RATE).normalized(),
            hit = hit,
        )
    }

    private fun findHit(frame: Frame, at: ScreenPoint): HitResult? {
        val hits = frame.hitTest(at.x, at.y).filter { hit ->
            when (val t = hit.trackable) {
                is Plane -> t.isPoseInPolygon(hit.hitPose) && t.subsumedBy == null
                is DepthPoint -> true
                is Point -> t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL
                else -> false
            } && hit.trackable.trackingState == TrackingState.TRACKING
        }
        // A plane averages many points. Prefer it to a single point that is about as far away.
        val first = hits.firstOrNull() ?: return null
        val plane = hits.firstOrNull { it.trackable is Plane } ?: return first
        return if (plane.distance <= first.distance * 1.03f + 0.02f) plane else first
    }

    private fun placeAtTarget() {
        val target = target ?: return
        val id = target.existing ?: run {
            val pose = Pose.makeTranslation(target.position.x, target.position.y, target.position.z)
            val plane = target.hit?.trackable as? Plane
            val anchor = try {
                plane?.createAnchor(pose) ?: session?.createAnchor(pose) ?: return
            } catch (e: NotTrackingException) {
                Log.w(TAG, "Lost tracking while placing a point", e)
                return
            } catch (e: ResourceExhaustedException) {
                Log.w(TAG, "Too many points", e)
                return
            }
            val new = nextId++
            anchors[new] = anchor
            positions[new] = target.position
            new
        }
        sketch = sketch.place(id)
        dropUnusedAnchors()
    }

    private fun dropUnusedAnchors() {
        val used = sketch.points
        for (id in anchors.keys - used) {
            anchors.remove(id)?.detach()
            positions.remove(id)
        }
    }

    private fun readings(projection: Projection): List<Reading> = buildList {
        fun addLength(a: Vec3, b: Vec3, kind: Reading.Kind) {
            projection.visibleMiddle(a, b)?.let { add(Reading(it, a.distanceTo(b), kind)) }
        }
        for (outline in sketch.outlines) {
            val corners = outline.map(positions::getValue)
            val area = polygonArea(corners) ?: continue
            projection.toScreen(corners.centroid())?.let { add(Reading(it, area, Reading.Kind.AREA)) }
        }
        for ((from, to) in sketch.segments) {
            addLength(positions.getValue(from), positions.getValue(to), Reading.Kind.LENGTH)
        }
        val start = sketch.pending?.let(positions::getValue)
        val end = target?.position
        if (start != null && end != null) {
            addLength(start, end, Reading.Kind.LIVE_LENGTH)
        }
    }

    private fun drawSketch(projection: Projection, camera: Camera) {
        val shapes = shapes ?: return
        fun line(a: Vec3, b: Vec3, dp: Float, color: FloatArray) {
            val (p, q) = projection.toScreen(a, b) ?: return
            shapes.line(p, q, dp * density, color)
        }
        fun dot(at: Vec3, dp: Float, color: FloatArray) {
            projection.toScreen(at)?.let { shapes.dot(it, dp * density, color) }
        }

        val lines = sketch.segments.map { positions.getValue(it.from) to positions.getValue(it.to) }
        val live = sketch.pending?.let(positions::getValue)?.let { a -> target?.let { a to it.position } }
        for ((a, b) in lines + listOfNotNull(live)) {
            line(a, b, 5f, SHADOW)
            line(a, b, 3f, WHITE)
        }
        for (id in sketch.points) {
            dot(positions.getValue(id), 6.5f, SHADOW)
            dot(positions.getValue(id), 5f, WHITE)
        }

        val target = target
        if (target == null) {
            shapes.dot(projection.center, 3f * density, FAINT)
        } else {
            val color = if (target.existing != null) YELLOW else WHITE
            // Lies on the surface, sized to look the same from any distance.
            val radius = target.position.distanceTo(camera.pose.position()) * RETICLE_SIZE
            val (u, v) = planeBasis(target.normal)
            val ring = List(RING_STEPS + 1) { i ->
                val angle = i * 2 * Math.PI.toFloat() / RING_STEPS
                target.position + u * (cos(angle) * radius) + v * (sin(angle) * radius)
            }
            for (i in 0 until RING_STEPS) line(ring[i], ring[i + 1], 2.5f, color)
            dot(target.position, 3f, color)
        }
        shapes.flush(width, height)
    }

    private fun Pose.position() = Vec3(tx(), ty(), tz())
    private fun Pose.up() = yAxis.let { Vec3(it[0], it[1], it[2]) }

    private companion object {
        const val TAG = "ArMeasurer"
        const val SNAP_DP = 22f
        const val STEADY_RANGE = 0.05f
        const val STEADY_RATE = 0.35f
        const val RETICLE_SIZE = 0.07f
        const val RING_STEPS = 48
        val WHITE = floatArrayOf(1f, 1f, 1f, 1f)
        val YELLOW = floatArrayOf(1f, 0.79f, 0.2f, 1f)
        val SHADOW = floatArrayOf(0f, 0f, 0f, 0.35f)
        val FAINT = floatArrayOf(1f, 1f, 1f, 0.6f)
    }
}
