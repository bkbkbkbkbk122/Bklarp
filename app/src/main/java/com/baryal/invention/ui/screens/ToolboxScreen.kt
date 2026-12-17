package com.baryal.invention.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BorderOuter
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.core.ShellCmd
import com.baryal.invention.core.Shell
import com.baryal.invention.core.ShellToggles
import com.baryal.invention.ui.components.Confirm
import com.baryal.invention.ui.components.ConfirmDialog
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.OutputDialog
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private val timeouts = listOf(30_000 to "30s", 60_000 to "1m", 300_000 to "5m", 600_000 to "10m", 2_147_483_647 to "Never")

private fun toggleIcon(key: String): Pair<ImageVector, Color> = when (key) {
    "batterypct" -> Icons.Rounded.BatteryFull to IOS.Green
    "adblock" -> Icons.Rounded.Block to IOS.Red
    "wifi" -> Icons.Rounded.Wifi to IOS.Blue
    "bluetooth" -> Icons.Rounded.Bluetooth to IOS.Blue
    "data" -> Icons.Rounded.SignalCellularAlt to IOS.Green
    "airplane" -> Icons.Rounded.AirplanemodeActive to IOS.Orange
    "saver" -> Icons.Rounded.BatterySaver to IOS.Yellow
    "awake" -> Icons.Rounded.WbSunny to IOS.Orange
    "dark" -> Icons.Rounded.Contrast to IOS.Indigo
    "rotate" -> Icons.Rounded.ScreenRotation to IOS.Teal
    "headsup" -> Icons.Rounded.NotificationsActive to IOS.Red
    "taps" -> Icons.Rounded.TouchApp to IOS.Pink
    "pointer" -> Icons.Rounded.MyLocation to IOS.Purple
    else -> Icons.Rounded.BorderOuter to IOS.Teal
}

