package dev.ray.odinturbo.engine

import android.view.InputDevice
import android.view.KeyEvent
import dev.ray.odinturbo.model.Btn
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.shizuku.ShizukuBridge
import java.util.concurrent.atomic.AtomicInteger

/** Sends button presses through the Shizuku shell-uid service, as the built-in controller. */
object Injector {
    /** Successful injected key-downs since start (for the presses/s counter). */
    val sentPresses = AtomicInteger()

    @Volatile private var cachedDeviceId: Int? = null
    private val hatLock = Any()
    private val heldDpad = mutableSetOf<Btn>()

    /** The built-in controller's current deviceId (it can change after a reboot). */
    fun controllerDeviceId(): Int {
        cachedDeviceId?.let { id -> if (InputDevice.getDevice(id) != null) return id }
        val cfg = ConfigStore.current
        val id = InputDevice.getDeviceIds().firstOrNull { id ->
            val d = InputDevice.getDevice(id)
            d != null && (d.descriptor == cfg.controllerDescriptor || d.name == cfg.controllerName)
        } ?: -1
        cachedDeviceId = id
        return id
    }

    fun forgetDevice() { cachedDeviceId = null }

    fun isController(event: KeyEvent): Boolean {
        val d = event.device ?: return false
        val cfg = ConfigStore.current
        return d.descriptor == cfg.controllerDescriptor || d.name == cfg.controllerName
    }

    private fun deviceId(): Int =
        if (ConfigStore.current.inject.useRealDeviceId) controllerDeviceId() else -1

    private fun keySource(): Int {
        var src = InputDevice.SOURCE_GAMEPAD
        if (ConfigStore.current.inject.addJoystickSource) src = src or InputDevice.SOURCE_JOYSTICK
        return src
    }

    // Evdev-written presses look real (scan code set). We remember when we sent each one so our
    // own screens can still tell them apart from the physical button. Entries expire quickly:
    // presses that went to a game never come back here to be claimed.
    private val pendingOurs = java.util.concurrent.ConcurrentHashMap<Int, java.util.concurrent.ConcurrentLinkedDeque<Long>>()
    private const val OURS_MS = 150L
    @Volatile private var lastDpadWrite = 0L

    private fun pending(keyCode: Int) = pendingOurs.getOrPut(keyCode) { java.util.concurrent.ConcurrentLinkedDeque() }.also { q ->
        val oldest = android.os.SystemClock.uptimeMillis() - OURS_MS
        while (true) { val t = q.peekFirst() ?: break; if (t < oldest) q.pollFirst() else break }
    }

    /** True (once per event) if this key event is one we wrote to the controller's evdev node. */
    fun claimOurs(event: KeyEvent): Boolean {
        val dpad = Btn.fromKeyCode(event.keyCode)?.takeIf { it.isDpad }
        if (dpad != null && event.flags and KeyEvent.FLAG_FALLBACK != 0) {
            // Android makes these keys from the hat axis or left stick, with scan code 0, for the
            // physical D-pad too. Ours only while we hold it or have just written it.
            return synchronized(hatLock) { dpad in heldDpad || heldDpad.any { it in Btn.leftStick } } ||
                android.os.SystemClock.uptimeMillis() - lastDpadWrite < OURS_MS
        }
        if (event.scanCode == 0) return true
        return pending(event.keyCode).pollFirst() != null
    }

    private fun writeAsController(btn: Btn, down: Boolean): Boolean {
        val svc = ShizukuBridge.service ?: return false
        val name = ConfigStore.current.controllerName
        val events = if (btn.isStick) {
            val (neg, pos) = Btn.forAxis(btn.axis)!!
            val v = synchronized(hatLock) {
                if (down) { heldDpad -= if (btn == pos) neg else pos; heldDpad += btn } else heldDpad -= btn
                when { pos in heldDpad -> STICK_MAX; neg in heldDpad -> -STICK_MAX; else -> 0 }
            }
            intArrayOf(EV_ABS, btn.axis, v, EV_SYN, 0, 0)
        } else if (btn.isDpad) {
            val (x, y) = synchronized(hatLock) {
                if (down) heldDpad += btn else heldDpad -= btn
                val x = (if (Btn.RIGHT in heldDpad) 1 else 0) - (if (Btn.LEFT in heldDpad) 1 else 0)
                val y = (if (Btn.DOWN in heldDpad) 1 else 0) - (if (Btn.UP in heldDpad) 1 else 0)
                x to y
            }
            lastDpadWrite = android.os.SystemClock.uptimeMillis()
            intArrayOf(EV_ABS, ABS_HAT0X, x, EV_ABS, ABS_HAT0Y, y, EV_SYN, 0, 0)
        } else {
            pending(btn.keyCode).addLast(android.os.SystemClock.uptimeMillis())
            intArrayOf(EV_KEY, btn.scanCode, if (down) 1 else 0, EV_SYN, 0, 0)
        }
        val ok = svc.writeEvdev(name, events)
        if (!ok && !btn.isDpad && !btn.isStick) pending(btn.keyCode).pollLast()
        if (ok && down) sentPresses.incrementAndGet()
        return ok
    }

    private const val EV_SYN = 0
    private const val EV_KEY = 1
    private const val EV_ABS = 3
    private const val ABS_HAT0X = 0x10
    private const val ABS_HAT0Y = 0x11
    private const val STICK_MAX = 32767

    /** Presses (down = true) or releases one button. [downTime] must be the same for both. */
    fun key(btn: Btn, down: Boolean, downTime: Long): Boolean {
        val svc = ShizukuBridge.service ?: return false
        val opts = ConfigStore.current.inject
        if (opts.asRealController) {
            return try { writeAsController(btn, down) } catch (t: Throwable) { false }
        }
        if (btn.isStick) return false // sticks need "Send as the real controller"
        return try {
            if (btn.isDpad && opts.dpadAsHat) {
                val (x, y) = synchronized(hatLock) {
                    if (down) heldDpad += btn else heldDpad -= btn
                    val x = (if (Btn.RIGHT in heldDpad) 1f else 0f) - (if (Btn.LEFT in heldDpad) 1f else 0f)
                    val y = (if (Btn.DOWN in heldDpad) 1f else 0f) - (if (Btn.UP in heldDpad) 1f else 0f)
                    x to y
                }
                val ok = svc.injectHat(x, y, deviceId(), InputDevice.SOURCE_JOYSTICK)
                if (ok && down) sentPresses.incrementAndGet()
                ok
            } else {
                val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
                val ok = svc.injectKey(btn.keyCode, action, downTime, deviceId(), keySource())
                if (ok && down) sentPresses.incrementAndGet()
                ok
            }
        } catch (t: Throwable) {
            false
        }
    }
}
