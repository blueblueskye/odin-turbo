package dev.ray.keytest;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Throwaway Phase 4 tool: shows and logs (tag "KeyTest") every key / gamepad motion event
 * the app receives, with keycode, scan code, deviceId, device name, descriptor and source.
 * Consumes every key except HOME so B/BACK does not close it.
 */
public class MainActivity extends Activity {
    private static final String TAG = "KeyTest";
    private TextView text;
    private ScrollView scroll;
    private final StringBuilder lines = new StringBuilder();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        text = new TextView(this);
        text.setTextSize(14);
        text.setTypeface(android.graphics.Typeface.MONOSPACE);
        text.setPadding(24, 24, 24, 24);
        scroll = new ScrollView(this);
        scroll.addView(text);
        setContentView(scroll);
        add("KeyTest ready. Press buttons. (HOME exits)");
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null) continue;
            add(String.format("device id=%d name=\"%s\" vendor=0x%04x product=0x%04x desc=%s sources=0x%08x",
                    id, d.getName(), d.getVendorId(), d.getProductId(), d.getDescriptor(), d.getSources()));
        }
    }

    private void add(String s) {
        Log.i(TAG, s);
        lines.append(s).append('\n');
        if (lines.length() > 20000) lines.delete(0, lines.length() - 15000);
        text.setText(lines);
        scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        InputDevice d = e.getDevice();
        add(String.format("KEY %s %s scan=%d dev=%d \"%s\" desc=%s src=0x%08x repeat=%d t=%d",
                e.getAction() == KeyEvent.ACTION_DOWN ? "DOWN" : e.getAction() == KeyEvent.ACTION_UP ? "UP  " : "MULT",
                KeyEvent.keyCodeToString(e.getKeyCode()), e.getScanCode(), e.getDeviceId(),
                d != null ? d.getName() : "?", d != null ? d.getDescriptor() : "?",
                e.getSource(), e.getRepeatCount(), e.getEventTime()));
        return e.getKeyCode() != KeyEvent.KEYCODE_HOME;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if (hx != 0f || hy != 0f) {
            add(String.format("HAT x=%.0f y=%.0f dev=%d src=0x%08x", hx, hy, e.getDeviceId(), e.getSource()));
        }
        return true;
    }
}
