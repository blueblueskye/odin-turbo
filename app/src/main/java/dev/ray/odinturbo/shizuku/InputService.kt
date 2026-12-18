package dev.ray.odinturbo.shizuku

import android.os.SystemClock
import android.util.Log
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import dev.ray.odinturbo.BuildConfig
import dev.ray.odinturbo.IInputService
import dev.ray.odinturbo.IRawListener
import dev.ray.odinturbo.IShortcutListener
import dev.ray.odinturbo.model.Btn
import dev.ray.odinturbo.model.ShotKeys
import dev.ray.odinturbo.model.VolumeKeys
import dev.ray.odinturbo.service.TurboAccessibilityService
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.system.exitProcess

/**
 * Shizuku UserService. Shizuku starts this class in its own process with the shell uid,
 * which holds INJECT_EVENTS and can read /dev/input/event*.
 */
class InputService() : IInputService.Stub() {

    @Suppress("unused") // Shizuku may call the Context constructor
    constructor(@Suppress("UNUSED_PARAMETER") context: android.content.Context) : this()

    private val inject: (InputEvent) -> Boolean

    init {
        try {
            HiddenApiBypass.addHiddenApiExemptions("")
        } catch (t: Throwable) {
            Log.w(TAG, "hidden api exemption failed", t)
        }
        inject = createInjector()
    }

    private fun createInjector(): (InputEvent) -> Boolean {
        // Android 14+: InputManagerGlobal; older: InputManager.getInstance()
        val candidates = listOf("android.hardware.input.InputManagerGlobal", "android.hardware.input.InputManager")
        for (name in candidates) {
            try {
                val cls = Class.forName(name)
                val instance = cls.getMethod("getInstance").invoke(null)
                val method = cls.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
                Log.i(TAG, "injector: $name")
                return { ev -> method.invoke(instance, ev, INJECT_MODE_ASYNC) as Boolean }
            } catch (t: Throwable) {
                Log.w(TAG, "injector $name unavailable: $t")
            }
        }
        return { false }
    }

    override fun destroy() {
        stopRaw()
        exitProcess(0)
    }

    override fun getUid(): Int = android.os.Process.myUid()

    override fun injectKey(keyCode: Int, action: Int, downTime: Long, deviceId: Int, source: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        val ev = KeyEvent(downTime, now, action, keyCode, 0, 0, deviceId, 0, 0, source)
        return try {
            inject(ev)
        } catch (t: Throwable) {
            Log.e(TAG, "injectKey failed", t); false
        }
    }

