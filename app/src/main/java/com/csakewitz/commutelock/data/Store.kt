package com.csakewitz.commutelock.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Saved routes and settings, kept on the phone only. */
class Store(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("commutelock", Context.MODE_PRIVATE)

    fun loadRoutes(): List<SavedRoute> {
        val arr = JSONArray(prefs.getString(KEY_ROUTES, "[]"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val wps = o.getJSONArray("waypoints")
            SavedRoute(
                id = o.getString("id"),
                letter = o.getString("letter"),
                name = o.getString("name"),
                origin = o.getString("origin"),
                destination = o.getString("destination"),
                waypoints = (0 until wps.length()).map { wps.getString(it) },
            )
        }.sortedBy { it.letter }
    }

    fun saveRoutes(routes: List<SavedRoute>) {
        val arr = JSONArray()
        routes.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("letter", r.letter)
                    .put("name", r.name)
                    .put("origin", r.origin)
                    .put("destination", r.destination)
                    .put("waypoints", JSONArray(r.waypoints))
            )
        }
        prefs.edit().putString(KEY_ROUTES, arr.toString()).apply()
    }

    fun loadSettings(): Settings = Settings(
        apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
        alertThresholdMinutes = prefs.getInt(KEY_THRESHOLD, 5),
        refreshSeconds = prefs.getInt(KEY_REFRESH, 60),
    )

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putString(KEY_API_KEY, s.apiKey.trim())
            .putInt(KEY_THRESHOLD, s.alertThresholdMinutes)
            .putInt(KEY_REFRESH, s.refreshSeconds)
            .apply()
    }

    private companion object {
        const val KEY_ROUTES = "routes"
        const val KEY_API_KEY = "api_key"
        const val KEY_THRESHOLD = "alert_threshold_min"
        const val KEY_REFRESH = "refresh_seconds"
    }
}
