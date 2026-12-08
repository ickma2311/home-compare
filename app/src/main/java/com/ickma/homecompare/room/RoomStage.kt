package com.ickma.homecompare.room

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ickma.homecompare.data.Direction
import com.ickma.homecompare.data.Format
import com.ickma.homecompare.data.Home
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.data.Pin
import com.ickma.homecompare.data.Room
import com.ickma.homecompare.data.TourState
import com.ickma.homecompare.ui.ChoiceButton
import com.ickma.homecompare.ui.DangerButton
import com.ickma.homecompare.ui.Nav
import com.ickma.homecompare.ui.Palette
import com.ickma.homecompare.ui.PlainButton
import com.ickma.homecompare.ui.PrimaryButton
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

private const val TAG = "HomeCompare/Room"
private const val ROOM_PANEL_ID = "room_panel"
private const val PIN_PREFIX = "pin:"

/** Pin labels float this far from the user, in meters. Closer than the photo, so they stay on top. */
private const val PIN_DISTANCE_M = 2.5f

/**
 * Position of the room panel, in meters, relative to the eye. 0.2.0 had it at 0.55 m down and
 * 0.9 m away (about 31 degrees below the eye line), so the panel was at the bottom edge of the
 * view and the user had to look down to find "Pin where I look". Now its center is about 12
 * degrees below the eye line: the top rows are in the default view, and the photo in front of
 * the user is still free.
 */
private const val PANEL_DOWN_M = 0.22f
private const val PANEL_DISTANCE_M = 1.0f

/** One nudge step of a pin, in degrees. */
private const val NUDGE_DEG = 5f

/** The immersive room: a 360 photo around the user, pin labels, and a control panel in front. */
@Composable
fun RoomStage(initialHomeId: String?, initialRoomId: String?) {
    LaunchedEffect(initialHomeId, initialRoomId) {
        if (initialHomeId != null && TourState.target.value == null) TourState.select(initialHomeId, initialRoomId)
    }
    DisposableEffect(Unit) {
        TourState.setInRoom(true)
        onDispose { TourState.setInRoom(false) }
    }

    // Head pose, to put a pin where the user looks. Not every device or emulator gives it.
    val hmd = remember { HMDTrackingProvider() }
    DisposableEffect(hmd) {
        try {
            Log.i(TAG, "Head tracking start: ${hmd.start()}, support: ${hmd.supportState}")
        } catch (e: Exception) {
            Log.w(TAG, "Head tracking not available", e)
        }
        onDispose { runCatching { hmd.stop() } }
    }

    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val target by TourState.target.collectAsStateWithLifecycle()
    val home = data.home(target?.homeId ?: initialHomeId)
    val room = home?.rooms?.firstOrNull { it.id == target?.roomId } ?: home?.rooms?.firstOrNull()
    val selectedPin = remember { mutableStateOf<String?>(null) }
    val message = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(home?.id, room?.id) { message.value = null }

    // The scene is built again only when the room or the set of pins changes. Pin moves, room
    // turns and text changes update the scene in place.
    val roomPins = if (home != null && room != null) home.pins.filter { it.roomId == room.id } else emptyList()
    key(home?.id, room?.id, room?.panorama, roomPins.map { it.id }) {
        RoomScene(home, room, roomPins, hmd, selectedPin, message)
    }
}

