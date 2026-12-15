package dev.ray.odinturbo.shizuku

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import dev.ray.odinturbo.BuildConfig
import dev.ray.odinturbo.IInputService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

/** App-side Shizuku state + connection to [InputService]. */
object ShizukuBridge {
    private const val TAG = "OdinTurboShizuku"
    private const val REQUEST_CODE = 4242

    data class State(
        val running: Boolean = false,
        val permission: Boolean = false,
        val serviceConnected: Boolean = false,
    ) {
        val ready get() = running && permission && serviceConnected
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile
    var service: IInputService? = null
        private set

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, InputService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("input")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                service = IInputService.Stub.asInterface(binder)
                Log.i(TAG, "input service connected, uid=${runCatching { service?.uid }.getOrNull()}")
            }
            refresh()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            refresh()
        }
    }

    private var bound = false
    private var initialized = false

    fun init() {
        if (initialized) return
        initialized = true
        Shizuku.addBinderReceivedListenerSticky {
            refresh()
            bindIfPossible()
        }
        Shizuku.addBinderDeadListener {
            service = null
            bound = false
            refresh()
        }
        Shizuku.addRequestPermissionResultListener { _, result ->
            refresh()
            if (result == PackageManager.PERMISSION_GRANTED) bindIfPossible()
        }
    }

    private fun isRunning() = try { Shizuku.pingBinder() } catch (_: Throwable) { false }

    private fun hasPermission() = isRunning() && try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }

    fun refresh() {
        _state.value = State(
            running = isRunning(),
            permission = hasPermission(),
            serviceConnected = service?.asBinder()?.pingBinder() == true,
        )
    }

    fun requestPermission() {
        if (!isRunning()) return
        if (hasPermission()) { bindIfPossible(); return }
        try { Shizuku.requestPermission(REQUEST_CODE) } catch (t: Throwable) { Log.e(TAG, "request failed", t) }
    }

    fun bindIfPossible() {
        if (!hasPermission()) return
        if (bound && service?.asBinder()?.pingBinder() == true) return
        try {
            Shizuku.bindUserService(userServiceArgs, connection)
            bound = true
        } catch (t: Throwable) {
            Log.e(TAG, "bindUserService failed", t)
        }
    }

    /** Turns on our accessibility service; false if not connected or it failed. */
    fun enableAccessibility(): Boolean = try { service?.enableOwnAccessibilityService() == true } catch (_: Throwable) { false }

    /** Allows our overlay; false if not connected or it failed. */
    fun allowOverlay(): Boolean = try { service?.allowOwnOverlay() == true } catch (_: Throwable) { false }
}
