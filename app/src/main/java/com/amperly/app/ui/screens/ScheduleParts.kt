package com.amperly.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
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
import com.amperly.app.ui.C
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun DayChips(days: Set<DayOfWeek>, color: androidx.compose.ui.graphics.Color, onChange: (Set<DayOfWeek>) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { d ->
            val on = d in days
            Box(
                Modifier.size(38.dp).background(if (on) color.copy(alpha = 0.2f) else C.cardHi, CircleShape)
                    .border(1.dp, if (on) color else C.line, CircleShape)
                    .clickable { onChange(if (on) days - d else days + d) },
                contentAlignment = Alignment.Center,
            ) {
                Text(d.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), color = if (on) color else C.sub,
                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}

/** A tappable time box that opens a 24h time picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(label: String, time: LocalTime, modifier: Modifier = Modifier, onChange: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(
        modifier.background(C.cardHi, RoundedCornerShape(12.dp)).border(1.dp, C.line, RoundedCornerShape(12.dp))
            .clickable { open = true }.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(label, fontSize = 12.sp, color = C.sub)
        Text("%02d:%02d".format(time.hour, time.minute), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = C.text)
    }
    if (open) {
        val state = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton({ onChange(LocalTime.of(state.hour, state.minute)); open = false }) { Text("OK") } },
            dismissButton = { TextButton({ open = false }) { Text("Cancel") } },
            text = {
                TimePicker(state, colors = TimePickerDefaults.colors(
                    clockDialColor = C.cardHi, selectorColor = C.green,
                    timeSelectorSelectedContainerColor = C.green.copy(alpha = 0.2f),
                    timeSelectorSelectedContentColor = C.green,
                ))
            },
            containerColor = C.card,
        )
    }
}

fun daysSummary(days: Set<DayOfWeek>): String = when {
    days.isEmpty() -> "No days"
    days.size == 7 -> "Every day"
    days == DayOfWeek.entries.take(5).toSet() -> "Weekdays"
    days == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "Weekends"
    else -> days.sortedBy { it.ordinal }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
}
