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
        // Permission is granted: commands work right away through Shizuku's process API,
        // and we also bind the faster user service in the background.
        _state.value = State.READY
        if (service == null) {
            try {
                Shizuku.bindUserService(serviceArgs, connection)
            } catch (t: Throwable) {
                lastError = "bindUserService: ${t.message}"
            }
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

    val isReady: Boolean get() = _state.value == State.READY

    /** Last problem seen, for the connection test. */
    @Volatile
    var lastError: String? = null

    /** Which route commands take right now. */
    val route: String get() = if (service != null) "user service" else "process API"

    /** Runs a shell command with ADB rights. Returns null when Shizuku isn't connected. */
    suspend fun exec(command: String): String? = withContext(Dispatchers.IO) { execBlocking(command) }

    fun execBlocking(command: String): String? {
        if (_state.value != State.READY) return null
        val s = service
        if (s != null) {
            try {
                return s.exec(command)
            } catch (t: Throwable) {
                lastError = "user service: ${t.message}"
                service = null
            }
        }
        return execViaProcess(command)
    }

    /** Fallback: run through Shizuku.newProcess (works even if the user service can't start). */
    private fun execViaProcess(command: String): String? = try {
        val m = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
        )
        m.isAccessible = true
        val p = m.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
        val err = StringBuilder()
        val t = Thread { try { err.append(p.errorStream.bufferedReader().readText()) } catch (_: Throwable) {} }
        t.start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        t.join(2000)
        out + err
    } catch (t: Throwable) {
        lastError = "process API: ${t.cause?.message ?: t.message}"
        null
    }
}
