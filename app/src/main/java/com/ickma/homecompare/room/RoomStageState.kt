package com.ickma.homecompare.room

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ickma.homecompare.data.Direction
import com.ickma.homecompare.data.Pin
import com.ickma.homecompare.data.Room
import com.ickma.homecompare.data.TourSettings
import com.ickma.homecompare.data.ViewTurn
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System as EcsSystem
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialViewAttachments
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine

private const val TAG = "HomeCompare/Room"

internal const val ROOM_PANEL_ID = "room_panel"
internal const val PIN_PREFIX = "pin:"

/** Pin labels float this far from the user, in meters. Closer than the photo, so they stay on top. */
private const val PIN_DISTANCE_M = 2.5f

/**
 * The pin label content is drawn at 1.5 times the size of version 0.2.1 (sharp text). The rest of
 * the size comes from the scale of the label entity.
 */
internal const val PIN_CONTENT_SCALE = 1.5f

/**
 * Position of the room panel, in meters, relative to the eye. Its center is about 12 degrees
 * below the eye line: the top rows are in the default view, and the photo in front of the user is
 * still free.
 */
private const val PANEL_DOWN_M = 0.22f
private const val PANEL_DISTANCE_M = 1.0f

/** The hidden panel (the "Show" pill) is about 32 degrees below the eye line: out of the main view. */
private const val PILL_DOWN_M = 0.62f

/** During a cross fade the new photo is a little nearer than the old photo, so it draws on top. */
private const val FADE_SCALE = 0.97f

/** The engine frame hook counts as alive when its last call is not older than this. */
private const val ENGINE_ALIVE_NS = 250_000_000L

/** After a change of the pin set, the app looks for the new label entities for this long. */
private const val PIN_RETRY_NS = 2_000_000_000L

/**
 * All state of the 360 room that lives as long as the stage: the photo spheres, the temporary
 * view turn, the pin labels and the panel state. The scene is built one time. A new room, a new
 * pin or a turn changes the scene in place, so the view never snaps back and never goes dark.
 *
 * Call everything on the main thread (Compose effects, button handlers and frame callbacks run
 * there). The PICO entity calls also need the main thread.
 */
internal class RoomStageState(val initialHomeId: String?) {
    /**
     * The room whose photo is in the scene now. During a photo load it is still the old room.
     * [showId] is new for each photo that goes into the scene. The pin labels use it in their
     * ids, so a room that the user comes back to gets new labels (the SDK can keep a label that
     * it destroyed under its old id).
     */
    data class Shown(val homeId: String, val roomId: String, val showId: Int) {
        fun isRoom(homeId: String, roomId: String) = this.homeId == homeId && this.roomId == roomId

        fun pinTag(pinId: String) = "$PIN_PREFIX$showId:$pinId"
    }

    // State that the panel shows.
    var ready by mutableStateOf(false)
        private set

    var shown by mutableStateOf<Shown?>(null)
        private set

    var loading by mutableStateOf(false)
        private set

    var loadError by mutableStateOf(false)
        private set

    var looking by mutableStateOf(false)
        private set

    var panelHidden by mutableStateOf(false)

    val selectedPin = mutableStateOf<String?>(null)
    val message = mutableStateOf<String?>(null)

    /** One photo sphere. [turn] is the view turn of this photo. */
    private class Layer(val built: PanoramaSphere.Built, val turn: ViewTurn, var baseYawDeg: Float, val fadeStartNs: Long, val fadeNs: Long) {
        var fading = fadeNs > 0L
        var appliedYawDeg = Float.NaN
    }

    private var root: Entity? = null
    private var pinRoot: Entity? = null
    private var panel: Entity? = null
    private var attachments: SpatialViewAttachments? = null

    /** The photo on top, and the photo under it during a cross fade. */
    private var current: Layer? = null
    private var old: Layer? = null

    /** The view turn of [current]. It exists also before the first photo. */
    private var turn = ViewTurn()
    private var lookSpeedDegPerSec = TourSettings.LOOK_SPEED_DEFAULT

    private val pinEntities = HashMap<String, Entity>()
    private var wantedPins: List<Pin> = emptyList()
    private var pinEntityScale = TourSettings.PIN_SCALE_DEFAULT / PIN_CONTENT_SCALE
    private var pinRetryUntilNs = 0L
    private var pinRootYawDeg = Float.NaN

