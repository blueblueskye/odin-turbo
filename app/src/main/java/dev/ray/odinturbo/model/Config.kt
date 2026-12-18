package dev.ray.odinturbo.model

import android.view.KeyEvent
import kotlinx.serialization.Serializable

/** Gamepad buttons the app can press. [scanCode] is the Linux code seen on the Odin controller. */
@Serializable
enum class Btn(
    val label: String,
    val keyCode: Int,
    val scanCode: Int,
    val isDpad: Boolean = false,
    val axis: Int = -1,     // stick directions: Linux ABS axis code
    val axisDir: Int = 0,   // -1 / +1 (Y axes: +1 = down)
) {
    A("A", KeyEvent.KEYCODE_BUTTON_A, 0x130),
    B("B", KeyEvent.KEYCODE_BUTTON_B, 0x131),
    X("X", KeyEvent.KEYCODE_BUTTON_X, 0x133),
    Y("Y", KeyEvent.KEYCODE_BUTTON_Y, 0x134),
    L1("L1", KeyEvent.KEYCODE_BUTTON_L1, 0x136),
    R1("R1", KeyEvent.KEYCODE_BUTTON_R1, 0x137),
    L2("L2", KeyEvent.KEYCODE_BUTTON_L2, 0x138),
    R2("R2", KeyEvent.KEYCODE_BUTTON_R2, 0x139),
    L3("L3", KeyEvent.KEYCODE_BUTTON_THUMBL, 0x13d),
    R3("R3", KeyEvent.KEYCODE_BUTTON_THUMBR, 0x13e),
    UP("↑", KeyEvent.KEYCODE_DPAD_UP, -1, true),
    DOWN("↓", KeyEvent.KEYCODE_DPAD_DOWN, -1, true),
    LEFT("←", KeyEvent.KEYCODE_DPAD_LEFT, -1, true),
    RIGHT("→", KeyEvent.KEYCODE_DPAD_RIGHT, -1, true),
    START("Start", KeyEvent.KEYCODE_BUTTON_START, 0x13b),
    SELECT("Select", KeyEvent.KEYCODE_BUTTON_SELECT, 0x13a),
    // Analog sticks, pushed fully in one direction (left stick ABS_X/ABS_Y, right ABS_Z/ABS_RZ).
    LS_UP("L↑", 0, -1, axis = 1, axisDir = -1),
    LS_DOWN("L↓", 0, -1, axis = 1, axisDir = 1),
    LS_LEFT("L←", 0, -1, axis = 0, axisDir = -1),
    LS_RIGHT("L→", 0, -1, axis = 0, axisDir = 1),
    RS_UP("R↑", 0, -1, axis = 5, axisDir = -1),
    RS_DOWN("R↓", 0, -1, axis = 5, axisDir = 1),
    RS_LEFT("R←", 0, -1, axis = 2, axisDir = -1),
    RS_RIGHT("R→", 0, -1, axis = 2, axisDir = 1);

    val isStick: Boolean get() = axis >= 0

    companion object {
        val faceAndShoulder = listOf(A, B, X, Y, L1, R1, L2, R2, L3, R3)
        val dpad = listOf(UP, DOWN, LEFT, RIGHT)
        val leftStick = listOf(LS_UP, LS_DOWN, LS_LEFT, LS_RIGHT)
        val rightStick = listOf(RS_UP, RS_DOWN, RS_LEFT, RS_RIGHT)
        fun fromScanCode(code: Int): Btn? = if (code < 0) null else entries.firstOrNull { it.scanCode == code }
        fun fromKeyCode(code: Int): Btn? = if (code == 0) null else entries.firstOrNull { it.keyCode == code }
        /** The two stick directions that share [axis]: (negative, positive). */
        fun forAxis(axis: Int): Pair<Btn, Btn>? {
            val dirs = entries.filter { it.axis == axis }
            if (dirs.size != 2) return null
            return dirs.first { it.axisDir < 0 } to dirs.first { it.axisDir > 0 }
        }
    }
}

/** Label for a chord, e.g. DOWN+RIGHT -> "↘". */
fun chordLabel(buttons: Collection<Btn>): String {
    val set = buttons.toSet()
    val diagonal = when {
        Btn.DOWN in set && Btn.RIGHT in set -> "↘"
        Btn.DOWN in set && Btn.LEFT in set -> "↙"
        Btn.UP in set && Btn.RIGHT in set -> "↗"
        Btn.UP in set && Btn.LEFT in set -> "↖"
        else -> null
    }
    val rest = if (diagonal != null) set.filterNot { it.isDpad } else set.toList()
    val parts = listOfNotNull(diagonal) + rest.sortedBy { it.ordinal }.map { it.label }
    return parts.joinToString("+").ifEmpty { "–" }
}

