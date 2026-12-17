package com.baryal.invention.security

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.baryal.invention.core.Notifications
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Runs about every 15 minutes:
 *  - Install Guard: scans apps installed or updated since last time, and new APKs in Download.
 *  - Battery alerts: charge limit reached, battery too hot.
 */
class WatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Prefs.init(applicationContext)
        if (Prefs.installGuard.value) guard()
        battery()
        return Result.success()
    }

    private fun guard() {
        val ctx = applicationContext
        val pm = ctx.packageManager
        val seq = Prefs.guardSeq.value
        val changed = pm.getChangedPackages(seq.coerceAtLeast(0))
        if (changed != null) {
            Prefs.guardSeq.value = changed.sequenceNumber
            if (seq >= 0) {
                changed.packageNames.forEach { pkg ->
                    val f = Scanner.scanOneApp(ctx, pkg) ?: return@forEach
                    Notifications.postAlert(
                        ctx, pkg.hashCode(),
                        if (f.verdict == Verdict.THREAT) "⚠️ Threat in new app: ${f.title}" else "New app needs review: ${f.title}",
                        f.reasons.joinToString(". "),
                    )
                }
            }
        }
        if (Perms.hasAllFiles(ctx)) {
            val last = Prefs.guardLastFileCheck.value.toLongOrNull() ?: 0L
            val now = System.currentTimeMillis()
            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (last > 0) {
                dl.walkTopDown().maxDepth(3).filter { it.isFile && it.lastModified() > last }.take(200).forEach { file ->
                    val f = Scanner.scanOneFile(ctx, file) ?: return@forEach
                    Notifications.postAlert(
                        ctx, file.absolutePath.hashCode(),
                        if (f.verdict == Verdict.THREAT) "⚠️ Dangerous download: ${file.name}" else "Suspicious download: ${file.name}",
                        f.reasons.joinToString(". "),
                    )
                }
            }
            Prefs.guardLastFileCheck.value = now.toString()
        }
    }

    private fun battery() {
        val ctx = applicationContext
        val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / b.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f

        if (Prefs.chargeAlert.value) {
            if (charging && level >= Prefs.chargeLimit.value && !Prefs.chargeNotified.value) {
                Notifications.postAlert(ctx, 2001, "Battery at $level%", "Unplug now to keep your battery healthy longer.")
                Prefs.chargeNotified.value = true
            }
            if (!charging) Prefs.chargeNotified.value = false
        }
        if (Prefs.heatAlert.value && temp >= 45f) {
            Notifications.postAlert(ctx, 2002, "Battery is hot (${"%.0f".format(temp)}°C)", "Close heavy apps or games and let your phone cool down.")
        }
    }

    companion object {
        private const val NAME = "watch"

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<WatchWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        /** Remembers the current app state so only apps installed from now on are checked. */
        fun primeGuard(context: Context) {
            val changed = context.packageManager.getChangedPackages(0)
            Prefs.guardSeq.value = changed?.sequenceNumber ?: 0
            Prefs.guardLastFileCheck.value = System.currentTimeMillis().toString()
        }

        @Suppress("unused")
        private fun unusedFile(f: File) = f
    }
}
