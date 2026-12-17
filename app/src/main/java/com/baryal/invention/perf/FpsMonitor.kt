package com.baryal.invention.perf

import android.os.SystemClock
import com.baryal.invention.core.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Real whole-screen FPS, read from SurfaceFlinger's frame counter through Shizuku.
 * Works in games and every other app, because it counts frames the screen actually shows.
 */
object FpsMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var users = 0

    private val _fps = MutableStateFlow<Float?>(null)
    val fps: StateFlow<Float?> = _fps

    private val _history = MutableStateFlow<List<Float>>(emptyList())
    val history: StateFlow<List<Float>> = _history

    /** null = unknown yet, false = this phone blocks the frame counter */
    private val _supported = MutableStateFlow<Boolean?>(null)
    val supported: StateFlow<Boolean?> = _supported

    private val counterRegex = Regex("""Parcel\(\s*([0-9a-fA-F]+)""")

    @Synchronized
    fun acquire() {
        users++
        if (job?.isActive != true) job = scope.launch { loop() }
    }

    @Synchronized
    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) {
            job?.cancel()
            job = null
            _fps.value = null
        }
    }

    private fun readCounter(): Long? {
        val out = Shell.execBlocking("service call SurfaceFlinger 1013") ?: return null
        return counterRegex.find(out)?.groupValues?.get(1)?.toLongOrNull(16)
    }

    private suspend fun CoroutineScope.loop() {
        var prevCount: Long? = null
        var prevTime = 0L
        while (isActive) {
            if (!Shell.isReady) {
                _fps.value = null
                prevCount = null
                delay(1000)
                continue
            }
            val count = readCounter()
            val now = SystemClock.elapsedRealtime()
            if (count == null) {
                _supported.value = false
                _fps.value = null
                prevCount = null
                delay(2000)
                continue
            }
            _supported.value = true
            val prev = prevCount
            if (prev != null && now > prevTime && count >= prev) {
                val f = ((count - prev) * 1000f / (now - prevTime)).coerceIn(0f, 240f)
                _fps.value = f
                _history.value = (_history.value + f).takeLast(60)
            }
            prevCount = count
            prevTime = now
            delay(1000)
        }
    }
}