@Serializable enum class Slot { M1, M2 }
@Serializable enum class ActionType { TURBO, MACRO, OFF }
@Serializable enum class TurboMode { HOLD, TOGGLE }
@Serializable enum class MacroMode { ONCE, LOOP_WHILE_HELD, TAP_TOGGLE }

@Serializable
data class TurboConfig(
    val target: Btn = Btn.A,
    val mode: TurboMode = TurboMode.HOLD,
    val rate: Int = 15,        // presses per second, 5..30
    val pressPct: Int = 50,    // % of each beat the button is held down
)

/** Old chord-based step (v0.1 configs). Only read to convert into [MacroAction]s. */
@Serializable
data class MacroStep(
    val buttons: List<Btn>,
    val holdMs: Int = 30,
    val waitMs: Int = 10,
)

/** What one macro action does with its button. */
@Serializable enum class ActKind { PRESS, RELEASE, TAP }

/**
 * One macro action: press (and keep holding), release, or tap (press [holdMs], then release)
 * a button, then wait [waitMs] before the next action.
 */
@Serializable
data class MacroAction(
    val kind: ActKind,
    val btn: Btn,
    val waitMs: Int = 0,
    val holdMs: Int = 30, // TAP only
) {
    val label: String get() = when (kind) {
        ActKind.PRESS -> "${btn.label} down"
        ActKind.RELEASE -> "${btn.label} up"
        ActKind.TAP -> btn.label
    }
    val durationMs: Int get() = waitMs + if (kind == ActKind.TAP) holdMs else 0
}

@Serializable
data class MacroConfig(
    val name: String = "Hadouken",
    val actions: List<MacroAction>? = null, // null = convert from [steps]
    val steps: List<MacroStep> = listOf(
        MacroStep(listOf(Btn.DOWN), 30, 10),
        MacroStep(listOf(Btn.DOWN, Btn.RIGHT), 30, 10),
        MacroStep(listOf(Btn.RIGHT), 30, 10),
        MacroStep(listOf(Btn.X), 30, 0),
    ),
    val mode: MacroMode = MacroMode.ONCE,
) {
    /** The macro as actions (old step-based macros are converted). */
    val acts: List<MacroAction> get() = actions ?: MacroTimeline.fromSteps(steps)
    val totalMs get() = acts.sumOf { it.durationMs }
    fun withActs(a: List<MacroAction>) = copy(actions = a, steps = emptyList())
}

/** Conversions between timed press/release events and [MacroAction]s. */
object MacroTimeline {
    data class Event(val timeMs: Long, val down: Boolean, val btn: Btn)

    /** Events must be sorted by time. Adjacent press+release of one button becomes a TAP. */
    fun toActions(events: List<Event>): List<MacroAction> {
        val raw = events.mapIndexed { i, e ->
            val wait = ((events.getOrNull(i + 1)?.timeMs ?: e.timeMs) - e.timeMs).toInt().coerceIn(0, 10_000)
            MacroAction(if (e.down) ActKind.PRESS else ActKind.RELEASE, e.btn, wait)
        }
        val out = mutableListOf<MacroAction>()
        var i = 0
        while (i < raw.size) {
            val a = raw[i]; val b = raw.getOrNull(i + 1)
            if (a.kind == ActKind.PRESS && b != null && b.kind == ActKind.RELEASE && b.btn == a.btn) {
                out += MacroAction(ActKind.TAP, a.btn, waitMs = b.waitMs, holdMs = a.waitMs.coerceAtLeast(1))
                i += 2
            } else { out += a; i++ }
        }
        return out
    }

    fun fromSteps(steps: List<MacroStep>): List<MacroAction> {
        val events = mutableListOf<Event>()
        val held = mutableSetOf<Btn>()
        var t = 0L
        steps.filter { it.buttons.isNotEmpty() }.let { list ->
            list.forEachIndexed { i, s ->
                for (b in s.buttons.distinct()) if (held.add(b)) events += Event(t, true, b)
                t += s.holdMs
                val keep = if (s.waitMs == 0) list.getOrNull(i + 1)?.buttons?.toSet() ?: emptySet() else emptySet()
                for (b in held.toList()) if (b !in keep) { held -= b; events += Event(t, false, b) }
                t += s.waitMs
            }
        }
        return toActions(events)
    }
}

