package dev.ray.odinturbo.shizuku

import android.os.SystemClock
import android.util.Log
import dev.ray.odinturbo.IVolumeListener
import dev.ray.odinturbo.model.Btn
import dev.ray.odinturbo.model.VolumeKeys
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Runs inside [InputService] (shell uid). Reads the controller's evdev node and reports volume
 * steps while the hold button of [keys] is down and its up or down button is pressed. The hold
 * button must go down first.
 *
 * It only listens: the game still receives these buttons.
 */
internal class VolumeComboWatcher(
    private val findNode: () -> String?,
    keys: VolumeKeys,
    private val listener: IVolumeListener,
) {
    private val timer = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var stopped = false
    @Volatile private var stream: FileInputStream? = null
    private val hold = Watched(keys.hold)
    private val up = Watched(keys.up)
    private val down = Watched(keys.down)
    private val buttons = arrayOf(hold, up, down)
    private var holdActive = false
    private var active: Watched? = null // the button that is changing the volume now
    private var repeat: ScheduledFuture<*>? = null

    fun start() = Thread(::run, "volume-combo").start()

    fun stop() {
        stopped = true
        // Closing may not unblock a pending read; the thread then exits on the next event.
        try { stream?.close() } catch (_: Throwable) {}
        timer.shutdownNow()
    }

    /** Call before writing (type, code, value) triples to the controller. */
    fun noteOwnWrite(events: IntArray) {
        for (i in events.indices step 3) {
            for (b in buttons) if (b.isDown(events[i], events[i + 1], events[i + 2]) == true) b.noteOwnPress()
        }
    }

    private fun run() {
        while (!stopped) {
            try {
                findNode()?.let { readLoop(it) }
            } catch (t: Throwable) {
                if (!stopped) Log.w(TAG, "volume combo reader: $t")
            }
            reset()
            if (!stopped) SystemClock.sleep(RETRY_MS) // controller gone (e.g. sleep): try again
        }
    }

    private fun readLoop(path: String) {
        FileInputStream(path).use { input ->
            stream = input
            val buf = ByteArray(EVENT_SIZE * 64) // evdev always returns whole events
            val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            while (!stopped) {
                val n = input.read(buf)
                if (n < 0) return
                for (at in 0..n - EVENT_SIZE step EVENT_SIZE) {
                    if (stopped) return
                    handle(
                        type = bb.getShort(at + 16).toInt() and 0xffff,
                        code = bb.getShort(at + 18).toInt() and 0xffff,
                        value = bb.getInt(at + 20),
                    )
                }
                // Moving sticks send hundreds of events per second: handle them in batches
                // instead of waking up for each one.
                SystemClock.sleep(BATCH_MS)
            }
        }
    }

    private fun handle(type: Int, code: Int, value: Int) {
        if (type == EV_SYN && code == SYN_DROPPED) {
            // The kernel buffer overflowed, so a release may be lost: start clean.
            reset()
            return
        }
        if (type != EV_KEY && type != EV_ABS) return
        // Releases first: one hat event can let go of "up" and press "down" at the same time.
        for (b in buttons) if (b.isDown(type, code, value) == false && b.release(type)) onRelease(b)
        for (b in buttons) if (b.isDown(type, code, value) == true && b.press(type)) onPress(b)
    }

    private fun onPress(b: Watched) {
        if (b.isOwnPress()) return
        if (b === hold) {
            holdActive = true
        } else if (holdActive) {
            stopRepeat()
            active = b
            startRepeat(if (b === up) 1 else -1)
        }
    }

    private fun onRelease(b: Watched) {
        if (b === hold) { holdActive = false; stopRepeat() }
        if (b === active) stopRepeat()
    }

    private fun reset() {
        buttons.forEach { it.clear() }
        holdActive = false
        stopRepeat()
    }

    private fun startRepeat(direction: Int) {
        step(direction)
        repeat = timer.scheduleWithFixedDelay({ step(direction) }, REPEAT_DELAY_MS, REPEAT_MS, TimeUnit.MILLISECONDS)
    }

    private fun stopRepeat() {
        repeat?.cancel(false)
        repeat = null
        active = null
    }

    private fun step(direction: Int) {
        try {
            listener.onVolumeStep(direction)
        } catch (t: Throwable) {
            Log.w(TAG, "volume listener gone: $t")
            stop()
        }
    }

    /** One button of the shortcut, as it shows up in the controller's events. */
    private class Watched(private val btn: Btn) {
        // L2 / R2 can arrive as a key, as an analog axis or as both, so each is tracked on its own.
        private var keyDown = false
        private var axisDown = false
        // When we last wrote this press ourselves (turbo/macro): those must not change the volume.
        @Volatile private var ownPressAt = 0L

        private val axis = when (btn) {
            Btn.UP, Btn.DOWN -> ABS_HAT0Y
            Btn.LEFT, Btn.RIGHT -> ABS_HAT0X
            Btn.L2 -> ABS_BRAKE
            Btn.R2 -> ABS_GAS
            else -> -1
        }

        /** true = this event presses the button, false = it releases it, null = about something else. */
        fun isDown(type: Int, code: Int, value: Int): Boolean? = when {
            type == EV_KEY && code == btn.scanCode -> if (value == 2) null else value != 0 // 2 = auto-repeat
            type == EV_ABS && code == axis -> when (btn) {
                Btn.UP, Btn.LEFT -> value < 0
                Btn.DOWN, Btn.RIGHT -> value > 0
                else -> value > TRIGGER_HALF
            }
            else -> null
        }

        /** Returns true if the button was up before. */
        fun press(type: Int): Boolean {
            val was = keyDown || axisDown
            if (type == EV_KEY) keyDown = true else axisDown = true
            return !was
        }

        /** Returns true if the button was down before and is up now. */
        fun release(type: Int): Boolean {
            val was = keyDown || axisDown
            if (type == EV_KEY) keyDown = false else axisDown = false
            return was && !keyDown && !axisDown
        }

        fun clear() { keyDown = false; axisDown = false }
        fun noteOwnPress() { ownPressAt = SystemClock.uptimeMillis() }
        fun isOwnPress() = SystemClock.uptimeMillis() - ownPressAt < OWN_WRITE_MS
    }

    private companion object {
        const val TAG = "OdinTurboInput"
        const val EVENT_SIZE = 24 // struct input_event on 64-bit
        const val EV_SYN = 0
        const val SYN_DROPPED = 3
        const val EV_KEY = 1
        const val EV_ABS = 3
        const val ABS_GAS = 0x09   // R2
        const val ABS_BRAKE = 0x0a // L2
        const val ABS_HAT0X = 0x10
        const val ABS_HAT0Y = 0x11
        const val TRIGGER_HALF = 32767 / 2
        const val BATCH_MS = 8L
        const val OWN_WRITE_MS = 50L
        const val REPEAT_DELAY_MS = 400L
        const val REPEAT_MS = 120L
        const val RETRY_MS = 2_000L
    }
}
