package com.csakewitz.commutelock.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.csakewitz.commutelock.data.Settings
import com.csakewitz.commutelock.net.AppSignature

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: Settings, onSave: (Settings) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var key by remember { mutableStateOf(settings.apiKey) }
    var show by remember { mutableStateOf(false) }
    var threshold by remember { mutableStateOf(settings.alertThresholdMinutes) }
    var refresh by remember { mutableStateOf(settings.refreshSeconds) }
    val sha1 = remember { AppSignature.sha1Pretty(context) ?: "unknown" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Google API key", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = key, onValueChange = { key = it }, label = { Text("API key") }, singleLine = true,
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { TextButton(onClick = { show = !show }) { Text(if (show) "Hide" else "Show") } },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { clipboard.getText()?.text?.trim()?.let { key = it } }) { Text("Paste key") }
            Text(
                "Stored only on this phone. Create it in Google Cloud Console → APIs & Services → Credentials, " +
                    "restricted to Android apps with the package and fingerprint below, and to the Routes API.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()
            Text("Alert me when arrival slips by", style = MaterialTheme.typography.titleMedium)
            val thresholds = listOf(3, 5, 10)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                thresholds.forEachIndexed { i, m ->
                    SegmentedButton(selected = threshold == m, onClick = { threshold = m }, shape = SegmentedButtonDefaults.itemShape(i, thresholds.size)) { Text("$m min") }
                }
            }
            Text("Update travel time during a drive every", style = MaterialTheme.typography.titleMedium)
            val intervals = listOf(60, 120, 300)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                intervals.forEachIndexed { i, s ->
                    SegmentedButton(selected = refresh == s, onClick = { refresh = s }, shape = SegmentedButtonDefaults.itemShape(i, intervals.size)) { Text("${s / 60} min") }
                }
            }
            Text(
                "Each update is one Routes API request. Longer intervals cost less.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    onSave(settings.copy(apiKey = key, alertThresholdMinutes = threshold, refreshSeconds = refresh))
                    Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                    onBack()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save settings") }

            HorizontalDivider()
            Text("For restricting your API key", style = MaterialTheme.typography.titleMedium)
            Text("Package name", style = MaterialTheme.typography.labelMedium)
            Text(context.packageName, fontFamily = FontFamily.Monospace)
            Text("SHA-1 certificate fingerprint", style = MaterialTheme.typography.labelMedium)
            Text(sha1, fontFamily = FontFamily.Monospace)
            OutlinedButton(onClick = {
                clipboard.setText(AnnotatedString(sha1))
                Toast.makeText(context, "Fingerprint copied", Toast.LENGTH_SHORT).show()
            }) { Text("Copy fingerprint") }
        }
    }
}
