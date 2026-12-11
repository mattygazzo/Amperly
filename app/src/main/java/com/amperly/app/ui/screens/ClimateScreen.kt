package com.amperly.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@Composable
fun ClimateScreen(vm: MainViewModel) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val hvac = snap?.hvac
    val temp = settings.hvacTemperature

    ScreenColumn("Climate") {
        Card {
            Label("Pre-conditioning")
            Text(if (hvac?.on == true) "On" else "Off", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                color = if (hvac?.on == true) C.blue else C.text)
            val details = listOfNotNull(
                hvac?.externalTemperature?.let { "Outside %.0f °C".format(it) },
                Fmt.instant(hvac?.nextHvacStartDate)?.let { "next start ${Fmt.day(it)} ${Fmt.time(it)}" },
                hvac?.socThreshold?.let { "needs at least $it% battery" },
            )
            if (details.isNotEmpty()) Hint(details.joinToString(" · "))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                val c = IconButtonDefaults.filledTonalIconButtonColors(containerColor = C.cardHi, contentColor = C.text)
                FilledTonalIconButton({ vm.repo.updateSettings { it.copy(hvacTemperature = (it.hvacTemperature - 1).coerceAtLeast(16.0)) } }, colors = c) {
                    Icon(Icons.Outlined.Remove, "Colder")
                }
                Text(fmtTemp(temp) + "C", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = C.text,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                FilledTonalIconButton({ vm.repo.updateSettings { it.copy(hvacTemperature = (it.hvacTemperature + 1).coerceAtMost(26.0)) } }, colors = c) {
                    Icon(Icons.Outlined.Add, "Warmer")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton("Start now", Icons.Outlined.AcUnit, color = C.blue, busy = vm.busy == "hvac", modifier = Modifier.weight(1f)) {
                    vm.command("hvac", "Climate start sent") { vm.repo.startHvac(temp) }
                }
                ActionButton("Stop", primary = false, color = C.blue, busy = vm.busy == "hvac-stop", enabled = hvac?.on != false) {
                    vm.command("hvac-stop", "Climate stop sent") { vm.repo.stopHvac() }
                }
            }
        }
    }
}
