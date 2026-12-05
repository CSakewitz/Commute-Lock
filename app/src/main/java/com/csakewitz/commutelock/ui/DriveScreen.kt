package com.csakewitz.commutelock.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csakewitz.commutelock.drive.DriveStatus
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriveScreen(status: DriveStatus?, onOpenMaps: () -> Unit, onEnd: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    fun time(ms: Long) = DateFormat.getTimeFormat(context).format(Date(ms))
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(status?.let { "Route ${it.letter} · locked" } ?: "No active drive") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (status == null) {
                Text("The drive has ended.")
                Button(onClick = onBack) { Text("Back to routes") }
                return@Column
            }
            Text(
                "${status.name} · ${if (status.toWork) "trip to work" else "trip to home"}",
                style = MaterialTheme.typography.titleMedium,
            )
            if (status.updating) LinearProgressIndicator(Modifier.fillMaxWidth())
            val est = status.estimate
            if (status.arrived) {
                Text("You've arrived", fontSize = 40.sp, fontWeight = FontWeight.Bold)
            } else if (est != null && status.arrivalMillis != null) {
                Text("${est.minutes} min", fontSize = 56.sp, fontWeight = FontWeight.Bold)
                Text("Arrive ${time(status.arrivalMillis)}", style = MaterialTheme.typography.titleLarge)
                Text(
                    (if (est.delayMinutes > 0) "+${est.delayMinutes} min from traffic" else "Light traffic") +
                        " · %.1f mi".format(est.distanceMeters / 1609.344),
                    color = if (est.delayMinutes >= 5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Updated ${time(est.fetchedAtMillis)} · via points passed ${status.viaPassed} of ${status.viaTotal}" +
                        if (!status.hasLocation) " · waiting for GPS" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("Getting travel time…", style = MaterialTheme.typography.titleLarge)
            }
            status.lastAlert?.let {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                    Text(it, modifier = Modifier.padding(12.dp))
                }
            }
            status.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = onOpenMaps, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Open in Google Maps") }
            OutlinedButton(onClick = onEnd, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("End drive") }
            Text(
                "The route stays locked: Commute Lock never reroutes. The travel time updates every minute in your notifications while Google Maps guides you.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
