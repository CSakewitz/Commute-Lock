package com.csakewitz.commutelock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.csakewitz.commutelock.data.*

class PlusCodesTest {
    private fun assertNear(expLat: Double, expLng: Double, actual: PlusCodes.LatLng, tol: Double = 0.0002) {
        assertEquals("lat", expLat, actual.lat, tol)
        assertEquals("lng", expLng, actual.lng, tol)
    }

    @Test fun encodeKnownLocations() {
        // Google Zurich office, the example in the Open Location Code docs.
        assertEquals("8FVC9G8F+6X", PlusCodes.encode(47.365590, 8.524997))
    }

    @Test fun decodeRoundTrips() {
        val points = listOf(
            30.2672 to -97.7431, 47.3656 to 8.5250, -33.8688 to 151.2093,
            51.5074 to -0.1278, 35.6762 to 139.6503, -22.9068 to -43.1729,
        )
        for ((lat, lng) in points) {
            val code = PlusCodes.encode(lat, lng)
            assertTrue(code, PlusCodes.isFull(code))
            assertNear(lat, lng, PlusCodes.decode(code))
        }
    }

    @Test fun decodeZurich() {
        assertNear(47.365590, 8.524997, PlusCodes.decode("8FVC9G8F+6X"))
        assertNear(47.365590, 8.524997, PlusCodes.decode("8fvc9g8f+6x"))
    }

    @Test fun shortCodeRecoversNearReference() {
        val target = 30.4512 to -97.7921
        val full = PlusCodes.encode(target.first, target.second)
        val short = full.substring(4) // what Google Maps shows, e.g. "CWC8+R9"
        assertTrue(short, PlusCodes.isShort(short))
        // Reference ~30 km away still recovers the same place.
        val recovered = PlusCodes.recoverNearest(short, PlusCodes.LatLng(30.2672, -97.7431))
        assertEquals(full, recovered)
    }

    @Test fun shortCodeRecoversAcrossCellBoundary() {
        // Target just north of a 1-degree line, reference just south of it.
        val full = PlusCodes.encode(40.01, -75.2)
        val recovered = PlusCodes.recoverNearest(full.substring(4), PlusCodes.LatLng(39.95, -75.2))
        assertEquals(full, recovered)
    }

    @Test fun findsCodeInsideGoogleMapsText() {
        assertEquals("CWC8+R9", PlusCodes.find("CWC8+R9 Austin, Texas"))
        assertEquals("8FVC9G8F+6X", PlusCodes.find("Plus code: 8FVC9G8F+6X Zurich"))
        assertEquals(null, PlusCodes.find("30.4512,-97.7921"))
        assertEquals(null, PlusCodes.find("123 Main St"))
    }

    @Test fun resolveLeavesNonCodesAlone() {
        assertEquals("123 Main St, Austin", PlusCodes.resolve("123 Main St, Austin", null))
        assertEquals("30.4512,-97.7921", PlusCodes.resolve("30.4512,-97.7921", null))
        // Short code with no reference stays as typed, so Google Maps can look it up by name.
        assertEquals("CWC8+R9 Austin, TX", PlusCodes.resolve("CWC8+R9 Austin, TX", null))
        assertFalse(PlusCodes.resolve("8FVC9G8F+6X", null).contains("+"))
    }

    @Test fun routeResolutionUsesEarlierPoints() {
        val viaFull = PlusCodes.encode(30.40, -97.75)
        val viaShort = PlusCodes.encode(30.45, -97.79).substring(4)
        val (points, converted, unresolved) = resolvePlusCodes(
            origin = "30.2672,-97.7431",
            destination = "Some Office, Austin, TX",
            waypoints = listOf(viaFull, "$viaShort Austin, Texas"),
        )
        assertEquals(4, points.size)
        assertEquals(2, converted)
        assertEquals(0, unresolved)
        assertNear(30.45, -97.79, parseLatLng(points[2])!!)
        assertEquals("Some Office, Austin, TX", points[3])
    }

    @Test fun routeResolutionReportsUnresolvedShortCodes() {
        val (_, _, unresolved) = resolvePlusCodes("Home address", "Work address", listOf("CWC8+R9 Austin, Texas"))
        assertEquals(1, unresolved)
    }

    @Test fun extractPointsKeepsPlusCodeLine() {
        assertEquals(listOf("CWC8+R9 Austin, Texas"), extractPoints("CWC8+R9 Austin, Texas"))
    }
}
