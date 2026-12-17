package com.baryal.invention.security

import android.content.Context
import com.baryal.invention.core.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shared scan state so a scan keeps going when you switch tabs. */
object ScanRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var job: Job? = null

    private val _progress = MutableStateFlow<ScanProgress?>(null)
    val progress: StateFlow<ScanProgress?> = _progress

    private val _report = MutableStateFlow<ScanReport?>(null)
    val report: StateFlow<ScanReport?> = _report

    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _report.value = ScanReport.fromJson(Prefs.lastReport.value)
    }

    val isRunning: Boolean get() = job?.isActive == true

    fun start(context: Context, includeFiles: Boolean) {
        if (isRunning) return
        val app = context.applicationContext
        job = scope.launch { run(app, includeFiles) }
    }

    fun cancel() {
        job?.cancel()
        _progress.value = null
    }

    suspend fun run(context: Context, includeFiles: Boolean): ScanReport? = mutex.withLock {
        ensureLoaded()
        _progress.value = ScanProgress("Starting", "", 0f)
        try {
            var r = Scanner.scan(context, includeFiles) { _progress.value = it }
            if (VirusTotal.hasKey) r = r.copy(findings = r.findings + virusTotalPhase(context, r.findings.map { it.target }.toSet()))
            save(r)
            r
        } finally {
            _progress.value = null
        }
    }

    /** Checks apps installed from outside a store against VirusTotal (70+ antivirus engines). */
    @Suppress("DEPRECATION")
    private suspend fun virusTotalPhase(context: Context, already: Set<String>): List<Finding> {
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(0).filter {
            (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != context.packageName &&
                it.packageName !in already && it.packageName !in Prefs.trustedApps.value && !Scanner.isFromStore(pm, it.packageName)
        }.take(25)
        val out = mutableListOf<Finding>()
        apps.forEachIndexed { i, ai ->
            val label = try { ai.loadLabel(pm).toString() } catch (_: Exception) { ai.packageName }
            _progress.value = ScanProgress("Checking with VirusTotal", "$label (${i + 1}/${apps.size})", null)
            val hash = Scanner.sha256(java.io.File(ai.sourceDir ?: return@forEachIndexed)) ?: return@forEachIndexed
            val cached = VirusTotal.cached(hash)
            val res = cached ?: try {
                VirusTotal.lookup(hash).also { kotlinx.coroutines.delay(15_500) } // free key: 4 per minute
            } catch (e: VirusTotal.RateLimited) {
                kotlinx.coroutines.delay(61_000)
                try { VirusTotal.lookup(hash) } catch (_: Exception) { null }
            } catch (_: Exception) { null }
            if (res != null && res.known) {
                when {
                    res.malicious >= 3 -> out += Finding(TargetKind.APP, label, ai.packageName, Verdict.THREAT, listOf("VirusTotal: ${VirusTotal.describe(res)}"))
                    res.malicious >= 1 -> out += Finding(TargetKind.APP, label, ai.packageName, Verdict.SUSPICIOUS, listOf("VirusTotal: ${VirusTotal.describe(res)} (a few engines only, may be a false alarm)"))
                }
            }
        }
        return out
    }

    private fun save(r: ScanReport) {
        _report.value = r
        Prefs.lastReport.value = r.toJson()
    }

    /** Removes a finding (after delete / uninstall / trust). */
    fun dismiss(target: String) {
        val r = _report.value ?: return
        save(r.copy(findings = r.findings.filterNot { it.target == target }))
    }
}
