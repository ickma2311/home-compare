package com.ickma.homecompare

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ickma.homecompare.room.RoomStage
import com.ickma.homecompare.ui.HomeListScreen
import com.ickma.homecompare.ui.NotesWindow
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.Immersion
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.foundation.dsl.WorldScale
import com.pico.spatial.ui.platform.resize.ContainerResizeType

/** Window container id of the notes window. One instance per home, so notes sit side by side. */
const val NOTES_WINDOW_ID = "notes"

/** Stage id of the immersive 360 room. */
const val ROOM_STAGE_ID = "room"

/** Bundle key for the home id passed between containers. */
const val BUNDLE_HOME_ID = "home_id"

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        // Window 1: the list of homes (size and style come from AndroidManifest.xml).
        DefaultWindowContainer {
            PicoTheme { HomeListScreen(Modifier.windowConstraints(width = 1100.dp, height = 760.dp)) }
        }

        // Window 2: notes and checklist for one home.
        WindowContainer(
            id = NOTES_WINDOW_ID,
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 560.dp, height = 760.dp, depth = 0.dp),
            resizeType = ContainerResizeType.ContentMinSize,
            worldScale = WorldScale.Dynamic,
            enableMaterialBackground = true,
        ) {
            PicoTheme {
                NotesWindow(
                    homeId = bundle?.getString(BUNDLE_HOME_ID),
                    modifier = Modifier.windowConstraints(width = 560.dp, height = 760.dp),
                )
            }
        }

        // Stage: the user stands inside the 360 photo of a room.
        Stage(id = ROOM_STAGE_ID, immersion = Immersion(default = 100, min = 0, max = 100)) {
            PicoTheme { RoomStage(initialHomeId = bundle?.getString(BUNDLE_HOME_ID)) }
        }
    }