@Composable
private fun RoomScene(
    home: Home?,
    room: Room?,
    pins: List<Pin>,
    hmd: HMDTrackingProvider,
    selectedPin: MutableState<String?>,
    message: MutableState<String?>,
) {
    val context = LocalContext.current
    val loadError = remember { mutableStateOf(false) }
    // Filled when the scene is built; used to move things without a new build.
    var sphere by remember { mutableStateOf<Entity?>(null) }
    val pinEntities = remember { mutableStateMapOf<String, Entity>() }

    val texture = remember { arrayOfNulls<TextureResource>(1) }
    val disposed = remember { booleanArrayOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            disposed[0] = true
            texture[0]?.let(::closeLater)
        }
    }

    // Room turn: set the sphere yaw. Pins are children of the sphere, so they turn with it.
    val yaw = room?.yawOffsetDeg ?: 0f
    LaunchedEffect(sphere, yaw) {
        sphere?.components?.get(TransformComponent::class.java)?.setEulerAngles(EulerAngles(0f, yaw, 0f))
    }
    // Pin moves: set each label position and facing.
    val geometry = pins.map { Triple(it.id, it.yawDeg, it.pitchDeg) }
    LaunchedEffect(geometry, pinEntities.size) {
        geometry.forEach { (id, pinYaw, pinPitch) -> pinEntities[id]?.let { placePin(it, pinYaw, pinPitch) } }
    }

    SpatialView(
        attachments = {
            AttachmentPanel(id = ROOM_PANEL_ID) {
                RoomPanel(home?.id, room?.id, hmd, selectedPin, message, loadError)
            }
            pins.forEach { pin ->
                AttachmentPanel(id = PIN_PREFIX + pin.id) { PinLabel(home?.id, pin.id, selectedPin) }
            }
        },
        initial = { content, attachments ->
            // Root at eye height. It does not turn, so the panel stays in front of the user.
            val root = Entity()
            root.components[TransformComponent::class.java]?.setPosition(Vector3(0f, PanoramaSphere.EYE_HEIGHT_M, 0f))
            content.addEntity(root)

            val built =
                if (room == null) {
                    null
                } else {
                    try {
                        PanoramaSphere.create(context, room.panorama, room.yawOffsetDeg).also {
                            root.addChild(it.entity)
                            texture[0] = it.texture
                            // The scene closed while the photo loaded: free the texture now.
                            if (disposed[0]) closeLater(it.texture)
                            Log.i(TAG, "Panorama loaded: ${room.panorama}")
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        // Also catches OutOfMemoryError for a very large photo.
                        Log.e(TAG, "Panorama failed: ${room.panorama}", e)
                        loadError.value = true
                        null
                    }
                }

            attachments.entity(ROOM_PANEL_ID)?.apply {
                components[TransformComponent::class.java]?.setPosition(Vector3(0f, -PANEL_DOWN_M, -PANEL_DISTANCE_M))
                root.addChild(this)
            }

            // Pins are children of the sphere, so they turn with the photo.
            val sphereEntity = built?.entity
            if (sphereEntity != null) {
                pins.forEach { pin ->
                    attachments.entity(PIN_PREFIX + pin.id)?.let { label ->
                        placePin(label, pin.yawDeg, pin.pitchDeg)
                        sphereEntity.addChild(label)
                        pinEntities[pin.id] = label
                    }
                }
            }
            sphere = sphereEntity
        },
    )
}

/** Frees a GPU texture a moment after its scene is gone. */
private fun closeLater(texture: TextureResource) {
    Handler(Looper.getMainLooper()).postDelayed({ runCatching { texture.close() } }, 2_000)
}

private fun placePin(label: Entity, yawDeg: Float, pitchDeg: Float) {
    val p = Direction.toVector(yawDeg, pitchDeg, PIN_DISTANCE_M)
    label.components[TransformComponent::class.java]?.apply {
        setPosition(Vector3(p.x, p.y, p.z))
        // Turn the label to face the user at the center.
        setEulerAngles(EulerAngles(0f, -yawDeg, 0f))
    }
}

/** Yaw and pitch in room coordinates of where the user looks now. Null when the head pose is not known. */
private fun lookDirection(hmd: HMDTrackingProvider, room: Room): Direction.YawPitch? {
    val rotation =
        try {
            hmd.latestData?.hmdPose?.rotation
        } catch (e: Exception) {
            Log.w(TAG, "No head pose", e)
            null
        } ?: return null
    val forward = rotation.rotateVector(Vector3(0f, 0f, -1f))
    val world = Direction.fromVector(forward.x, forward.y, forward.z) ?: return null
    return Direction.YawPitch(Direction.worldToRoomYaw(world.yawDeg, room.yawOffsetDeg), world.pitchDeg)
}

