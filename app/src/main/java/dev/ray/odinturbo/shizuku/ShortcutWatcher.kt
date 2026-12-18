package dev.ray.odinturbo.shizuku

import android.os.SystemClock
import android.util.Log
import dev.ray.odinturbo.IShortcutListener
import dev.ray.odinturbo.model.Btn
import dev.ray.odinturbo.model.ShotKeys
import dev.ray.odinturbo.model.VolumeKeys
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Runs inside [InputService] (shell uid). Reads the controller's evdev node and reports two
 * shortcuts, each "hold one button first, then press another":
 * - volume ([volume]): steps while the hold button is down and up or down is pressed (repeats);
 * - screenshot ([shot]): one screenshot per press.
 * A null set of keys turns that shortcut off.
 *
 * It only listens: the game still receives these buttons.
 */
internal class ShortcutWatcher(
    private val findNode: () -> String?,
    private val volume: VolumeKeys?,
    private val shot: ShotKeys?,
    private val listener: IShortcutListener,
) {
    private val timer = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var stopped = false
    @Volatile private var stream: FileInputStream? = null
    // One entry per button: a button may belong to both shortcuts (e.g. the same hold button).
    private val buttons: Map<Btn, Watched> =
        (listOfNotNull(volume?.hold, volume?.up, volume?.down, shot?.hold, shot?.press)).distinct().associateWith { Watched(it) }
    private var volumeHold = false
    private var shotHold = false
    private var active: Btn? = null // the button that is changing the volume now
    private var repeat: ScheduledFuture<*>? = null
    private var lastShotAt = 0L

    fun start() = Thread(::run, "shortcuts").start()

    fun stop() {
        stopped = true
        // Closing may not unblock a pending read; the thread then exits on the next event.
        try { stream?.close() } catch (_: Throwable) {}
        timer.shutdownNow()
    }

    /** Call before writing (type, code, value) triples to the controller. */
    fun noteOwnWrite(events: IntArray) {
        for (i in events.indices step 3) {
            for (b in buttons.values) if (b.isDown(events[i], events[i + 1], events[i + 2]) == true) b.noteOwnPress()
        }
    }

    private fun run() {
        while (!stopped) {
            try {
                findNode()?.let { readLoop(it) }
            } catch (t: Throwable) {
                if (!stopped) Log.w(TAG, "shortcut reader: $t")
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
        for (b in buttons.values) if (b.isDown(type, code, value) == false && b.release(type)) onRelease(b.btn)
        for (b in buttons.values) if (b.isDown(type, code, value) == true && b.press(type)) onPress(b)
    }

    private fun onPress(w: Watched) {
        if (w.isOwnPress()) return
        val b = w.btn
        // Checked before the hold flags change, so a button that is both a hold button and the
        // other button of a shortcut only counts as the other button when its hold is down.
        val volumeStep = volume != null && volumeHold && (b == volume.up || b == volume.down)
        val takeShot = shot != null && shotHold && b == shot.press
        if (volume != null && b == volume.hold) volumeHold = true
        if (shot != null && b == shot.hold) shotHold = true
        if (volumeStep) {
            stopRepeat()
            active = b
            startRepeat(if (b == volume?.up) 1 else -1)
        }
        if (takeShot) screenshot()
    }

    private fun onRelease(b: Btn) {
        if (volume != null && b == volume.hold) { volumeHold = false; stopRepeat() }
        if (shot != null && b == shot.hold) shotHold = false
        if (b == active) stopRepeat()
    }

    private fun reset() {
        buttons.values.forEach { it.clear() }
        volumeHold = false
        shotHold = false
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

    private fun step(direction: Int) = call { listener.onVolumeStep(direction) }

    private fun screenshot() {
        val now = SystemClock.uptimeMillis()
        if (now - lastShotAt < SHOT_GAP_MS) return // the system needs a moment per screenshot
        lastShotAt = now
        call { listener.onScreenshot() }
    }

    private fun call(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.w(TAG, "shortcut listener gone: $t")
            stop()
        }
    }

    /** One button of the shortcut, as it shows up in the controller's events. */
    private class Watched(val btn: Btn) {
        // L2 / R2 can arrive as a key, as an analog axis or as both, so each is tracked on its own.
        private var keyDown = false
        private var axisDown = false
        // When we last wrote this press ourselves (turbo/macro): those must not trigger a shortcut.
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
        const val SHOT_GAP_MS = 1_000L
        const val RETRY_MS = 2_000L
    }
}
