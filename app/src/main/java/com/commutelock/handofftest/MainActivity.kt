package com.commutelock.handofftest

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A launch waiting for the tester to say what Google Maps did. */
data class PendingTest(val route: SavedRoute, val toWork: Boolean, val method: LaunchMethod)

class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private val routes = mutableStateListOf<SavedRoute>()
    private val results = mutableStateListOf<TestResult>()

    /** Set just before handing off; once we come back to the app we ask for the result. */
    private var pending by mutableStateOf<PendingTest?>(null)
    private var awaitingReturn = false
    private var askForResult by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = Store(this)
        routes.addAll(store.loadRoutes())
        results.addAll(store.loadResults())
        setContent { MaterialTheme { App() } }
    }

    override fun onResume() {
        super.onResume()
        if (awaitingReturn && pending != null) {
            awaitingReturn = false
            askForResult = true
        }
    }

    private fun handOff(route: SavedRoute, toWork: Boolean, method: LaunchMethod) {
        val uri = MapsLauncher.uriFor(method, route.forDirection(toWork))
        pending = PendingTest(route, toWork, method)
        awaitingReturn = true
        if (!MapsLauncher.launch(this, uri)) {
            awaitingReturn = false
            askForResult = true
            Toast.makeText(this, "Nothing could open that link", Toast.LENGTH_LONG).show()
        }
    }

    private fun recordResult(outcome: Outcome, notes: String) {
        val p = pending ?: return
        val result = TestResult(
            timeMillis = System.currentTimeMillis(),
            routeLetter = p.route.letter,
            routeName = p.route.name,
            toWork = p.toWork,
            method = p.method,
            waypointCount = p.route.waypoints.size,
            outcome = outcome,
            notes = notes.trim(),
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            mapsVersion = MapsLauncher.mapsVersion(this) ?: "not installed",
        )
        results.add(0, result)
        store.saveResults(results)
        pending = null
        askForResult = false
    }

    private fun shareLog() {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val header = "time,route,direction,method,via_points,outcome,device,android,maps_version,notes"
        val lines = results.map { r ->
            listOf(
                fmt.format(Date(r.timeMillis)),
                "${r.routeLetter} ${r.routeName}",
                if (r.toWork) "to work" else "to home",
                r.method.name,
                r.waypointCount.toString(),
                r.outcome.name,
                r.device,
                r.androidVersion,
                r.mapsVersion,
                r.notes,
            ).joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" }
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Commute Lock handoff test results")
            putExtra(Intent.EXTRA_TEXT, (listOf(header) + lines).joinToString("\n"))
        }
        startActivity(Intent.createChooser(send, "Share test log"))
    }

    @Composable
    private fun App() {
        var screen by remember { mutableStateOf<Screen>(Screen.Routes) }
        var toWork by remember { mutableStateOf(true) }

        BackHandler(enabled = screen != Screen.Routes) { screen = Screen.Routes }

        when (val s = screen) {
            Screen.Routes -> RoutesScreen(
                routes = routes,
                toWork = toWork,
                onDirection = { toWork = it },
                mapsVersion = MapsLauncher.mapsVersion(this),
                resultCount = results.size,
                onLaunch = { route, method -> handOff(route, toWork, method) },
                onEdit = { screen = Screen.Edit(it) },
                onAdd = { screen = Screen.Edit(null) },
                onLog = { screen = Screen.Log },
            )
            is Screen.Edit -> EditScreen(
                existing = s.route,
                takenLetters = routes.filter { it.id != s.route?.id }.map { it.letter },
                onSave = { saved ->
                    val i = routes.indexOfFirst { it.id == saved.id }
                    if (i >= 0) routes[i] = saved else routes.add(saved)
                    val sorted = routes.sortedBy { it.letter }
                    routes.clear()
                    routes.addAll(sorted)
                    store.saveRoutes(routes)
                    screen = Screen.Routes
                },
                onDelete = { id ->
                    routes.removeAll { it.id == id }
                    store.saveRoutes(routes)
                    screen = Screen.Routes
                },
                onBack = { screen = Screen.Routes },
            )
            Screen.Log -> LogScreen(
                results = results,
                onShare = ::shareLog,
                onClear = {
                    results.clear()
                    store.saveResults(results)
                },
                onBack = { screen = Screen.Routes },
            )
        }

        val p = pending
        if (askForResult && p != null) {
            ResultDialog(
                pending = p,
                onSave = ::recordResult,
                onDiscard = {
                    pending = null
                    askForResult = false
                },
            )
        }
    }
}

