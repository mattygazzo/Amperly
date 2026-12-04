package com.amperly.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amperly.app.data.ChargeSession
import com.amperly.app.data.Fmt
import com.amperly.app.ui.C
import com.amperly.app.ui.Card
import com.amperly.app.ui.Hint
import com.amperly.app.ui.Label
import com.amperly.app.ui.MainViewModel
import com.amperly.app.ui.ScreenColumn
import com.amperly.app.ui.Stat
import java.util.Locale

@Composable
fun HistoryScreen(vm: MainViewModel) {
    var days by rememberSaveable { mutableIntStateOf(30) }
    var loading by remember { mutableStateOf(true) }
    var sessions by remember { mutableStateOf<List<ChargeSession>?>(null) }

    LaunchedEffect(days) {
        loading = true
        sessions = vm.load { vm.repo.charges(days) }
        loading = false
    }

    ScreenColumn("History") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30 to "30 days", 90 to "90 days", 365 to "1 year").forEach { (d, label) ->
                FilterChip(days == d, { days = d }, { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.green.copy(alpha = 0.18f), selectedLabelColor = C.green))
            }
        }
        val list = sessions
        when {
            loading -> CircularProgressIndicator()
            list == null -> Hint("Charge history is not available right now.")
            list.isEmpty() -> Hint("No charges recorded in this period.")
            else -> {
                val energy = list.sumOf { it.chargeEnergyRecovered ?: 0.0 }
                val added = list.sumOf { s -> ((s.chargeEndBatteryLevel ?: 0) - (s.chargeStartBatteryLevel ?: 0)).coerceAtLeast(0) }
                Card {
                    Label("Summary")
                    Row(Modifier.fillMaxWidth()) {
                        Stat("Charges", list.size.toString(), Modifier.weight(1f))
                        Stat("Energy", "%.0f kWh".format(Locale.getDefault(), energy), Modifier.weight(1f))
                        Stat("Added", "$added%", Modifier.weight(1f))
                    }
                }
                list.forEach { ChargeRow(it) }
            }
        }
    }
}

@Composable
private fun ChargeRow(s: ChargeSession) {
    val start = Fmt.instant(s.chargeStartDate)
    val end = Fmt.instant(s.chargeEndDate)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(start?.let { "${Fmt.day(it)} · ${Fmt.time(it)}" } ?: "Unknown date", fontWeight = FontWeight.SemiBold, color = C.text)
                Hint(listOfNotNull(
                    end?.let { "until ${Fmt.time(it)}" },
                    Fmt.duration(s.chargeDuration?.toInt()),
                    s.chargeStartInstantaneousPower?.takeIf { it > 0 }?.let { "%.0f kW".format(it) },
                    s.chargeEndStatus?.takeIf { !it.equals("ok", true) },
                ).joinToString(" · "))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${s.chargeStartBatteryLevel ?: "?"}% → ${s.chargeEndBatteryLevel ?: "?"}%", color = C.green, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                s.chargeEnergyRecovered?.let { Hint("%.1f kWh".format(Locale.getDefault(), it)) }
            }
        }
    }
}
