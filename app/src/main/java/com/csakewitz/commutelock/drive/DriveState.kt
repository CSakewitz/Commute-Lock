package com.csakewitz.commutelock.drive

import com.csakewitz.commutelock.data.TravelEstimate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DriveStatus(
    val routeId: String,
    val letter: String,
    val name: String,
    val toWork: Boolean,
    val estimate: TravelEstimate? = null,
    val arrivalMillis: Long? = null,
    val viaPassed: Int = 0,
    val viaTotal: Int = 0,
    val error: String? = null,
    val updating: Boolean = false,
    val lastAlert: String? = null,
    val arrived: Boolean = false,
    val hasLocation: Boolean = false,
)

/** The running drive, shared between the service and the screens. Null when not driving. */
object DriveState {
    private val _status = MutableStateFlow<DriveStatus?>(null)
    val status: StateFlow<DriveStatus?> = _status.asStateFlow()

    fun set(s: DriveStatus?) { _status.value = s }
    fun update(f: (DriveStatus) -> DriveStatus) { _status.value?.let { _status.value = f(it) } }
}
