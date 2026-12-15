package dev.ray.odinturbo

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import dev.ray.odinturbo.engine.Injector
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.ray.odinturbo.engine.InputLog
import dev.ray.odinturbo.engine.VolumeCombo
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.shizuku.ShizukuBridge
import dev.ray.odinturbo.ui.AppRoot
import dev.ray.odinturbo.ui.UiFlags
import dev.ray.odinturbo.ui.theme.BrutalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ConfigStore.init(applicationContext)
        ShizukuBridge.init()
        VolumeCombo.init(applicationContext)
        val cream = 0xFFFFF4DE.toInt()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(cream, cream),
            navigationBarStyle = SystemBarStyle.light(cream, cream),
        )
        setContent { BrutalTheme { AppRoot() } }
    }

    override fun onResume() {
        super.onResume()
        ShizukuBridge.refresh()
        ShizukuBridge.bindIfPossible()
        UiFlags.bumpResume()
    }

    /** Logs gamepad keys for the Test screen and, while testing/recording, keeps them from the UI. */
    private val stickHeld = mutableSetOf<String>()

    override fun dispatchGenericMotionEvent(event: android.view.MotionEvent): Boolean {
        if (event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK)) {
            val axes = listOf(
                Triple(android.view.MotionEvent.AXIS_X, "L←", "L→"),
                Triple(android.view.MotionEvent.AXIS_Y, "L↑", "L↓"),
                Triple(android.view.MotionEvent.AXIS_Z, "R←", "R→"),
                Triple(android.view.MotionEvent.AXIS_RZ, "R↑", "R↓"),
            )
            for ((axis, neg, pos) in axes) {
                val v = event.getAxisValue(axis)
                for ((label, on) in listOf(neg to (v <= -0.5f), pos to (v >= 0.5f))) {
                    val off = if (label == neg) v > -0.3f else v < 0.3f
                    if (on && stickHeld.add(label)) InputLog.addStick(label, true, event.deviceId, event.device?.name ?: "?", event.eventTime)
                    else if (off && stickHeld.remove(label)) InputLog.addStick(label, false, event.deviceId, event.device?.name ?: "?", event.eventTime)
                }
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private val holdB = Runnable { UiFlags.onHoldB?.invoke() }

    @SuppressLint("RestrictedApi") // false positive: this overrides the public Activity method
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val gamepad = KeyEvent.isGamepadButton(event.keyCode) ||
            event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER
        val ours = gamepad && Injector.claimOurs(event)
        if (gamepad) InputLog.add(event, "APP", injected = ours)
        if (gamepad && UiFlags.captureKeys) {
            if (event.keyCode == KeyEvent.KEYCODE_BUTTON_B && !ours && event.repeatCount == 0) {
                window.decorView.removeCallbacks(holdB)
                if (event.action == KeyEvent.ACTION_DOWN) window.decorView.postDelayed(holdB, 800)
            }
            return true
        }
        // Our own presses must never click our own UI, e.g. turbo "A" landing on a focused button.
        if (ours) return true
        return super.dispatchKeyEvent(event)
    }
}
