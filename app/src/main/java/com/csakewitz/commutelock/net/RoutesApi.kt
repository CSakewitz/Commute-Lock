package com.csakewitz.commutelock.net

import com.csakewitz.commutelock.data.PlusCodes
import com.csakewitz.commutelock.data.TravelEstimate
import com.csakewitz.commutelock.data.parseLatLng
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Google Routes API (computeRoutes). The locked route is sent as origin, destination and
 * pass-through ("via") intermediates, so the answer is the travel time on that path only.
 */
class RoutesApi(
    private val apiKey: String,
    /** Package name and signing-certificate SHA-1, for an API key restricted to this app. */
    private val androidPackage: String?,
    private val androidCertSha1: String?,
) {
    class ApiException(message: String, val httpCode: Int) : IOException(message)

    fun computeTravelTime(origin: String, destination: String, waypoints: List<String>, nowMillis: Long = System.currentTimeMillis()): TravelEstimate {
        val body = buildRequest(origin, destination, waypoints).toString()
        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("X-Goog-Api-Key", apiKey)
            setRequestProperty("X-Goog-FieldMask", FIELD_MASK)
            androidPackage?.let { setRequestProperty("X-Android-Package", it) }
            androidCertSha1?.let { setRequestProperty("X-Android-Cert", it) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw ApiException(errorMessage(text, code), code)
            return parseResponse(text, nowMillis)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val ENDPOINT = "https://routes.googleapis.com/directions/v2:computeRoutes"
        const val FIELD_MASK = "routes.duration,routes.staticDuration,routes.distanceMeters"

        /** A point as the Routes API wants it: coordinates if we have them, else an address. */
        fun waypointJson(point: String, via: Boolean = false): JSONObject {
            val o = JSONObject()
            val ll = parseLatLng(point)
            if (ll != null) {
                o.put("location", JSONObject().put("latLng", JSONObject().put("latitude", ll.lat).put("longitude", ll.lng)))
            } else {
                o.put("address", point)
            }
            if (via) o.put("via", true)
            return o
        }

        fun buildRequest(origin: String, destination: String, waypoints: List<String>): JSONObject =
            JSONObject()
                .put("origin", waypointJson(origin))
                .put("destination", waypointJson(destination))
                .put("intermediates", JSONArray().apply { waypoints.forEach { put(waypointJson(it, via = true)) } })
                .put("travelMode", "DRIVE")
                .put("routingPreference", "TRAFFIC_AWARE")
                .put("computeAlternativeRoutes", false)
                .put("languageCode", "en-US")
                .put("units", "IMPERIAL")

        fun parseResponse(text: String, nowMillis: Long): TravelEstimate {
            val routes = JSONObject(text).optJSONArray("routes")
            if (routes == null || routes.length() == 0) {
                throw ApiException("Google found no route through these points. Check that each point is on a drivable road.", 200)
            }
            val r = routes.getJSONObject(0)
            val duration = parseDuration(r.optString("duration"))
            return TravelEstimate(
                durationSeconds = duration,
                staticDurationSeconds = parseDuration(r.optString("staticDuration")).takeIf { it > 0 } ?: duration,
                distanceMeters = r.optLong("distanceMeters"),
                fetchedAtMillis = nowMillis,
            )
        }

        /** "1234s" or "1234.5s" → seconds. */
        fun parseDuration(s: String): Long = s.removeSuffix("s").toDoubleOrNull()?.toLong() ?: 0L

        fun errorMessage(text: String, code: Int): String {
            val msg = runCatching { JSONObject(text).getJSONObject("error").optString("message") }.getOrNull()
            val hint = when (code) {
                400 -> "Google couldn't use one of the points."
                401, 403 -> "The API key was refused. Check it in Settings, that Routes API is enabled, and the key's app restriction."
                429 -> "Too many requests right now; it will retry."
                else -> "Google returned an error ($code)."
            }
            return if (msg.isNullOrBlank()) hint else "$hint ($msg)"
        }

        /** Converts plus codes to coordinates before sending (short codes need a nearby point). */
        fun normalize(points: List<String>): List<String> {
            var ref: PlusCodes.LatLng? = points.firstNotNullOfOrNull { parseLatLng(it) }
            return points.map { p -> PlusCodes.resolve(p, ref).also { r -> parseLatLng(r)?.let { ref = it } } }
        }
    }
}
