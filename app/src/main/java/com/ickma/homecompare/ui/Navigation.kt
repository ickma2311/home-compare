package com.ickma.homecompare.ui

import android.os.Bundle
import com.ickma.homecompare.BUNDLE_HOME_ID
import com.ickma.homecompare.BUNDLE_ROOM_ID
import com.ickma.homecompare.COMPARE_WINDOW_ID
import com.ickma.homecompare.HOME_WINDOW_ID
import com.ickma.homecompare.ROOM_STAGE_ID
import com.ickma.homecompare.SETTINGS_WINDOW_ID
import com.ickma.homecompare.data.TourState
import com.pico.spatial.ui.platform.containers.SpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.closeStage

/** All window and stage moves in one place. */
object Nav {
    fun openHome(nav: SpatialNavigator, homeId: String) =
        nav.openWindowContainer(HOME_WINDOW_ID, homeId, Bundle().apply { putString(BUNDLE_HOME_ID, homeId) })

    fun closeHome(nav: SpatialNavigator, homeId: String) = nav.closeWindowContainer(HOME_WINDOW_ID, homeId)

    fun openCompare(nav: SpatialNavigator) = nav.openWindowContainer(COMPARE_WINDOW_ID, COMPARE_WINDOW_ID, Bundle())

    fun openSettings(nav: SpatialNavigator) = nav.openWindowContainer(SETTINGS_WINDOW_ID, SETTINGS_WINDOW_ID, Bundle())

    /** Enters the room, or switches the room when the user is already inside. */
    suspend fun tour(nav: SpatialNavigator, homeId: String, roomId: String?) {
        TourState.select(homeId, roomId)
        if (!TourState.inRoom.value) {
            nav.openStage(
                ROOM_STAGE_ID,
                StageStyle.Full,
                Bundle().apply {
                    putString(BUNDLE_HOME_ID, homeId)
                    putString(BUNDLE_ROOM_ID, roomId)
                },
            )
        }
    }

    suspend fun leaveRoom() = closeStage()
}
