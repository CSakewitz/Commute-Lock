package com.csakewitz.commutelock.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.csakewitz.commutelock.data.PlusCodes
import com.csakewitz.commutelock.data.SavedRoute
import com.csakewitz.commutelock.data.extractPoints
import com.csakewitz.commutelock.data.parseLatLng
import com.csakewitz.commutelock.data.resolvePlusCodes
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditRouteScreen(
    existing: SavedRoute?,
    takenLetters: List<String>,
    onSave: (SavedRoute) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
) {
    val nextLetter = remember { ('A'..'Z').map { it.toString() }.firstOrNull { it !in takenLetters } ?: "Z" }
    var letter by remember { mutableStateOf(existing?.letter ?: nextLetter) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var origin by remember { mutableStateOf(existing?.origin ?: "") }
    var destination by remember { mutableStateOf(existing?.destination ?: "") }
    var waypointText by remember { mutableStateOf(existing?.waypoints?.joinToString("\n") ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }

    val waypoints = waypointText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val letterClean = letter.trim().uppercase().take(2)
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    fun lastKnownPoint(): PlusCodes.LatLng? =
        (listOf(origin) + waypoints + listOf(destination)).mapNotNull { parseLatLng(it) }.lastOrNull()

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    val pasteInto: ((String) -> Unit) -> Unit = { set ->
        val point = extractPoints(clipboard.getText()?.text.orEmpty()).firstOrNull()
        if (point == null) toast("Clipboard is empty. Copy a point in Google Maps first.")
        else set(PlusCodes.resolve(point, lastKnownPoint()))
    }

    val missing = when {
        letterClean.isEmpty() -> "Add a letter"
        letterClean in takenLetters -> "Letter $letterClean is already used"
        origin.isBlank() -> "Add Home"
        destination.isBlank() -> "Add Work"
        else -> null
    }
    val save: () -> Unit = {
        if (missing != null) toast(missing)
        else {
            val (points, converted, unresolved) = resolvePlusCodes(origin.trim(), destination.trim(), waypoints)
            if (converted > 0 || unresolved > 0) {
                toast(buildString {
                    if (converted > 0) append("Converted $converted plus code${if (converted == 1) "" else "s"} to coordinates. ")
                    if (unresolved > 0) append("$unresolved short plus code${if (unresolved == 1) "" else "s"} kept as text: add one point as coordinates or a full code.")
                }.trim())
            }
            onSave(
                SavedRoute(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    letter = letterClean,
                    name = name.trim().ifEmpty { "Route $letterClean" },
                    origin = points.first(),
                    destination = points.last(),
                    waypoints = points.subList(1, points.size - 1),
                )
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New route" else "Edit route ${existing.letter}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                actions = { TextButton(onClick = save) { Text("Save") } },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    missing?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Button(onClick = save, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text("Save route (${waypoints.size} via point${if (waypoints.size == 1) "" else "s"})")
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = letter, onValueChange = { letter = it }, label = { Text("Letter") }, singleLine = true,
                    isError = letterClean in takenLetters, modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true,
                    modifier = Modifier.weight(3f),
                )
            }
            OutlinedTextField(
                value = origin, onValueChange = { origin = it }, label = { Text("Home (start of the trip to work)") },
                trailingIcon = { TextButton(onClick = { pasteInto { origin = it } }) { Text("Paste") } },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = destination, onValueChange = { destination = it }, label = { Text("Work") },
                trailingIcon = { TextButton(onClick = { pasteInto { destination = it } }) { Text("Paste") } },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = waypointText, onValueChange = { waypointText = it },
                label = { Text("Via points, one per line, home → work") },
                supportingText = { Text("${waypoints.size} via points. Coordinates (30.4512,-97.7921) or plus codes (CWC8+R9). Up to 8 tested.") },
                minLines = 4, maxLines = 10, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val points = extractPoints(clipboard.getText()?.text.orEmpty())
                        if (points.isEmpty()) toast("Clipboard is empty. Copy a point in Google Maps first.")
                        else {
                            val existingLines = waypointText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                            var ref = (listOf(origin) + existingLines).mapNotNull { parseLatLng(it) }.lastOrNull() ?: parseLatLng(destination)
                            val added = points.map { p -> PlusCodes.resolve(p, ref).also { r -> parseLatLng(r)?.let { ref = it } } }
                            waypointText = (existingLines + added).joinToString("\n")
                            Toast.makeText(context, "Added ${added.size} point${if (added.size == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Paste point") }
                OutlinedButton(
                    onClick = { waypointText = waypoints.dropLast(1).joinToString("\n") },
                    enabled = waypoints.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) { Text("Remove last") }
            }
            Text(
                "Tip: long-press the road in Google Maps, swipe up the Dropped pin card, tap the coordinates or plus code to copy, then Paste point.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (existing != null) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Delete route", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete route ${existing.letter}?") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete(existing.id) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
