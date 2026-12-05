package com.csakewitz.commutelock

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.csakewitz.commutelock.data.SavedRoute
import com.csakewitz.commutelock.data.Trip
import com.csakewitz.commutelock.drive.DriveService
import com.csakewitz.commutelock.drive.DriveState
import com.csakewitz.commutelock.net.MapsHandoff
import com.csakewitz.commutelock.net.RoutesApi
import com.csakewitz.commutelock.ui.AppViewModel
import com.csakewitz.commutelock.ui.DriveScreen
import com.csakewitz.commutelock.ui.EditRouteScreen
import com.csakewitz.commutelock.ui.RoutesScreen
import com.csakewitz.commutelock.ui.SettingsScreen

sealed interface Screen {
    data object Routes : Screen
    data class Edit(val route: SavedRoute?) : Screen
    data object Drive : Screen
    data object Settings : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DriveService.createChannels(this)
        setContent { MaterialTheme { CommuteLockApp() } }
    }
}

/** The locked trip for a route and direction, plus codes converted to coordinates. */
fun lockedTrip(route: SavedRoute, toWork: Boolean): Trip {
    val t = route.forDirection(toWork)
    val pts = RoutesApi.normalize(listOf(t.origin) + t.waypoints + listOf(t.destination))
    return Trip(pts.first(), pts.last(), pts.subList(1, pts.size - 1))
}

@Composable
fun CommuteLockApp(vm: AppViewModel = viewModel()) {
    val context = LocalContext.current
    val routes by vm.routes.collectAsStateWithLifecycle()
    val estimates by vm.estimates.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val toWork by vm.toWork.collectAsStateWithLifecycle()
    val drive by DriveState.status.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf<Screen>(Screen.Routes) }
    var pendingStart by remember { mutableStateOf<SavedRoute?>(null) }

    LaunchedEffect(Unit) { vm.refreshAll() }
    BackHandler(enabled = screen != Screen.Routes) { screen = Screen.Routes }

    fun beginDrive(route: SavedRoute) {
        val dir = vm.toWork.value
        DriveService.start(context, route, dir)
        if (!MapsHandoff.open(context, lockedTrip(route, dir), navigate = true)) {
            Toast.makeText(context, "Couldn't open Google Maps", Toast.LENGTH_LONG).show()
        }
        screen = Screen.Drive
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val route = pendingStart
        pendingStart = null
        val located = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasLocationPermission(context)
        if (route != null && located) beginDrive(route)
        else if (route != null) {
            Toast.makeText(context, "Location is needed to keep your travel time current while you drive.", Toast.LENGTH_LONG).show()
        }
    }

    fun onStart(route: SavedRoute) {
        if (drive?.routeId == route.id) { screen = Screen.Drive; return }
        if (settings.apiKey.isBlank()) {
            Toast.makeText(context, "Add your Google API key first", Toast.LENGTH_LONG).show()
            screen = Screen.Settings
            return
        }
        // A running drive on another route is replaced by the new one (the service re-initialises).
        val needed = buildList {
            if (!hasLocationPermission(context)) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) beginDrive(route)
        else {
            pendingStart = route
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    when (val s = screen) {
        Screen.Routes -> RoutesScreen(
            routes = routes,
            estimates = estimates,
            toWork = toWork,
            hasApiKey = settings.apiKey.isNotBlank(),
            drive = drive,
            onDirection = vm::setDirection,
            onRefresh = vm::refreshAll,
            onStart = ::onStart,
            onEdit = { screen = Screen.Edit(it) },
            onAdd = { screen = Screen.Edit(null) },
            onSettings = { screen = Screen.Settings },
            onOpenDrive = { screen = Screen.Drive },
        )
        is Screen.Edit -> EditRouteScreen(
            existing = s.route,
            takenLetters = routes.filter { it.id != s.route?.id }.map { it.letter },
            onSave = { vm.saveRoute(it); screen = Screen.Routes },
            onDelete = { vm.deleteRoute(it); screen = Screen.Routes },
            onBack = { screen = Screen.Routes },
        )
        Screen.Drive -> DriveScreen(
            status = drive,
            onOpenMaps = {
                val d = drive ?: return@DriveScreen
                val route = routes.firstOrNull { it.id == d.routeId } ?: return@DriveScreen
                MapsHandoff.open(context, lockedTrip(route, d.toWork), navigate = true)
            },
            onEnd = { DriveService.stop(context); screen = Screen.Routes },
            onBack = { screen = Screen.Routes },
        )
        Screen.Settings -> SettingsScreen(
            settings = settings,
            onSave = vm::saveSettings,
            onBack = { screen = Screen.Routes },
        )
    }
}

fun hasLocationPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
