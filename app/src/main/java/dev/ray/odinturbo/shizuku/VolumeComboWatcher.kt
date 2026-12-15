package dev.ray.odinturbo.shizuku

import android.os.SystemClock
import android.util.Log
import dev.ray.odinturbo.IVolumeListener
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Runs inside [InputService] (shell uid). Reads the controller's evdev node and reports volume
 * steps while R1 is held and the D-pad is pushed up or down. R1 must go down first.
 *
 * It only listens: the game still receives R1 and the D-pad.
 */
internal class VolumeComboWatcher(
    private val findNode: () -> String?,
    private val listener: IVolumeListener,
) {
    private val timer = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var stopped = false
    @Volatile private var stream: FileInputStream? = null
    private var r1Held = false
    private var repeat: ScheduledFuture<*>? = null

    // When we last wrote such a press ourselves (turbo/macro): those must not change the volume.
    @Volatile private var ownR1At = 0L
    @Volatile private var ownHatAt = 0L

    fun start() = Thread(::run, "volume-combo").start()

    fun stop() {
        stopped = true
        // Closing may not unblock a pending read; the thread then exits on the next event.
        try { stream?.close() } catch (_: Throwable) {}
        timer.shutdownNow()
    }

    /** Call before writing (type, code, value) triples to the controller. */
    fun noteOwnWrite(events: IntArray) {
        val now = SystemClock.uptimeMillis()
        for (i in events.indices step 3) {
            if (events[i + 2] == 0) continue
            if (events[i] == EV_KEY && events[i + 1] == BTN_R1) ownR1At = now
            if (events[i] == EV_ABS && events[i + 1] == ABS_HAT0Y) ownHatAt = now
        }
    }

    private fun run() {
        while (!stopped) {
            try {
                findNode()?.let { readLoop(it) }
            } catch (t: Throwable) {
                if (!stopped) Log.w(TAG, "volume combo reader: $t")
            }
            r1Held = false
            stopRepeat()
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
            r1Held = false
            stopRepeat()
        } else if (type == EV_KEY && code == BTN_R1) {
            if (value == 1) r1Held = !isOwn(ownR1At)
            if (value == 0) { r1Held = false; stopRepeat() }
        } else if (type == EV_ABS && code == ABS_HAT0Y) {
            stopRepeat()
            if (value != 0 && r1Held && !isOwn(ownHatAt)) startRepeat(if (value < 0) 1 else -1)
        }
    }

    private fun isOwn(writtenAt: Long) = SystemClock.uptimeMillis() - writtenAt < OWN_WRITE_MS

    private fun startRepeat(direction: Int) {
        step(direction)
        repeat = timer.scheduleWithFixedDelay({ step(direction) }, REPEAT_DELAY_MS, REPEAT_MS, TimeUnit.MILLISECONDS)
    }

    private fun stopRepeat() {
        repeat?.cancel(false)
        repeat = null
    }

    private fun step(direction: Int) {
        try {
            listener.onVolumeStep(direction)
        } catch (t: Throwable) {
            Log.w(TAG, "volume listener gone: $t")
            stop()
        }
    }

    private companion object {
        const val TAG = "OdinTurboInput"
        const val EVENT_SIZE = 24 // struct input_event on 64-bit
        const val EV_SYN = 0
        const val SYN_DROPPED = 3
        const val EV_KEY = 1
        const val EV_ABS = 3
        const val BTN_R1 = 0x137
        const val ABS_HAT0Y = 0x11
        const val BATCH_MS = 8L
        const val OWN_WRITE_MS = 50L
        const val REPEAT_DELAY_MS = 400L
        const val REPEAT_MS = 120L
        const val RETRY_MS = 2_000L
    }
}
