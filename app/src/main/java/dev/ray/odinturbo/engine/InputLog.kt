package dev.ray.odinturbo.engine

import android.os.SystemClock
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Live key events for the Test screen. */
object InputLog {
    data class Entry(
        val seq: Long,
        val via: String,          // "APP" = arrived in our activity, "FILTER" = caught by the service
        val down: Boolean,
        val keyName: String,
        val deviceId: Int,
        val deviceName: String,
        val injected: Boolean,    // sent by us (scan code 0, or written to the controller evdev)
        val eventTime: Long,
        val latencyMs: Long,
        val note: String = "",
    )

    private val seq = AtomicLong()
    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    /** Injected key-downs that arrived in our activity. */
    val arrivedPresses = AtomicInteger()
    private val latencySum = AtomicLong()
    private val latencyCount = AtomicInteger()

    @Volatile var enabled = false

    fun add(event: KeyEvent, via: String, note: String = "", injected: Boolean = event.scanCode == 0) {
        val down = event.action == KeyEvent.ACTION_DOWN
        val latency = SystemClock.uptimeMillis() - event.eventTime
        if (via == "APP" && injected && down && event.repeatCount == 0) {
            arrivedPresses.incrementAndGet()
            latencySum.addAndGet(latency); latencyCount.incrementAndGet()
        }
        if (!enabled) return
        val e = Entry(seq.incrementAndGet(), via, down, KeyEvent.keyCodeToString(event.keyCode)
            .removePrefix("KEYCODE_"), event.deviceId, event.device?.name ?: "?", injected,
            event.eventTime, latency, note)
        _entries.value = (listOf(e) + _entries.value).take(60)
    }

    /** Stick direction changes (joystick MotionEvents), e.g. "R→" DOWN/UP. */
    fun addStick(label: String, down: Boolean, deviceId: Int, deviceName: String, eventTime: Long) {
        if (!enabled) return
        val e = Entry(seq.incrementAndGet(), "APP", down, "STICK $label", deviceId, deviceName, false,
            eventTime, SystemClock.uptimeMillis() - eventTime, "")
        _entries.value = (listOf(e) + _entries.value).take(60)
    }

    fun clear() {
        _entries.value = emptyList()
        resetLatency()
    }

    fun resetLatency() { latencySum.set(0); latencyCount.set(0) }

    fun averageLatencyMs(): Double {
        val n = latencyCount.get()
        return if (n == 0) 0.0 else latencySum.get().toDouble() / n
    }
}
