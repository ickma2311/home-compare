package com.ickma.homecompare

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ickma.homecompare.room.RoomStage
import com.ickma.homecompare.ui.CompareScreen
import com.ickma.homecompare.ui.HomeListScreen
import com.ickma.homecompare.ui.HomeScreen
import com.ickma.homecompare.ui.SettingsScreen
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

/** One window per home (instance key = home id), so homes sit side by side in space. */
const val HOME_WINDOW_ID = "home"
const val COMPARE_WINDOW_ID = "compare"
const val SETTINGS_WINDOW_ID = "settings"

/** Stage id of the immersive 360 room. */
const val ROOM_STAGE_ID = "room"

/** Bundle keys passed between containers. */
const val BUNDLE_HOME_ID = "home_id"
const val BUNDLE_ROOM_ID = "room_id"

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        // Window 1: all homes, with search, filter and sort. Size and style: AndroidManifest.xml.
        DefaultWindowContainer {
            PicoTheme { HomeListScreen(Modifier.windowConstraints(width = 1280.dp, height = 860.dp)) }
        }

        // Window 2: one home (details, rooms, checklist and notes, visit).
        WindowContainer(
            id = HOME_WINDOW_ID,
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 760.dp, height = 900.dp, depth = 0.dp),
            resizeType = ContainerResizeType.ContentMinSize,
            worldScale = WorldScale.Dynamic,
            enableMaterialBackground = true,
        ) {
            PicoTheme {
                HomeScreen(
                    homeId = bundle?.getString(BUNDLE_HOME_ID),
                    modifier = Modifier.windowConstraints(width = 760.dp, height = 900.dp),
                )
            }
        }

        // Window 3: compare table.
        WindowContainer(
            id = COMPARE_WINDOW_ID,
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 1400.dp, height = 820.dp, depth = 0.dp),
            resizeType = ContainerResizeType.ContentMinSize,
            worldScale = WorldScale.Dynamic,
            enableMaterialBackground = true,
        ) {
            PicoTheme { CompareScreen(Modifier.windowConstraints(width = 1400.dp, height = 820.dp)) }
        }

        // Window 4: checklist items, units, backup.
        WindowContainer(
            id = SETTINGS_WINDOW_ID,
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 700.dp, height = 860.dp, depth = 0.dp),
            resizeType = ContainerResizeType.ContentMinSize,
            worldScale = WorldScale.Dynamic,
            enableMaterialBackground = true,
        ) {
            PicoTheme { SettingsScreen(Modifier.windowConstraints(width = 700.dp, height = 860.dp)) }
        }

        // Stage: the user stands inside the 360 photo of a room.
        Stage(id = ROOM_STAGE_ID, immersion = Immersion(default = 100, min = 0, max = 100)) {
            PicoTheme {
                RoomStage(
                    initialHomeId = bundle?.getString(BUNDLE_HOME_ID),
                    initialRoomId = bundle?.getString(BUNDLE_ROOM_ID),
                )
            }
        }
    }
