package com.ickma.homecompare.room

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.data.Pin
import com.ickma.homecompare.data.TourSettings
import com.ickma.homecompare.data.TourState
import com.ickma.homecompare.ui.ChoiceButton
import com.ickma.homecompare.ui.DangerButton
import com.ickma.homecompare.ui.Nav
import com.ickma.homecompare.ui.Palette
import com.ickma.homecompare.ui.PlainButton
import com.ickma.homecompare.ui.PrimaryButton
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.launch

private const val TAG = "HomeCompare/Room"

/** One nudge step of a pin, in degrees. */
private const val NUDGE_DEG = 5f

/**
 * The immersive room: a 360 photo around the user, pin labels, and a control panel in front.
 * The scene is built one time ([RoomStageState]). A new room, a new pin and a view turn change
 * it in place.
 */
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

    val context = LocalContext.current
    val nav = LocalSpatialNavigator.current
    val stage = remember { RoomStageState(initialHomeId) }
    DisposableEffect(stage) {
        stage.start()
        onDispose { stage.dispose() }
    }
    LaunchedEffect(stage) { stage.runFrames() }

    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val target by TourState.target.collectAsStateWithLifecycle()
    val place = TourState.resolve(data, target, initialHomeId)
    val home = place?.home
    val room = place?.room

    // Settings apply at once, also during "Look around".
    LaunchedEffect(stage, data.settings.lookSpeedDegPerSec) { stage.setLookSpeed(data.settings.lookSpeedDegPerSec) }
    LaunchedEffect(stage, data.settings.pinLabelScale) { stage.setPinScale(data.settings.pinLabelScale) }
    val fadeMs = rememberUpdatedState(data.settings.photoFadeMs)

    // The tour of a home starts: close the window of that home, so it does not cover the room.
    // "Home window" on the room panel opens it again.
    // A window with typed text that is not saved yet (a visit draft) stays open.
    LaunchedEffect(home?.id) {
        val id = home?.id ?: return@LaunchedEffect
        if (HomeRepository.data.value.settings.closeHomeWindowInTour && !TourState.hasUnsavedDraft(id)) {
            runCatching { Nav.closeHome(nav, id) }.onFailure { Log.w(TAG, "Cannot close the home window", it) }
        }
    }
    LaunchedEffect(home?.id, room?.id) {
        stage.message.value = null
        stage.selectedPin.value = null
    }

    // The photo. The old photo stays in the scene until the new one is ready.
    LaunchedEffect(stage.ready, home?.id, room?.id, room?.panorama) {
        if (stage.ready) stage.showRoom(context, home?.id, room, fadeMs.value)
    }

    // Pins and the saved room yaw follow the room whose photo is in the scene.
    val shown = stage.shown
    val shownHome = data.home(shown?.homeId)
    val shownRoom = shownHome?.rooms?.firstOrNull { it.id == shown?.roomId }
    val pins = if (shownHome != null && shownRoom != null) shownHome.pins.filter { it.roomId == shownRoom.id } else emptyList()
    LaunchedEffect(shown, shownRoom?.yawOffsetDeg) { shownRoom?.let { stage.setBaseYaw(it.yawOffsetDeg) } }
    LaunchedEffect(stage.ready, pins.map { Triple(it.id, it.yawDeg, it.pitchDeg) }) {
        if (stage.ready) stage.setPins(pins)
    }
    LaunchedEffect(stage.ready, stage.panelHidden) { stage.applyPanelPosition() }

    SpatialView(
        attachments = {
            // The content reads its data from the stage state and the repository, not from values
            // captured here. So it stays correct when the SDK keeps a panel between updates.
            AttachmentPanel(id = ROOM_PANEL_ID) { RoomPanel(stage, hmd) }
            if (shown != null) pins.forEach { pin -> AttachmentPanel(id = shown.pinTag(pin.id)) { PinLabel(pin.id, stage) } }
        },
        // After each change of the attachments: put new pin labels in the scene.
        update = { _, _ -> stage.setPins(pins) },
        initial = { content, attachments ->
            stage.build(content, attachments)
            stage.setPins(pins)
        },
    )
}

/**
 * Yaw and pitch in room coordinates of where the user looks now. [sphereYawDeg] is the full turn
 * of the photo: the saved room yaw plus the temporary view yaw. Null when the head pose is not known.
 */