@Serializable
data class SlotConfig(
    val action: ActionType,
    val turbo: TurboConfig = TurboConfig(),
    val macro: MacroConfig = MacroConfig(),
)

@Serializable
data class Profile(
    val id: String,
    val name: String,
    val packageName: String? = null, // null = "Default (all games)"
    val m1: SlotConfig = SlotConfig(ActionType.TURBO),
    val m2: SlotConfig = SlotConfig(ActionType.MACRO),
) {
    fun slot(s: Slot) = if (s == Slot.M1) m1 else m2
    fun withSlot(s: Slot, c: SlotConfig) = if (s == Slot.M1) copy(m1 = c) else copy(m2 = c)
    val isDefault get() = packageName == null
}

/** Knobs for Phase 6 experiments when a game ignores injected presses. */
@Serializable
data class InjectOptions(
    // Write to /dev/input/eventN of the built-in controller: presses arrive as the real
    // "Odin Controller" (real deviceId + scan codes). Works with games that ignore deviceId -1.
    val asRealController: Boolean = true,
    val useRealDeviceId: Boolean = true,   // false = deviceId -1
    val addJoystickSource: Boolean = false,
    val dpadAsHat: Boolean = false,        // D-pad as AXIS_HAT motion instead of DPAD keys
)

/** Volume shortcut: hold [hold], then press [up] or [down]. Three different buttons, no sticks. */
@Serializable
data class VolumeKeys(
    val hold: Btn = Btn.R1,
    val up: Btn = Btn.UP,
    val down: Btn = Btn.DOWN,
) {
    val label: String get() = "${hold.label} + ${up.label} / ${down.label}"

    // A button that is already in use swaps places, so the three always stay different.
    fun withHold(b: Btn) = VolumeKeys(b, if (up == b) hold else up, if (down == b) hold else down)
    fun withUp(b: Btn) = VolumeKeys(if (hold == b) up else hold, b, if (down == b) up else down)
    fun withDown(b: Btn) = VolumeKeys(if (hold == b) down else hold, if (up == b) down else up, b)

    companion object {
        val choices = listOf(Btn.A, Btn.B, Btn.X, Btn.Y, Btn.L1, Btn.R1, Btn.L2, Btn.R2, Btn.L3, Btn.R3,
            Btn.START, Btn.SELECT) + Btn.dpad
    }
}

/** Screenshot shortcut: hold [hold], then press [press]. Two different buttons, no sticks. */
@Serializable
data class ShotKeys(
    val hold: Btn = Btn.SELECT,
    val press: Btn = Btn.R1,
) {
    val label: String get() = "${hold.label} + ${press.label}"

    // Picking the other button swaps the two, so they always stay different.
    fun withHold(b: Btn) = ShotKeys(b, if (press == b) hold else press)
    fun withPress(b: Btn) = ShotKeys(if (hold == b) press else hold, b)
}

@Serializable
data class AppConfig(
    val masterEnabled: Boolean = true,
    val autoSwitch: Boolean = true,
    val showPill: Boolean = true,
    val showToast: Boolean = true,
    val showEdgePanel: Boolean = false, // user prefers no floating handle; can be enabled in Settings
    val volumeCombo: Boolean = true,    // the shortcut in [volumeKeys] changes the media volume
    val volumeKeys: VolumeKeys = VolumeKeys(),
    val screenshotCombo: Boolean = false, // the shortcut in [shotKeys] takes a screenshot
    val shotKeys: ShotKeys = ShotKeys(),
    val activeProfileId: String = DEFAULT_PROFILE_ID,
    val profiles: List<Profile> = listOf(Profile(DEFAULT_PROFILE_ID, "Default (all games)")),
    val inject: InjectOptions = InjectOptions(),
    // From docs/odin3-input.md (M1/M2 on "Default" in Odin Settings)
    val m1KeyCode: Int = KeyEvent.KEYCODE_BUTTON_Z,
    val m2KeyCode: Int = KeyEvent.KEYCODE_BUTTON_C,
    val controllerName: String = "Odin Controller",
    val controllerDescriptor: String = "", // optional; the name is enough on the Odin 3
) {
    val activeProfile: Profile
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.first()

    companion object {
        const val DEFAULT_PROFILE_ID = "default"
    }
}

/** Linux scan codes of M1 / M2 on the Odin controller (excluded from macro recording). */
const val SCAN_M1 = 0x135
const val SCAN_M2 = 0x132