    private var loadSerial = 0
    private var disposed = false

    // Frame drivers.
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var awake = true
    private var lastEngineTickNs = Long.MIN_VALUE / 2
    private var engineSeen = false

    // ---- Scene ---------------------------------------------------------------------------

    /** Builds the fixed part of the scene. Call one time, from `initial` of the SpatialView. */
    fun build(content: SpatialViewContent, attachments: SpatialViewAttachments) {
        // Root at eye height. It does not turn, so the panel stays in front of the user.
        val root = Entity()
        root.components[TransformComponent::class.java]?.setPosition(Vector3(0f, PanoramaSphere.EYE_HEIGHT_M, 0f))
        content.addEntity(root)
        // Pins are children of this entity. It turns with the photo.
        val pinRoot = Entity()
        root.addChild(pinRoot)
        this.root = root
        this.pinRoot = pinRoot
        this.attachments = attachments
        panel = attachments.entity(ROOM_PANEL_ID)?.also { root.addChild(it) }
        applyPanelPosition()
        ready = true
    }

    /** Moves the panel: in front of the user, or low (the "Show" pill) when it is hidden. */
    fun applyPanelPosition() {
        val down = if (panelHidden) PILL_DOWN_M else PANEL_DOWN_M
        panel?.components?.get(TransformComponent::class.java)?.setPosition(Vector3(0f, -down, -PANEL_DISTANCE_M))
    }

    /**
     * Shows the photo of [room]. The old photo stays until the new photo is ready, so there is no
     * dark gap. With [fadeMs] > 0 the new photo fades in over the old photo. A null room removes
     * the photo. A new call cancels an older call that still loads (structured concurrency).
     */
    suspend fun showRoom(context: Context, homeId: String?, room: Room?, fadeMs: Int) {
        val root = root ?: return
        val serial = ++loadSerial
        if (homeId == null || room == null) {
            // No room: also stop "Look around", so the next room does not start with a turn.
            look(false)
            clearLayers()
            shown = null
            loading = false
            loadError = false
            return
        }
        loading = true
        loadError = false
        try {
            val fade = fadeMs > 0
            val built = PanoramaSphere.create(context, room.panorama, room.yawOffsetDeg, fadeIn = fade)
            if (disposed) {
                release(built)
                return
            }
            val now = System.nanoTime()
            // The new photo starts at its main view. "Look around" goes on in the new room.
            val nextTurn = ViewTurn()
            if (turn.isLooking) nextTurn.startLook(now, lookSpeedDegPerSec)
            val layer = Layer(built, nextTurn, room.yawOffsetDeg, now, fadeMs * 1_000_000L)
            if (fade) setScale(built.entity, FADE_SCALE)

            // At most 2 photos: end a fade that still runs, then put the new photo on top.
            val previous = current
            if (previous != null && previous.fading) finishFade(previous)
            old?.let(::removeLayer)
            old = null
            root.addChild(built.entity)
            current = layer
            turn = nextTurn
            if (previous != null) {
                if (fade) old = previous else removeLayer(previous)
            }
            shown = Shown(homeId, room.id, serial)
            Log.i(TAG, "Panorama shown: ${room.panorama}, fade $fadeMs ms")
            poke()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Also catches OutOfMemoryError for a very large photo.
            Log.e(TAG, "Panorama failed: ${room.panorama}", e)
            if (serial == loadSerial) {
                clearLayers()
                shown = null
                loadError = true
            }
        } finally {
            if (serial == loadSerial) loading = false
        }
    }

    /** The saved yaw of the shown room changed (the "Turn" buttons in the home window). */
    fun setBaseYaw(yawDeg: Float) {
        current?.baseYawDeg = yawDeg
        poke()
    }

    private fun finishFade(layer: Layer) {
        layer.fading = false
        runCatching { PanoramaSphere.makeOpaque(layer.built) }.onFailure { Log.w(TAG, "Cannot end the fade", it) }
        setScale(layer.built.entity, 1f)
        old?.let(::removeLayer)
        old = null
    }

    private fun removeLayer(layer: Layer) {
        runCatching { layer.built.entity.removeFromParent() }
        release(layer.built)
    }

