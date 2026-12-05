package com.csakewitz.commutelock.net

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.csakewitz.commutelock.data.Trip

/**
 * Hands the locked route to Google Maps. The navigate link kept all via points in the
 * handoff test (Pixel 6, Android 17, Maps 26.48); the preview link is the fallback.
 */
object MapsHandoff {
    const val MAPS_PACKAGE = "com.google.android.apps.maps"

    fun directionsUrl(trip: Trip, navigate: Boolean): Uri {
        val b = Uri.Builder()
            .scheme("https")
            .authority("www.google.com")
            .appendEncodedPath("maps/dir/")
            .appendQueryParameter("api", "1")
            .appendQueryParameter("origin", trip.origin)
            .appendQueryParameter("destination", trip.destination)
            .appendQueryParameter("travelmode", "driving")
        if (trip.waypoints.isNotEmpty()) b.appendQueryParameter("waypoints", trip.waypoints.joinToString("|"))
        if (navigate) b.appendQueryParameter("dir_action", "navigate")
        return b.build()
    }

    fun open(context: Context, trip: Trip, navigate: Boolean = true): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, directionsUrl(trip, navigate)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (isMapsInstalled(context)) intent.setPackage(MAPS_PACKAGE)
        return try {
            context.startActivity(intent); true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    fun isMapsInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(MAPS_PACKAGE, 0); true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }
}
