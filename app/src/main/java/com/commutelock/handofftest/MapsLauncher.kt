package com.commutelock.handofftest

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

object MapsLauncher {
    const val MAPS_PACKAGE = "com.google.android.apps.maps"

    /**
     * Documented "Maps URLs" directions link:
     * https://www.google.com/maps/dir/?api=1&origin=..&destination=..&waypoints=a|b&travelmode=driving[&dir_action=navigate]
     */
    fun directionsUrl(trip: Trip, navigate: Boolean): Uri {
        val b = Uri.Builder()
            .scheme("https")
            .authority("www.google.com")
            .appendEncodedPath("maps/dir/")
            .appendQueryParameter("api", "1")
            .appendQueryParameter("origin", trip.origin)
            .appendQueryParameter("destination", trip.destination)
            .appendQueryParameter("travelmode", "driving")
        if (trip.waypoints.isNotEmpty()) {
            b.appendQueryParameter("waypoints", trip.waypoints.joinToString("|"))
        }
        if (navigate) b.appendQueryParameter("dir_action", "navigate")
        return b.build()
    }

    /**
     * The google.navigation: intent. Its documented form takes only a destination (q=);
     * the waypoints parameter here is NOT documented and is exactly what this test checks.
     * It always starts from the phone's current location.
     */
    fun navigationIntentUri(trip: Trip): Uri {
        val q = Uri.encode(trip.destination)
        val wp = trip.waypoints.joinToString("|") { Uri.encode(it) }
        val s = buildString {
            append("google.navigation:q=").append(q).append("&mode=d")
            if (trip.waypoints.isNotEmpty()) append("&waypoints=").append(wp)
        }
        return Uri.parse(s)
    }

    fun uriFor(method: LaunchMethod, trip: Trip): Uri = when (method) {
        LaunchMethod.NAVIGATE_LINK -> directionsUrl(trip, navigate = true)
        LaunchMethod.PREVIEW_LINK -> directionsUrl(trip, navigate = false)
        LaunchMethod.NAV_INTENT -> navigationIntentUri(trip)
    }

    /** Returns true if an activity was started. */
    fun launch(context: Context, uri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, uri)
        if (isMapsInstalled(context)) intent.setPackage(MAPS_PACKAGE)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    fun isMapsInstalled(context: Context): Boolean = mapsVersion(context) != null

    fun mapsVersion(context: Context): String? = try {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(MAPS_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(MAPS_PACKAGE, 0)
        }
        info.versionName ?: "unknown"
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}
