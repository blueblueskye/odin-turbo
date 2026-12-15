package dev.ray.odinturbo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ray.odinturbo.model.Slot
import dev.ray.odinturbo.ui.screens.HomeScreen
import dev.ray.odinturbo.ui.screens.MacroEditorScreen
import dev.ray.odinturbo.ui.screens.ProfilesScreen
import dev.ray.odinturbo.ui.screens.SettingsScreen
import dev.ray.odinturbo.ui.screens.TestScreen
import dev.ray.odinturbo.ui.screens.TurboSetupScreen
import dev.ray.odinturbo.ui.theme.Brutal
import dev.ray.odinturbo.ui.theme.BrutalType
import dev.ray.odinturbo.ui.theme.brutalBorder
import dev.ray.odinturbo.ui.theme.gamepadEntry

sealed interface Route {
    data object Home : Route
    data object Profiles : Route
    data object Test : Route
    data object Settings : Route
    data class Turbo(val slot: Slot) : Route
    data class Macro(val slot: Slot) : Route
}

/** Small global UI flags read by MainActivity. */
object UiFlags {
    /** While true the activity swallows gamepad keys (Test screen, macro recording). */
    @Volatile var captureKeys = false
    /** Called when B is held while keys are captured, so the gamepad can get out again. */
    @Volatile var onHoldB: (() -> Unit)? = null
    var resumeCount by mutableIntStateOf(0)
    fun bumpResume() { resumeCount++ }
}

class Nav {
    var stack by mutableStateOf(listOf<Route>(Route.Home))
    val current get() = stack.last()
    fun go(r: Route) { stack = stack + r }
    fun top(r: Route) { stack = listOf(r) }
    fun back(): Boolean = if (stack.size > 1) { stack = stack.dropLast(1); true } else false
}

@Composable
fun AppRoot() {
    val nav = remember { Nav() }
    BackHandler(enabled = nav.current != Route.Home) { if (!nav.back()) nav.top(Route.Home) }

    val railFocus = remember { RailFocus() }
    Row(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) railFocus.vertical = e.key == Key.DirectionUp || e.key == Key.DirectionDown
                false
            }
            .background(Brutal.Cream)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Box(Modifier.weight(1f).fillMaxHeight().gamepadEntry(nav.current)) {
            when (val r = nav.current) {
                Route.Home -> HomeScreen(nav)
                Route.Profiles -> ProfilesScreen(nav)
                Route.Test -> TestScreen(onLeave = { nav.top(Route.Home) })
                Route.Settings -> SettingsScreen()
                is Route.Turbo -> TurboSetupScreen(r.slot, nav)
                is Route.Macro -> MacroEditorScreen(r.slot, nav)
            }
        }
        NavRail(nav, railFocus)
    }
}

/**
 * Keeps D-pad up/down inside the screen: the rail can only be entered sideways. (By distance
 * alone, "down" from a top-row control would often land on a rail item.)
 */
private class RailFocus {
    var vertical = false // last D-pad direction pressed
    var inside = false
    val canFocus get() = inside || !vertical
}

/** Navigation rail on the RIGHT (left-handed layout). */
@Composable
private fun NavRail(nav: Nav, focus: RailFocus) {
    val items = listOf(Route.Home to ("⌂" to "Home"), Route.Profiles to ("☰" to "Profiles"),
        Route.Test to ("◎" to "Test"), Route.Settings to ("⚙" to "Settings"))
    val root = when (nav.stack.first()) { Route.Profiles -> Route.Profiles; Route.Test -> Route.Test; Route.Settings -> Route.Settings; else -> Route.Home }
    Column(
        Modifier
            .fillMaxHeight()
            .width(96.dp)
            .onFocusChanged { focus.inside = it.hasFocus }
            .background(Brutal.Yellow)
            .drawBehind { drawLine(Brutal.Ink, Offset(0f, 0f), Offset(0f, size.height), 3.dp.toPx()) }
            .padding(start = 12.dp, end = 8.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items.forEach { (route, glyphLabel) ->
            val selected = root == route
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (selected) Modifier.brutalBorder(Brutal.Card, radius = 8.dp, shadow = 4.dp) else Modifier.padding(end = 4.dp, bottom = 4.dp))
                    .focusProperties { canFocus = focus.canFocus }
                    .clickable(role = Role.Tab) { nav.top(route) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(glyphLabel.first, style = BrutalType.Title.copy(fontSize = 24.sp))
                Spacer(Modifier.height(2.dp))
                Text(glyphLabel.second, style = BrutalType.Small.copy(color = Brutal.Ink))
            }
        }
    }
}

/** Sets [UiFlags.captureKeys] while the calling screen is shown. */
@Composable
fun CaptureGamepadKeys(active: Boolean = true) {
    DisposableEffect(active) {
        UiFlags.captureKeys = active
        onDispose { UiFlags.captureKeys = false }
    }
}
