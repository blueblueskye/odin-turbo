package dev.ray.odinturbo.engine

import android.content.Context
import android.media.AudioManager
import android.util.Log
import dev.ray.odinturbo.IVolumeListener
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.shizuku.ShizukuBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Hold R1 + D-pad up/down = media volume. The D-pad is invisible to the accessibility key
 * filter (hat axis), so the Shizuku service watches the controller and calls back here.
 */
object VolumeCombo {
    private const val TAG = "OdinTurboVolume"
    private var initialized = false

    /** Set by the accessibility service; nothing is read from the controller while the screen is off. */
    val screenOn = MutableStateFlow(true)

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val audio = context.applicationContext.getSystemService(AudioManager::class.java)
        val listener = object : IVolumeListener.Stub() {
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
        }
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(ConfigStore.config, Engine.runtime, ShizukuBridge.state, screenOn) { cfg, run, shizuku, screen ->
                val on = cfg.masterEnabled && cfg.volumeCombo && !run.paused && screen
                // The service is part of the key: a reconnected service must be told again.
                Triple(on, cfg.controllerName, if (shizuku.serviceConnected) ShizukuBridge.service else null)
            }.distinctUntilChanged().collect { (on, name, service) ->
                try {
                    service?.watchVolumeCombo(name, if (on) listener else null)
                } catch (t: Throwable) {
                    Log.w(TAG, "watchVolumeCombo failed: $t")
                }
            }
        }
    }
}
