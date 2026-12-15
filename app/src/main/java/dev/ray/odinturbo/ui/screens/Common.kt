package dev.ray.odinturbo.ui.screens

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.ray.odinturbo.service.TurboAccessibilityService
import dev.ray.odinturbo.shizuku.ShizukuBridge
import dev.ray.odinturbo.ui.Status
import dev.ray.odinturbo.ui.UiFlags
import dev.ray.odinturbo.ui.theme.Brutal
import dev.ray.odinturbo.ui.theme.BrutalButton
import dev.ray.odinturbo.ui.theme.BrutalCard
import dev.ray.odinturbo.ui.theme.BrutalChip
import dev.ray.odinturbo.ui.theme.BrutalType
import dev.ray.odinturbo.ui.theme.brutalBorder
import dev.ray.odinturbo.ui.theme.gamepadEntry

/** Snapshot of everything the app needs to work. */
data class Health(
    val shizukuRunning: Boolean,
    val shizukuPermission: Boolean,
    val shizukuService: Boolean,
    val accessibilityOn: Boolean,
    val overlayAllowed: Boolean,
)

@Composable
fun rememberHealth(): Health {
    val context = LocalContext.current
    val sh by ShizukuBridge.state.collectAsState()
    val connected by TurboAccessibilityService.connected.collectAsState()
    val resume = UiFlags.resumeCount
    val a11y = remember(resume, connected) { connected || Status.accessibilityEnabled(context) }
    val overlay = remember(resume) { Status.overlayAllowed(context) }
    return Health(sh.running, sh.permission, sh.serviceConnected, a11y, overlay)
}

/** Shows the first problem with a one-tap fix, or nothing when all is well. */
@Composable
fun HealthBanner(health: Health, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (text, action) = when {
        !health.shizukuRunning -> "Shizuku is not running. Open the Shizuku app and tap Start." to null
        !health.shizukuPermission -> "Odin Turbo needs Shizuku permission." to ("Grant Shizuku" to { ShizukuBridge.requestPermission() })
        !health.shizukuService -> "Connecting to the Shizuku input service…" to ("Retry" to { ShizukuBridge.bindIfPossible() })
        !health.accessibilityOn -> "The accessibility service is off, so M1/M2 can't be caught." to
            ("Turn on" to {
                if (!ShizukuBridge.enableAccessibility()) Status.openAccessibilitySettings(context)
                UiFlags.bumpResume()
            })
        !health.overlayAllowed -> "Overlay permission is missing (pill, toast, edge panel)." to
            ("Allow" to { ShizukuBridge.allowOverlay(); UiFlags.bumpResume() })
        else -> return
    }
    Row(
        modifier.fillMaxWidth().brutalBorder(Brutal.Red, radius = 8.dp, shadow = 4.dp).padding(horizontal = 12.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("!", style = BrutalType.Heading)
        Spacer(Modifier.width(12.dp))
        Text(text, style = BrutalType.Label, modifier = Modifier.weight(1f))
        if (action != null) BrutalButton(action.first, action.second, fill = Brutal.Card)
    }
}

@Composable
fun ShizukuChip(health: Health) {
    val ok = health.shizukuRunning && health.shizukuPermission && health.shizukuService
    val text = when {
        ok -> "Shizuku connected"
        !health.shizukuRunning -> "Shizuku off"
        !health.shizukuPermission -> "Shizuku: no permission"
        else -> "Shizuku: connecting"
    }
    Row(
        Modifier.brutalBorder(if (ok) Brutal.Cyan else Brutal.Red, radius = 20.dp, shadow = 3.dp, border = 2.5.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).background(Brutal.Ink, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(text, style = BrutalType.Label)
    }
}

data class AppEntry(val label: String, val packageName: String)

/** Picks a launchable app for a new game profile. */
@Composable
fun AppPickerDialog(onDismiss: () -> Unit, onPick: (AppEntry) -> Unit) {
    val context = LocalContext.current
    val apps = remember {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }
    Dialog(onDismissRequest = onDismiss) {
        BrutalCard(Modifier.fillMaxWidth().heightIn(max = 520.dp).gamepadEntry()) {
            Text("New game profile", style = BrutalType.Title)
            Text("Pick the game or emulator. The profile starts as a copy of Default.", style = BrutalType.BodyMuted)
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(apps, key = { it.packageName }) { app ->
                    Column(
                        Modifier.fillMaxWidth().brutalBorder(Brutal.Card, radius = 6.dp, shadow = 3.dp, border = 2.dp)
                            .clickable { onPick(app) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(app.label, style = BrutalType.Label)
                        Text(app.packageName, style = BrutalType.Small)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            BrutalButton("Cancel", onDismiss, fill = Brutal.Card)
        }
    }
}

/**
 * "A › B › C" chips that wrap onto up to [maxLines] lines. If they still don't fit, the rest
 * is summed up as "+N".
 */
@Composable
fun ArrowChips(labels: List<String>, fill: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, maxLines: Int = 2) {
    SubcomposeLayout(modifier.fillMaxWidth()) { constraints ->
        val gap = 6.dp.roundToPx()
        val loose = Constraints(maxWidth = constraints.maxWidth)
        fun chip(slot: Any, text: String, arrow: Boolean) = subcompose(slot) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrutalChip(text, fill = fill)
                if (arrow) Text("›", style = BrutalType.Heading, modifier = Modifier.padding(horizontal = 5.dp))
            }
        }.first().measure(loose)
        // Positions for these pieces, or null if they need more than maxLines lines.
        fun place(pieces: List<Placeable>): List<IntOffset>? {
            var x = 0; var line = 0
            val lineHeight = (pieces.maxOfOrNull { it.height } ?: 0) + gap
            return pieces.map { p ->
                if (x > 0 && x + p.width > constraints.maxWidth) { x = 0; line++ }
                if (line >= maxLines) return null
                IntOffset(x, line * lineHeight).also { x += p.width }
            }
        }
        val shown = labels.take(40)
        val chips = shown.mapIndexed { i, l -> chip(i, l, arrow = i < labels.lastIndex) }
        var pieces = chips
        var at = if (shown.size == labels.size) place(pieces) else null
        var n = shown.size
        while (at == null && n > 0) {
            n--
            pieces = chips.take(n) + chip("more$n", "+${labels.size - n}", arrow = false)
            at = place(pieces)
        }
        val spots = at.orEmpty()
        val height = pieces.zip(spots).maxOfOrNull { (p, o) -> o.y + p.height } ?: 0
        layout(constraints.maxWidth, height) { pieces.zip(spots).forEach { (p, o) -> p.place(o) } }
    }
}
