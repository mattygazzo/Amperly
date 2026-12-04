package com.amperly.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amperly.app.data.ChargeProgram
import com.amperly.app.data.Schedules
import com.amperly.app.ui.ActionButton
import com.amperly.app.ui.C
import com.amperly.app.ui.Card
import com.amperly.app.ui.Hint
import com.amperly.app.ui.Label
import com.amperly.app.ui.MainViewModel
import com.amperly.app.ui.ScreenColumn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalTime

@Composable
fun ChargingScreen(vm: MainViewModel) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // charge levels
    var target by remember(snap?.soc?.socTarget) { mutableIntStateOf(snap?.soc?.socTarget ?: 80) }
    var minimum by remember(snap?.soc?.socMin) { mutableIntStateOf(snap?.soc?.socMin ?: 15) }
    val levelsChanged = target != snap?.soc?.socTarget || minimum != snap?.soc?.socMin

    // schedules
    var loading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf<String?>(null) }
    var programs by remember { mutableStateOf<List<ChargeProgram>>(emptyList()) }
    var original by remember { mutableStateOf<List<ChargeProgram>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        loading = true
        val s = vm.load { vm.repo.chargeSettings() }
        loadFailed = s == null
        if (s != null) {
            mode = s.mode
            val list = Schedules.padded(s.schedules.map { Schedules.chargeFromApi(it) }, 5, { it.id }) { ChargeProgram(it) }
            programs = list; original = list
        }
        loading = false
    }

    ScreenColumn("Charging", actions = {
        IconButton({ reload++ }) { Icon(Icons.Outlined.Refresh, "Reload", tint = C.sub) }
    }) {
        Card {
            Label("Charge levels")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Charge limit", color = C.text, modifier = Modifier.weight(1f))
                Text("$target%", color = C.green, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Slider(target.toFloat(), { target = it.toInt() }, valueRange = 55f..100f, steps = 8,
                colors = com.amperly.app.ui.sliderColors(C.green))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Always charge up to", color = C.text, modifier = Modifier.weight(1f))
                Text("$minimum%", color = C.blue, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Slider(minimum.toFloat(), { minimum = it.toInt() }, valueRange = 15f..45f, steps = 5,
                colors = com.amperly.app.ui.sliderColors(C.blue))
            Hint("When plugged in the car always charges immediately up to the minimum level, even outside the schedule, and stops at the limit.")
            ActionButton("Save levels", Icons.Outlined.Save, busy = vm.busy == "soc", enabled = levelsChanged,
                modifier = Modifier.fillMaxWidth()) {
                vm.command("soc", "Charge levels sent to the car", refreshAfter = false) { vm.repo.setSocLevels(minimum, target) }
            }
        }

        Card {
            Label("Charge mode")
            if (loading) CircularProgressIndicator()
            else {
                val scheduled = mode?.contains("sched", ignoreCase = true) == true
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("always_charging" to "Charge now", "schedule_mode" to "Scheduled").forEachIndexed { i, (value, label) ->
                        SegmentedButton(
                            selected = (i == 1) == scheduled,
                            onClick = {
                                if ((i == 1) != scheduled) vm.command("mode", "Charge mode sent", refreshAfter = false) {
                                    vm.repo.setChargeMode(value); mode = if (i == 1) "scheduled" else "always"
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                            colors = SegmentedButtonDefaults.colors(activeContainerColor = C.green.copy(alpha = 0.18f), activeContentColor = C.green),
                        ) { Text(label) }
                    }
                }
                Hint(if (mode == null) "The car did not report its current mode." else "\"Charge now\" charges as soon as you plug in; \"Scheduled\" waits for the programs below.")
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Charge programs", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = C.text, modifier = Modifier.weight(1f))
        }
        when {
            loading -> CircularProgressIndicator()
            loadFailed -> Hint("Charge programs are not available for this car right now.")
            else -> {
                Hint("Times are your local time. The car stores up to 5 weekly programs.")
                programs.forEach { p ->
                    ChargeProgramCard(p) { updated -> programs = programs.map { if (it.id == updated.id) updated else it } }
                }
                ActionButton("Save programs", Icons.Outlined.Save, busy = vm.busy == "sched", enabled = programs != original,
                    modifier = Modifier.fillMaxWidth()) {
                    val toSave = programs
                    vm.command("sched", "Charge programs sent to the car", refreshAfter = false) {
                        vm.repo.saveChargeSchedules(toSave); original = toSave
                    }
                }
            }
        }
    }
}

@Composable
private fun ChargeProgramCard(p: ChargeProgram, onChange: (ChargeProgram) -> Unit) {
    var expanded by remember { mutableStateOf(p.activated) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Program ${p.id}", fontWeight = FontWeight.SemiBold, color = C.text)
                Hint(if (p.days.isEmpty()) "Not set" else "${daysSummary(p.days)} · %02d:%02d → %02d:%02d".format(p.start.hour, p.start.minute, p.end.hour, p.end.minute))
            }
            Switch(p.activated, {
                onChange(p.copy(activated = it, days = if (it && p.days.isEmpty()) java.time.DayOfWeek.entries.toSet() else p.days))
                if (it) expanded = true
            }, colors = SwitchDefaults.colors(checkedTrackColor = C.green))
        }
        if (expanded || p.activated) {
            DayChips(p.days, C.green) { onChange(p.copy(days = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeField("Start", p.start, Modifier.weight(1f)) { onChange(p.copy(start = it)) }
                TimeField("End", p.end, Modifier.weight(1f)) { end ->
                    var minutes = Duration.between(p.start, end).toMinutes().toInt()
                    if (minutes <= 0) minutes += 24 * 60
                    onChange(p.copy(durationMin = minutes.coerceIn(15, 24 * 60 - 15)))
                }
            }
            if (p.mixed) Hint("This program had different times on different days; saving applies the same times to all selected days.")
        }
    }
}
