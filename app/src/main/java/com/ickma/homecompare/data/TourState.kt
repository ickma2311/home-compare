package com.ickma.homecompare.data

import kotlinx.coroutines.flow.MutableStateFlow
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
}
