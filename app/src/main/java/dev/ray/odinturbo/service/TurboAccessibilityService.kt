package dev.ray.odinturbo.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import dev.ray.odinturbo.engine.Engine
import dev.ray.odinturbo.engine.InputLog
import dev.ray.odinturbo.engine.Injector
import dev.ray.odinturbo.engine.Shortcuts
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.model.Slot
import dev.ray.odinturbo.shizuku.ShizukuBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Catches M1/M2 with the accessibility key filter (and consumes them), passes every other key
 * through, and follows the foreground app to switch profiles. Also hosts the overlay.
 */
class TurboAccessibilityService : AccessibilityService() {

    private var overlay: OverlayController? = null
    private val launchable = mutableMapOf<String, Boolean>()

    /** Screen off: stop toggled turbo and looping macros so they can't run on in a bag. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val on = intent.action == Intent.ACTION_SCREEN_ON
            if (!on) Engine.stopAll()
            Shortcuts.screenOn.value = on
        }
    }
    private var receiverRegistered = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        ConfigStore.init(applicationContext)
        ShizukuBridge.init()
        Shortcuts.init(applicationContext)
        ShizukuBridge.bindIfPossible()
        Injector.forgetDevice()
        overlay = OverlayController(this).also { it.start() }
        if (!receiverRegistered) {
            registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) })
            receiverRegistered = true
        }
        Shortcuts.screenOn.value = getSystemService(PowerManager::class.java).isInteractive
        instance = this
        _connected.value = true
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val cfg = ConfigStore.current
        val slot = when (event.keyCode) {
            cfg.m1KeyCode -> Slot.M1
            cfg.m2KeyCode -> Slot.M2
            else -> return false
        }
        if (!Injector.isController(event)) return false
        if (event.repeatCount > 0) return Engine.isActive // swallow auto-repeat, act only on the first down
        val down = event.action == KeyEvent.ACTION_DOWN
        val consumed = Engine.onMButton(slot, down)
        InputLog.add(event, "FILTER", if (consumed) "$slot caught" else "$slot passed")
        return consumed
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        // Only real apps count (games, launcher), not system UI, IMEs or overlays.
        val isApp = launchable.getOrPut(pkg) { packageManager.getLaunchIntentForPackage(pkg) != null }
        if (!isApp) return
        if (_foreground.value == pkg) return
        _foreground.value = pkg
        val cfg = ConfigStore.current
        if (!cfg.autoSwitch) return
        val target = cfg.profiles.firstOrNull { it.packageName == pkg } ?: cfg.profiles.first { it.isDefault }
        if (target.id != cfg.activeProfileId) {
            Engine.stopAll()
            ConfigStore.setActiveProfile(target.id)
        }
    }

    override fun onInterrupt() {
        Engine.stopAll()
    }

    override fun onDestroy() {
        Engine.stopAll()
        if (receiverRegistered) { unregisterReceiver(screenReceiver); receiverRegistered = false }
        Shortcuts.screenOn.value = true // nobody updates it any more
        overlay?.stop()
        overlay = null
        if (instance === this) instance = null
        _connected.value = false
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: TurboAccessibilityService? = null
        private val main = Handler(Looper.getMainLooper())

        /** The system screenshot (with its preview), as if the power + volume down keys were pressed. */
        fun takeScreenshot(): Boolean {
            val service = instance ?: return false
            main.post { service.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) }
            return true
        }

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        private val _foreground = MutableStateFlow<String?>(null)
        /** Last foreground app package (launchable apps only). */
        val foreground: StateFlow<String?> = _foreground.asStateFlow()
    }
}
