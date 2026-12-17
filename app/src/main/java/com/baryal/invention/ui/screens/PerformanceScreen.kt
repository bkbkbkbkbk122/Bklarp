package com.baryal.invention.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Shell
import com.baryal.invention.perf.DeviceStats
import com.baryal.invention.perf.FpsMonitor
import com.baryal.invention.perf.FpsOverlayService
import com.baryal.invention.perf.Stats
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.LargeTitle
import com.baryal.invention.ui.components.LineChart
import com.baryal.invention.ui.components.ProgressBar
import com.baryal.invention.ui.components.ScreenPadding
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.Segmented
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PerformanceScreen(onTool: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val shell by Shell.state.collectAsState()
    val fps by FpsMonitor.fps.collectAsState()
    val history by FpsMonitor.history.collectAsState()
    val supported by FpsMonitor.supported.collectAsState()
    val method by FpsMonitor.method.collectAsState()
    val frontApp by FpsMonitor.app.collectAsState()
    var diag by remember { mutableStateOf<String?>(null) }
    val overlayOn by FpsOverlayService.running.collectAsState()
    var stats by remember { mutableStateOf(Stats()) }
    val ready = shell == Shell.State.READY

    DisposableEffect(Unit) {
        FpsMonitor.acquire()
        onDispose { FpsMonitor.release() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            stats = DeviceStats.read(ctx)
            delay(1500)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { LargeTitle("Performance", "Live FPS and device stats") }

        // ---- FPS ----
        item {
            val f = fps
            val color = when {
                f == null -> g.subtext
                f >= 50 -> IOS.Green
                f >= 30 -> IOS.Yellow
                else -> IOS.Red
            }
            GlassCard(Modifier.fillMaxWidth(), tint = if (f != null) color else null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(f?.roundToInt()?.toString() ?: "--", color = g.text, fontSize = 64.sp, fontWeight = FontWeight.Black, lineHeight = 64.sp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.padding8()) {
                        Text("FPS", color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("${if (method == FpsMonitor.Method.NONE) "screen" else method.label} · max ${stats.maxRefreshHz.roundToInt()} Hz", color = g.subtext, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                LineChart(history, if (f != null) color else IOS.Blue, stats.maxRefreshHz.coerceAtLeast(60f), Modifier.fillMaxWidth().height(110.dp))
                Spacer(Modifier.height(8.dp))
                when {
                    !ready -> {
                        Text("Real FPS needs Shizuku (started with Wireless debugging).", color = g.subtext, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        GlassButton("Set up Shizuku", icon = Icons.Rounded.Usb) { onTool(ToolPage.SHIZUKU) }
                    }
                    supported == false -> Text("Your phone blocks the frame counter, so FPS can't be read on this device.", color = g.subtext, fontSize = 13.sp)
                    else -> Text(
                        (frontApp?.let { "Reading: $it. " } ?: "") + "Counts frames really shown, in any app or game. A still screen reads 0; that's normal.",
                        color = g.subtext, fontSize = 13.sp, lineHeight = 17.sp,
                    )
                }
                if (ready) {
                    Spacer(Modifier.height(10.dp))
                    GlassButton("FPS not right? Run a check", filled = false) {
                        scope.launch { diag = FpsMonitor.diagnostics() }
                    }
                }
            }
        }

        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.PictureInPicture, IOS.Pink, "Floating FPS meter", "Glass pill over games · drag to move") {
                    IosSwitch(overlayOn, { on ->
                        if (on) {
                            if (Perms.canOverlay(ctx)) FpsOverlayService.start(ctx) else Perms.requestOverlay(ctx)
                        } else FpsOverlayService.stop(ctx)
                    })
                }
            }
        }

        // ---- Stats ----
        item {
            SectionLabel("Device")
            GlassCard(Modifier.fillMaxWidth()) {
                StatLine(Icons.Rounded.Memory, IOS.Purple, "Memory", "${stats.ramUsedMb} / ${stats.ramTotalMb} MB", stats.ramUsedMb.toFloat() / stats.ramTotalMb)
                Spacer(Modifier.height(14.dp))
                StatLine(
                    Icons.Rounded.BatteryChargingFull, if (stats.batteryTempC > 42) IOS.Red else IOS.Green, "Battery",
                    "${stats.batteryLevel}% · ${"%.1f".format(stats.batteryTempC)}°C${if (stats.charging) " · charging" else ""}",
                    stats.batteryLevel / 100f,
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.MonitorHeart, IOS.Orange, size = 30.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("CPU cores", color = g.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text(if (stats.cpuMhz.isEmpty()) "locked" else "${stats.cpuMhz.size} cores", color = g.subtext, fontSize = 13.sp)
                }
                if (stats.cpuMhz.isEmpty()) {
                    Text("Your phone hides CPU speed from apps. Connect Shizuku to see it.", color = g.subtext, fontSize = 12.sp)
                } else {
                    val top = stats.cpuMhz.max().coerceAtLeast(1)
                    stats.cpuMhz.forEachIndexed { i, mhz ->
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("CPU$i", color = g.subtext, fontSize = 12.sp, modifier = Modifier.width(44.dp))
                            Box(Modifier.weight(1f)) { ProgressBar(mhz / maxOf(top, 2800).toFloat(), IOS.Orange) }
                            Text("$mhz MHz", color = g.text, fontSize = 12.sp, modifier = Modifier.width(78.dp).padding8Start())
                        }
                    }
                }
            }
        }

        // ---- Battery alerts ----
        item {
            val chargeOn by com.baryal.invention.core.Prefs.chargeAlert.flow.collectAsState()
            val limit by com.baryal.invention.core.Prefs.chargeLimit.flow.collectAsState()
            val heatOn by com.baryal.invention.core.Prefs.heatAlert.flow.collectAsState()
            SectionLabel("Battery alerts")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                SettingRow(Icons.Rounded.BatteryChargingFull, IOS.Green, "Charge limit alert", "Reminds you to unplug at $limit% to slow battery wear") {
                    IosSwitch(chargeOn, { com.baryal.invention.core.Prefs.chargeAlert.value = it })
                }
                if (chargeOn) {
                    val limits = listOf(80, 85, 90, 95)
                    Segmented(limits.map { "$it%" }, limits.indexOf(limit).coerceAtLeast(0), { com.baryal.invention.core.Prefs.chargeLimit.value = limits[it] })
                    Spacer(Modifier.height(6.dp))
                }
                SettingRow(Icons.Rounded.MonitorHeart, IOS.Red, "Overheat alert", "Warns you when the battery passes 45°C") {
                    IosSwitch(heatOn, { com.baryal.invention.core.Prefs.heatAlert.value = it })
                }
                Text("Checked about every 15 minutes.", color = g.subtext, fontSize = 12.sp)
            }
        }

        // ---- Shizuku tweaks ----
        item {
            SectionLabel("Boost (needs Shizuku)")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                SettingRow(Icons.Rounded.CleaningServices, IOS.Green, "Clear background apps", "Frees RAM before gaming") {
                    GlassButton("Boost", filled = false, enabled = ready) {
                        scope.launch {
                            val before = DeviceStats.read(ctx).ramUsedMb
                            Shell.exec("am kill-all")
                            delay(800)
                            val after = DeviceStats.read(ctx).ramUsedMb
                            Toast.makeText(ctx, "Freed ${(before - after).coerceAtLeast(0)} MB", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                var lockHz by remember { mutableStateOf(false) }
                SettingRow(Icons.Rounded.Visibility, IOS.Teal, "Lock max refresh rate", "Keeps the screen at ${stats.maxRefreshHz.roundToInt()} Hz") {
                    IosSwitch(lockHz, { on ->
                        lockHz = on
                        scope.launch {
                            val hz = stats.maxRefreshHz
                            if (on) {
                                Shell.exec("settings put system peak_refresh_rate $hz; settings put system min_refresh_rate $hz")
                            } else {
                                Shell.exec("settings delete system min_refresh_rate")
                            }
                        }
                    }, enabled = ready)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Animation, IOS.Indigo)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("Animation speed", color = g.text, fontWeight = FontWeight.Medium)
                        Text("Faster animations make the phone feel snappier", color = g.subtext, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                var anim by remember { mutableIntStateOf(2) }
                val scales = listOf("0", "0.5", "1")
                Segmented(listOf("Off", "Fast", "Normal"), anim, { i ->
                    if (!ready) {
                        Toast.makeText(ctx, "Connect Shizuku first", Toast.LENGTH_SHORT).show()
                        return@Segmented
                    }
                    anim = i
                    val s = scales[i]
                    scope.launch {
                        Shell.exec("settings put global window_animation_scale $s; settings put global transition_animation_scale $s; settings put global animator_duration_scale $s")
                    }
                })
            }
        }
    }
    diag?.let { com.baryal.invention.ui.components.OutputDialog("FPS check", it) { diag = null } }
}

@Composable
private fun StatLine(icon: androidx.compose.ui.graphics.vector.ImageVector, color: androidx.compose.ui.graphics.Color, label: String, value: String, fraction: Float) {
    val g = LocalGlass.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, color, size = 30.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(label, color = g.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text(value, color = g.subtext, fontSize = 13.sp)
            }
            Spacer(Modifier.height(6.dp))
            ProgressBar(fraction, color)
        }
    }
}

private fun Modifier.padding8() = this.then(Modifier.padding(bottom = 10.dp))
private fun Modifier.padding8Start() = this.then(Modifier.padding(start = 8.dp))
