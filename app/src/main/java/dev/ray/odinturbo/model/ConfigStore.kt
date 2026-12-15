package dev.ray.odinturbo.model

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/** Settings, profiles and macros, kept in memory and saved as JSON in filesDir/config.json. */
object ConfigStore {
    private const val TAG = "OdinTurboConfig"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private val writer = Executors.newSingleThreadExecutor()
    private lateinit var file: File

    private val _config = MutableStateFlow(AppConfig())
    val config: StateFlow<AppConfig> = _config.asStateFlow()

    val current: AppConfig get() = _config.value

    fun init(context: Context) {
        if (::file.isInitialized) return
        file = File(context.filesDir, "config.json")
        if (file.exists()) {
            try {
                _config.value = json.decodeFromString(AppConfig.serializer(), file.readText())
            } catch (t: Throwable) {
                Log.e(TAG, "config.json unreadable, using defaults", t)
                file.copyTo(File(context.filesDir, "config.broken.json"), overwrite = true)
            }
        }
    }

    fun update(change: (AppConfig) -> AppConfig) {
        _config.update(change)
        val snapshot = _config.value
        writer.execute {
            try {
                val tmp = File(file.parentFile, "config.json.tmp")
                tmp.writeText(json.encodeToString(AppConfig.serializer(), snapshot))
                tmp.renameTo(file)
            } catch (t: Throwable) {
                Log.e(TAG, "save failed", t)
            }
        }
    }

    fun updateProfile(id: String, change: (Profile) -> Profile) = update { cfg ->
        cfg.copy(profiles = cfg.profiles.map { if (it.id == id) change(it) else it })
    }

    fun setActiveProfile(id: String) = update { it.copy(activeProfileId = id) }

    /** Adds a per-game profile that starts as a copy of the default profile. */
    fun addGameProfile(name: String, packageName: String): String {
        current.profiles.firstOrNull { it.packageName == packageName }?.let { return it.id }
        val id = UUID.randomUUID().toString()
        update { cfg ->
            val base = cfg.profiles.first { it.isDefault }
            cfg.copy(profiles = cfg.profiles + base.copy(id = id, name = name, packageName = packageName),
                activeProfileId = id)
        }
        return id
    }

    fun deleteProfile(id: String) = update { cfg ->
        val target = cfg.profiles.firstOrNull { it.id == id } ?: return@update cfg
        if (target.isDefault) return@update cfg
        val rest = cfg.profiles.filterNot { it.id == id }
        cfg.copy(profiles = rest,
            activeProfileId = if (cfg.activeProfileId == id) AppConfig.DEFAULT_PROFILE_ID else cfg.activeProfileId)
    }
}
