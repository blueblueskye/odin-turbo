package dev.ray.odinturbo.engine

import android.content.Context
import android.media.AudioManager
import android.util.Log
import dev.ray.odinturbo.IInputService
import dev.ray.odinturbo.IShortcutListener
import dev.ray.odinturbo.model.AppConfig
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.model.ShotKeys
import dev.ray.odinturbo.model.VolumeKeys
import dev.ray.odinturbo.service.TurboAccessibilityService
import dev.ray.odinturbo.shizuku.ShizukuBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Button shortcuts: hold one button and press another.
 * - Volume ([AppConfig.volumeKeys], default R1 + D-pad up/down): media volume.
 * - Screenshot ([AppConfig.shotKeys], default Select + R1): the system screenshot.
 * The D-pad is invisible to the accessibility key filter (hat axis), so the Shizuku service
 * watches the controller and calls back here.
 */
object Shortcuts {
    private const val TAG = "OdinTurboShortcut"
    private var initialized = false

    /** What the service was last told; it is told again when any of this changes. */
    private data class Watch(val controller: String, val volume: VolumeKeys?, val shot: ShotKeys?, val service: IInputService?)

    /** Set by the accessibility service; nothing is read from the controller while the screen is off. */
    val screenOn = MutableStateFlow(true)

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val audio = context.applicationContext.getSystemService(AudioManager::class.java)
        val listener = object : IShortcutListener.Stub() {
            override fun onVolumeStep(direction: Int) {
                try {
                    audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        if (direction > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                        AudioManager.FLAG_SHOW_UI,
                    )
                    Log.d(TAG, "step $direction -> ${audio.getStreamVolume(AudioManager.STREAM_MUSIC)}")
                } catch (t: Throwable) {
                    Log.e(TAG, "volume step failed", t)
                }
            }

            override fun onScreenshot() {
                val ok = TurboAccessibilityService.takeScreenshot()
                Log.d(TAG, "screenshot -> $ok")
            }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(ConfigStore.config, Engine.runtime, ShizukuBridge.state, screenOn) { cfg, run, shizuku, screen ->
                val on = cfg.masterEnabled && !run.paused && screen
                // The service is part of the key: a reconnected service must be told again.
                Watch(
                    cfg.controllerName,
                    cfg.volumeKeys.takeIf { on && cfg.volumeCombo },
                    cfg.shotKeys.takeIf { on && cfg.screenshotCombo },
                    if (shizuku.serviceConnected) ShizukuBridge.service else null,
                )
            }.distinctUntilChanged().collect { (name, volume, shot, service) ->
                try {
                    val any = volume != null || shot != null
                    service?.watchShortcuts(
                        name,
                        volume?.let { arrayOf(it.hold.name, it.up.name, it.down.name) },
                        shot?.let { arrayOf(it.hold.name, it.press.name) },
                        if (any) listener else null,
                    )
                } catch (t: Throwable) {
                    Log.w(TAG, "watchShortcuts failed: $t")
                }
            }
        }
    }
}
