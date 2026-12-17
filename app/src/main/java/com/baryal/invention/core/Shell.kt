package com.baryal.invention.core

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.baryal.invention.BuildConfig
import com.baryal.invention.IShellService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/**
 * Bridge to Shizuku. Shizuku is started with Wireless Debugging (no root needed)
 * and gives this app ADB-level shell access for FPS reading and system tweaks.
 */
object Shell {
    enum class State { NOT_INSTALLED, NOT_RUNNING, NO_PERMISSION, CONNECTING, READY }

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE = 4242

    private val _state = MutableStateFlow(State.NOT_RUNNING)
    val state: StateFlow<State> = _state

    @Volatile
    private var service: IShellService? = null
    private var appContext: Context? = null
    private var initialized = false

    private val serviceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                service = IShellService.Stub.asInterface(binder)
                _state.value = State.READY
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            refresh()
        }
    }

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        Shizuku.addBinderReceivedListenerSticky { refresh() }
        Shizuku.addBinderDeadListener {
            service = null
            refresh()
        }
        Shizuku.addRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == REQUEST_CODE) refresh()
        }
        refresh()
    }

    fun isShizukuInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun refresh() {
        val ctx = appContext
        val running = try { Shizuku.pingBinder() } catch (t: Throwable) { false }
        if (!running) {
            service = null
            _state.value = if (ctx != null && !isShizukuInstalled(ctx)) State.NOT_INSTALLED else State.NOT_RUNNING
            return
        }
        val granted = try {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (t: Throwable) { false }
        if (!granted) {
            _state.value = State.NO_PERMISSION
            return
        }
        if (service != null) {
            _state.value = State.READY
            return
        }
        _state.value = State.CONNECTING
        try {
            Shizuku.bindUserService(serviceArgs, connection)
        } catch (t: Throwable) {
            _state.value = State.NOT_RUNNING
        }
    }

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        } catch (_: Throwable) {
        }
    }

    val isReady: Boolean get() = service != null && _state.value == State.READY

    /** Runs a shell command with ADB rights. Returns null when Shizuku isn't connected. */
    suspend fun exec(command: String): String? = withContext(Dispatchers.IO) { execBlocking(command) }

    fun execBlocking(command: String): String? {
        val s = service ?: return null
        return try {
            s.exec(command)
        } catch (t: Throwable) {
            null
        }
    }
}
