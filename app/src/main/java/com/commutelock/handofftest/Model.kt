package com.commutelock.handofftest

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A saved commute route, stored in the "to work" direction. */
data class SavedRoute(
    val id: String = UUID.randomUUID().toString(),
    val letter: String,
    val name: String,
    val origin: String,
    val destination: String,
    /** Pass-through points, in order from origin to destination. "lat,lng" or an address. */
    val waypoints: List<String>,
) {
    /** The route for the chosen direction: "to home" swaps the ends and reverses the via points. */
    fun forDirection(toWork: Boolean): Trip =
        if (toWork) Trip(origin, destination, waypoints)
        else Trip(destination, origin, waypoints.reversed())
}

data class Trip(val origin: String, val destination: String, val waypoints: List<String>)

enum class LaunchMethod(val label: String, val description: String) {
    NAVIGATE_LINK("Navigate", "Maps URL with waypoints and dir_action=navigate"),
    PREVIEW_LINK("Preview", "Maps URL with waypoints, opens the route preview"),
    NAV_INTENT("Intent", "google.navigation: intent with waypoints (undocumented)"),
}

enum class Outcome(val label: String) {
    KEPT_ALL("Kept all via points"),
    DROPPED_SOME("Dropped some"),
    DROPPED_ALL("Dropped all / straight to destination"),
    DID_NOT_OPEN("Maps did not open or errored"),
}

data class TestResult(
    val timeMillis: Long,
    val routeLetter: String,
    val routeName: String,
    val toWork: Boolean,
    val method: LaunchMethod,
    val waypointCount: Int,
    val outcome: Outcome,
    val notes: String,
    val device: String,
    val androidVersion: String,
    val mapsVersion: String,
)

/** Small JSON-in-SharedPreferences store; plenty for a test harness. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("handoff_test", Context.MODE_PRIVATE)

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
        }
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

    fun loadResults(): List<TestResult> {
        val arr = JSONArray(prefs.getString(KEY_RESULTS, "[]"))
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            runCatching {
                TestResult(
                    timeMillis = o.getLong("time"),
                    routeLetter = o.getString("letter"),
                    routeName = o.getString("name"),
                    toWork = o.getBoolean("toWork"),
                    method = LaunchMethod.valueOf(o.getString("method")),
                    waypointCount = o.getInt("wpCount"),
                    outcome = Outcome.valueOf(o.getString("outcome")),
                    notes = o.optString("notes"),
                    device = o.optString("device"),
                    androidVersion = o.optString("android"),
                    mapsVersion = o.optString("maps"),
                )
            }.getOrNull()
        }
    }

    fun saveResults(results: List<TestResult>) {
        val arr = JSONArray()
        results.forEach { r ->
            arr.put(
                JSONObject()
                    .put("time", r.timeMillis)
                    .put("letter", r.routeLetter)
                    .put("name", r.routeName)
                    .put("toWork", r.toWork)
                    .put("method", r.method.name)
                    .put("wpCount", r.waypointCount)
                    .put("outcome", r.outcome.name)
                    .put("notes", r.notes)
                    .put("device", r.device)
                    .put("android", r.androidVersion)
                    .put("maps", r.mapsVersion)
            )
        }
        prefs.edit().putString(KEY_RESULTS, arr.toString()).apply()
    }

    private companion object {
        const val KEY_ROUTES = "routes"
        const val KEY_RESULTS = "results"
    }
}
