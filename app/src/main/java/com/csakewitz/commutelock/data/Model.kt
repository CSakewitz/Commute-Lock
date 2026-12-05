package com.csakewitz.commutelock.data

import java.util.UUID

/** A saved commute route, stored in the "to work" direction. */
data class SavedRoute(
    val id: String = UUID.randomUUID().toString(),
    val letter: String,
    val name: String,
    val origin: String,
    val destination: String,
    /** Pass-through points, home → work. "lat,lng" or an address. */
    val waypoints: List<String>,
) {
    /** "To home" swaps the ends and reverses the via points. */
    fun forDirection(toWork: Boolean): Trip =
        if (toWork) Trip(origin, destination, waypoints)
        else Trip(destination, origin, waypoints.reversed())
}

data class Trip(val origin: String, val destination: String, val waypoints: List<String>)

/** One answer from the Routes API for a locked route. */
data class TravelEstimate(
    /** With current traffic. */
    val durationSeconds: Long,
    /** Without traffic: our "typical" baseline. */
    val staticDurationSeconds: Long,
    val distanceMeters: Long,
    val fetchedAtMillis: Long,
) {
    val delaySeconds: Long get() = (durationSeconds - staticDurationSeconds).coerceAtLeast(0)
    val minutes: Long get() = roundMinutes(durationSeconds)
    val delayMinutes: Long get() = roundMinutes(delaySeconds)
}

fun roundMinutes(seconds: Long): Long = (seconds + 30) / 60

data class Settings(
    val apiKey: String = "",
    /** Alert when the arrival time slips by at least this many minutes during a drive. */
    val alertThresholdMinutes: Int = 5,
    /** How often a drive refreshes the travel time. */
    val refreshSeconds: Int = 60,
)

/**
 * Pulls points out of pasted text: "lat,lng" pairs (also inside Google Maps links), or if
 * there are none, the first line as-is (an address or a plus code with a town name).
 */
fun extractPoints(text: String): List<String> {
    val t = text.trim()
    if (t.isEmpty()) return emptyList()
    val pair = Regex("""(-?\d{1,2}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)""")
    val found = pair.findAll(t).mapNotNull { m ->
        val lat = m.groupValues[1].toDouble()
        val lng = m.groupValues[2].toDouble()
        if (lat in -90.0..90.0 && lng in -180.0..180.0) "${m.groupValues[1]},${m.groupValues[2]}" else null
    }.distinct().toList()
    return found.ifEmpty { listOf(t.lines().first().trim()) }
}
