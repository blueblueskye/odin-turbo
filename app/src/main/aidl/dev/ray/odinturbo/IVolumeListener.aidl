package dev.ray.odinturbo;

// Volume shortcut (hold R1 + D-pad up/down), reported by the shell-uid service.
oneway interface IVolumeListener {
    // direction: +1 = louder, -1 = quieter
    void onVolumeStep(int direction);
}