sealed interface Screen {
    data object Routes : Screen
    data class Edit(val route: SavedRoute?) : Screen
    data object Log : Screen
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutesScreen(
    routes: List<SavedRoute>,
    toWork: Boolean,
    onDirection: (Boolean) -> Unit,
    mapsVersion: String?,
    resultCount: Int,
    onLaunch: (SavedRoute, LaunchMethod) -> Unit,
    onEdit: (SavedRoute) -> Unit,
    onAdd: () -> Unit,
    onLog: () -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Handoff test") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Add route") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = if (mapsVersion != null) "Google Maps $mapsVersion installed"
                    else "Google Maps is not installed: links will open in a browser",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (mapsVersion != null) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.error,
                )
            }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = toWork,
                        onClick = { onDirection(true) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("To work") }
                    SegmentedButton(
                        selected = !toWork,
                        onClick = { onDirection(false) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("To home") }
                }
            }
            if (routes.isEmpty()) {
                item {
                    Text(
                        "No routes yet. Tap + and add your commute with 1–8 via points " +
                            "(\"lat,lng\" is most reliable).",
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(routes, key = { it.id }) { route ->
                RouteCard(route, toWork, onLaunch = { onLaunch(route, it) }, onEdit = { onEdit(route) })
            }
            item {
                OutlinedButton(onClick = onLog, modifier = Modifier.fillMaxWidth()) {
                    Text("Test log ($resultCount)")
                }
            }
            item {
                Text(
                    "Navigate: link with dir_action=navigate · Preview: link, route overview · " +
                        "Intent: google.navigation: with undocumented waypoints (starts from your location).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(72.dp))
            }
        }
    }
}

@Composable
fun RouteCard(route: SavedRoute, toWork: Boolean, onLaunch: (LaunchMethod) -> Unit, onEdit: () -> Unit) {
    val trip = route.forDirection(toWork)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(route.letter, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(route.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (toWork) "Trip to work" else "Trip to home",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "From ${if (toWork) "Home" else "Work"}: ${trip.origin}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                    )
                    Text(
                        "To ${if (toWork) "Work" else "Home"}: ${trip.destination}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                    )
                    Text(
                        "${trip.waypoints.size} via point${if (trip.waypoints.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit ${route.name}") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onLaunch(LaunchMethod.NAVIGATE_LINK) }, modifier = Modifier.weight(1f)) {
                    Text(LaunchMethod.NAVIGATE_LINK.label)
                }
                OutlinedButton(onClick = { onLaunch(LaunchMethod.PREVIEW_LINK) }, modifier = Modifier.weight(1f)) {
                    Text(LaunchMethod.PREVIEW_LINK.label)
                }
                OutlinedButton(onClick = { onLaunch(LaunchMethod.NAV_INTENT) }, modifier = Modifier.weight(1f)) {
                    Text(LaunchMethod.NAV_INTENT.label)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(
    existing: SavedRoute?,
    takenLetters: List<String>,
    onSave: (SavedRoute) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
) {
    val nextLetter = remember {
        ('A'..'Z').map { it.toString() }.firstOrNull { it !in takenLetters } ?: "Z"
    }
    var letter by remember { mutableStateOf(existing?.letter ?: nextLetter) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var origin by remember { mutableStateOf(existing?.origin ?: "") }
    var destination by remember { mutableStateOf(existing?.destination ?: "") }
    var waypointText by remember { mutableStateOf(existing?.waypoints?.joinToString("\n") ?: "") }

    val waypoints = waypointText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val letterClean = letter.trim().uppercase().take(2)

    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    /** The last coordinate already in the route, used to place short plus codes like "CWC8+R9". */
    fun lastKnownPoint(): PlusCodes.LatLng? =
        (listOf(origin) + waypoints + listOf(destination)).mapNotNull { parseLatLng(it) }.lastOrNull()

    val pasteInto: ((String) -> Unit) -> Unit = { set ->
        val point = extractPoints(clipboard.getText()?.text.orEmpty()).firstOrNull()
        if (point == null) {
            Toast.makeText(context, "Clipboard is empty. Copy a point in Google Maps first.", Toast.LENGTH_LONG).show()
        } else {
            set(PlusCodes.resolve(point, lastKnownPoint()))
        }
    }

    val missing = when {
        letterClean.isEmpty() -> "Add a letter"
        letterClean in takenLetters -> "Letter $letterClean is already used"
        origin.isBlank() -> "Add Home"
        destination.isBlank() -> "Add Work"
        else -> null
    }
    val save: () -> Unit = {
        if (missing != null) {
            Toast.makeText(context, missing, Toast.LENGTH_LONG).show()
        } else {
            val (points, converted, unresolved) = resolvePlusCodes(origin.trim(), destination.trim(), waypoints)
            if (converted > 0 || unresolved > 0) {
                val msg = buildString {
                    if (converted > 0) append("Converted $converted plus code${if (converted == 1) "" else "s"} to coordinates. ")
                    if (unresolved > 0) append("$unresolved short plus code${if (unresolved == 1) "" else "s"} kept as text: add one point as coordinates or a full code.")
                }
                Toast.makeText(context, msg.trim(), Toast.LENGTH_LONG).show()
            }
            onSave(
                SavedRoute(
                    id = existing?.id ?: java.util.UUID.randomUUID().toString(),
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
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = { TextButton(onClick = save) { Text("Save") } },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (missing != null) {
                        Text(missing, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = save, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text("Save route (${waypoints.size} via point${if (waypoints.size == 1) "" else "s"})")
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = letter, onValueChange = { letter = it },
                    label = { Text("Letter") }, singleLine = true,
                    isError = letterClean in takenLetters,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Name") }, singleLine = true,
                    modifier = Modifier.weight(3f),
                )
            }
            OutlinedTextField(
                value = origin, onValueChange = { origin = it },
                label = { Text("Home (start of the trip to work)") },
                trailingIcon = { TextButton(onClick = { pasteInto { origin = it } }) { Text("Paste") } },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = destination, onValueChange = { destination = it },
                label = { Text("Work") },
                trailingIcon = { TextButton(onClick = { pasteInto { destination = it } }) { Text("Paste") } },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = waypointText, onValueChange = { waypointText = it },
                label = { Text("Via points, one per line, home → work") },
                supportingText = {
                    Text("${waypoints.size} via points. Coordinates (30.4512,-97.7921) or plus codes (CWC8+R9 or 862FCWC8+R9)")
                },
                minLines = 4,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val text = clipboard.getText()?.text.orEmpty()
                        val points = extractPoints(text)
                        if (points.isEmpty()) {
                            Toast.makeText(context, "Clipboard is empty. Copy a point in Google Maps first.", Toast.LENGTH_LONG).show()
                        } else {
                            val existingLines = waypointText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                            var ref = (listOf(origin) + existingLines).mapNotNull { parseLatLng(it) }.lastOrNull()
                                ?: parseLatLng(destination)
                            val added = points.map { p ->
                                PlusCodes.resolve(p, ref).also { r -> parseLatLng(r)?.let { ref = it } }
                            }
                            waypointText = (existingLines + added).joinToString("\n")
                            Toast.makeText(context, "Added ${points.size} point${if (points.size == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Paste point") }
                OutlinedButton(
                    onClick = {
                        val lines = waypointText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        waypointText = lines.dropLast(1).joinToString("\n")
                    },
                    enabled = waypoints.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) { Text("Remove last") }
            }
            if (existing != null) {
                TextButton(onClick = { onDelete(existing.id) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Delete route", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/**
 * Pulls "lat,lng" pairs out of pasted text: plain coordinates ("30.4512, -97.7921"),
 * Google Maps links ("…/@30.4512,-97.7921,15z" or "?q=30.4512,-97.7921"), or several lines.
 * If no coordinates are found, the trimmed text itself is returned as one point (an address).
 */
fun extractPoints(text: String): List<String> {
    val t = text.trim()
    if (t.isEmpty()) return emptyList()
    val pair = Regex("""(-?\d{1,2}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)""")
    val found = pair.findAll(t).mapNotNull { m ->
        val lat = m.groupValues[1].toDouble()
        val lng = m.groupValues[2].toDouble()
        if (lat in -90.0..90.0 && lng in -180.0..180.0) "${m.groupValues[1]},${m.groupValues[2]}" else null
    }.distinct().toList()
    return found.ifEmpty { listOf(t.lines().first().trim()) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(results: List<TestResult>, onShare: () -> Unit, onClear: () -> Unit, onBack: () -> Unit) {
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    var confirmClear by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Test log") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = onShare, enabled = results.isNotEmpty()) {
                        Icon(Icons.Filled.Share, contentDescription = "Share log as CSV")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (results.isEmpty()) item { Text("No results yet.") }
            items(results) { r ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "${r.routeLetter} · ${if (r.toWork) "to work" else "to home"} · ${r.method.label} · ${r.waypointCount} via",
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(r.outcome.label)
                        if (r.notes.isNotEmpty()) Text(r.notes, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${fmt.format(Date(r.timeMillis))} · ${r.device} · Android ${r.androidVersion} · Maps ${r.mapsVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (results.isNotEmpty()) {
                item {
                    TextButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Clear log", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all results?") },
            confirmButton = { TextButton(onClick = { onClear(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ResultDialog(pending: PendingTest, onSave: (Outcome, String) -> Unit, onDiscard: () -> Unit) {
    var outcome by remember { mutableStateOf<Outcome?>(null) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("What did Google Maps do?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Route ${pending.route.letter}, ${if (pending.toWork) "to work" else "to home"}, " +
                        "${pending.method.label}, ${pending.route.waypoints.size} via points.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Outcome.entries.forEach { o ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = outcome == o, onClick = { outcome = o }, role = Role.RadioButton)
                            .padding(vertical = 4.dp),
                    ) {
                        RadioButton(selected = outcome == o, onClick = null)
                        Text(o.label, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                OutlinedTextField(
                    value = notes, onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { outcome?.let { onSave(it, notes) } }, enabled = outcome != null) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDiscard) { Text("Skip") } },
    )
}
