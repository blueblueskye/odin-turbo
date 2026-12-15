package dev.ray.odinturbo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ray.odinturbo.engine.Engine
import dev.ray.odinturbo.model.ActionType
import dev.ray.odinturbo.model.Btn
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.model.Slot
import dev.ray.odinturbo.model.TurboMode
import dev.ray.odinturbo.ui.Nav
import dev.ray.odinturbo.ui.Route
import dev.ray.odinturbo.ui.theme.Badge
import dev.ray.odinturbo.ui.theme.Brutal
import dev.ray.odinturbo.ui.theme.BrutalButton
import dev.ray.odinturbo.ui.theme.BrutalCard
import dev.ray.odinturbo.ui.theme.BrutalType
import dev.ray.odinturbo.ui.theme.ButtonGlyph
import dev.ray.odinturbo.ui.theme.Grow
import dev.ray.odinturbo.ui.theme.SectionTitle
import dev.ray.odinturbo.ui.theme.Segmented
import dev.ray.odinturbo.ui.theme.brutalBorder
import dev.ray.odinturbo.ui.theme.BrutalSlider

/** Title row shared by the turbo and macro editors, with the slot's action switch. */
@Composable
fun EditorHeader(slot: Slot, title: String, action: ActionType, nav: Nav) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BrutalButton("←", { nav.back() }, fill = Brutal.Card)
        Spacer(Modifier.width(14.dp))
        Text("$slot · $title", style = BrutalType.Title)
        Spacer(Modifier.width(12.dp))
        Badge(ConfigStore.current.activeProfile.name, Brutal.Card)
        Grow()
        Segmented(
            listOf(ActionType.TURBO to "Turbo", ActionType.MACRO to "Macro", ActionType.OFF to "Off"),
            action,
            { a ->
                if (a == action) return@Segmented
                setAction(slot, a)
                when (a) {
                    ActionType.TURBO -> { nav.back(); nav.go(Route.Turbo(slot)) }
                    ActionType.MACRO -> { nav.back(); nav.go(Route.Macro(slot)) }
                    ActionType.OFF -> nav.back()
                }
            },
            accent = if (action == ActionType.MACRO) Brutal.Cyan else Brutal.Orange,
            modifier = Modifier.width(300.dp),
        )
    }
}

@Composable
fun TurboSetupScreen(slot: Slot, nav: Nav) {
    val cfg by ConfigStore.config.collectAsState()
    val profile = cfg.activeProfile
    val saved = profile.slot(slot).turbo
    var target by remember(profile.id) { mutableStateOf(saved.target) }
    var mode by remember(profile.id) { mutableStateOf(saved.mode) }
    var rate by remember(profile.id) { mutableStateOf(saved.rate.toFloat()) }
    var pct by remember(profile.id) { mutableStateOf(saved.pressPct.toFloat()) }
    val draft = saved.copy(target = target, mode = mode, rate = rate.toInt(), pressPct = pct.toInt())
    val dirty = draft != saved

    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
        EditorHeader(slot, "Turbo setup", ActionType.TURBO, nav)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Left: target + mode
            BrutalCard(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SectionTitle("Target button")
                    Spacer(Modifier.height(10.dp))
                    Btn.faceAndShoulder.chunked(5).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { b ->
                                ButtonGlyph(b.label, target == b, size = 48.dp, round = b.ordinal <= Btn.Y.ordinal, onClick = { target = b })
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("D-pad", style = BrutalType.Label, modifier = Modifier.width(56.dp))
                        Btn.dpad.forEach { b ->
                            ButtonGlyph(b.label, target == b, size = 48.dp, round = false, onClick = { target = b })
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    SectionTitle("Mode")
                    Spacer(Modifier.height(8.dp))
                    Segmented(listOf(TurboMode.HOLD to "Hold", TurboMode.TOGGLE to "Toggle"), mode, { mode = it })
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (mode == TurboMode.HOLD) "Hold $slot: ${target.label} repeats until you let go."
                        else "Tap $slot to start repeating ${target.label}, tap again to stop.",
                        style = BrutalType.BodyMuted,
                    )
                }
            }
            // Right: speed, preview, press length, save
            BrutalCard(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    SectionTitle("Speed")
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${rate.toInt()}", style = BrutalType.Display.copy(fontSize = 64.sp, lineHeight = 64.sp))
                        Spacer(Modifier.width(8.dp))
                        Text("presses/s", style = BrutalType.Heading, modifier = Modifier.padding(bottom = 10.dp))
                    }
                    BrutalSlider(rate, { rate = it }, 5f..30f, accent = Brutal.Orange)
                    Row { Text("5", style = BrutalType.Small); Grow(); Text("30", style = BrutalType.Small) }
                    Spacer(Modifier.height(12.dp))
                    SectionTitle("One second")
                    Spacer(Modifier.height(6.dp))
                    BeatPreview(rate.toInt(), pct.toInt())
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("Press length")
                        Grow()
                        val ms = (1000f / rate * pct / 100f).toInt()
                        Text("${pct.toInt()}% · $ms ms down", style = BrutalType.Label)
                    }
                    BrutalSlider(pct, { pct = it }, 20f..80f, step = 5f, accent = Brutal.Orange)
                }
                Spacer(Modifier.height(10.dp))
                BrutalButton(
                    if (dirty) "Save" else "Saved ✓",
                    {
                        Engine.stopAll()
                        ConfigStore.updateProfile(profile.id) { p ->
                            p.withSlot(slot, p.slot(slot).copy(action = ActionType.TURBO, turbo = draft))
                        }
                    },
                    fill = if (dirty) Brutal.Orange else Brutal.Card,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** One second of turbo: one block per press, block width = press length. */
@Composable
private fun BeatPreview(rate: Int, pct: Int) {
    Box(
        Modifier.fillMaxWidth().height(40.dp)
            .brutalBorder(Brutal.Card, radius = 6.dp, shadow = 3.dp, border = 2.5.dp)
            .padding(6.dp)
            .drawBehind {
                val slot = size.width / rate
                val w = (slot * pct / 100f).coerceAtLeast(2f)
                for (i in 0 until rate) {
                    drawRect(Brutal.Orange, topLeft = Offset(i * slot, 0f), size = Size(w, size.height))
                    drawRect(Brutal.Ink, topLeft = Offset(i * slot, 0f), size = Size(2.dp.toPx(), size.height))
                }
            },
    )
}

