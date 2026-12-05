package com.csakewitz.commutelock.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csakewitz.commutelock.data.SavedRoute
import com.csakewitz.commutelock.drive.DriveStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutesScreen(
    routes: List<SavedRoute>,
    estimates: Map<String, EstimateState>,
    toWork: Boolean,
    hasApiKey: Boolean,
    drive: DriveStatus?,
    onDirection: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onStart: (SavedRoute) -> Unit,
    onEdit: (SavedRoute) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onOpenDrive: () -> Unit,
) {
    val loaded = routes.mapNotNull { r -> estimates[AppViewModel.estimateKey(r.id, toWork)]?.estimate?.let { r.id to it } }
    val bestId = if (loaded.size >= 2) loaded.minByOrNull { it.second.durationSeconds }?.first else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Commute Lock") },
                actions = {
                    IconButton(onClick = onRefresh, enabled = hasApiKey) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh travel times") }
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Add route") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (drive != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenDrive),
                    ) {
                        Text(
                            "Driving Route ${drive.letter}" + (drive.estimate?.let { " · ${it.minutes} min left" } ?: "") + " · tap to view",
                            modifier = Modifier.padding(14.dp),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            if (!hasApiKey) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onSettings),
                    ) {
                        Text(
                            "Add your Google API key in Settings to see live travel times.",
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = toWork, onClick = { onDirection(true) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("To work") }
                    SegmentedButton(selected = !toWork, onClick = { onDirection(false) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("To home") }
                }
            }
            if (routes.isEmpty()) {
                item {
                    Text(
                        "No routes yet. Tap + to add your commute: Home, Work and the roads you want, as via points.",
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(routes, key = { it.id }) { route ->
                RouteCard(
                    route = route,
                    toWork = toWork,
                    state = estimates[AppViewModel.estimateKey(route.id, toWork)],
                    best = route.id == bestId,
                    driving = drive?.routeId == route.id,
                    onStart = { onStart(route) },
                    onEdit = { onEdit(route) },
                )
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
fun RouteCard(
    route: SavedRoute,
    toWork: Boolean,
    state: EstimateState?,
    best: Boolean,
    driving: Boolean,
    onStart: () -> Unit,
    onEdit: () -> Unit,
) {
    val est = state?.estimate
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = if (best) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(route.letter, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(route.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        (if (toWork) "Trip to work" else "Trip to home") +
                            " · ${route.waypoints.size} via point${if (route.waypoints.size == 1) "" else "s"}" +
                            if (best) " · fastest now" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    when {
                        est != null -> {
                            Text("${est.minutes} min", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                if (est.delayMinutes > 0) "+${est.delayMinutes} min traffic" else "Light traffic",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (est.delayMinutes >= 5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        state?.loading == true -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        else -> Text("–", style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
            state?.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onStart, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text(if (driving) "Driving · open" else "Start")
                }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit ${route.name}") }
            }
        }
    }
}
