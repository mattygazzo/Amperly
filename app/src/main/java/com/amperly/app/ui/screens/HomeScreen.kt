package com.amperly.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amperly.app.data.Fmt
import com.amperly.app.ui.ActionButton
import com.amperly.app.ui.C
import com.amperly.app.ui.Card
import com.amperly.app.ui.Hint
import com.amperly.app.ui.Label
import com.amperly.app.ui.MainViewModel
import com.amperly.app.ui.ScreenColumn
import com.amperly.app.ui.Stat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel, openSettings: () -> Unit) {
    val session by vm.session.collectAsStateWithLifecycle()
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val b = snap?.battery
    var confirmHorn by remember { mutableStateOf(false) }

    PullToRefreshBox(isRefreshing = vm.refreshing, onRefresh = { vm.refresh() }) {
        ScreenColumn(
            session.vehicle?.modelName ?: "My car",
            actions = {
                IconButton({ vm.refresh() }, enabled = !vm.refreshing) { Icon(Icons.Outlined.Refresh, "Refresh", tint = C.sub) }
                IconButton(openSettings) { Icon(Icons.Outlined.Settings, "Settings", tint = C.sub) }
            },
        ) {
            session.vehicle?.plate?.takeIf { it.isNotBlank() }?.let { Text(it, color = C.sub, fontSize = 14.sp) }
            if (session.demo) Hint("Demo mode: data is simulated and no command reaches a real car.")

            // ---------------- battery
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BatteryRing(b?.batteryLevel, b?.charging == true, target = snap?.soc?.socTarget)
                    Spacer(Modifier.width(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(Fmt.km(b?.batteryAutonomy), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = C.text)
                        Text("estimated range", fontSize = 13.sp, color = C.sub)
                        Spacer(Modifier.size(4.dp))
                        Text(Fmt.chargeLine(b), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            color = if (b?.charging == true) C.green else C.text)
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    // not every model reports these (the Megane E-Tech doesn't): show them only when present
                    b?.batteryAvailableEnergy?.takeIf { it > 0 }?.let { Stat("Energy", Fmt.kwh(it), Modifier.weight(1f)) }
                    b?.batteryTemperature?.let { Stat("Battery temp", "%.0f °C".format(it), Modifier.weight(1f)) }
                    Stat("Charge limit", snap?.soc?.socTarget?.let { "$it%" } ?: "--", Modifier.weight(1f))
                }
                val carTime = Fmt.ago(b?.timestamp)
                if (vm.refreshing && snap == null) Hint("Loading…")
                else Hint(listOfNotNull(carTime?.let { "Car reported $it" }, snap?.fetchedAt?.takeIf { it > 0 }?.let { "checked ${Fmt.ago(it)}" }).joinToString(" · "))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionButton("Start charging", Icons.Outlined.Bolt, busy = vm.busy == "charge-start",
                        enabled = b?.plugged != false && b?.charging != true, modifier = Modifier.weight(1f)) {
                        vm.command("charge-start", "Charge start sent to the car") { vm.repo.startCharge() }
                    }
                    ActionButton("Stop", Icons.Outlined.PowerSettingsNew, busy = vm.busy == "charge-stop", primary = false,
                        color = C.red, enabled = b?.charging == true) {
                        vm.command("charge-stop", "Charge stop sent to the car") { vm.repo.stopCharge() }
                    }
                }
            }

            // ---------------- climate
            Card {
                val hvac = snap?.hvac
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("Climate")
                        Text(if (hvac?.on == true) "Pre-conditioning on" else "Off", fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                            color = if (hvac?.on == true) C.blue else C.text)
                        hvac?.externalTemperature?.let { Hint("Outside %.0f °C".format(it)) }
                    }
                    if (hvac?.on == true) ActionButton("Stop", busy = vm.busy == "hvac", primary = false, color = C.blue) {
                        vm.command("hvac", "Climate stop sent") { vm.repo.stopHvac() }
                    } else ActionButton("Start ${fmtTemp(settings.hvacTemperature)}", Icons.Outlined.AcUnit, busy = vm.busy == "hvac", color = C.blue) {
                        vm.command("hvac", "Climate start sent") { vm.repo.startHvac(settings.hvacTemperature) }
                    }
                }
            }

            // ---------------- location
            Card {
                val loc = snap?.location
                Label("Location")
                if (loc?.gpsLatitude != null && loc.gpsLongitude != null) {
                    Text("%.5f, %.5f".format(Locale.US, loc.gpsLatitude, loc.gpsLongitude), fontSize = 16.sp, color = C.text)
                    Fmt.ago(loc.lastUpdateTime)?.let { Hint("Last position $it") }
                } else Hint("No position available yet")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Open in Maps", Icons.Outlined.Map, primary = false, color = C.text,
                        enabled = loc?.gpsLatitude != null, modifier = Modifier.weight(1f)) {
                        val uri = Uri.parse("geo:${loc!!.gpsLatitude},${loc.gpsLongitude}?q=${loc.gpsLatitude},${loc.gpsLongitude}(My car)")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            .onFailure { vm.toast("No maps app installed") }
                    }
                    ActionButton("Update", Icons.Outlined.MyLocation, primary = false, color = C.text, busy = vm.busy == "loc") {
                        vm.command("loc", "Position update requested") { vm.repo.refreshLocation() }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Flash lights", Icons.Outlined.FlashlightOn, primary = false, color = C.amber,
                        busy = vm.busy == "lights", modifier = Modifier.weight(1f)) {
                        vm.command("lights", "Lights request sent", refreshAfter = false) { vm.repo.hornOrLights("lights") }
                    }
                    ActionButton("Horn", Icons.Outlined.Campaign, primary = false, color = C.amber,
                        busy = vm.busy == "horn", modifier = Modifier.weight(1f)) { confirmHorn = true }
                }
            }

            // ---------------- odometer
            Card {
                Row {
                    Stat("Odometer", Fmt.km(snap?.cockpit?.totalMileage), Modifier.weight(1f))
                    Stat("VIN", session.vehicle?.vin?.let { if (it.length > 8) "…" + it.takeLast(8) else it } ?: "--", Modifier.weight(1f))
                }
            }
            snap?.errors?.forEach { Text(it, color = C.amber, fontSize = 13.sp) }
        }
    }

    if (confirmHorn) AlertDialog(
        onDismissRequest = { confirmHorn = false },
        title = { Text("Sound the horn?") },
        text = { Text("The car will honk wherever it is.") },
        confirmButton = {
            TextButton({ confirmHorn = false; vm.command("horn", "Horn request sent", refreshAfter = false) { vm.repo.hornOrLights("horn") } }) { Text("Honk") }
        },
        dismissButton = { TextButton({ confirmHorn = false }) { Text("Cancel") } },
    )
}

