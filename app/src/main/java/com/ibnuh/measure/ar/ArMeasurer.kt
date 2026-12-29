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
import com.ibnuh.measure.core.AimFilter
import com.ibnuh.measure.core.Hit
import com.ibnuh.measure.core.Projection
import com.ibnuh.measure.core.Ray
import com.ibnuh.measure.core.ScreenPoint
import com.ibnuh.measure.core.SettleCheck
import com.ibnuh.measure.core.Sketch
import com.ibnuh.measure.core.Surface
import com.ibnuh.measure.core.Vec3
import com.ibnuh.measure.core.centerRay
import com.ibnuh.measure.core.centroid
import com.ibnuh.measure.core.isHidden
import com.ibnuh.measure.core.pickHit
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

enum class Hint { STARTING, FIND_SURFACE, SETTLING, FIRST_POINT, LOST_START, DARK, FAST, PLAIN, CAMERA_BUSY, NONE }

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

    // Only touched on the GL thread, or in pause when it is stopped.
    private var background: CameraBackground? = null
    private var shapes: ShapeBatch? = null
    private var width = 0
    private var height = 0
    private var rotation = -1
    private var sketch = Sketch()
    private var nextId = 0L
    private val anchors = mutableMapOf<Long, Anchor>()
    private val positions = mutableMapOf<Long, Vec3>()
    private val aim = AimFilter()
    private val settle = SettleCheck()
    private var target: Target? = null

    /** The aim when the finger came down on the add button, before the tap could shake it. */
    private var pressed: Target? = null
    private var pressedAt = 0L

    /** When tracking was lost, or 0 while it works. */
    private var lostAt = 0L

    /** Where a new point would go. */
    private class Target(
        val position: Vec3,
        val normal: Vec3,
        /** False while AR is still working out where things are. */
        val ready: Boolean,
        /** Set when the target is a point that is already in the sketch. */
        val existing: Long? = null,
        val plane: Plane? = null,
    )

    /** Starts the session, creating it the first time. ARCore must already be installed. */
    fun resume() {
        val s = session ?: Session(context).also { created ->
            created.configure(
                Config(created).apply {
                    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    // Google advises this for tracking: refocusing changes how the lens sees the room.
                    focusMode = Config.FocusMode.FIXED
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
        target = null
        pressed = null
        aim.clear()
        settle.reset()
        _readings.value = emptyList()
        _status.value = MeasureStatus()
    }

    fun close() {
        running = false
        session?.close()
        session = null
    }

    /** Call when the finger comes down on the add button. [placePoint] follows if it is a tap. */
    fun pressPoint() {
        actions += {
            pressed = target?.takeIf { it.ready }
            pressedAt = System.nanoTime()
        }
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
            pressed = null
            aim.clear()
            // A short dropout does not undo what AR has learned about the room.
            val now = System.nanoTime()
            if (lostAt == 0L) lostAt = now
            if (now - lostAt > LOST_TIME) settle.reset()
            show(hintFor(camera.trackingFailureReason))
            return
        }

        lostAt = 0L

        updatePositions()
        val view = FloatArray(16).also { camera.getViewMatrix(it, 0) }
        val lens = FloatArray(16).also { camera.getProjectionMatrix(it, 0, 0.05f, 50f) }
        val projection = projectionOf(view, lens)
        target = findTarget(frame, session, projection, centerRay(view, lens))
        while (true) (actions.poll() ?: break)()

        drawSketch(projection, camera)
        _readings.value = readings(projection)
        val startLost = sketch.pending != null && sketch.pending !in positions
        _status.value = MeasureStatus(
            hint = when {
                startLost -> Hint.LOST_START
                target == null -> Hint.FIND_SURFACE
                target?.ready == false -> Hint.SETTLING
                sketch.isEmpty -> Hint.FIRST_POINT
                else -> Hint.NONE
            },
            canPlace = target?.ready == true && !startLost,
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

    private fun projectionOf(view: FloatArray, lens: FloatArray): Projection {
        val both = FloatArray(16)
        Matrix.multiplyMM(both, 0, lens, 0, view, 0)
        return Projection(both, width, height)
    }

    /**
     * ARCore keeps correcting anchors as it learns the room, so read them every frame. A point
     * it has lost sight of has no position: the old one no longer fits the others.
     */
    private fun updatePositions() {
        for ((id, anchor) in anchors) {
            if (anchor.trackingState == TrackingState.TRACKING) positions[id] = anchor.pose.position()
            else positions.remove(id)
        }
    }

    private fun findTarget(frame: Frame, session: Session, projection: Projection, ray: Ray): Target? {
        val now = System.nanoTime()
        val center = projection.center
        val surfaces = session.getAllTrackables(Plane::class.java)
            .filter { it.trackingState == TrackingState.TRACKING && it.subsumedBy == null }
            .map { it.toSurface() }
        settle.update(now, ray.origin, surfaces)
        val hit = aim.add(now, ray, pickHit(ray, surfaces, findDepth(frame, center)))

        val nearest = sketch.points
            .filter { it != sketch.pending }
            .mapNotNull { id ->
                val at = positions[id] ?: return@mapNotNull null
                // Next to an edge the aim is often on what lies behind, so only skip hidden points.
                if (hit != null && isHidden(at, ray, hit)) return@mapNotNull null
                projection.toScreen(at)?.let { Triple(id, at, it.distanceTo(center)) }
            }
            .minByOrNull { it.third }
        if (nearest != null && nearest.third < SNAP_DP * density) {
            return Target(nearest.second, hit?.normal ?: Vec3(0f, 1f, 0f), ready = true, existing = nearest.first)
        }
        if (hit == null) return null
        return Target(hit.position, hit.normal, ready = settle.isSettled(now, hit), plane = hit.surface as Plane?)
    }

    private fun Plane.toSurface(): Surface {
        val pose = centerPose
        val corners = polygon
        val outline = List(corners.limit() / 2) { i ->
            val p = pose.transformPoint(floatArrayOf(corners.get(2 * i), 0f, corners.get(2 * i + 1)))
            Vec3(p[0], p[1], p[2])
        }
        return Surface(this, pose.position(), pose.up(), outline)
    }

    /** The nearest single measurement, from the depth image or a tracked detail in the picture. */
    private fun findDepth(frame: Frame, at: ScreenPoint): Hit? = frame.hitTest(at.x, at.y).firstOrNull { hit ->
        val t = hit.trackable
        t.trackingState == TrackingState.TRACKING &&
            (t is DepthPoint || (t is Point && t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL))
    }?.let { Hit(it.hitPose.position(), it.hitPose.up(), surface = null) }

    private fun placeAtTarget() {
        val steady = pressed?.takeIf {
            System.nanoTime() - pressedAt < TAP_TIME && (it.existing == null || it.existing in positions)
        }
        pressed = null
        val target = steady ?: target?.takeIf { it.ready } ?: return
        // Never measure from a point that is lost right now.
        if (sketch.pending != null && sketch.pending !in positions) return
        val id = target.existing ?: run {
            val pose = Pose.makeTranslation(target.position.x, target.position.y, target.position.z)
            val anchor = try {
                target.plane?.takeIf { it.trackingState == TrackingState.TRACKING }?.createAnchor(pose) ?: session?.createAnchor(pose) ?: return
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
            val corners = outline.mapNotNull(positions::get).takeIf { it.size == outline.size } ?: continue
            val area = polygonArea(corners) ?: continue
            projection.toScreen(corners.centroid())?.let { add(Reading(it, area, Reading.Kind.AREA)) }
        }
        for ((from, to) in sketch.segments) {
            addLength(positions[from] ?: continue, positions[to] ?: continue, Reading.Kind.LENGTH)
        }
        val start = sketch.pending?.let(positions::get)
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

        val lines = sketch.segments.mapNotNull { (from, to) ->
            positions[from]?.let { a -> positions[to]?.let { b -> a to b } }
        }
        val live = sketch.pending?.let(positions::get)?.let { a -> target?.let { a to it.position } }
        for ((a, b) in lines + listOfNotNull(live)) {
            line(a, b, 5f, SHADOW)
            line(a, b, 3f, WHITE)
        }
        for (id in sketch.points) {
            val at = positions[id] ?: continue
            dot(at, 6.5f, SHADOW)
            dot(at, 5f, WHITE)
        }

        val target = target
        if (target == null) {
            shapes.dot(projection.center, 3f * density, FAINT)
        } else {
            val color = when {
                !target.ready -> FAINT
                target.existing != null -> YELLOW
                else -> WHITE
            }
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
        const val SNAP_DP = 18f

        /** Holding the button longer than this means the aim may have moved on purpose. */
        const val TAP_TIME = 600_000_000L
        const val LOST_TIME = 1_000_000_000L
        const val RETICLE_SIZE = 0.07f
        const val RING_STEPS = 48
        val WHITE = floatArrayOf(1f, 1f, 1f, 1f)
        val YELLOW = floatArrayOf(1f, 0.79f, 0.2f, 1f)
        val SHADOW = floatArrayOf(0f, 0f, 0f, 0.35f)
        val FAINT = floatArrayOf(1f, 1f, 1f, 0.6f)
    }
}
