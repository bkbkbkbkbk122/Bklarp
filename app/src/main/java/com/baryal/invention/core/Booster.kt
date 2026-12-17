package com.baryal.invention.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Frees memory by closing apps running in the background.
 * With Shizuku it finds and closes each running app; without it, it asks Android
 * to drop the background processes of every installed app.
 */
object Booster {
    data class Result(val closed: Int, val freedMb: Long, val withShizuku: Boolean)

    private fun availMb(ctx: Context): Long {
        val mi = ActivityManager.MemoryInfo()
        ctx.getSystemService(ActivityManager::class.java)?.getMemoryInfo(mi)
        return mi.availMem / (1024 * 1024)
    }

    @Suppress("DEPRECATION")
    suspend fun boost(ctx: Context, exclude: String? = null): Result = withContext(Dispatchers.IO) {
        val before = availMb(ctx)
        val pm = ctx.packageManager
        val home = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        val ime = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
        val skip = ShellCmd.PROTECTED + setOfNotNull(home, ime, exclude, ctx.packageName)
        val apps = pm.getInstalledApplications(0)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName !in skip }
            .map { it.packageName }

        var closed = 0
        if (Shell.isReady) {
            val running = Shell.execBlocking("ps -A -o NAME 2>/dev/null").orEmpty()
                .lines().map { it.trim().substringBefore(':') }.toSet()
            val targets = apps.filter { it in running }
            Shell.execBlocking("am kill-all")
            if (targets.isNotEmpty()) {
                Shell.execBlocking(targets.joinToString("; ") { "am kill $it" })
            }
            closed = targets.size
        } else {
            val am = ctx.getSystemService(ActivityManager::class.java)
            apps.forEach { p -> try { am?.killBackgroundProcesses(p) } catch (_: Exception) {} }
        }
        delay(1200)
        Result(closed, (availMb(ctx) - before).coerceAtLeast(0), Shell.isReady)
    }

    fun message(r: Result): String = when {
        r.withShizuku && r.closed > 0 -> "Closed ${r.closed} apps, freed ${r.freedMb} MB"
        r.withShizuku -> "Nothing was running in the background. Freed ${r.freedMb} MB"
        else -> "Freed ${r.freedMb} MB. Connect Shizuku for a stronger boost"
    }
}
