package dev.ray.odinturbo.engine

import dev.ray.odinturbo.IRawListener
import dev.ray.odinturbo.model.Btn
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.model.MacroAction
import dev.ray.odinturbo.model.MacroTimeline
import dev.ray.odinturbo.model.SCAN_M1
import dev.ray.odinturbo.model.SCAN_M2
import dev.ray.odinturbo.shizuku.ShizukuBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Records a macro from the raw controller events (read through Shizuku), so D-pad presses,
 * which arrive as hat axes and not as keys, are captured too.
 *
 * Every change of the set of held buttons starts a new step; time with nothing held becomes
 * the previous step's wait.
 */
object Recorder {
    private const val EV_KEY = 1
    private const val EV_ABS = 3
    private const val ABS_HAT0X = 0x10
    private const val ABS_HAT0Y = 0x11
    private const val STICK_ON = 16_000      // of 32767: counts as pushed
    private const val STICK_OFF = 10_000     // back under this: released (hysteresis)
    private const val MIN_STATE_US = 8_000L  // shorter states are glitches between chord presses

    private data class Change(val timeUs: Long, val held: Set<Btn>)

    private val changes = mutableListOf<Change>()
    private val held = linkedSetOf<Btn>()

    private val _live = MutableStateFlow<List<Set<Btn>>>(emptyList())
    /** Non-empty states recorded so far (for the live preview). */
    val live: StateFlow<List<Set<Btn>>> = _live.asStateFlow()

    private val _recording = MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording.asStateFlow()

    private val _stopRequested = MutableStateFlow(false)
    /** True once M1 or M2 was pressed and released during a recording: the gamepad way to stop. */
    val stopRequested: StateFlow<Boolean> = _stopRequested.asStateFlow()

    private val listener = object : IRawListener.Stub() {
        override fun onRaw(type: Int, code: Int, value: Int, timeUs: Long) = handle(type, code, value, timeUs)
    }

    /** Returns false if the Shizuku service is not available or the controller was not found. */
    fun start(): Boolean {
        val svc = ShizukuBridge.service ?: return false
        synchronized(this) { changes.clear(); held.clear() }
        _live.value = emptyList()
        _stopRequested.value = false
        val ok = try { svc.startRaw(ConfigStore.current.controllerName, listener) } catch (_: Throwable) { false }
        if (ok) { _recording.value = true; Engine.recording = true }
        return ok
    }

    /** Stops and converts the recording into macro actions. */
    fun stop(): List<MacroAction> {
        try { ShizukuBridge.service?.stopRaw() } catch (_: Throwable) {}
        _recording.value = false
        Engine.recording = false
        val list = synchronized(this) { changes.toList() }
        return toActions(list)
    }

    private fun handle(type: Int, code: Int, value: Int, timeUs: Long) {
        synchronized(this) {
            val before = held.toSet()
            when (type) {
                EV_KEY -> {
                    if (code == SCAN_M1 || code == SCAN_M2) {
                        if (value == 0 && _recording.value) _stopRequested.value = true
                        return
                    }
                    val btn = Btn.fromScanCode(code) ?: return
                    when (value) {
                        1 -> held += btn
                        0 -> held -= btn
                        else -> return // auto-repeat
                    }
                }
                EV_ABS -> when (code) {
                    ABS_HAT0X -> { held -= Btn.LEFT; held -= Btn.RIGHT
                        if (value < 0) held += Btn.LEFT else if (value > 0) held += Btn.RIGHT }
                    ABS_HAT0Y -> { held -= Btn.UP; held -= Btn.DOWN
                        if (value < 0) held += Btn.UP else if (value > 0) held += Btn.DOWN }
                    else -> {
                        val (neg, pos) = Btn.forAxis(code) ?: return
                        when {
                            value >= STICK_ON -> { held -= neg; held += pos }
                            value <= -STICK_ON -> { held -= pos; held += neg }
                            value in -STICK_OFF..STICK_OFF -> { held -= neg; held -= pos }
                            else -> return // between thresholds: keep
                        }
                    }
                }
                else -> return
            }
            if (held == before) return
            changes += Change(timeUs, held.toSet())
            _live.value = changes.map { it.held }.filter { it.isNotEmpty() }
        }
    }

    private fun toActions(list: List<Change>): List<MacroAction> {
        // Drop very short in-between states (e.g. two buttons of a chord landing a few ms apart).
        val clean = list.filterIndexed { i, c ->
            val next = list.getOrNull(i + 1) ?: return@filterIndexed true
            !(next.timeUs - c.timeUs < MIN_STATE_US && c.held.isNotEmpty() && next.held.isNotEmpty() && i > 0)
        }
        val events = mutableListOf<MacroTimeline.Event>()
        var prev = emptySet<Btn>()
        val t0 = clean.firstOrNull()?.timeUs ?: 0L
        for (c in clean) {
            val ms = (c.timeUs - t0) / 1000
            for (b in prev - c.held) events += MacroTimeline.Event(ms, false, b)
            for (b in c.held - prev) events += MacroTimeline.Event(ms, true, b)
            prev = c.held
        }
        return MacroTimeline.toActions(events).take(128)
    }
}
