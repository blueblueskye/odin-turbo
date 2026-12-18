package dev.ray.odinturbo;

// Button shortcuts (hold one button, press another), reported by the shell-uid service.
oneway interface IShortcutListener {
    // Volume shortcut. direction: +1 = louder, -1 = quieter
    void onVolumeStep(int direction);

    // Screenshot shortcut was pressed.
    void onScreenshot();
}