    private fun clearLayers() {
        current?.let(::removeLayer)
        old?.let(::removeLayer)
        current = null
        old = null
        turn = ViewTurn().also { if (looking) it.startLook(System.nanoTime(), lookSpeedDegPerSec) }
    }

    /** Frees the GPU memory of a photo a moment after it left the scene. */
    private fun release(built: PanoramaSphere.Built) {
        Handler(Looper.getMainLooper()).postDelayed({ built.close() }, 2_000)
    }

    // ---- View turn -----------------------------------------------------------------------

    /** The temporary view yaw now, in degrees. Add it to the saved room yaw. */
    fun viewYawDeg(): Float = turn.yawAt(System.nanoTime())

    /** An eased turn by [deltaDeg]. Stops "Look around". */
    fun turnBy(deltaDeg: Float) {
        val now = System.nanoTime()
        turn.turnBy(deltaDeg, now, TourSettings.TURN_DURATION_MS * 1_000_000L)
        // The old photo of a cross fade stops too.
        old?.turn?.stop(now)
        looking = false
        poke()
    }

    /** Starts or stops "Look around". It starts only from this call (a tap), never by itself. */
    fun look(on: Boolean) {
        val now = System.nanoTime()
        if (on) {
            turn.startLook(now, lookSpeedDegPerSec)
        } else {
            turn.stop(now)
            old?.turn?.stop(now)
        }
        looking = on
        poke()
    }

    fun setLookSpeed(degPerSec: Float) {
        lookSpeedDegPerSec = TourSettings.lookSpeed(degPerSec)
        if (turn.isLooking) {
            turn.startLook(System.nanoTime(), lookSpeedDegPerSec)
            poke()
        }
    }

    // ---- Pins ----------------------------------------------------------------------------

    /** Sets the pins of the shown room. New label entities go under the pin root; old ones leave. */
    fun setPins(pins: List<Pin>) {
        wantedPins = pins
        if (!placePins()) {
            // The label entity of a new pin can come a frame later than the pin.
            pinRetryUntilNs = System.nanoTime() + PIN_RETRY_NS
            poke()
        }
    }

    fun setPinScale(settingScale: Float) {
        pinEntityScale = TourSettings.pinScale(settingScale) / PIN_CONTENT_SCALE
        placePins()
    }

