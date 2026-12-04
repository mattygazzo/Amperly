package com.amperly.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amperly.app.data.Fmt
import com.amperly.app.data.HvacProgram
import com.amperly.app.data.Schedules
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
    var startAt by remember { mutableStateOf(LocalTime.of(7, 30)) }

    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var programs by remember { mutableStateOf<List<HvacProgram>>(emptyList()) }
    var original by remember { mutableStateOf<List<HvacProgram>>(emptyList()) }

    LaunchedEffect(Unit) {
        val s = vm.load { vm.repo.hvacSettings() }
        failed = s == null
        if (s != null) {
            val list = Schedules.padded(s.schedules.map { Schedules.hvacFromApi(it) }, 5, { it.id }) { HvacProgram(it) }
            programs = list; original = list
        }
        loading = false
    }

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

        Card {
            Label("Start at a set time (once)")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeField("Start at", startAt, Modifier.weight(1f)) { startAt = it }
                val whenAt = nextOccurrence(startAt)
                ActionButton("Schedule", Icons.Outlined.Schedule, color = C.blue, primary = false, busy = vm.busy == "hvac-at") {
                    vm.command("hvac-at", "Climate scheduled for ${Fmt.day(whenAt.toInstant())} ${Fmt.time(whenAt.toInstant())}") {
                        vm.repo.startHvac(temp, whenAt.toInstant())
                    }
                }
            }
            Hint("Pre-conditioning starts at ${"%02d:%02d".format(startAt.hour, startAt.minute)} ${if (nextOccurrence(startAt).toLocalDate() == LocalDate.now()) "today" else "tomorrow"}.")
        }

        Text("Weekly programs", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = C.text)
        when {
            loading -> CircularProgressIndicator()
            failed -> Hint("Climate programs are not available for this car right now.")
            else -> {
                Hint("The car is ready at the chosen time on the selected days. Times are your local time.")
                programs.forEach { p ->
                    HvacProgramCard(p) { u -> programs = programs.map { if (it.id == u.id) u else it } }
                }
                ActionButton("Save programs", Icons.Outlined.Save, color = C.blue, busy = vm.busy == "hvac-sched",
                    enabled = programs != original, modifier = Modifier.fillMaxWidth()) {
                    val toSave = programs
                    vm.command("hvac-sched", "Climate programs sent to the car", refreshAfter = false) {
                        vm.repo.saveHvacSchedules(toSave); original = toSave
                    }
                }
            }
        }
    }
}

private fun nextOccurrence(t: LocalTime): ZonedDateTime {
    val now = ZonedDateTime.now(ZoneId.systemDefault())
    val today = now.with(t).withSecond(0).withNano(0)
    return if (today.isAfter(now.plusMinutes(5))) today else today.plusDays(1)
}

@Composable
private fun HvacProgramCard(p: HvacProgram, onChange: (HvacProgram) -> Unit) {
    var expanded by remember { mutableStateOf(p.activated) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Program ${p.id}", fontWeight = FontWeight.SemiBold, color = C.text)
                Hint(if (p.days.isEmpty()) "Not set" else "${daysSummary(p.days)} · ready at %02d:%02d".format(p.readyAt.hour, p.readyAt.minute))
            }
            Switch(p.activated, {
                onChange(p.copy(activated = it, days = if (it && p.days.isEmpty()) java.time.DayOfWeek.entries.take(5).toSet() else p.days))
                if (it) expanded = true
            }, colors = SwitchDefaults.colors(checkedTrackColor = C.blue))
        }
        if (expanded || p.activated) {
            DayChips(p.days, C.blue) { onChange(p.copy(days = it)) }
            TimeField("Ready at", p.readyAt, Modifier.fillMaxWidth()) { onChange(p.copy(readyAt = it)) }
            if (p.mixed) Hint("This program had different times on different days; saving applies the same time to all selected days.")
        }
    }
}
