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
            val r = Scanner.scan(context, includeFiles) { _progress.value = it }
            save(r)
            r
        } finally {
            _progress.value = null
        }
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