    /** Returns true when each wanted pin has its label entity in the scene. */
    private fun placePins(): Boolean {
        val source = attachments ?: return true
        val parent = pinRoot ?: return true
        var complete = true
        val ids = HashSet<String>()
        for (pin in wantedPins) {
            ids += pin.id
            val tag = shown?.pinTag(pin.id)
            val label = if (tag == null) null else runCatching { source.entity(tag) }.getOrNull()
            if (label == null) {
                complete = false
                continue
            }
            val before = pinEntities[pin.id]
            if (before !== label) {
                // The label of an earlier showing of this room leaves the scene.
                if (before != null) runCatching { before.removeFromParent() }
                parent.addChild(label)
                pinEntities[pin.id] = label
            }
            val p = Direction.toVector(pin.yawDeg, pin.pitchDeg, PIN_DISTANCE_M)
            label.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(p.x, p.y, p.z))
                // Turn the label to face the user at the center.
                setEulerAngles(EulerAngles(0f, -pin.yawDeg, 0f))
                setScaleVector(Vector3(pinEntityScale, pinEntityScale, pinEntityScale))
            }
        }
        val each = pinEntities.entries.iterator()
        while (each.hasNext()) {
            val entry = each.next()
            if (entry.key !in ids) {
                runCatching { entry.value.removeFromParent() }
                each.remove()
            }
        }
        return complete
    }

    // ---- Frames --------------------------------------------------------------------------

    /**
     * Applies the scene state for the time [nowNs]. Returns true while something still moves.
     * All motion is a function of time, so a late or lost frame never changes the speed.
     */
    private fun onFrame(nowNs: Long): Boolean {
        if (disposed) return false
        return try {
            frame(nowNs)
        } catch (e: Throwable) {
            // Motion stops here. Show that on the panel too: the button goes back to "Look around".
            Log.w(TAG, "Frame update failed", e)
            runCatching { turn.stop(nowNs) }
            looking = false
            false
        }
    }

    private fun frame(nowNs: Long): Boolean {
        var busy = false
        if (pinRetryUntilNs != 0L) {
            if (placePins() || nowNs > pinRetryUntilNs) pinRetryUntilNs = 0L else busy = true
        }
        current?.let { layer ->
            val yaw = layer.baseYawDeg + layer.turn.yawAt(nowNs)
            if (yaw != layer.appliedYawDeg) {
                setYaw(layer.built.entity, yaw)
                layer.appliedYawDeg = yaw
            }
            if (yaw != pinRootYawDeg) {
                pinRoot?.let { setYaw(it, yaw) }
                pinRootYawDeg = yaw
            }
            if (layer.fading) {
                val t = ((nowNs - layer.fadeStartNs).toDouble() / layer.fadeNs).coerceIn(0.0, 1.0)
                if (t >= 1.0) {
                    finishFade(layer)
                } else {
                    layer.built.material.setOpacity(ViewTurn.ease(t).toFloat())
                    busy = true
                }
            }
            layer.turn.settle(nowNs)
            if (layer.turn.isMoving(nowNs)) busy = true
        }
        // The old photo of a cross fade keeps its own turn until it leaves.
        old?.let { layer ->
            val yaw = layer.baseYawDeg + layer.turn.yawAt(nowNs)
            if (yaw != layer.appliedYawDeg) {
                setYaw(layer.built.entity, yaw)
                layer.appliedYawDeg = yaw
            }
        }
        return busy
    }

    private fun setYaw(entity: Entity, yawDeg: Float) {
        entity.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, yawDeg, 0f))
    }

    private fun setScale(entity: Entity, scale: Float) {
        entity.components[TransformComponent::class.java]?.setScaleVector(Vector3(scale, scale, scale))
    }

    /** Something changed: run frames again. */
    private fun poke() {
        awake = true
        wake.trySend(Unit)
    }

    /**
     * The frame loop of the stage. It runs as long as the calling coroutine. It follows the
     * display frames (Choreographer) and sleeps when nothing moves. When the engine frame hook
     * ([RoomFrameSystem]) is alive, that hook applies the frames and this loop only waits.
     */
    suspend fun runFrames() {
        while (true) {
            val frameNs = awaitDisplayFrame()
            val engineAlive = abs(System.nanoTime() - lastEngineTickNs) < ENGINE_ALIVE_NS
            if (!engineAlive && awake) awake = onFrame(frameNs)
            if (!awake) {
                wake.receive()
                awake = true
            }
        }
    }

    private suspend fun awaitDisplayFrame(): Long =
        suspendCancellableCoroutine { continuation ->
            val choreographer = Choreographer.getInstance()
            val callback = Choreographer.FrameCallback { frameNs -> if (continuation.isActive) continuation.resume(frameNs) }
            choreographer.postFrameCallback(callback)
            continuation.invokeOnCancellation { choreographer.removeFrameCallback(callback) }
        }

    /** One frame of the PICO engine, for one scene. See [RoomFrameSystem]. */
    private fun engineFrame(context: SceneUpdateContext) {
        val scene = runCatching { root?.scene }.getOrNull()
        if (scene != null && context.scene !== scene) return
        lastEngineTickNs = System.nanoTime()
        if (!engineSeen) {
            engineSeen = true
            Log.i(TAG, "Frame driver: engine frames")
        }
        if (awake) awake = onFrame(lastEngineTickNs)
    }

    fun start() {
        active = this
        runCatching { EcsSystem.register(RoomFrameSystem::class.java) }
            .onFailure { Log.w(TAG, "No engine frame hook; the display frames drive the turn", it) }
    }

    fun dispose() {
        disposed = true
        if (active === this) {
            active = null
            runCatching { EcsSystem.unregister(RoomFrameSystem::class.java) }
        }
        current?.let(::removeLayer)
        old?.let(::removeLayer)
        current = null
        old = null
        pinEntities.clear()
    }

    companion object {
        private var active: RoomStageState? = null

        internal fun engineTick(context: SceneUpdateContext) {
            val stage = active ?: return
            // Entity calls need the main thread. On another thread the display frames do the work.
            if (Looper.myLooper() != Looper.getMainLooper()) return
            stage.engineFrame(context)
        }
    }
}

/**
 * Frame hook of the PICO engine (ECS system). The engine makes one object of this class and calls
 * [update] for each scene on each engine frame, so a turn moves in step with the rendered frames.
 */
class RoomFrameSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        RoomStageState.engineTick(context)
    }
}