private fun lookDirection(hmd: HMDTrackingProvider, sphereYawDeg: Float): Direction.YawPitch? {
    val rotation =
        try {
            hmd.latestData?.hmdPose?.rotation
        } catch (e: Exception) {
            Log.w(TAG, "No head pose", e)
            null
        } ?: return null
    val forward = rotation.rotateVector(Vector3(0f, 0f, -1f))
    val world = Direction.fromVector(forward.x, forward.y, forward.z) ?: return null
    return Direction.YawPitch(Direction.worldToRoomYaw(world.yawDeg, sphereYawDeg), world.pitchDeg)
}

@Composable
private fun PinLabel(pinId: String, stage: RoomStageState) {
    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val pin = data.home(stage.shown?.homeId)?.pins?.firstOrNull { it.id == pinId } ?: return
    val selected = stage.selectedPin.value == pinId
    // Sizes are PIN_CONTENT_SCALE (1.5) times the sizes of version 0.2.1.
    Column(
        Modifier.widthIn(max = 540.dp)
            .background(if (selected) Color(0xEE1D4ED8) else Color(0xDD111827), RoundedCornerShape(24.dp))
            .padding(horizontal = 24.dp, vertical = 15.dp)
    ) {
        Text(
            "📍 " + pin.text.ifBlank { "New pin" },
            fontSize = 33.sp,
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RoomPanel(stage: RoomStageState, hmd: HMDTrackingProvider) {
    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val target by TourState.target.collectAsStateWithLifecycle()
    val nav = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    val place = TourState.resolve(data, target, stage.initialHomeId)
    val home = place?.home
    val room = place?.room
    var message by stage.message
    val selectedPin = stage.selectedPin

    if (stage.panelHidden) {
        // The panel as a small pill, low in the view. The room is free for a look around.
        Row(Modifier.width(860.dp), horizontalArrangement = Arrangement.Center) {
            Row(
                Modifier.background(Color(0xE6111827), RoundedCornerShape(40.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlainButton("▲ Show", { stage.panelHidden = false })
                if (stage.looking) PlainButton("■ Stop", { stage.look(false) })
            }
        }
        return
    }

    Column(
        modifier = Modifier.width(860.dp).background(Color(0xE6111827), RoundedCornerShape(28.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (home == null || room == null) {
            Text("This home has no 360 rooms now.", fontSize = 24.sp, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Leave room", { scope.launch { Nav.leaveRoom() } })
                PlainButton("Home list", { TourState.requestHomeList() })
            }
            return@Column
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            PlainButton("Home list", { TourState.requestHomeList() })
            PlainButton("Home window", { Nav.openHome(nav, home.id) })
            PrimaryButton("Leave", { scope.launch { Nav.leaveRoom() } })
        }
        if (stage.loadError) Text("Cannot show this 360 photo. Delete the room and add the photo again.", fontSize = 16.sp, color = Palette.danger)

        // View: smooth turns, a slow look around, and hide this panel.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PlainButton("⟲ Turn left", { stage.turnBy(-TourSettings.TURN_STEP_DEG) })
            PlainButton("Turn right ⟳", { stage.turnBy(TourSettings.TURN_STEP_DEG) })
            ChoiceButton(if (stage.looking) "■ Stop" else "▶ Look around", stage.looking, { stage.look(!stage.looking) })
            Spacer(Modifier.weight(1f))
            PlainButton("▼ Hide", { stage.panelHidden = true })
        }

        // Pins. Near the top, so "Pin where I look" is near the eye line.
        val pins = home.pins.filter { it.roomId == room.id }
        // A pin needs the photo of this room in the scene (not the old photo during a load).
        val photoReady = stage.shown?.isRoom(home.id, room.id) == true
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(
                "📍 Pin where I look",
                {
                    // The photo turn is the saved room yaw plus the temporary view yaw.
                    val sphereYaw = room.yawOffsetDeg + stage.viewYawDeg()
                    val dir = lookDirection(hmd, sphereYaw)
                    val yaw = dir?.yawDeg ?: Direction.worldToRoomYaw(0f, sphereYaw)
                    val pitch = dir?.pitchDeg ?: 0f
                    message = if (dir == null) "Head direction not known. The pin is in front. Move it with the arrows." else null
                    selectedPin.value = HomeRepository.addPin(home.id, room.id, yaw, pitch)
                },
                enabled = photoReady,
            )
            Text(
                if (stage.loading) "Loading the 360 photo…" else "${Format.pins(pins.size)} in this room",
                fontSize = 16.sp,
                color = Palette.muted,
            )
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
