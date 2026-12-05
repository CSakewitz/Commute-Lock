package com.csakewitz.commutelock

import com.csakewitz.commutelock.data.PlusCodes.LatLng
import com.csakewitz.commutelock.data.Trip
import com.csakewitz.commutelock.drive.DriveProgress
import com.csakewitz.commutelock.drive.SlowdownDetector
import com.csakewitz.commutelock.drive.distanceMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveLogicTest {
    private val trip = Trip(
        origin = "30.000000,-97.000000",
        destination = "30.100000,-97.000000",
        waypoints = listOf("30.020000,-97.000000", "Some Road, Austin", "30.060000,-97.000000", "30.080000,-97.000000"),
    )

    @Test fun distanceIsSensible() {
        // 0.01° of latitude ≈ 1.11 km
        assertEquals(1112.0, distanceMeters(LatLng(30.0, -97.0), LatLng(30.01, -97.0)), 5.0)
    }

    @Test fun startsWithAllViaPointsAhead() {
        val p = DriveProgress(trip)
        assertEquals(trip.waypoints, p.remainingWaypoints)
        assertEquals(trip.origin, p.currentOrigin)
    }

    @Test fun passingAViaPointDropsIt() {
        val p = DriveProgress(trip)
        p.onLocation(LatLng(30.0201, -97.0))     // ~11 m from the first via point
        assertEquals(1, p.passedCount)
        assertEquals(trip.waypoints.drop(1), p.remainingWaypoints)
        assertEquals("30.020100,-97.000000", p.currentOrigin)
    }

    @Test fun nearbyButNotAtAViaPointKeepsIt() {
        val p = DriveProgress(trip)
        p.onLocation(LatLng(30.0175, -97.0))     // ~280 m short
        assertEquals(0, p.passedCount)
    }

    @Test fun reachingALaterPointPassesEarlierOnesIncludingAddresses() {
        val p = DriveProgress(trip)
        p.onLocation(LatLng(30.06, -97.0005))    // at the third via point
        assertEquals(3, p.passedCount)
        assertEquals(listOf("30.080000,-97.000000"), p.remainingWaypoints)
    }

    @Test fun progressNeverGoesBackwards() {
        val p = DriveProgress(trip)
        p.onLocation(LatLng(30.06, -97.0))
        p.onLocation(LatLng(30.02, -97.0))       // GPS jump back near the first via point
        assertEquals(3, p.passedCount)
    }

    @Test fun arrivalDetection() {
        val p = DriveProgress(trip)
        assertFalse(p.hasArrived())
        p.onLocation(LatLng(30.0995, -97.0))     // ~55 m away
        assertTrue(p.hasArrived())
    }

    @Test fun slowdownAlertsOnlyPastThreshold() {
        val d = SlowdownDetector(thresholdMinutes = 5)
        val t0 = 8 * 3_600_000L
        assertNull(d.onArrivalEstimate(t0))                       // baseline
        assertNull(d.onArrivalEstimate(t0 + 3 * 60_000))          // +3: below threshold
        assertEquals(6, d.onArrivalEstimate(t0 + 6 * 60_000))     // +6: alert
        assertNull(d.onArrivalEstimate(t0 + 9 * 60_000))          // +3 more since the alert
        assertEquals(5, d.onArrivalEstimate(t0 + 11 * 60_000))    // +5 since the alert
    }

    @Test fun baselineFollowsImprovements() {
        val d = SlowdownDetector(thresholdMinutes = 5)
        val t0 = 8 * 3_600_000L
        d.onArrivalEstimate(t0)
        d.onArrivalEstimate(t0 - 4 * 60_000)                      // traffic cleared
        assertEquals(5, d.onArrivalEstimate(t0 + 1 * 60_000))     // +5 from the better time
    }
}
