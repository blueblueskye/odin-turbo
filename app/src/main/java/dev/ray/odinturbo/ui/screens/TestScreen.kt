package dev.ray.odinturbo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ray.odinturbo.engine.Engine
import dev.ray.odinturbo.engine.InputLog
import dev.ray.odinturbo.engine.Injector
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.ui.CaptureGamepadKeys
import dev.ray.odinturbo.ui.UiFlags
import dev.ray.odinturbo.ui.theme.Brutal
import dev.ray.odinturbo.ui.theme.BrutalButton
import dev.ray.odinturbo.ui.theme.BrutalCard
import dev.ray.odinturbo.ui.theme.BrutalType
import dev.ray.odinturbo.ui.theme.Grow
import dev.ray.odinturbo.ui.theme.SectionTitle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun TestScreen(onLeave: () -> Unit) {
    CaptureGamepadKeys(true)
    DisposableEffect(Unit) {
        UiFlags.onHoldB = onLeave
        onDispose { UiFlags.onHoldB = null }
    }
    LifecycleResumeEffect(Unit) { // only log while the app is in front
        InputLog.enabled = true
        onPauseOrDispose { InputLog.enabled = false }
    }
    val entries by InputLog.entries.collectAsState()
    val cfg by ConfigStore.config.collectAsState()
    var sentPerSec by remember { mutableIntStateOf(0) }
    var arrivedPerSec by remember { mutableIntStateOf(0) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        var lastSent = Injector.sentPresses.get()
        var lastArrived = InputLog.arrivedPresses.get()
        while (true) {
            delay(1000)
            val s = Injector.sentPresses.get(); val a = InputLog.arrivedPresses.get()
            sentPerSec = s - lastSent; arrivedPerSec = a - lastArrived
            if (sentPerSec > 0 || arrivedPerSec > 0) android.util.Log.i("OdinTurboTest", "per second: sent=$sentPerSec arrived=$arrivedPerSec")
            lastSent = s; lastArrived = a
        }
    } }

    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Test", style = BrutalType.Title)
            Spacer(Modifier.width(12.dp))
            Text("Press M1 / M2 here. Hold B to leave.", style = BrutalType.BodyMuted)
            Grow()
            BrutalButton("Clear", { InputLog.clear() }, fill = Brutal.Card)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BrutalCard(Modifier.weight(1.5f).fillMaxHeight(), contentPadding = 12.dp) {
                SectionTitle("Live key events (newest first)")
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(entries, key = { it.seq }) { e ->
                        Text(
                            String.format(Locale.US, "%-6s %-4s %-14s dev=%-3d %-9s t=%d %s%s",
                                e.via, if (e.down) "DOWN" else "UP", e.keyName, e.deviceId,
                                if (e.keyName.startsWith("STICK")) "" else if (e.injected) "injected" else "real", e.eventTime,
                                if (e.via == "APP" && e.injected) "lat=${e.latencyMs}ms " else "", e.note),
                            style = BrutalType.Mono,
                            maxLines = 1,
                        )
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BrutalCard(Modifier.fillMaxWidth(), fill = Brutal.Orange) {
                    SectionTitle("Injected presses / s")
                    Row(verticalAlignment = Alignment.Bottom) {
                        // Sized so two-digit counts and both words fit on one line.
                        val number = BrutalType.Display.copy(fontSize = 44.sp, lineHeight = 60.sp)
                        Text("$sentPerSec", style = number, maxLines = 1)
                        Spacer(Modifier.width(6.dp))
                        Text("sent", style = BrutalType.Label, maxLines = 1, modifier = Modifier.padding(bottom = 14.dp))
                        Grow()
                        Text("$arrivedPerSec", style = number, maxLines = 1)
                        Spacer(Modifier.width(6.dp))
                        Text("arrived", style = BrutalType.Label, maxLines = 1, modifier = Modifier.padding(bottom = 14.dp))
                    }
                    Text("“arrived” = injected key-downs this screen received", style = BrutalType.Small.copy(color = Brutal.Ink))
                }
                BrutalCard(Modifier.fillMaxWidth()) {
                    val t = cfg.activeProfile.m1.turbo
                    SectionTitle("Timing test")
                    // Result replaces the description so it is never pushed off-screen.
                    val r = testResult
                    if (r != null) Text(r, style = BrutalType.Label)
                    else Text("Sends 30 presses of ${t.target.label} at ${t.rate}/s (M1 turbo settings) and counts what arrives.", style = BrutalType.BodyMuted)
                    Spacer(Modifier.height(10.dp))
                    BrutalButton(if (testing) "Running…" else "Run timing test", {
                        if (testing) return@BrutalButton
                        testing = true; testResult = null
                        val a0 = InputLog.arrivedPresses.get(); val s0 = Injector.sentPresses.get()
                        InputLog.resetLatency()
                        val start = System.nanoTime()
                        Engine.runTimingTest(30) {
                            val secs = (System.nanoTime() - start) / 1e9
                            Thread.sleep(150) // let the last events arrive
                            val sent = Injector.sentPresses.get() - s0
                            val arrived = InputLog.arrivedPresses.get() - a0
                            val text = String.format(Locale.US, "%d sent · %d arrived · %.2f s (%.1f/s) · avg latency %.1f ms",
                                sent, arrived, secs, sent / secs, InputLog.averageLatencyMs())
                            android.util.Log.i("OdinTurboTest", "timing test: $text")
                            testResult = text
                            testing = false
                        }
                    }, fill = Brutal.Yellow, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
