package dev.ray.odinturbo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ray.odinturbo.engine.Engine
import dev.ray.odinturbo.model.ActionType
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.model.MacroMode
import dev.ray.odinturbo.model.Slot
import dev.ray.odinturbo.model.SlotConfig
import dev.ray.odinturbo.model.TurboMode
import dev.ray.odinturbo.model.chordLabel
import dev.ray.odinturbo.ui.Nav
import dev.ray.odinturbo.ui.Route
import dev.ray.odinturbo.ui.theme.Badge
import dev.ray.odinturbo.ui.theme.Brutal
import dev.ray.odinturbo.ui.theme.BrutalButton
import dev.ray.odinturbo.ui.theme.BrutalCard
import dev.ray.odinturbo.ui.theme.BrutalSwitch
import dev.ray.odinturbo.ui.theme.BrutalType
import dev.ray.odinturbo.ui.theme.Grow
import dev.ray.odinturbo.ui.theme.brutalBorder

@Composable
fun HomeScreen(nav: Nav) {
    val cfg by ConfigStore.config.collectAsState()
    val rt by Engine.runtime.collectAsState()
    val health = rememberHealth()
    var picking by remember { mutableStateOf(false) }
    val profile = cfg.activeProfile

    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
        // Top row: title, Shizuku chip, master switch
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Odin Turbo", style = BrutalType.Title.copy(fontSize = 28.sp))
            Spacer(Modifier.width(16.dp))
            ShizukuChip(health)
            Grow()
            if (rt.paused) {
                BrutalButton("Paused · resume", { Engine.setPaused(false) }, fill = Brutal.Orange)
                Spacer(Modifier.width(14.dp))
            }
            Text("Service", style = BrutalType.Label)
            Spacer(Modifier.width(10.dp))
            BrutalSwitch(cfg.masterEnabled, { on ->
                if (!on) Engine.stopAll()
                ConfigStore.update { it.copy(masterEnabled = on) }
            })
        }
        Spacer(Modifier.height(8.dp))
        HealthBanner(health)
        Spacer(Modifier.height(8.dp))

        // The two cards
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SlotCard(Slot.M1, profile.m1, rt.turboOn.contains(Slot.M1) || rt.macroPlaying == Slot.M1, nav, Modifier.weight(1f).fillMaxHeight())
            SlotCard(Slot.M2, profile.m2, rt.turboOn.contains(Slot.M2) || rt.macroPlaying == Slot.M2, nav, Modifier.weight(1f).fillMaxHeight())
        }
        Spacer(Modifier.height(8.dp))

        // Bottom bar: profile picker + new game profile
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfilePicker()
            Spacer(Modifier.width(12.dp))
            Text(if (cfg.autoSwitch) "Auto-switch: on" else "Auto-switch: off", style = BrutalType.BodyMuted)
            Grow()
            BrutalButton("+ Game profile", { picking = true })
        }
    }

    if (picking) AppPickerDialog(onDismiss = { picking = false }) { app ->
        ConfigStore.addGameProfile(app.label, app.packageName)
        picking = false
    }
}

@Composable
private fun SlotCard(slot: Slot, cfg: SlotConfig, active: Boolean, nav: Nav, modifier: Modifier) {
    BrutalCard(modifier, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(slot.name, Brutal.Card)
            Spacer(Modifier.width(8.dp))
            when (cfg.action) {
                ActionType.TURBO -> Badge("TURBO", Brutal.Orange)
                ActionType.MACRO -> Badge("MACRO", Brutal.Cyan)
                ActionType.OFF -> Badge("OFF", Brutal.Card)
            }
            Grow()
            if (active) Text("● running", style = BrutalType.Label)
        }
        Spacer(Modifier.height(8.dp))
        when (cfg.action) {
            ActionType.TURBO -> TurboCardBody(slot, cfg, nav)
            ActionType.MACRO -> MacroCardBody(slot, cfg, nav)
            ActionType.OFF -> OffCardBody(slot, nav)
        }
    }
}

