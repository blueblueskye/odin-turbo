package dev.ray.odinturbo;

// Raw Linux input events (struct input_event) read from the controller's /dev/input node.
oneway interface IRawListener {
    void onRaw(int type, int code, int value, long timeUs);
}