    override fun injectHat(x: Float, y: Float, deviceId: Int, source: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0; toolType = MotionEvent.TOOL_TYPE_UNKNOWN
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            setAxisValue(MotionEvent.AXIS_HAT_X, x)
            setAxisValue(MotionEvent.AXIS_HAT_Y, y)
        })
        val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE, 1, props, coords,
            0, 0, 1f, 1f, deviceId, 0, source, 0)
        return try {
            inject(ev)
        } catch (t: Throwable) {
            Log.e(TAG, "injectHat failed", t); false
        } finally {
            ev.recycle()
        }
    }

    override fun enableOwnAccessibilityService(): Boolean {
        val key = "enabled_accessibility_services"
        // If the list can't be read, stop: writing it anyway would turn off other apps' services.
        val current = run("settings", "get", "secure", key)?.trim() ?: return false
        val me = "${BuildConfig.APPLICATION_ID}/${TurboAccessibilityService::class.java.name}"
        val items = current.split(':').filter { it.isNotBlank() && it != "null" }
        if (items.none { it.equals(me, ignoreCase = true) }) {
            run("settings", "put", "secure", key, (items + me).joinToString(":")) ?: return false
        }
        return run("settings", "put", "secure", "accessibility_enabled", "1") != null
    }

    override fun allowOwnOverlay(): Boolean =
        run("appops", "set", BuildConfig.APPLICATION_ID, "SYSTEM_ALERT_WINDOW", "allow") != null

    /** Runs one program directly (no shell, so nothing in [args] is interpreted); null if it failed. */
    private fun run(vararg args: String): String? = try {
        val p = ProcessBuilder(*args).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        val code = p.waitFor()
        if (code == 0) out else { Log.w(TAG, "${args[0]} ${args[1]} failed ($code): $out"); null }
    } catch (t: Throwable) {
        Log.e(TAG, "${args[0]} failed", t); null
    }

    // ---- raw input reading -------------------------------------------------------------

    @Volatile private var rawGeneration = 0
    @Volatile private var rawStream: FileInputStream? = null

    override fun startRaw(deviceName: String, listener: IRawListener): Boolean {
        val path = findEventNode(deviceName) ?: return false
        stopRaw()
        val generation = ++rawGeneration
        val stream = try { FileInputStream(path) } catch (t: Throwable) {
            Log.e(TAG, "open $path failed", t); return false
        }
        rawStream = stream
        Thread({
            // struct input_event on 64-bit: timeval (2 x long) + u16 type + u16 code + s32 value = 24 bytes
            val buf = ByteArray(24)
            val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            try {
                while (generation == rawGeneration) {
                    var read = 0
                    while (read < 24) {
                        val n = stream.read(buf, read, 24 - read)
                        if (n < 0) return@Thread
                        read += n
                    }
                    if (generation != rawGeneration) break
                    val sec = bb.getLong(0)
                    val usec = bb.getLong(8)
                    val type = bb.getShort(16).toInt() and 0xffff
                    val code = bb.getShort(18).toInt() and 0xffff
                    val value = bb.getInt(20)
                    if (type == 0) continue // EV_SYN
                    try {
                        listener.onRaw(type, code, value, sec * 1_000_000L + usec)
                    } catch (t: Throwable) {
                        break // listener died
                    }
                }
            } catch (t: Throwable) {
                Log.i(TAG, "raw reader ended: $t")
            } finally {
                try { stream.close() } catch (_: Throwable) {}
            }
        }, "raw-reader").start()
        return true
    }

    override fun stopRaw() {
        rawGeneration++
        // Closing may not unblock a pending read; the thread then exits on the next event.
        try { rawStream?.close() } catch (_: Throwable) {}
        rawStream = null
    }

    // ---- button shortcuts (volume, screenshot) --------------------------------------------

    @Volatile private var shortcutWatcher: ShortcutWatcher? = null

    @Synchronized
    override fun watchShortcuts(deviceName: String, volume: Array<String>?, shot: Array<String>?, listener: IShortcutListener?) {
        shortcutWatcher?.stop()
        val volumeKeys = volume?.takeIf { it.size == 3 }?.let { VolumeKeys(Btn.valueOf(it[0]), Btn.valueOf(it[1]), Btn.valueOf(it[2])) }
        val shotKeys = shot?.takeIf { it.size == 2 }?.let { ShotKeys(Btn.valueOf(it[0]), Btn.valueOf(it[1])) }
        shortcutWatcher = listener?.takeIf { volumeKeys != null || shotKeys != null }?.let { l ->
            ShortcutWatcher({ findEventNode(deviceName) }, volumeKeys, shotKeys, l).also { it.start() }
        }
    }

    // ---- raw input writing (inject as the real controller) -----------------------------

    private val writeLock = Any()
    private var writePath: String? = null
    private var writeStream: java.io.FileOutputStream? = null

    override fun writeEvdev(deviceName: String, events: IntArray): Boolean {
        if (events.isEmpty() || events.size % 3 != 0) return false
        synchronized(writeLock) {
            try {
                if (writeStream == null) {
                    val path = findEventNode(deviceName) ?: return false
                    writeStream = java.io.FileOutputStream(path)
                    writePath = path
                    Log.i(TAG, "evdev writer: $path")
                }
                val n = events.size / 3
                val bb = ByteBuffer.allocate(24 * n).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until n) {
                    bb.putLong(0L); bb.putLong(0L) // timestamp is set by the kernel
                    bb.putShort(events[i * 3].toShort())
                    bb.putShort(events[i * 3 + 1].toShort())
                    bb.putInt(events[i * 3 + 2])
                }
                shortcutWatcher?.noteOwnWrite(events)
                writeStream!!.write(bb.array())
                return true
            } catch (t: Throwable) {
                Log.e(TAG, "writeEvdev to $writePath failed", t)
                try { writeStream?.close() } catch (_: Throwable) {}
                writeStream = null; writePath = null // reopen next time (node may have changed)
                return false
            }
        }
    }

    /** Finds /dev/input/eventN for a device name using /proc/bus/input/devices. */
    private fun findEventNode(name: String): String? {
        return try {
            var currentName: String? = null
            for (line in File("/proc/bus/input/devices").readLines()) {
                when {
                    line.startsWith("N: Name=") -> currentName = line.removePrefix("N: Name=").trim('"')
                    line.startsWith("H: Handlers=") && currentName == name -> {
                        val ev = Regex("event\\d+").find(line)?.value ?: continue
                        return "/dev/input/$ev"
                    }
                }
            }
            null
        } catch (t: Throwable) {
            Log.e(TAG, "findEventNode failed", t); null
        }
    }

    companion object {
        private const val TAG = "OdinTurboInput"
        private const val INJECT_MODE_ASYNC = 0
    }
}
