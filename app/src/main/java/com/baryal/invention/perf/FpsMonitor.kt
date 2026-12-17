package com.baryal.invention.perf

import android.os.SystemClock
import com.baryal.invention.core.Shell
import com.baryal.invention.core.ShellCmd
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
 * Real FPS through Shizuku, with several methods so it works on more phones:
 *  1. LAYER: frame timestamps of the app in front (`dumpsys SurfaceFlinger --latency`). Most accurate for games.
 *  2. COUNTER: SurfaceFlinger's global frame counter (`service call SurfaceFlinger 1013`).
 *  3. TIMESTATS: SurfaceFlinger's per-layer stats on newer Android versions.
 * It tries them in order and keeps whichever works on this phone.
 */
object FpsMonitor {
    enum class Method(val label: String) { NONE("—"), LAYER("App frames"), COUNTER("Screen frames"), GFX("App render stats") }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var users = 0

    private val _fps = MutableStateFlow<Float?>(null)
    val fps: StateFlow<Float?> = _fps
    private val _history = MutableStateFlow<List<Float>>(emptyList())
    val history: StateFlow<List<Float>> = _history
    /** null = unknown yet, false = nothing works on this phone */
    private val _supported = MutableStateFlow<Boolean?>(null)
    val supported: StateFlow<Boolean?> = _supported
    private val _method = MutableStateFlow(Method.NONE)
    val method: StateFlow<Method> = _method
    private val _app = MutableStateFlow<String?>(null)
    val app: StateFlow<String?> = _app

    /** Set to measure a specific app instead of whatever is in front. */
    val forcedApp = MutableStateFlow<String?>(null)

    private val counterRegex = Regex("""Parcel\(\s*([0-9a-fA-F]+)""")
    private val pkgRegex = Regex("""(?:mCurrentFocus|mFocusedApp|mFocusedWindow|topResumedActivity|mResumedActivity)[^\n]*?\s([a-zA-Z][\w.]+)/""")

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

    // ---------------------------------------------------------------- helpers
    fun focusedPackage(): String? {
        val out = Shell.execBlocking("dumpsys window displays 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' ; dumpsys activity activities 2>/dev/null | grep -E 'topResumedActivity|mResumedActivity' | head -3")
            ?: return null
        return pkgRegex.findAll(out).map { it.groupValues[1] }.firstOrNull { it != "com.android.systemui" }
    }

    private var layerCachePkg: String? = null
    private var layerCacheTime = 0L
    private var layerCache: List<String> = emptyList()

    private fun layersFor(pkg: String): List<String> {
        val now = SystemClock.elapsedRealtime()
        if (pkg == layerCachePkg && now - layerCacheTime < 5000) return layerCache
        val out = Shell.execBlocking("dumpsys SurfaceFlinger --list") ?: return emptyList()
        val short = pkg.substringAfterLast('.')
        val all = out.lines().map { it.trim() }.filter { l ->
            (l.contains(pkg) || (l.startsWith("SurfaceView") && l.contains(short))) &&
                !l.contains("Background for") && !l.startsWith("Bounds for") && !l.contains("Letterbox")
        }
        // SurfaceView layers carry game frames; BLAST layers carry the real buffers on Android 12+
        val ranked = all.sortedByDescending { n ->
            (if (n.startsWith("SurfaceView")) 4 else 0) + (if (n.contains("BLAST")) 2 else 0) + (if (n.contains("/")) 1 else 0)
        }
        layerCachePkg = pkg
        layerCacheTime = now
        layerCache = ranked.take(6)
        return layerCache
    }

