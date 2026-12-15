package dev.ray.odinturbo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.ray.odinturbo.engine.Engine
import dev.ray.odinturbo.model.ActionType
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.model.SlotConfig
import dev.ray.odinturbo.service.TurboAccessibilityService
import dev.ray.odinturbo.ui.Nav
import dev.ray.odinturbo.ui.Route
import dev.ray.odinturbo.ui.theme.Badge
import dev.ray.odinturbo.ui.theme.Brutal
import dev.ray.odinturbo.ui.theme.BrutalButton
import dev.ray.odinturbo.ui.theme.BrutalCard
import dev.ray.odinturbo.ui.theme.BrutalSwitch
import dev.ray.odinturbo.ui.theme.BrutalType
import dev.ray.odinturbo.ui.theme.Grow

@Composable
fun ProfilesScreen(nav: Nav) {
    val cfg by ConfigStore.config.collectAsState()
    val fg by TurboAccessibilityService.foreground.collectAsState()
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Profiles", style = BrutalType.Title)
            Grow()
            Text("Auto-switch by game", style = BrutalType.Label)
            Spacer(Modifier.width(10.dp))
            BrutalSwitch(cfg.autoSwitch, { on -> ConfigStore.update { it.copy(autoSwitch = on) } })
            Spacer(Modifier.width(16.dp))
            BrutalButton("+ Game profile", { picking = true })
        }
        Text("Last app in front: ${fg ?: "–"}", style = BrutalType.BodyMuted)
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(cfg.profiles, key = { it.id }) { p ->
                val active = p.id == cfg.activeProfileId
                BrutalCard(Modifier.fillMaxWidth(), fill = if (active) Brutal.Yellow else Brutal.Card, contentPadding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(p.name, style = BrutalType.Heading)
                                if (active) { Spacer(Modifier.width(10.dp)); Badge("ACTIVE", Brutal.Card) }
                            }
                            Text(p.packageName ?: "Used for every game without its own profile", style = BrutalType.Small)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SlotSummary("M1", p.m1)
                                SlotSummary("M2", p.m2)
                            }
                        }
                        if (!active) BrutalButton("Use", { Engine.stopAll(); ConfigStore.setActiveProfile(p.id) }, fill = Brutal.Card)
                        else BrutalButton("Edit", { nav.top(Route.Home) }, fill = Brutal.Card)
                        if (!p.isDefault) {
                            Spacer(Modifier.width(10.dp))
                            if (confirmDelete == p.id) BrutalButton("Sure? Delete", { ConfigStore.deleteProfile(p.id); confirmDelete = null }, fill = Brutal.Red)
                            else BrutalButton("Delete", { confirmDelete = p.id }, fill = Brutal.Card)
                        }
                    }
                }
            }
        }
    }

    if (picking) AppPickerDialog(onDismiss = { picking = false }) { app ->
        ConfigStore.addGameProfile(app.label, app.packageName)
        picking = false
    }
}

@Composable
private fun SlotSummary(name: String, s: SlotConfig) {
    val (text, fill) = when (s.action) {
        ActionType.TURBO -> "$name turbo ${s.turbo.target.label} ${s.turbo.rate}/s" to Brutal.Orange
        ActionType.MACRO -> "$name macro ${s.macro.name}" to Brutal.Cyan
        ActionType.OFF -> "$name off" to Brutal.Card
    }
    Badge(text, fill)
}
