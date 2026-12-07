package com.ickma.homecompare.ui

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ickma.homecompare.BUNDLE_HOME_ID
import com.ickma.homecompare.NOTES_WINDOW_ID
import com.ickma.homecompare.ROOM_STAGE_ID
import com.ickma.homecompare.data.DEFAULT_CHECKLIST
import com.ickma.homecompare.data.Home
import com.ickma.homecompare.data.HomeCatalog
import com.ickma.homecompare.data.HomeNotes
import com.ickma.homecompare.data.NotesStore
import com.ickma.homecompare.data.TourState
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.closeStage
import kotlinx.coroutines.launch

/** Main window: the homes side by side, with price, size, checklist score and actions. */
@Composable
fun HomeListScreen(modifier: Modifier = Modifier) {
    val notes by NotesStore.notes.collectAsStateWithLifecycle()
    val currentHomeId by TourState.currentHomeId.collectAsStateWithLifecycle()
    val inRoom by TourState.inRoom.collectAsStateWithLifecycle()
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxSize().padding(36.dp)) {
        Text("Home Compare", fontSize = 40.sp, fontWeight = FontWeight.Bold)
        Text(
            "Step into each home in 360. Write notes next to you. Compare before you visit.",
            fontSize = 20.sp,
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            HomeCatalog.homes.forEach { home ->
                HomeCard(
                    home = home,
                    notes = notes[home.id] ?: HomeNotes(),
                    touring = inRoom && home.id == currentHomeId,
                    modifier = Modifier.weight(1f),
                    onTour = {
                        TourState.select(home.id)
                        if (!inRoom) {
                            scope.launch {
                                navigator.openStage(
                                    ROOM_STAGE_ID,
                                    StageStyle.Full,
                                    Bundle().apply { putString(BUNDLE_HOME_ID, home.id) },
                                )
                            }
                        }
                    },
                    onNotes = {
                        navigator.openWindowContainer(
                            NOTES_WINDOW_ID,
                            home.id,
                            Bundle().apply { putString(BUNDLE_HOME_ID, home.id) },
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        if (inRoom) {
            Button(onClick = { scope.launch { closeStage() } }) { Text("Leave the room") }
        }
    }
}

@Composable
private fun HomeCard(
    home: Home,
    notes: HomeNotes,
    touring: Boolean,
    modifier: Modifier = Modifier,
    onTour: () -> Unit,
    onNotes: () -> Unit,
) {
    val border = if (touring) Color(0x553B82F6) else Color(0x22FFFFFF)
    Column(
        modifier =
            modifier.background(border, RoundedCornerShape(28.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(home.title, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(home.priceLabel, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(home.sizeLabel, fontSize = 20.sp)
        Text(home.summary, fontSize = 18.sp)
        Text(
            "Checklist: ${notes.checkedCount} of ${DEFAULT_CHECKLIST.size}",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        val firstLine = notes.text.lineSequence().firstOrNull { it.isNotBlank() }
        Text(
            if (firstLine != null) "Note: $firstLine" else "No notes yet",
            fontSize = 16.sp,
            maxLines = 2,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(onClick = onTour) { Text(if (touring) "Touring now" else "Tour in 360") }
            Button(onClick = onNotes) { Text("Notes") }
        }
        Text(home.photoCredit, fontSize = 12.sp, color = Color(0x99FFFFFF))
    }
}
