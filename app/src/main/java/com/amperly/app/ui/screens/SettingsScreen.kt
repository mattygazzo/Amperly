package com.amperly.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amperly.app.BuildConfigInfo
import com.amperly.app.data.RenaultConfig
import com.amperly.app.ui.ActionButton
import com.amperly.app.ui.C
import com.amperly.app.ui.Card
import com.amperly.app.ui.Hint
import com.amperly.app.ui.Label
import com.amperly.app.ui.MainViewModel
import com.amperly.app.ui.ScreenColumn

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel, back: () -> Unit) {
    val session by vm.session.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    if (showLicenses) LicensesDialog { showLicenses = false }

    ScreenColumn("Settings", actions = {
        IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = C.sub) }
    }) {
        if (session.vehicles.size > 1) Card {
            Label("Vehicle")
            session.vehicles.forEach { v ->
                Row(Modifier.fillMaxWidth().clickable { vm.selectVehicle(v.vin) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(v.vin == session.vin, { vm.selectVehicle(v.vin) })
                    Column {
                        Text(v.displayName, color = C.text)
                        Hint(v.vin)
                    }
                }
            }
        }

        Card {
            Label("Background updates")
            Hint("How often Amperly checks the car for the widget and notifications. Android may delay checks to save battery.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 60 to "1 h", 120 to "2 h").forEach { (m, label) ->
                    FilterChip(settings.refreshMinutes == m, { vm.setRefreshMinutes(m) }, { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.green.copy(alpha = 0.18f), selectedLabelColor = C.green))
                }
            }
            if (settings.refreshMinutes == 0) Hint("Off: Amperly never contacts the car in the background. Data is refreshed only when you open the app, pull to refresh, or tap ↻ on the widget.")
        }

        Card {
            Label("Notifications")
            if (settings.refreshMinutes == 0) Text("Notifications need background updates, which are off.", color = C.amber, fontSize = 13.sp)
            Toggle("Charging finished or stopped", settings.notifyChargeDone) { v -> vm.repo.updateSettings { it.copy(notifyChargeDone = v) } }
            Toggle("Charging started", settings.notifyChargeStarted) { v -> vm.repo.updateSettings { it.copy(notifyChargeStarted = v) } }
            Toggle("Low battery", settings.notifyLowBattery) { v -> vm.repo.updateSettings { it.copy(notifyLowBattery = v) } }
            if (settings.notifyLowBattery) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Warn below", color = C.text, modifier = Modifier.weight(1f))
                    Text("${settings.lowBatteryThreshold}%", color = C.amber, fontWeight = FontWeight.Bold)
                }
                Slider(settings.lowBatteryThreshold.toFloat(), { v -> vm.repo.updateSettings { it.copy(lowBatteryThreshold = v.toInt()) } },
                    valueRange = 5f..50f, steps = 8, colors = com.amperly.app.ui.sliderColors(C.amber))
            }
        }

        Card {
            Label("Account")
            Text(if (session.demo) "Demo mode" else session.email, color = C.text)
            if (!session.demo) Hint(
                (if (session.password.isNotBlank()) "Automatic sign-in is on: the password is stored encrypted on this phone."
                else "Automatic sign-in is off: you'll be asked to sign in when the Renault session expires.") +
                    " Country: ${session.country}."
            )
            ActionButton(if (session.demo) "Leave demo" else "Sign out", Icons.AutoMirrored.Outlined.Logout, primary = false, color = C.red,
                modifier = Modifier.fillMaxWidth()) { confirmLogout = true }
        }

        Card {
            Label("Privacy")
            Hint("Amperly only connects to Renault's servers:")
            RenaultConfig.ALLOWED_HOSTS.forEach { Text("• $it", color = C.text, fontSize = 13.sp) }
            Hint("Any other connection is blocked in code. No analytics, no ads, no crash reports. Credentials and tokens are encrypted with the Android Keystore and never included in backups. Signing out deletes them.")
        }

        Card {
            Label("About")
            Text("Amperly ${BuildConfigInfo.version(androidx.compose.ui.platform.LocalContext.current)}", color = C.text)
            Hint("Unofficial app, not affiliated with, endorsed or supported by Renault. It uses the same unofficial connected-car API as the official app; Renault may change or block it at any time.")
            Hint("Use at your own risk. Remote commands (charging, climate, horn, lights) are sent to your car through Renault's servers; the app is provided \"as is\", without warranty of any kind, and the authors are not liable for any damage or cost arising from its use.")
            Hint("Renault, MY Renault, Dacia, Alpine and model names are trademarks of their respective owners, used only to describe compatibility.")
            Hint("Amperly is open-source software released under the MIT License. Endpoint knowledge comes from the open-source renault-api project (MIT).")
            ActionButton("Open-source licenses", primary = false, color = C.text, modifier = Modifier.fillMaxWidth()) { showLicenses = true }
        }
    }

    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false },
        title = { Text(if (session.demo) "Leave demo?" else "Sign out?") },
        text = { Text("Stored credentials and car data will be deleted from this phone.") },
        confirmButton = { TextButton({ confirmLogout = false; vm.logout() }) { Text("Sign out", color = C.red) } },
        dismissButton = { TextButton({ confirmLogout = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Toggle(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = C.text, modifier = Modifier.weight(1f))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.green))
    }
}

private val LIBRARIES = listOf(
    "AndroidX (Activity, Annotation, Arch Core, Collection, Compose UI, Foundation, Material, Material 3, Material Icons, Core, Lifecycle, Room, SQLite, Security Crypto, Startup, Tracing, WorkManager and related)" to "Apache License 2.0 · The Android Open Source Project",
    "OkHttp, Okio" to "Apache License 2.0 · Square, Inc.",
    "Kotlin standard library, kotlinx.coroutines, kotlinx.serialization, JetBrains annotations" to "Apache License 2.0 · JetBrains s.r.o. and Kotlin contributors",
    "Google Tink" to "Apache License 2.0 · Google LLC",
    "Gson, Guava ListenableFuture" to "Apache License 2.0 · Google LLC",
)

@Composable
private fun LicensesDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var fullText by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.card,
        title = { Text(if (fullText == null) "Open-source licenses" else "Apache License 2.0") },
        text = {
            Column(Modifier.androidx_verticalScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val t = fullText
                if (t != null) Text(t, fontSize = 11.sp, color = C.sub, lineHeight = 14.sp)
                else {
                    Text("Amperly · MIT License", color = C.text, fontWeight = FontWeight.SemiBold)
                    LIBRARIES.forEach { (name, license) ->
                        Column {
                            Text(name, color = C.text, fontSize = 14.sp)
                            Text(license, color = C.sub, fontSize = 12.sp)
                        }
                    }
                    Hint("Endpoint and payload knowledge: renault-api (hacf-fr/renault-api), MIT License. No code was copied.")
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
        dismissButton = {
            if (fullText == null) TextButton({
                fullText = context.resources.openRawResource(com.amperly.app.R.raw.apache_license).bufferedReader().use { it.readText() }
            }) { Text("Apache 2.0 text") }
            else TextButton({ fullText = null }) { Text("Back") }
        },
    )
}

@Composable
private fun Modifier.androidx_verticalScroll(): Modifier =
    this.verticalScroll(androidx.compose.foundation.rememberScrollState())
