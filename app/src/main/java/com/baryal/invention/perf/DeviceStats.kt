package com.baryal.invention.perf

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.view.Display
import com.baryal.invention.core.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class Stats(
    val ramUsedMb: Long = 0,
    val ramTotalMb: Long = 1,
    val batteryTempC: Float = 0f,
    val batteryLevel: Int = 0,
    val charging: Boolean = false,
    val cpuMhz: List<Int> = emptyList(),
    val refreshHz: Float = 60f,
    val maxRefreshHz: Float = 60f,
)

object DeviceStats {

    suspend fun read(context: Context): Stats = withContext(Dispatchers.IO) {
        val am = context.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val total = (mi.totalMem / (1024 * 1024)).coerceAtLeast(1)
        val used = ((mi.totalMem - mi.availMem) / (1024 * 1024)).coerceAtLeast(0)

        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temp = (battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = (battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        val hz = display?.refreshRate ?: 60f
        val maxHz = display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: hz

        Stats(
            ramUsedMb = used,
            ramTotalMb = total,
            batteryTempC = temp,
            batteryLevel = level * 100 / scale,
            charging = charging,
            cpuMhz = cpuFreqs(),
            refreshHz = hz,
            maxRefreshHz = maxHz,
        )
    }

    private fun cpuFreqs(): List<Int> {
        val cores = Runtime.getRuntime().availableProcessors()
        val direct = (0 until cores).mapNotNull { i ->
            try {
                File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq").readText().trim().toInt() / 1000
            } catch (_: Exception) {
                null
            }
        }
        if (direct.isNotEmpty()) return direct
        // Many phones block this for apps; Shizuku (shell) can still read it.
        val out = Shell.execBlocking("cat /sys/devices/system/cpu/cpu*/cpufreq/scaling_cur_freq 2>/dev/null") ?: return emptyList()
        return out.lines().mapNotNull { it.trim().toIntOrNull()?.div(1000) }
    }
}
