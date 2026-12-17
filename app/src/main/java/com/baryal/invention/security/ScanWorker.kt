package com.baryal.invention.security

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.baryal.invention.core.Notifications
import java.util.concurrent.TimeUnit

/** The daily automatic scan. */
class ScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (Signatures.canUpdate) Signatures.update(applicationContext)
        val report = ScanRepository.run(applicationContext, includeFiles = true) ?: return Result.retry()
        val issues = report.threats + report.suspicious
        if (issues > 0) {
            Notifications.postScanResult(
                applicationContext,
                "Daily scan: $issues issue${if (issues == 1) "" else "s"} found",
                "${report.threats} threat(s), ${report.suspicious} suspicious. Tap to review.",
            )
        } else {
            Notifications.postScanResult(
                applicationContext,
                "Daily scan: all clear",
                "Checked ${report.appsScanned} apps and ${report.filesScanned} files. Nothing found.",
            )
        }
        return Result.success()
    }
}

object ScanScheduler {
    private const val NAME = "daily_scan"

    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<ScanWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}