@Composable
private fun ColumnScope.TurboCardBody(slot: Slot, cfg: SlotConfig, nav: Nav) {
    val t = cfg.turbo
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.requiredSize(84.dp).background(Brutal.Orange, CircleShape).border(3.dp, Brutal.Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(t.target.label, style = BrutalType.Display.copy(fontSize = if (t.target.label.length > 1) 30.sp else 40.sp)) }
        Spacer(Modifier.width(16.dp))
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${t.rate}", style = BrutalType.Display)
                Spacer(Modifier.width(6.dp))
                Text("presses/s", style = BrutalType.Heading, modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(if (t.mode == TurboMode.HOLD) "Repeats while held" else "Tap to start, tap to stop", style = BrutalType.Body)
            Text("Press ${t.pressPct}% of each beat", style = BrutalType.BodyMuted)
        }
    }
    Spacer(Modifier.weight(1f))
    BrutalButton("Edit turbo →", { nav.go(Route.Turbo(slot)) }, fill = Brutal.Yellow, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ColumnScope.MacroCardBody(slot: Slot, cfg: SlotConfig, nav: Nav) {
    val m = cfg.macro
    // Weighted, so the button below always gets its full height first.
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val lines = if (maxHeight < 135.dp) 1 else 2 // less room while the red bar shows
        Column {
            Text(m.name, style = BrutalType.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            ArrowChips(m.acts.map { it.label }, Brutal.Cyan, maxLines = lines)
            Spacer(Modifier.height(10.dp))
            val modeText = when (m.mode) {
                MacroMode.ONCE -> "plays once per press"
                MacroMode.LOOP_WHILE_HELD -> "loops while held"
                MacroMode.TAP_TOGGLE -> "tap to loop, tap to stop"
            }
            Text("${m.acts.size} actions · ${m.totalMs} ms · $modeText", style = BrutalType.Body)
        }
    }
    BrutalButton("Edit macro →", { nav.go(Route.Macro(slot)) }, fill = Brutal.Yellow, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ColumnScope.OffCardBody(slot: Slot, nav: Nav) {
    Column(Modifier.weight(1f)) {
        Text("Not used", style = BrutalType.Title)
        Text("$slot works as a normal button.", style = BrutalType.BodyMuted)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BrutalButton("Use as turbo", {
            setAction(slot, ActionType.TURBO); nav.go(Route.Turbo(slot))
        }, fill = Brutal.Orange, modifier = Modifier.weight(1f))
        BrutalButton("Use as macro", {
            setAction(slot, ActionType.MACRO); nav.go(Route.Macro(slot))
        }, fill = Brutal.Cyan, modifier = Modifier.weight(1f))
    }
}

fun setAction(slot: Slot, action: ActionType) {
    Engine.stopAll()
    val id = ConfigStore.current.activeProfileId
    ConfigStore.updateProfile(id) { p -> p.withSlot(slot, p.slot(slot).copy(action = action)) }
}

@Composable
fun ProfilePicker() {
    val cfg by ConfigStore.config.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.brutalBorder(Brutal.Card, radius = 8.dp, shadow = 4.dp)
                .clickable(role = Role.DropdownList) { open = true }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Profile:", style = BrutalType.BodyMuted)
            Spacer(Modifier.width(8.dp))
            Text(cfg.activeProfile.name, style = BrutalType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(220.dp))
            Text("▾", style = BrutalType.Label)
        }
        DropdownMenu(open, { open = false }, modifier = Modifier.background(Brutal.Card)) {
            cfg.profiles.forEach { p ->
                Text(
                    (if (p.id == cfg.activeProfileId) "● " else "○ ") + p.name,
                    style = BrutalType.Label,
                    modifier = Modifier.fillMaxWidth()
                        .clickable { Engine.stopAll(); ConfigStore.setActiveProfile(p.id); open = false }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                )
            }
        }
    }
}