    /** FPS from presented-frame timestamps of one layer over the last second. */
    private fun layerFps(layer: String): Float? {
        val out = Shell.execBlocking("dumpsys SurfaceFlinger --latency ${ShellCmd.q(layer)}") ?: return null
        val nowNs = System.nanoTime()
        val stamps = out.lines().drop(1).mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 3) null else parts[1].toLongOrNull()
        }.filter { it in 1 until Long.MAX_VALUE }
        if (stamps.size < 2) return null
        val latest = stamps.max()
        // Not drawn for 1.5s: the app is idle (static screen)
        if (nowNs - latest > 1_500_000_000L) return 0f
        val windowStart = latest - 1_000_000_000L
        val inWindow = stamps.filter { it > windowStart }
        return inWindow.size.toFloat()
    }

    private var gfxPkg: String? = null
    private var gfxPrev = 0L
    private var gfxPrevTime = 0L

    /** Frames drawn by the app's renderer (works for normal apps and many games). */
    private fun gfxFps(pkg: String): Float? {
        val out = Shell.execBlocking("dumpsys gfxinfo $pkg | grep -m1 'Total frames rendered'") ?: return null
        val n = Regex("(\\d+)").find(out)?.value?.toLongOrNull() ?: return null
        val t = SystemClock.elapsedRealtime()
        val res = if (gfxPkg == pkg && t > gfxPrevTime && n >= gfxPrev) (n - gfxPrev) * 1000f / (t - gfxPrevTime) else null
        gfxPkg = pkg
        gfxPrev = n
        gfxPrevTime = t
        return res
    }

    private var tsEnabled = false
    private val tsPrev = HashMap<String, Pair<Long, Long>>()

    /** SurfaceFlinger TimeStats: total frames per layer (works on many Android 11+ phones where others fail). */
    private fun timeStatsFps(pkg: String): Float? {
        if (!tsEnabled) {
            Shell.execBlocking("dumpsys SurfaceFlinger --timestats -enable")
            tsEnabled = true
        }
        val out = Shell.execBlocking("dumpsys SurfaceFlinger --timestats -dump -maxlayers 8") ?: return null
        var best: Float? = null
        val now = SystemClock.elapsedRealtime()
        var layer: String? = null
        for (line in out.lines()) {
            val t = line.trim()
            if (t.startsWith("layerName")) layer = t.substringAfter("=").trim()
            if (t.startsWith("totalFrames") && layer != null && layer.contains(pkg)) {
                val total = t.substringAfter("=").trim().toLongOrNull() ?: continue
                val prev = tsPrev[layer]
                tsPrev[layer] = total to now
                if (prev != null && now > prev.second && total >= prev.first) {
                    val f = (total - prev.first) * 1000f / (now - prev.second)
                    if (best == null || f > best) best = f
                }
            }
        }
        return best
    }

    private fun readCounter(): Long? {
        val out = Shell.execBlocking("service call SurfaceFlinger 1013") ?: return null
        return counterRegex.find(out)?.groupValues?.get(1)?.toLongOrNull(16)
    }

    // ---------------------------------------------------------------- loop
    private suspend fun CoroutineScope.loop() {
        var prevCount: Long? = null
        var prevTime = 0L
        var pkgCheck = 0L
        var pkg: String? = null
        var layerFails = 0
        var misses = 0
        while (isActive) {
            if (!Shell.isReady) {
                _fps.value = null
                _method.value = Method.NONE
                prevCount = null
                delay(1000)
                continue
            }
            val now = SystemClock.elapsedRealtime()
            if (now - pkgCheck > 3000 || forcedApp.value != null) {
                pkg = forcedApp.value ?: focusedPackage()
                _app.value = pkg
                pkgCheck = now
            }

            var value: Float? = null
            // 1) per-app layer timestamps
            val p = pkg
            if (p != null && layerFails < 6) {
                // games can draw on several layers: take the busiest one
                for (layer in layersFor(p)) {
                    val f = layerFps(layer) ?: continue
                    if (value == null || f > value) value = f
                }
                if (value == null) layerFails++ else { layerFails = 0; _method.value = Method.LAYER }
            }
            // 2) global frame counter
            if (value == null || value == 0f) {
                val count = readCounter()
                val t = SystemClock.elapsedRealtime()
                if (count != null) {
                    val prev = prevCount
                    if (prev != null && t > prevTime && count >= prev) {
                        val f = (count - prev) * 1000f / (t - prevTime)
                        if (value == null || f > 0f) { value = f; _method.value = Method.COUNTER }
                    }
                    prevCount = count
                    prevTime = t
                } else {
                    prevCount = null
                }
            }
            // 3) SurfaceFlinger TimeStats
            if ((value == null || value == 0f) && p != null) {
                val f = timeStatsFps(p)
                if (f != null && (value == null || f > 0f)) {
                    value = f
                    _method.value = Method.LAYER
                }
            }
            // 4) the app's own renderer stats
            if ((value == null || value == 0f) && p != null) {
                val f = gfxFps(p)
                if (f != null && (value == null || f > 0f)) {
                    value = f
                    _method.value = Method.GFX
                }
            }
            if (layerFails >= 6 && now % 30_000 < 1100) layerFails = 0 // retry the layer method now and then

            if (value != null) {
                val f = value.coerceIn(0f, 240f)
                _supported.value = true
                _fps.value = f
                _history.value = (_history.value + f).takeLast(60)
                misses = 0
            } else if (++misses >= 4) {
                _supported.value = false
                _fps.value = null
            }
            delay(1000)
        }
    }

    /** Text report to help figure out why FPS isn't showing on a phone. */
    suspend fun diagnostics(): String = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        sb.appendLine("Shizuku: ${Shell.state.value}")
        if (!Shell.isReady) return@withContext sb.appendLine("Shizuku isn't connected, so FPS can't be read.").toString()
        sb.appendLine("Shell user: ${Shell.execBlocking("id")?.trim()}")
        sb.appendLine("Android: " + (Shell.execBlocking("getprop ro.build.version.release")?.trim() ?: "?") +
            " · " + (Shell.execBlocking("getprop ro.product.model")?.trim() ?: "?"))
        val p = focusedPackage()
        sb.appendLine("App in front: ${p ?: "not found"}")
        if (p != null) {
            val layers = layersFor(p)
            sb.appendLine("Layers found: ${layers.size}")
            layers.forEach { l -> sb.appendLine("  $l → ${layerFps(l)?.let { "%.0f fps".format(it) } ?: "no data"}") }
        }
        val c1 = readCounter()
        Thread.sleep(500)
        val c2 = readCounter()
        sb.appendLine("Frame counter: ${if (c1 != null && c2 != null) "${(c2 - c1) * 2} fps" else "blocked on this phone"}")
        if (p != null) {
            gfxFps(p)
            Thread.sleep(500)
            sb.appendLine("App renderer: ${gfxFps(p)?.let { "%.0f fps".format(it) } ?: "no data"}")
        }
        sb.appendLine("Shell route: ${Shell.route}")
        Shell.lastError?.let { sb.appendLine("Last error: $it") }
        sb.appendLine("Method in use: ${_method.value.label}")
        sb.toString()
    }
}
