package dev.ray.odinturbo.engine

import android.os.Process
import android.os.SystemClock
import dev.ray.odinturbo.model.ActKind
import dev.ray.odinturbo.model.Btn
import dev.ray.odinturbo.model.MacroConfig
import dev.ray.odinturbo.model.TurboConfig
import java.util.concurrent.locks.LockSupport

/** Sleeps until System.nanoTime() reaches [deadline]. No busy-waiting: park is precise enough. */
internal fun sleepUntil(deadline: Long) {
    while (true) {
        val remaining = deadline - System.nanoTime()
        if (remaining <= 0) return
        LockSupport.parkNanos(remaining)
    }
}

/** Repeats one button at a fixed rate on its own high-priority thread until [stop]. */
class TurboRunner(private val cfg: TurboConfig, private val onEnd: () -> Unit = {}) : Thread("turbo") {
    @Volatile private var running = true

    fun stopRunner() { running = false; LockSupport.unpark(this) }

    override fun run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        val rate = cfg.rate.coerceIn(5, 30)
        val period = 1_000_000_000L / rate
        val press = (period * cfg.pressPct.coerceIn(10, 90) / 100)
            .coerceIn(8_000_000L, period - 8_000_000L)
        var beat = System.nanoTime()
        while (running) {
            val downTime = SystemClock.uptimeMillis()
            Injector.key(cfg.target, true, downTime)
            sleepUntil(beat + press)
            Injector.key(cfg.target, false, downTime)  // always release, even if stopped meanwhile
            beat += period
            val now = System.nanoTime()
            if (now > beat + period) beat = now        // fell behind (e.g. binder hiccup): resync
            if (!running) break
            sleepUntil(beat)
        }
        onEnd()
    }
}

/** Plays a macro once or in a loop; [cancel] releases whatever is held. */
class MacroRunner(
    private val macro: MacroConfig,
    private val loop: Boolean,
    private val onEnd: () -> Unit = {},
) : Thread("macro") {
    @Volatile private var cancelled = false

    fun cancel() { cancelled = true; LockSupport.unpark(this) }

    override fun run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        val acts = macro.acts
        if (acts.isEmpty()) { onEnd(); return }
        val held = linkedMapOf<Btn, Long>() // button -> downTime
        var t = System.nanoTime()
        fun press(b: Btn) {
            if (b in held) return
            val dt = SystemClock.uptimeMillis(); held[b] = dt; Injector.key(b, true, dt)
        }
        fun release(b: Btn) {
            val dt = held.remove(b) ?: return
            Injector.key(b, false, dt)
        }
        try {
            do {
                for (a in acts) {
                    if (cancelled) return
                    when (a.kind) {
                        ActKind.PRESS -> press(a.btn)
                        ActKind.RELEASE -> release(a.btn)
                        ActKind.TAP -> {
                            release(a.btn) // a tap of a held button: let go first
                            press(a.btn)
                            t += a.holdMs.coerceAtLeast(1) * 1_000_000L
                            sleepUntilOrCancel(t)
                            release(a.btn)
                            if (cancelled) return
                        }
                    }
                    t += a.waitMs.coerceAtLeast(0) * 1_000_000L
                    sleepUntilOrCancel(t)
                    val now = System.nanoTime()
                    if (now > t + 50_000_000L) t = now
                }
                if (loop) {
                    // Each round starts clean; keep at least 16 ms between rounds.
                    for (b in held.keys.toList()) release(b)
                    if (acts.last().waitMs < 16) { t += 16_000_000L; sleepUntilOrCancel(t) }
                }
            } while (loop && !cancelled)
        } finally {
            for (b in held.keys.toList()) release(b)
            onEnd()
        }
    }

    private fun sleepUntilOrCancel(deadline: Long) {
        while (!cancelled) {
            val remaining = deadline - System.nanoTime()
            if (remaining <= 0) return
            LockSupport.parkNanos(remaining)
        }
    }
}