@Composable
fun ShizukuToolboxScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val state by Shell.state.collectAsState()
    val ready = state == Shell.State.READY
    val toggles = remember { mutableStateMapOf<String, Boolean>() }
    var output by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var physicalDpi by remember { mutableIntStateOf(0) }
    var dpi by remember { mutableFloatStateOf(0f) }

    suspend fun readToggle(key: String) {
        val t = ShellToggles.byKey(key)
        val out = Shell.exec(t.read) ?: return
        toggles[key] = t.isOn(out)
    }

    suspend fun readDensity() {
        val out = Shell.exec("wm density") ?: return
        val phys = Regex("Physical density: (\\d+)").find(out)?.groupValues?.get(1)?.toIntOrNull() ?: return
        val over = Regex("Override density: (\\d+)").find(out)?.groupValues?.get(1)?.toIntOrNull()
        physicalDpi = phys
        dpi = (over ?: phys).toFloat()
    }

    LaunchedEffect(ready) {
        if (ready) {
            ShellToggles.all.forEach { readToggle(it.key) }
            readDensity()
        }
    }

    fun runCmd(cmd: String, done: String? = null, show: String? = null) {
        scope.launch {
            val out = Shell.exec(cmd)
            when {
                out == null -> Toast.makeText(ctx, "Connect Shizuku first", Toast.LENGTH_SHORT).show()
                show != null -> output = show to out
                ShellCmd.looksFailed(out) -> output = "Something went wrong" to out
                done != null -> Toast.makeText(ctx, done, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            Toast.makeText(ctx, "Installing…", Toast.LENGTH_SHORT).show()
            val path = withContext(Dispatchers.IO) {
                try {
                    val dir = ctx.getExternalFilesDir(null) ?: return@withContext null
                    val f = File(dir, "install.apk")
                    ctx.contentResolver.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } }
                    f.absolutePath
                } catch (e: Exception) {
                    null
                }
            }
            if (path == null) {
                Toast.makeText(ctx, "Couldn't read that file", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val out = Shell.exec("pm install -r -t ${ShellCmd.q(path)}")
            withContext(Dispatchers.IO) { File(path).delete() }
            if (out != null && out.contains("Success")) Toast.makeText(ctx, "Installed", Toast.LENGTH_SHORT).show()
            else output = "Install result" to (out ?: "Connect Shizuku first")
        }
    }

    ToolScaffold("Shizuku Toolbox", "ADB powers, no root", onBack) {
        if (!ready) {
            item {
                GlassCard(Modifier.fillMaxWidth(), tint = IOS.Orange) {
                    SettingRow(Icons.Rounded.Usb, IOS.Orange, "Shizuku isn't connected", "Every tool here needs it. It takes about 2 minutes to set up.") {}
                    Spacer(Modifier.height(10.dp))
                    GlassButton("Set up Shizuku", color = IOS.Orange, modifier = Modifier.fillMaxWidth()) { onPage(ToolPage.SHIZUKU) }
                }
            }
        }

        item {
            SectionLabel("Apps")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.Apps, IOS.Blue, "App Manager", "Freeze, debloat, force stop, block background", onClick = { onPage(ToolPage.APPS) }) { Arrow() }
                SettingRow(Icons.Rounded.Terminal, IOS.Green, "Terminal", "Run any ADB shell command", onClick = { onPage(ToolPage.TERMINAL) }) { Arrow() }
                if (!com.baryal.invention.BuildConfig.PLAY) SettingRow(Icons.Rounded.InstallMobile, IOS.Purple, "Install APK silently", "Pick an APK, it installs with no prompts", onClick = {
                    if (ready) apkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
                    else Toast.makeText(ctx, "Connect Shizuku first", Toast.LENGTH_SHORT).show()
                }) { Arrow() }
            }
        }

        ShellToggles.groups.forEach { (label, keys) ->
            item(key = "group_$label") {
                SectionLabel(label)
                GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                    keys.forEach { key ->
                        val t = ShellToggles.byKey(key)
                        val (icon, color) = toggleIcon(key)
                        SettingRow(icon, color, t.title, t.subtitle) {
                            IosSwitch(
                                checked = toggles[key] == true,
                                onCheckedChange = { on ->
                                    toggles[key] = on
                                    scope.launch {
                                        Shell.exec(if (on) t.on else t.off)
                                        kotlinx.coroutines.delay(700)
                                        readToggle(key)
                                    }
                                },
                                enabled = ready,
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionLabel("Battery")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.Bedtime, IOS.Indigo, "Deep sleep now", "Forces Doze so apps stop draining battery") {
                    GlassButton("Sleep", filled = false, enabled = ready) { runCmd("dumpsys deviceidle force-idle", "Deep sleep on (it ends when you use the phone)") }
                }
                SettingRow(Icons.Rounded.LightMode, IOS.Yellow, "Wake from deep sleep", "Back to normal") {
                    GlassButton("Wake", filled = false, enabled = ready) { runCmd("dumpsys deviceidle unforce", "Back to normal") }
                }
                SettingRow(Icons.Rounded.BatteryFull, IOS.Green, "Battery report", "Health, voltage, temperature, charge counter") {
                    GlassButton("View", filled = false, enabled = ready) { runCmd("dumpsys battery", show = "Battery report") }
                }
                SettingRow(Icons.Rounded.BatteryAlert, IOS.Orange, "Reset battery stats", "Clears the battery usage graph") {
                    GlassButton("Reset", filled = false, enabled = ready) { runCmd("dumpsys batterystats --reset", "Battery stats reset") }
                }
            }
        }

        item {
            SectionLabel("Display size")
            GlassCard(Modifier.fillMaxWidth()) {
                SettingRow(Icons.Rounded.ZoomIn, IOS.Teal, "Screen density", if (physicalDpi > 0) "${dpi.roundToInt()} dpi (default $physicalDpi). Lower = more fits on screen" else "Connect Shizuku to change") {}
                if (physicalDpi > 0) {
                    Slider(
                        value = dpi,
                        onValueChange = { dpi = it },
                        valueRange = (physicalDpi * 0.75f)..(physicalDpi * 1.2f),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = IOS.Teal, inactiveTrackColor = g.chip),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("Apply", color = IOS.Teal, enabled = ready) { runCmd("wm density ${dpi.roundToInt()}", "Density set to ${dpi.roundToInt()}") }
                        GlassButton("Reset", filled = false, enabled = ready) {
                            scope.launch { Shell.exec("wm density reset"); readDensity() }
                        }
                    }
                }
            }
        }

        item {
            SectionLabel("Cleanup")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.CleaningServices, IOS.Green, "Clear all app caches", "Frees space, logins and data stay") {
                    GlassButton("Clean", filled = false, enabled = ready) {
                        scope.launch {
                            val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
                            val before = stat.availableBytes
                            Shell.exec("pm trim-caches 999G")
                            val after = android.os.StatFs(android.os.Environment.getDataDirectory().path).availableBytes
                            Toast.makeText(ctx, "Freed ${((after - before).coerceAtLeast(0) / (1024 * 1024))} MB", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                SettingRow(Icons.Rounded.DeveloperBoard, IOS.Purple, "Running processes", "See what's using your CPU right now") {
                    GlassButton("View", filled = false, enabled = ready) { runCmd("top -b -n 1 -m 25", show = "Top processes") }
                }
            }
        }

        item {
            var recording by remember { mutableStateOf(false) }
            var refreshOverlay by remember { mutableStateOf(false) }
            var timeout by remember { mutableIntStateOf(-1) }
            LaunchedEffect(ready) {
                if (ready) {
                    recording = Shell.exec("pgrep screenrecord").orEmpty().isNotBlank()
                    val t = Shell.exec("settings get system screen_off_timeout")?.trim()?.toLongOrNull() ?: 0L
                    timeout = timeouts.indexOfFirst { it.first.toLong() >= t }.let { if (it < 0) timeouts.lastIndex else it }
                }
            }
            SectionLabel("Screen")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.Screenshot, IOS.Blue, "Screenshot in 3 seconds", "Saved to Pictures/Heros") {
                    GlassButton("Take", filled = false, enabled = ready) {
                        scope.launch {
                            (ctx as? android.app.Activity)?.moveTaskToBack(true)
                            kotlinx.coroutines.delay(3000)
                            val path = "/sdcard/Pictures/Heros/Screenshot_${System.currentTimeMillis()}.png"
                            Shell.exec("mkdir -p /sdcard/Pictures/Heros && screencap -p $path")
                            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(path), null, null)
                            Toast.makeText(ctx, "Screenshot saved", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                SettingRow(Icons.Rounded.Videocam, IOS.Red, "Screen recorder", if (recording) "Recording… tap Stop to save" else "Up to 3 minutes, saved to Movies/Heros (no sound)") {
                    GlassButton(if (recording) "Stop" else "Record", color = IOS.Red, filled = recording, enabled = ready) {
                        scope.launch {
                            if (recording) {
                                Shell.exec("pkill -INT screenrecord")
                                kotlinx.coroutines.delay(1200)
                                Shell.exec("ls -t /sdcard/Movies/Heros/*.mp4 2>/dev/null | head -1")?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                    android.media.MediaScannerConnection.scanFile(ctx, arrayOf(it), null, null)
                                }
                                recording = false
                                Toast.makeText(ctx, "Recording saved to Movies/Heros", Toast.LENGTH_SHORT).show()
                            } else {
                                Shell.exec("mkdir -p /sdcard/Movies/Heros && (screenrecord --time-limit 180 /sdcard/Movies/Heros/Recording_${System.currentTimeMillis()}.mp4 >/dev/null 2>&1 &)")
                                recording = true
                                (ctx as? android.app.Activity)?.moveTaskToBack(true)
                            }
                        }
                    }
                }
                SettingRow(Icons.Rounded.Lock, IOS.Indigo, "Lock screen now", "Turns the screen off like the power button") {
                    GlassButton("Lock", filled = false, enabled = ready) { runCmd("input keyevent 223") }
                }
                SettingRow(Icons.Rounded.Speed, IOS.Green, "Refresh rate on screen", "Shows the live Hz in the corner (developer overlay)") {
                    IosSwitch(refreshOverlay, { on ->
                        refreshOverlay = on
                        runCmd("service call SurfaceFlinger 1034 i32 ${if (on) 1 else 0}")
                    }, enabled = ready)
                }
                Spacer(Modifier.height(6.dp))
                Text("Screen timeout", color = g.subtext, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                com.baryal.invention.ui.components.Segmented(timeouts.map { it.second }, timeout.coerceAtLeast(0), { i ->
                    if (!ready) return@Segmented
                    timeout = i
                    runCmd("settings put system screen_off_timeout ${timeouts[i].first}", "Screen timeout: ${timeouts[i].second}")
                })
            }
        }

        item {
            var phys by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            LaunchedEffect(ready) {
                if (ready) {
                    val out = Shell.exec("wm size").orEmpty()
                    Regex("Physical size: (\\d+)x(\\d+)").find(out)?.let { m -> phys = m.groupValues[1].toInt() to m.groupValues[2].toInt() }
                }
            }
            SectionLabel("Game resolution")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                SettingRow(Icons.Rounded.AspectRatio, IOS.Orange, "Render resolution", phys?.let { "Native ${it.first}×${it.second}. Lower = more FPS and less heat in games" } ?: "Connect Shizuku to change") {}
                val p = phys
                if (p != null && physicalDpi > 0) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1080, 900, 720).filter { it < p.first }.forEach { w ->
                            GlassButton("${w}p", filled = false) {
                                val scale = w.toFloat() / p.first
                                val h = (p.second * scale).roundToInt()
                                val d = (physicalDpi * scale).roundToInt()
                                confirm = Confirm(
                                    "Switch to ${w}p?",
                                    "Everything gets slightly less sharp but games run faster and cooler. Tap Native here any time to undo. If the screen looks wrong, restarting the phone does NOT undo it, so come back here.",
                                    "Switch", danger = false,
                                ) { runCmd("wm size ${w}x$h; wm density $d", "Now ${w}p") }
                            }
                        }
                        GlassButton("Native", color = IOS.Orange) { runCmd("wm size reset; wm density reset", "Back to native") }
                    }
                }
            }
        }

        item {
            SectionLabel("Debloat")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                com.baryal.invention.core.DebloatPresets.all.forEach { preset ->
                    val installed = remember(preset) {
                        preset.packages.filter { pkg -> try { ctx.packageManager.getPackageInfo(pkg, 0); true } catch (_: Exception) { false } }
                    }
                    SettingRow(Icons.Rounded.DeleteSweep, IOS.Red, preset.name, if (installed.isEmpty()) "Not on this phone" else "${preset.desc} (${installed.size} found)") {
                        if (installed.isNotEmpty()) GlassButton("Remove", filled = false, enabled = ready) {
                            confirm = Confirm(
                                "Remove ${preset.name}?",
                                "Removes ${installed.size} pre-installed package(s) for your user: ${installed.joinToString()}.\n\nYou can restore them any time in App Manager → Removed.",
                                "Remove",
                            ) { runCmd(installed.joinToString("; ") { "pm uninstall -k --user 0 $it" }, "Removed ${installed.size} package(s)") }
                        }
                    }
                }
            }
        }

        item {
            SectionLabel("Power menu")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.RestartAlt, IOS.Blue, "Restart", null) {
                    GlassButton("Restart", filled = false, enabled = ready) {
                        confirm = Confirm("Restart phone?", "Your phone restarts now. Start Shizuku again afterwards.", "Restart") { runCmd("svc power reboot") }
                    }
                }
                SettingRow(Icons.Rounded.SettingsBackupRestore, IOS.Orange, "Reboot to recovery", "For advanced users") {
                    GlassButton("Recovery", filled = false, enabled = ready) {
                        confirm = Confirm("Reboot to recovery?", "The phone restarts into recovery mode. Use the volume and power buttons there.", "Reboot") { runCmd("svc power reboot recovery") }
                    }
                }
                SettingRow(Icons.Rounded.PowerSettingsNew, IOS.Red, "Reboot to bootloader", "For advanced users") {
                    GlassButton("Bootloader", filled = false, enabled = ready) {
                        confirm = Confirm("Reboot to bootloader?", "The phone restarts into bootloader/fastboot mode. Choose Start there to boot normally.", "Reboot") { runCmd("svc power reboot bootloader") }
                    }
                }
            }
        }

        item {
            Text(
                "Toggles like force dark and layout bounds reset after a restart. Wi-Fi, Bluetooth and airplane commands depend on your Android version.",
                color = g.subtext, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
    }

    output?.let { (t, o) -> OutputDialog(t, o) { output = null } }
    confirm?.let { c -> ConfirmDialog(c) { confirm = null } }
}
