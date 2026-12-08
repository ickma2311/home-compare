package com.ickma.homecompare.data

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Which home and room the user tours now. Shared by the windows and the room stage. */
object TourState {
    data class Target(val homeId: String, val roomId: String?)

    private val _target = MutableStateFlow<Target?>(null)
    val target: StateFlow<Target?> = _target.asStateFlow()

    private val _inRoom = MutableStateFlow(false)
    val inRoom: StateFlow<Boolean> = _inRoom.asStateFlow()

    fun select(homeId: String, roomId: String? = null) {
        _target.value = Target(homeId, roomId)
    }

    fun setInRoom(value: Boolean) {
        _inRoom.value = value
    }

    /** The room panel asks the home list window to show again (it is minimized during a tour). */
    private val _listRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val listRequests: SharedFlow<Unit> = _listRequests

    /** One event for each tap on a "Tour" button, also when the user is in a room already. */
    private val _tourStarts = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val tourStarts: SharedFlow<Unit> = _tourStarts

    fun tourStarted() {
        _tourStarts.tryEmit(Unit)
    }

    /** Homes whose window holds text that is not saved yet. The tour does not close such a window. */
    private val unsavedDrafts = HashSet<String>()

    fun setUnsavedDraft(homeId: String, unsaved: Boolean) {
        if (unsaved) unsavedDrafts.add(homeId) else unsavedDrafts.remove(homeId)
    }

    fun hasUnsavedDraft(homeId: String): Boolean = homeId in unsavedDrafts

    fun requestHomeList() {
        _listRequests.tryEmit(Unit)
    }

    /** A home and the room of it that a tour shows. [room] is null when the home has no rooms. */
    data class Place(val home: Home, val room: Room?)

    /**
     * The home and room for [target]. A room id that the home does not have (or no room id) gives
     * the first room. Without a target, [fallbackHomeId] is the home. Null when the home is gone.
     */
    fun resolve(data: AppData, target: Target?, fallbackHomeId: String?): Place? {
        val home = data.home(target?.homeId ?: fallbackHomeId) ?: return null
        val room = home.rooms.firstOrNull { it.id == target?.roomId } ?: home.rooms.firstOrNull()
        return Place(home, room)
    }
}
