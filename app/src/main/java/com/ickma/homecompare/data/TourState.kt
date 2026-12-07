package com.ickma.homecompare.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Which home the user is touring now. Shared by the list window, notes window and room stage. */
object TourState {
    private val _currentHomeId = MutableStateFlow(HomeCatalog.homes.first().id)
    val currentHomeId: StateFlow<String> = _currentHomeId.asStateFlow()

    private val _inRoom = MutableStateFlow(false)
    val inRoom: StateFlow<Boolean> = _inRoom.asStateFlow()

    fun select(homeId: String) {
        if (HomeCatalog.find(homeId) != null) _currentHomeId.value = homeId
    }

    fun setInRoom(value: Boolean) {
        _inRoom.value = value
    }
}
