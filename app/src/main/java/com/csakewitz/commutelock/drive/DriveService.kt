package com.csakewitz.commutelock.drive

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.csakewitz.commutelock.MainActivity
import com.csakewitz.commutelock.R
import com.csakewitz.commutelock.data.PlusCodes
import com.csakewitz.commutelock.data.SavedRoute
import com.csakewitz.commutelock.data.Store
import com.csakewitz.commutelock.data.Trip
import com.csakewitz.commutelock.net.AppSignature
import com.csakewitz.commutelock.net.MapsHandoff
import com.csakewitz.commutelock.net.RoutesApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Date

/**
 * Runs while a drive is active: refreshes the locked route's travel time every minute from
 * the car's position, keeps it in an ongoing notification, and alerts on slowdowns.
 * Google Maps does the guidance; this service never changes the route.
 */
class DriveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null
    private var progress: DriveProgress? = null
    private var detector: SlowdownDetector? = null
    private var route: SavedRoute? = null
    private var trip: Trip? = null
    private var toWork = true
    private var locationManager: LocationManager? = null

    private val locationListener = LocationListener { loc: Location ->
        progress?.onLocation(PlusCodes.LatLng(loc.latitude, loc.longitude))
        DriveState.update { it.copy(hasLocation = true, viaPassed = progress?.passedCount ?: 0) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopDrive()
            return START_NOT_STICKY
        }
        val routeId = intent?.getStringExtra(EXTRA_ROUTE_ID)
        val r = routeId?.let { id -> Store(this).loadRoutes().firstOrNull { it.id == id } }
        if (r == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannels(this)
        route = r
        toWork = intent.getBooleanExtra(EXTRA_TO_WORK, true)
        val t = r.forDirection(toWork)
        val normalized = RoutesApi.normalize(listOf(t.origin) + t.waypoints + listOf(t.destination))
        trip = Trip(normalized.first(), normalized.last(), normalized.subList(1, normalized.size - 1))
        progress = DriveProgress(trip!!)
        detector = SlowdownDetector(Store(this).loadSettings().alertThresholdMinutes)
        DriveState.set(DriveStatus(r.id, r.letter, r.name, toWork, viaTotal = t.waypoints.size, updating = true))

        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, buildOngoing(),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
            )
        } catch (e: Exception) {
            // Android refuses a location service without location permission.
            DriveState.set(null)
            stopSelf()
            return START_NOT_STICKY
        }
        startLocation()
        loop?.cancel()
        loop = scope.launch { refreshLoop() }
        return START_NOT_STICKY
    }

    private suspend fun refreshLoop() {
        while (scope.isActive) {
            refreshOnce()
            if (progress?.hasArrived() == true) {
                DriveState.update { it.copy(arrived = true) }
                notifyOngoing()
                delay(5_000)
                stopDrive()
                return
            }
            delay(Store(this).loadSettings().refreshSeconds * 1000L)
        }
    }

    private fun refreshOnce() {
        val p = progress ?: return
        val settings = Store(this).loadSettings()
        if (settings.apiKey.isBlank()) {
            DriveState.update { it.copy(error = "Add your Google API key in Settings", updating = false) }
            notifyOngoing()
            return
        }
        DriveState.update { it.copy(updating = true) }
        try {
            val est = AppSignature.routesApi(this, settings.apiKey)
                .computeTravelTime(p.currentOrigin, p.trip.destination, p.remainingWaypoints)
            val arrival = est.fetchedAtMillis + est.durationSeconds * 1000
            val slip = detector?.onArrivalEstimate(arrival)
            DriveState.update {
                it.copy(estimate = est, arrivalMillis = arrival, error = null, updating = false, viaPassed = p.passedCount)
            }
            if (slip != null) alertSlowdown(slip, arrival)
        } catch (e: Exception) {
            DriveState.update { it.copy(error = e.message ?: "Couldn't update", updating = false) }
        }
        notifyOngoing()
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return
        val lm = getSystemService(LocationManager::class.java) ?: return
        locationManager = lm
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER)) add(LocationManager.FUSED_PROVIDER)
            else {
                if (fine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
            }
        }
        providers.forEach { provider ->
            lm.getLastKnownLocation(provider)?.let { locationListener.onLocationChanged(it) }
            lm.requestLocationUpdates(provider, 5_000L, 10f, locationListener, Looper.getMainLooper())
        }
    }

    private fun stopDrive() {
        loop?.cancel()
        locationManager?.removeUpdates(locationListener)
        DriveState.set(null)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        locationManager?.removeUpdates(locationListener)
        DriveState.set(null)
        super.onDestroy()
    }

    // ---- notifications ----

    private fun timeText(millis: Long): String = DateFormat.getTimeFormat(this).format(Date(millis))

    private fun buildOngoing(): Notification {
        val s = DriveState.status.value
        val r = route
        val title = when {
            s == null || r == null -> "Commute Lock"
            s.arrived -> "Arrived · Route ${r.letter}"
            s.estimate != null -> "Route ${r.letter} · ${s.estimate.minutes} min"
            else -> "Route ${r.letter} · getting travel time…"
        }
        val text = when {
            s == null -> ""
            s.error != null -> s.error
            s.estimate != null && s.arrivalMillis != null -> buildString {
                append("Arrive ").append(timeText(s.arrivalMillis))
                if (s.estimate.delayMinutes > 0) append(" · +").append(s.estimate.delayMinutes).append(" min traffic")
                append(" · updated ").append(timeText(s.estimate.fetchedAtMillis))
            }
            else -> if (toWork) "Trip to work · locked" else "Trip to home · locked"
        }
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, DriveService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(this, CHANNEL_DRIVE)
            .setSmallIcon(R.drawable.ic_stat_route)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(openApp)
            .addAction(0, "End drive", stop)
        trip?.let { t ->
            val maps = PendingIntent.getActivity(
                this, 2, android.content.Intent(android.content.Intent.ACTION_VIEW, MapsHandoff.directionsUrl(
                    Trip(progress?.currentOrigin ?: t.origin, t.destination, progress?.remainingWaypoints ?: t.waypoints), navigate = true,
                )).apply { if (MapsHandoff.isMapsInstalled(this@DriveService)) setPackage(MapsHandoff.MAPS_PACKAGE) },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            b.addAction(0, "Open Maps", maps)
        }
        return b.build()
    }

    @SuppressLint("MissingPermission")
    private fun notifyOngoing() {
        if (NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildOngoing())
        }
    }

    @SuppressLint("MissingPermission")
    private fun alertSlowdown(slipMinutes: Int, arrivalMillis: Long) {
        val r = route ?: return
        val msg = "Route ${r.letter} slowed by $slipMinutes min · now arriving ${timeText(arrivalMillis)}"
        DriveState.update { it.copy(lastAlert = msg) }
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        val n = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_route)
            .setContentTitle("Traffic on your route")
            .setContentText(msg)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setAutoCancel(true)
            .setTimeoutAfter(5 * 60_000L)
            .build()
        NotificationManagerCompat.from(this).notify(ALERT_ID, n)
    }

    companion object {
        const val ACTION_STOP = "com.csakewitz.commutelock.STOP_DRIVE"
        const val EXTRA_ROUTE_ID = "route_id"
        const val EXTRA_TO_WORK = "to_work"
        const val CHANNEL_DRIVE = "drive"
        const val CHANNEL_ALERTS = "alerts"
        private const val NOTIFICATION_ID = 1
        private const val ALERT_ID = 2

        fun start(context: Context, route: SavedRoute, toWork: Boolean) {
            val i = Intent(context, DriveService::class.java)
                .putExtra(EXTRA_ROUTE_ID, route.id)
                .putExtra(EXTRA_TO_WORK, toWork)
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, DriveService::class.java).setAction(ACTION_STOP))
        }

        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DRIVE, "Active drive", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Travel time for the route you're driving"
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ALERTS, "Traffic alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Slowdowns on your locked route"
                }
            )
        }
    }
}