fun fmtTemp(t: Double) = if (t % 1.0 == 0.0) "%.0f°".format(t) else "%.1f°".format(t)

@Composable
private fun BatteryRing(level: Int?, charging: Boolean, target: Int?) {
    val p by animateFloatAsState((level ?: 0) / 100f, label = "level")
    val color = when {
        charging -> C.green
        (level ?: 100) <= 20 -> C.red
        (level ?: 100) <= 35 -> C.amber
        else -> C.green
    }
    Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(124.dp)) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(C.line, 135f, 270f, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            if (p > 0f) drawArc(color, 135f, 270f * p, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            target?.takeIf { it in 1..99 }?.let { t ->
                // small tick at the charge limit
                val angle = Math.toRadians(135.0 + 270.0 * t / 100)
                val r = arc.width / 2; val cx = size.width / 2; val cy = size.height / 2
                val o1 = Offset(cx + ((r - stroke) * Math.cos(angle)).toFloat(), cy + ((r - stroke) * Math.sin(angle)).toFloat())
                val o2 = Offset(cx + ((r + stroke * 0.6f) * Math.cos(angle)).toFloat(), cy + ((r + stroke * 0.6f) * Math.sin(angle)).toFloat())
                drawLine(C.text.copy(alpha = 0.7f), o1, o2, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (level == null) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text("$level%", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = C.text)
            if (charging) Icon(Icons.Outlined.Bolt, null, tint = C.green, modifier = Modifier.size(18.dp))
        }
    }
}