@Composable
private fun PinLabel(homeId: String?, pinId: String, selectedPin: MutableState<String?>) {
    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val pin = data.home(homeId)?.pins?.firstOrNull { it.id == pinId } ?: return
    val selected = selectedPin.value == pinId
    Column(
        Modifier.widthIn(max = 360.dp)
            .background(if (selected) Color(0xEE1D4ED8) else Color(0xDD111827), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            "📍 " + pin.text.ifBlank { "New pin" },
            fontSize = 22.sp,
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RoomPanel(
    homeId: String?,
    roomId: String?,
    hmd: HMDTrackingProvider,
    selectedPin: MutableState<String?>,
    messageState: MutableState<String?>,
    loadError: MutableState<Boolean>,
) {
    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val nav = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val home = data.home(homeId)
    val room = home?.rooms?.firstOrNull { it.id == roomId }
    var message by messageState

    Column(
        modifier = Modifier.width(860.dp).background(Color(0xE6111827), RoundedCornerShape(28.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (home == null || room == null) {
            Text("This home has no 360 rooms now.", fontSize = 24.sp, color = Color.White)
            PrimaryButton("Leave room", { scope.launch { Nav.leaveRoom() } })
            return@Column
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(home.title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${room.name} · ${Format.price(home, data.settings)} · ${Format.facts(home, data.settings)}",
                    fontSize = 17.sp,
                    color = Palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PlainButton("Home window", { Nav.openHome(nav, home.id) })
            PrimaryButton("Leave", { scope.launch { Nav.leaveRoom() } })
        }
        if (loadError.value) Text("Cannot show this 360 photo. Delete the room and add the photo again.", fontSize = 16.sp, color = Palette.danger)

        // Pins. First after the title, so "Pin where I look" is near the eye line.
        val pins = home.pins.filter { it.roomId == room.id }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton("📍 Pin where I look", {
                val dir = lookDirection(hmd, room)
                val yaw = dir?.yawDeg ?: Direction.worldToRoomYaw(0f, room.yawOffsetDeg)
                val pitch = dir?.pitchDeg ?: 0f
                message = if (dir == null) "Head direction not known. The pin is in front. Move it with the arrows." else null
                selectedPin.value = HomeRepository.addPin(home.id, room.id, yaw, pitch)
            })
            Text("${pins.size} pins in this room", fontSize = 16.sp, color = Palette.muted)
        }
        message?.let { Text(it, fontSize = 15.sp, color = Palette.warn) }
        if (pins.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pins.forEach { p ->
                    ChoiceButton(p.text.ifBlank { "New pin" }.take(16), selectedPin.value == p.id, {
                        selectedPin.value = if (selectedPin.value == p.id) null else p.id
                    })
                }
            }
        }
        val pin = pins.firstOrNull { it.id == selectedPin.value }
        if (pin != null) PinEditor(home.id, pin, onDone = { selectedPin.value = null })

        // Rooms of this home.
        if (home.rooms.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Rooms", fontSize = 16.sp, color = Palette.muted)
                home.rooms.forEach { r ->
                    ChoiceButton(r.name, r.id == room.id, {
                        selectedPin.value = null
                        TourState.select(home.id, r.id)
                    })
                }
            }
        }
        // Other homes with 360 rooms.
        val others = data.homes.filter { it.id != home.id && it.rooms.isNotEmpty() }
        if (others.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Go to", fontSize = 16.sp, color = Palette.muted)
                others.forEach { other ->
                    PlainButton(other.title.take(22), {
                        selectedPin.value = null
                        TourState.select(other.id, null)
                    })
                }
            }
        }

    }
}

@Composable
private fun PinEditor(homeId: String, pin: Pin, onDone: () -> Unit) {
    var text by remember(pin.id) { mutableStateOf(pin.text) }
    var confirmDelete by remember(pin.id) { mutableStateOf(false) }
    Column(
        Modifier.background(Palette.card, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextField(
            value = text,
            onValueChange = {
                text = it.take(200)
                HomeRepository.updatePin(homeId, pin.id) { p -> p.copy(text = text) }
            },
            placeholder = { Text("What is here? Example: crack in the wall") },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Move", fontSize = 16.sp, color = Palette.muted)
            PlainButton("←", { HomeRepository.updatePin(homeId, pin.id) { it.copy(yawDeg = it.yawDeg - NUDGE_DEG) } })
            PlainButton("→", { HomeRepository.updatePin(homeId, pin.id) { it.copy(yawDeg = it.yawDeg + NUDGE_DEG) } })
            PlainButton("↑", { HomeRepository.updatePin(homeId, pin.id) { it.copy(pitchDeg = it.pitchDeg + NUDGE_DEG) } })
            PlainButton("↓", { HomeRepository.updatePin(homeId, pin.id) { it.copy(pitchDeg = it.pitchDeg - NUDGE_DEG) } })
            if (!confirmDelete) {
                PlainButton("Delete pin", { confirmDelete = true })
            } else {
                DangerButton("Sure? Delete", {
                    HomeRepository.deletePin(homeId, pin.id)
                    onDone()
                })
            }
            PlainButton("Done", onDone)
        }
    }
}
