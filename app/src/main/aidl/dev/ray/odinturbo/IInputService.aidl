package dev.ray.odinturbo;

import dev.ray.odinturbo.IRawListener;
import dev.ray.odinturbo.IShortcutListener;

// Shizuku UserService, runs as the shell uid.
interface IInputService {
    // Shizuku convention: called by Shizuku when the service is unbound.
    void destroy() = 16777114;

    int getUid() = 1;

    // Builds a KeyEvent (eventTime = now) and injects it with INJECT_INPUT_EVENT_MODE_ASYNC.
    boolean injectKey(int keyCode, int action, long downTime, int deviceId, int source) = 2;

    // Injects a joystick MotionEvent carrying AXIS_HAT_X / AXIS_HAT_Y (D-pad as hat).
    boolean injectHat(float x, float y, int deviceId, int source) = 3;

    // 4 was a general shell command. Removed on purpose: only the two fixed setup steps below
    // are possible, and they only ever affect this app. Do not reuse the number.

    // Adds this app's accessibility service to the enabled ones (the others stay enabled).
    boolean enableOwnAccessibilityService() = 9;

    // Allows this app to draw over other apps.
    boolean allowOwnOverlay() = 10;

    // Starts reading raw events from the input device with this name; false if not found.
    boolean startRaw(String deviceName, IRawListener listener) = 5;

    void stopRaw() = 6;

    // Writes raw input_event triples (type, code, value, ...) to the named device's
    // /dev/input/eventN, so they arrive as that real device. Caller adds EV_SYN.
    boolean writeEvdev(String deviceName, in int[] events) = 7;

    // 8 was the volume shortcut with fixed buttons. Do not reuse the number.

    // 11 was the volume shortcut alone. Do not reuse the number.

    // Watches the named controller for the button shortcuts (Btn names):
    // volume = [hold, up, down], reports volume steps (repeating while held);
    // shot = [hold, press], reports one screenshot per press.
    // A null array turns that shortcut off; a null listener stops watching.
    void watchShortcuts(String deviceName, in String[] volume, in String[] shot, IShortcutListener listener) = 12;
}
