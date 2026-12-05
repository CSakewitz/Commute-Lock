package com.csakewitz.commutelock.drive

import com.csakewitz.commutelock.data.PlusCodes
import com.csakewitz.commutelock.data.Trip
import com.csakewitz.commutelock.data.parseLatLng
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Great-circle distance in metres. */
fun distanceMeters(a: PlusCodes.LatLng, b: PlusCodes.LatLng): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).pow(2)
    return 2 * r * asin(sqrt(h))
}

/**
 * Tracks progress along a locked route so each refresh asks for the time from where the
 * car is now, through only the via points still ahead.
 *
 * A via point counts as passed once the car comes within [passRadiusMeters] of it, or of any
 * later via point (then every earlier one counts as passed too). Via points given as
 * addresses can't be tracked by distance; they are passed when a later point is.
 */
class DriveProgress(val trip: Trip, private val passRadiusMeters: Double = 150.0) {
    private val points = trip.waypoints.map { parseLatLng(it) }
    private val destination = parseLatLng(trip.destination)

    var passedCount: Int = 0
        private set
    var lastLocation: PlusCodes.LatLng? = null
        private set

    fun onLocation(here: PlusCodes.LatLng) {
        lastLocation = here
        for (i in points.indices.reversed()) {
            if (i < passedCount) break
            val p = points[i] ?: continue
            if (distanceMeters(here, p) <= passRadiusMeters) {
                passedCount = i + 1
                break
            }
        }
    }

    val remainingWaypoints: List<String> get() = trip.waypoints.drop(passedCount)

    /** Origin for the next request: where the car is, else the route's start. */
    val currentOrigin: String
        get() = lastLocation?.let { String.format(java.util.Locale.US, "%.6f,%.6f", it.lat, it.lng) } ?: trip.origin

    fun hasArrived(radiusMeters: Double = 200.0): Boolean {
        val here = lastLocation ?: return false
        val dest = destination ?: return false
        return distanceMeters(here, dest) <= radiusMeters
    }
}

/**
 * Decides when a change in arrival time is worth an alert. The first estimate sets the
 * baseline; an alert fires when the arrival time slips by at least [thresholdMinutes] past it,
 * and the baseline then moves so the next alert needs a further slip. If traffic clears and
 * the arrival improves, the baseline follows it down.
 */
class SlowdownDetector(private val thresholdMinutes: Int) {
    var baselineArrivalMillis: Long? = null
        private set

    /** Returns the slip in whole minutes when an alert should fire, else null. */
    fun onArrivalEstimate(arrivalMillis: Long): Int? {
        val base = baselineArrivalMillis
        if (base == null) {
            baselineArrivalMillis = arrivalMillis
            return null
        }
        val slipMinutes = ((arrivalMillis - base) / 60_000.0)
        return when {
            slipMinutes >= thresholdMinutes -> {
                baselineArrivalMillis = arrivalMillis
                kotlin.math.round(slipMinutes).toInt()
            }
            arrivalMillis < base -> {
                baselineArrivalMillis = arrivalMillis
                null
            }
            else -> null
        }
    }
}
