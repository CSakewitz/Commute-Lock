package com.csakewitz.commutelock

import com.csakewitz.commutelock.net.RoutesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// org.json is part of Android, so these run under Robolectric.
@RunWith(RobolectricTestRunner::class)
class RoutesApiTest {
    @Test fun requestLocksRouteWithViaPoints() {
        val req = RoutesApi.buildRequest(
            origin = "30.267200,-97.743100",
            destination = "500 W 2nd St, Austin, TX",
            waypoints = listOf("30.300000,-97.750000", "Parmer Ln & Mopac, Austin"),
        )
        val origin = req.getJSONObject("origin").getJSONObject("location").getJSONObject("latLng")
        assertEquals(30.2672, origin.getDouble("latitude"), 1e-9)
        assertEquals(-97.7431, origin.getDouble("longitude"), 1e-9)
        assertEquals("500 W 2nd St, Austin, TX", req.getJSONObject("destination").getString("address"))

        val mids = req.getJSONArray("intermediates")
        assertEquals(2, mids.length())
        for (i in 0 until mids.length()) assertTrue("intermediate $i must be a pass-through via point", mids.getJSONObject(i).getBoolean("via"))
        assertEquals(30.3, mids.getJSONObject(0).getJSONObject("location").getJSONObject("latLng").getDouble("latitude"), 1e-9)
        assertEquals("Parmer Ln & Mopac, Austin", mids.getJSONObject(1).getString("address"))

        assertEquals("DRIVE", req.getString("travelMode"))
        assertEquals("TRAFFIC_AWARE", req.getString("routingPreference"))
        assertFalse(req.getBoolean("computeAlternativeRoutes"))
        assertFalse(req.getJSONObject("origin").has("via"))
    }

    @Test fun parsesDurationsAndDelay() {
        val est = RoutesApi.parseResponse(
            """{"routes":[{"distanceMeters":28330,"duration":"2165s","staticDuration":"1800s"}]}""",
            nowMillis = 1_000L,
        )
        assertEquals(2165, est.durationSeconds)
        assertEquals(1800, est.staticDurationSeconds)
        assertEquals(28330, est.distanceMeters)
        assertEquals(36, est.minutes)      // 2165 s ≈ 36.1 min
        assertEquals(6, est.delayMinutes)  // 365 s ≈ 6.1 min
        assertEquals(1_000L, est.fetchedAtMillis)
    }

    @Test fun missingStaticDurationMeansNoDelay() {
        val est = RoutesApi.parseResponse("""{"routes":[{"distanceMeters":100,"duration":"600s"}]}""", 0)
        assertEquals(0, est.delayMinutes)
    }

    @Test(expected = RoutesApi.ApiException::class)
    fun noRouteIsAnError() {
        RoutesApi.parseResponse("{}", 0)
    }

    @Test fun errorMessagesAreHelpful() {
        val m = RoutesApi.errorMessage("""{"error":{"code":403,"message":"API key not valid.","status":"PERMISSION_DENIED"}}""", 403)
        assertTrue(m, m.contains("API key was refused") && m.contains("API key not valid."))
        assertTrue(RoutesApi.errorMessage("not json", 500).contains("500"))
    }

    @Test fun durationParsing() {
        assertEquals(1234, RoutesApi.parseDuration("1234s"))
        assertEquals(12, RoutesApi.parseDuration("12.7s"))
        assertEquals(0, RoutesApi.parseDuration(""))
    }

    @Test fun normalizeConvertsPlusCodes() {
        val pts = RoutesApi.normalize(listOf("30.267200,-97.743100", "8FVC9G8F+6X", "Some address"))
        assertEquals("30.267200,-97.743100", pts[0])
        assertTrue(pts[1], pts[1].startsWith("47.3655") || pts[1].startsWith("47.3656"))
        assertEquals("Some address", pts[2])
    }
}
