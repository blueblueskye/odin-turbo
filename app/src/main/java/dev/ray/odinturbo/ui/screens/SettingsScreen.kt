package dev.ray.odinturbo.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.ray.odinturbo.BuildConfig
import dev.ray.odinturbo.engine.Engine
import dev.ray.odinturbo.engine.Injector
import dev.ray.odinturbo.model.AppConfig
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.shizuku.ShizukuBridge
import dev.ray.odinturbo.ui.Status
import dev.ray.odinturbo.ui.UiFlags
import dev.ray.odinturbo.ui.theme.Brutal
import dev.ray.odinturbo.ui.theme.BrutalButton
import dev.ray.odinturbo.ui.theme.BrutalCard
import dev.ray.odinturbo.ui.theme.BrutalSwitch
import dev.ray.odinturbo.ui.theme.BrutalType
import dev.ray.odinturbo.ui.theme.SectionTitle

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val cfg by ConfigStore.config.collectAsState()
    val health = rememberHealth()

    Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
        Text("Settings", style = BrutalType.Title)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BrutalCard(Modifier.fillMaxWidth()) {
                    SectionTitle("General")
                    Toggle("Service on", "Master switch for M1/M2 and the volume shortcut", cfg.masterEnabled) { on ->
                        if (!on) Engine.stopAll(); ConfigStore.update { it.copy(masterEnabled = on) }
                    }
                    Toggle("Volume shortcut", "Hold R1, then D-pad ↑ / ↓. The game still sees these buttons", cfg.volumeCombo) { on ->
                        ConfigStore.update { it.copy(volumeCombo = on) }
                    }
                    Toggle("Auto-switch profiles", "Follow the app in front", cfg.autoSwitch) { on -> ConfigStore.update { it.copy(autoSwitch = on) } }
                }
                BrutalCard(Modifier.fillMaxWidth()) {
                    SectionTitle("Overlay")
                    Toggle("Turbo pill", "“M1 turbo on · A · 15/s” while toggle-turbo runs", cfg.showPill) { on -> ConfigStore.update { it.copy(showPill = on) } }
                    Toggle("Macro toast", "Short note when a macro plays", cfg.showToast) { on -> ConfigStore.update { it.copy(showToast = on) } }
                    Toggle("Edge panel", "Slim tab on the right edge: pause all, switch profile", cfg.showEdgePanel) { on -> ConfigStore.update { it.copy(showEdgePanel = on) } }
                }
                BrutalCard(Modifier.fillMaxWidth()) {
                    SectionTitle("Injection (if a game ignores turbo)")
                    Toggle("Send as the real controller", "Write to the Odin Controller input device (best for games). Off = Android injection with the options below", cfg.inject.asRealController) { on ->
                        ConfigStore.update { it.copy(inject = it.inject.copy(asRealController = on)) }
                    }
                    Toggle("Use the controller's deviceId", "Off = deviceId -1 (virtual). Now: ${Injector.controllerDeviceId()}", cfg.inject.useRealDeviceId) { on ->
                        ConfigStore.update { it.copy(inject = it.inject.copy(useRealDeviceId = on)) }
                    }
                    Toggle("Add SOURCE_JOYSTICK", "Source = GAMEPAD | JOYSTICK instead of GAMEPAD", cfg.inject.addJoystickSource) { on ->
                        ConfigStore.update { it.copy(inject = it.inject.copy(addJoystickSource = on)) }
                    }
                    Toggle("D-pad as hat axis", "Send D-pad like the real controller (AXIS_HAT) instead of DPAD keys", cfg.inject.dpadAsHat) { on ->
                        ConfigStore.update { it.copy(inject = it.inject.copy(dpadAsHat = on)) }
                    }
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BrutalCard(Modifier.fillMaxWidth()) {
                    SectionTitle("Status")
                    StatusLine("Shizuku running", health.shizukuRunning, null)
                    StatusLine("Shizuku permission", health.shizukuPermission, "Grant" to { ShizukuBridge.requestPermission() })
                    StatusLine("Input service (shell)", health.shizukuService, "Connect" to { ShizukuBridge.bindIfPossible() })
                    StatusLine("Accessibility service", health.accessibilityOn, "Turn on" to {
                        if (!ShizukuBridge.enableAccessibility()) Status.openAccessibilitySettings(context)
                        UiFlags.bumpResume()
                    })
                    StatusLine("Overlay permission", health.overlayAllowed, "Allow" to { ShizukuBridge.allowOverlay(); UiFlags.bumpResume() })
                    Spacer(Modifier.height(8.dp))
                    BrutalButton("Open Accessibility settings", { Status.openAccessibilitySettings(context) }, fill = Brutal.Card, modifier = Modifier.fillMaxWidth())
                    if (!health.shizukuRunning) {
                        Spacer(Modifier.height(8.dp))
                        Text("Open the Shizuku app and tap Start.", style = BrutalType.Label.copy(color = Brutal.Red))
                    }
                }
                BrutalCard(Modifier.fillMaxWidth()) {
                    SectionTitle("Odin 3 buttons")
                    Text("M1 = ${KeyEvent.keyCodeToString(cfg.m1KeyCode)}, M2 = ${KeyEvent.keyCodeToString(cfg.m2KeyCode)}", style = BrutalType.Body)
                    Text("Controller: ${cfg.controllerName}", style = BrutalType.BodyMuted)
                    Text("Keep M1/M2 on “Default” in Odin Settings.", style = BrutalType.BodyMuted)
                    Spacer(Modifier.height(8.dp))
                    BrutalButton("Reset all settings", { Engine.stopAll(); ConfigStore.update { AppConfig() } }, fill = Brutal.Card)
                    Spacer(Modifier.height(8.dp))
                    Text("Odin Turbo ${BuildConfig.VERSION_NAME}", style = BrutalType.Small)
                }
            }
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = BrutalType.Label)
            Text(sub, style = BrutalType.Small)
        }
        Spacer(Modifier.width(12.dp))
        BrutalSwitch(checked, onChange)
    }
}

@Composable
private fun StatusLine(label: String, ok: Boolean, fix: Pair<String, () -> Unit>?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✓" else "✕", style = BrutalType.Heading.copy(color = if (ok) Brutal.Ink else Brutal.Red), modifier = Modifier.width(28.dp))
        Text(label, style = BrutalType.Label, modifier = Modifier.weight(1f))
        if (!ok && fix != null) BrutalButton(fix.first, fix.second, fill = Brutal.Yellow)
    }
}
