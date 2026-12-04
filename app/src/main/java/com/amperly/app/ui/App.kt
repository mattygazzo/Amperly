package com.amperly.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amperly.app.ui.screens.ChargingScreen
import com.amperly.app.ui.screens.ClimateScreen
import com.amperly.app.ui.screens.HistoryScreen
import com.amperly.app.ui.screens.HomeScreen
import com.amperly.app.ui.screens.LoginScreen
import com.amperly.app.ui.screens.SettingsScreen

object C {
    val bg = Color(0xFF0E1116)
    val card = Color(0xFF161A22)
    val cardHi = Color(0xFF1C212B)
    val line = Color(0xFF242A35)
    val text = Color(0xFFF2F3F5)
    val sub = Color(0xFF9AA1AE)
    val dim = Color(0xFF6B7280)
    val green = Color(0xFF3DDC97)
    val blue = Color(0xFF5AA9FF)
    val amber = Color(0xFFFFC14D)
    val red = Color(0xFFFF6B6B)
}

private val scheme = darkColorScheme(
    primary = C.green, onPrimary = Color(0xFF00281A), secondary = C.blue,
    background = C.bg, surface = C.card, surfaceVariant = C.cardHi, onSurface = C.text,
    onSurfaceVariant = C.sub, outline = C.line, error = C.red,
    surfaceContainer = C.card, surfaceContainerHigh = C.cardHi, surfaceContainerHighest = C.cardHi,
)

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Car", Icons.Outlined.DirectionsCar),
    CHARGE("Charging", Icons.Outlined.BatteryChargingFull),
    CLIMATE("Climate", Icons.Outlined.AcUnit),
    HISTORY("History", Icons.Outlined.History),
}

@Composable
fun App(vm: MainViewModel) {
    MaterialTheme(colorScheme = scheme) {
        val session by vm.session.collectAsStateWithLifecycle()
        val snack = remember { SnackbarHostState() }
        LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }

        if (!session.loggedIn) {
            Scaffold(containerColor = C.bg, snackbarHost = { SnackbarHost(snack) }) { pad ->
                Box(Modifier.padding(pad)) { LoginScreen(vm) }
            }
            return@MaterialTheme
        }

        var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
        var settingsOpen by rememberSaveable { mutableStateOf(false) }
        BackHandler(settingsOpen || tab != Tab.HOME) { if (settingsOpen) settingsOpen = false else tab = Tab.HOME }

        Scaffold(
            containerColor = C.bg,
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                if (!settingsOpen) NavigationBar(containerColor = C.card, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t, onClick = { tab = t },
                            icon = { Icon(t.icon, null) }, label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = C.green, selectedTextColor = C.green,
                                indicatorColor = C.green.copy(alpha = 0.14f),
                                unselectedIconColor = C.sub, unselectedTextColor = C.sub,
                            ),
                        )
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                if (settingsOpen) SettingsScreen(vm) { settingsOpen = false }
                else when (tab) {
                    Tab.HOME -> HomeScreen(vm) { settingsOpen = true }
                    Tab.CHARGE -> ChargingScreen(vm)
                    Tab.CLIMATE -> ClimateScreen(vm)
                    Tab.HISTORY -> HistoryScreen(vm)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ shared components

@Composable
fun ScreenColumn(
    title: String,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = if (title.length > 16) 22.sp else 26.sp, fontWeight = FontWeight.Bold, color = C.text,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            actions()
        }
        content()
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .background(C.card, RoundedCornerShape(20.dp))
            .border(1.dp, C.line, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun Label(text: String, color: Color = C.sub) =
    Text(text.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = color)

@Composable
fun sliderColors(color: Color) = androidx.compose.material3.SliderDefaults.colors(
    thumbColor = color, activeTrackColor = color, inactiveTrackColor = C.line,
    activeTickColor = Color(0x5500281A), inactiveTickColor = C.dim,
)

@Composable
fun Hint(text: String) = Text(text, fontSize = 13.sp, color = C.dim, lineHeight = 18.sp)

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = 12.sp, color = C.sub)
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = C.text)
    }
}

@Composable
fun ActionButton(
    text: String,
    icon: ImageVector? = null,
    busy: Boolean = false,
    enabled: Boolean = true,
    primary: Boolean = true,
    color: Color = C.green,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val inner: @Composable RowScope.() -> Unit = {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = if (primary) Color(0xFF00281A) else color)
        else if (icon != null) Icon(icon, null, Modifier.size(18.dp))
        if (busy || icon != null) Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.SemiBold)
    }
    val pad = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    if (primary) Button(
        onClick = onClick, enabled = enabled && !busy, modifier = modifier, contentPadding = pad,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color(0xFF00281A)),
        shape = RoundedCornerShape(14.dp), content = inner,
    ) else OutlinedButton(
        onClick = onClick, enabled = enabled && !busy, modifier = modifier, contentPadding = pad,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        border = androidx.compose.foundation.BorderStroke(1.dp, C.line),
        shape = RoundedCornerShape(14.dp), content = inner,
    )
}
