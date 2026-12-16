package dev.ray.odinturbo;

// Volume shortcut (hold one button, press another), reported by the shell-uid service.
oneway interface IVolumeListener {
    // direction: +1 = louder, -1 = quieter
    void onVolumeStep(int direction);
}
