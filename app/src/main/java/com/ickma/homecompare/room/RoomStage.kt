package com.ickma.homecompare.room

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.Bundle
import android.util.Log
import com.ickma.homecompare.BUNDLE_HOME_ID
import com.ickma.homecompare.NOTES_WINDOW_ID
import com.ickma.homecompare.data.HomeCatalog
import com.ickma.homecompare.data.NotesStore
import com.ickma.homecompare.data.TourState
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.closeStage
import kotlinx.coroutines.launch

private const val TAG = "HomeCompare/Room"
private const val ROOM_PANEL_ID = "room_panel"

/** The immersive room: a 360 photo around the user, plus a small panel in front. */
@Composable
fun RoomStage(initialHomeId: String?) {
    LaunchedEffect(initialHomeId) { initialHomeId?.let { TourState.select(it) } }
    DisposableEffect(Unit) {
        TourState.setInRoom(true)
        onDispose { TourState.setInRoom(false) }
    }
    val homeId by TourState.currentHomeId.collectAsStateWithLifecycle()
    // A new SpatialView for each home, so the sphere is rebuilt when the user switches homes.
    key(homeId) { PanoramaView(homeId) }
}

@Composable
private fun PanoramaView(homeId: String) {
    val context = LocalContext.current
    val home = HomeCatalog.find(homeId) ?: return
    val room = home.rooms.first()

    SpatialView(
        attachments = { AttachmentPanel(id = ROOM_PANEL_ID) { RoomPanel(homeId) } },
        initial = { content, attachments ->
            val sphere =
                try {
                    PanoramaSphere.create(context, room.panoramaAsset, room.yawOffsetDeg).also {
                        content.addEntity(it)
                        Log.i(TAG, "Panorama loaded: ${room.panoramaAsset}")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Panorama failed: ${room.panoramaAsset}", e)
                    null
                }
            // Same pattern as the official PICO Spatial Video sample: the attachment panel
            // becomes a child of the main entity. Position is relative to the sphere center
            // (eye height), so the panel sits low and in front of the user.
            attachments.entity(ROOM_PANEL_ID)?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0f, -0.55f, -0.9f))
                }
                sphere?.addChild(this)
            }
        },
    )
}

@Composable
private fun RoomPanel(homeId: String) {
    val home = HomeCatalog.find(homeId) ?: return
    val notes by NotesStore.notes.collectAsStateWithLifecycle()
    val homeNotes = notes[homeId]
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()

    Column(
        modifier =
            Modifier.width(520.dp)
                .background(Color(0xCC111827), RoundedCornerShape(24.dp))
                .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(home.title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            "${home.rooms.first().name} · ${home.priceLabel} · ${home.sizeLabel}",
            fontSize = 18.sp,
            color = Color(0xFFD1D5DB),
        )
        Text(
            "Checklist: ${homeNotes?.checkedCount ?: 0} of 5",
            fontSize = 18.sp,
            color = Color(0xFFD1D5DB),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    navigator.openWindowContainer(
                        NOTES_WINDOW_ID,
                        homeId,
                        Bundle().apply { putString(BUNDLE_HOME_ID, homeId) },
                    )
                }
            ) {
                Text("Notes")
            }
            HomeCatalog.homes
                .filter { it.id != homeId }
                .forEach { other ->
                    Button(onClick = { TourState.select(other.id) }) { Text("Go to ${other.title}") }
                }
            Button(onClick = { scope.launch { closeStage() } }) { Text("Leave") }
        }
    }
}
