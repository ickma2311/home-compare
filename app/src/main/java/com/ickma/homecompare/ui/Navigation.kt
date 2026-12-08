package com.ickma.homecompare.ui

import android.os.Bundle
import android.util.Log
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** All window and stage moves in one place. */
object Nav {
    fun openHome(nav: SpatialNavigator, homeId: String) =
        nav.openWindowContainer(HOME_WINDOW_ID, homeId, Bundle().apply { putString(BUNDLE_HOME_ID, homeId) })

    fun closeHome(nav: SpatialNavigator, homeId: String) = nav.closeWindowContainer(HOME_WINDOW_ID, homeId)

    fun openCompare(nav: SpatialNavigator) = nav.openWindowContainer(COMPARE_WINDOW_ID, COMPARE_WINDOW_ID, Bundle())

    fun openSettings(nav: SpatialNavigator) = nav.openWindowContainer(SETTINGS_WINDOW_ID, SETTINGS_WINDOW_ID, Bundle())

    /**
     * Scope for opening the stage. It is not the scope of a window: the window of the toured home
     * closes when the tour starts, and that must not cancel the call that opens the stage.
     */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Enters the room, or switches the room when the user is already inside. */
    fun tour(nav: SpatialNavigator, homeId: String, roomId: String?) {
        TourState.select(homeId, roomId)
        TourState.tourStarted()
        if (!TourState.inRoom.value) {
            scope.launch {
                try {
                    nav.openStage(
                        ROOM_STAGE_ID,
                        StageStyle.Full,
                        Bundle().apply {
                            putString(BUNDLE_HOME_ID, homeId)
                            putString(BUNDLE_ROOM_ID, roomId)
                        },
                    )
                } catch (e: Exception) {
                    Log.w("HomeCompare/Nav", "Cannot open the room", e)
                }
            }
        }
    }

    suspend fun leaveRoom() = closeStage()
}
