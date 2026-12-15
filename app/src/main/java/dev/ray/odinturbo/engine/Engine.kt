package dev.ray.odinturbo.engine

import android.util.Log
import dev.ray.odinturbo.model.ActionType
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.model.MacroMode
import dev.ray.odinturbo.model.Slot
import dev.ray.odinturbo.model.TurboMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Turns M1/M2 presses into turbo or macro playback for the active profile. */
object Engine {
    private const val TAG = "OdinTurboEngine"

    data class Runtime(
        val turboOn: Set<Slot> = emptySet(),
        val macroPlaying: Slot? = null,
        val paused: Boolean = false,
        /** Increments every time a macro starts (the overlay shows a toast). */
        val macroStarts: Int = 0,
    )

    private val _runtime = MutableStateFlow(Runtime())
    val runtime: StateFlow<Runtime> = _runtime.asStateFlow()

    private val lock = Any()
    private val turbo = mutableMapOf<Slot, TurboRunner>()
    private var macro: MacroRunner? = null
    private var macroSlot: Slot? = null

    /** True while the macro recorder runs: M1/M2 are still consumed but do nothing. */
    @Volatile var recording = false

    val isActive: Boolean
        get() = ConfigStore.current.masterEnabled && !_runtime.value.paused

    /** Called from the accessibility key filter. Returns true when the key was consumed. */
    fun onMButton(slot: Slot, down: Boolean): Boolean {
        if (!isActive) return false
        if (recording) return true
        val cfg = ConfigStore.current.activeProfile.slot(slot)
        when (cfg.action) {
            ActionType.OFF -> return false
            ActionType.TURBO -> synchronized(lock) {
                val running = turbo[slot] != null
                when (cfg.turbo.mode) {
                    TurboMode.HOLD -> if (down && !running) startTurbo(slot) else if (!down) stopTurbo(slot)
                    TurboMode.TOGGLE -> if (down) { if (running) stopTurbo(slot) else startTurbo(slot) }
                }
            }
            ActionType.MACRO -> synchronized(lock) {
                val playing = macro != null
                when (cfg.macro.mode) {
                    MacroMode.ONCE -> if (down) { if (playing) stopMacro() else startMacro(slot, loop = false) }
                    MacroMode.LOOP_WHILE_HELD -> if (down) { stopMacro(); startMacro(slot, loop = true) } else stopMacro()
                    MacroMode.TAP_TOGGLE -> if (down) { if (playing) stopMacro() else startMacro(slot, loop = true) }
                }
            }
        }
        return true
    }

    private fun startTurbo(slot: Slot) {
        val cfg = ConfigStore.current.activeProfile.slot(slot).turbo
        lateinit var runner: TurboRunner
        runner = TurboRunner(cfg) {
            synchronized(lock) { if (turbo[slot] === runner) turbo.remove(slot) }
            _runtime.update { it.copy(turboOn = it.turboOn - slot) }
        }
        turbo[slot] = runner
        _runtime.update { it.copy(turboOn = it.turboOn + slot) }
        runner.start()
        Log.d(TAG, "turbo $slot on: ${cfg.target} ${cfg.rate}/s ${cfg.mode}")
    }

    private fun stopTurbo(slot: Slot) {
        turbo.remove(slot)?.stopRunner()
        _runtime.update { it.copy(turboOn = it.turboOn - slot) }
    }

    private fun startMacro(slot: Slot, loop: Boolean) {
        val cfg = ConfigStore.current.activeProfile.slot(slot).macro
        lateinit var runner: MacroRunner
        runner = MacroRunner(cfg, loop) {
            synchronized(lock) {
                if (macro === runner) { macro = null; macroSlot = null }
            }
            _runtime.update { if (it.macroPlaying == slot) it.copy(macroPlaying = null) else it }
        }
        macro = runner
        macroSlot = slot
        _runtime.update { it.copy(macroPlaying = slot, macroStarts = it.macroStarts + 1) }
        runner.start()
    }

    private fun stopMacro() {
        macro?.cancel()
        macro = null
        macroSlot = null
        _runtime.update { it.copy(macroPlaying = null) }
    }

    fun stopAll() = synchronized(lock) {
        turbo.keys.toList().forEach { stopTurbo(it) }
        stopMacro()
    }

    fun setPaused(paused: Boolean) {
        if (paused) stopAll()
        _runtime.update { it.copy(paused = paused) }
    }

    /** Test screen: plays [count] presses of the M1 turbo target at its rate, then stops. */
    fun runTimingTest(count: Int, onDone: () -> Unit) {
        val cfg = ConfigStore.current.activeProfile.m1.turbo
        val start = Injector.sentPresses.get()
        lateinit var runner: TurboRunner
        runner = TurboRunner(cfg) { onDone() }
        Thread {
            runner.start()
            while (Injector.sentPresses.get() - start < count && runner.isAlive) Thread.sleep(2)
            runner.stopRunner()
        }.start()
    }
}
