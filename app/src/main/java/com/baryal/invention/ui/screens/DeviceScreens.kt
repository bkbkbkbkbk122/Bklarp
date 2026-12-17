package com.baryal.invention.ui.screens

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Shell
import com.baryal.invention.ui.components.Chip
import com.baryal.invention.ui.components.Confirm
import com.baryal.invention.ui.components.ConfirmDialog
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.components.rememberResumeTick
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

fun formatBytes(b: Long): String {
    if (b < 1024) return "$b B"
    val units = listOf("KB", "MB", "GB", "TB")
    var v = b / 1024.0
    var i = 0
    while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
    return String.format(Locale.US, if (v >= 100) "%.0f %s" else "%.1f %s", v, units[i])
}

private fun uptime(ms: Long): String {
    val m = ms / 60000
    val d = m / 1440
    val h = (m % 1440) / 60
    return if (d > 0) "${d}d ${h}h ${m % 60}m" else "${h}h ${m % 60}m"
}

// =============================================================== DEVICE INFO
private data class InfoSection(val title: String, val icon: ImageVector, val color: Color, val rows: List<Pair<String, String>>)

/** Factory battery size, read from Android's power profile. */
private fun designCapacity(ctx: Context): Int = try {
    val cls = Class.forName("com.android.internal.os.PowerProfile")
    val profile = cls.getConstructor(Context::class.java).newInstance(ctx)
    (cls.getMethod("getBatteryCapacity").invoke(profile) as Double).toInt()
} catch (_: Throwable) {
    0
}

private fun collectInfo(ctx: Context): List<InfoSection> {
    val am = ctx.getSystemService(ActivityManager::class.java)
    val mi = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
    val data = StatFs(Environment.getDataDirectory().path)
    val battery = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val health = when (battery?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
        BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
        BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
        else -> "Unknown"
    }
    val cycles = battery?.getIntExtra("android.os.extra.CYCLE_COUNT", -1) ?: -1
    val volt = (battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000f
    val tech = battery?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "?"
    val bm = ctx.getSystemService(BatteryManager::class.java)
    val chargeUah = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: 0

    val dm = ctx.resources.displayMetrics
    val (w, h) = if (Build.VERSION.SDK_INT >= 30) {
        val b = ctx.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        b.width() to b.height()
    } else dm.widthPixels to dm.heightPixels
    @Suppress("DEPRECATION")
    val hz = ctx.getSystemService(WindowManager::class.java).defaultDisplay.refreshRate

    val soc = if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE
    val sensors = ctx.getSystemService(SensorManager::class.java)?.getSensorList(Sensor.TYPE_ALL)?.size ?: 0

    return listOf(
        InfoSection("Phone", Icons.Rounded.PhoneAndroid, IOS.Blue, listOf(
            "Model" to "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            "Device" to Build.DEVICE,
            "Brand" to Build.BRAND,
        )),
        InfoSection("Software", Icons.Rounded.Android, IOS.Green, listOf(
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Security patch" to Build.VERSION.SECURITY_PATCH,
            "Build" to Build.DISPLAY,
            "Kernel" to (System.getProperty("os.version") ?: "?"),
            "Uptime" to uptime(SystemClock.elapsedRealtime()),
        )),
        InfoSection("Chip & memory", Icons.Rounded.Memory, IOS.Purple, listOf(
            "Processor" to soc,
            "CPU cores" to "${Runtime.getRuntime().availableProcessors()}",
            "Architecture" to Build.SUPPORTED_ABIS.joinToString(", "),
            "RAM" to "${formatBytes(mi.totalMem - mi.availMem)} used of ${formatBytes(mi.totalMem)}",
            "Storage" to "${formatBytes(data.totalBytes - data.availableBytes)} used of ${formatBytes(data.totalBytes)}",
        )),
        InfoSection("Display", Icons.Rounded.Wallpaper, IOS.Teal, listOf(
            "Resolution" to "$w × $h",
            "Density" to "${dm.densityDpi} dpi",
            "Refresh rate" to "${hz.toInt()} Hz",
            "Sensors" to "$sensors",
        )),
        InfoSection("Battery", Icons.Rounded.BatteryStd, IOS.Orange, buildList {
            add("Health" to health)
            if (cycles >= 0) add("Charge cycles" to "$cycles")
            add("Voltage" to String.format(Locale.US, "%.2f V", volt))
            add("Technology" to tech)
            if (chargeUah > 0) add("Charge now" to "${chargeUah / 1000} mAh")
            val level = (battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) * 100 / (battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
            val design = designCapacity(ctx)
            if (chargeUah > 0 && level >= 15) {
                val est = chargeUah / 10 / level // µAh → mAh, scaled to 100%
                add("Real capacity" to "~$est mAh (estimate)")
                if (design > 0) add("Battery health" to "~${(est * 100 / design).coerceAtMost(100)}% of $design mAh")
            } else if (design > 0) add("Design capacity" to "$design mAh")
        }),
    )
}

@Composable
fun DeviceInfoScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val info by produceState<List<InfoSection>>(emptyList()) { value = withContext(Dispatchers.IO) { collectInfo(ctx) } }
    ToolScaffold("Device Info", "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}", onBack) {
        info.forEach { sec ->
            item(key = sec.title) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(sec.icon, sec.color, size = 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(sec.title, color = g.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    sec.rows.forEach { (k, v) ->
                        Row(Modifier.padding(vertical = 5.dp)) {
                            Text(k, color = g.subtext, fontSize = 14.sp, modifier = Modifier.width(120.dp))
                            Text(v, color = g.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        if (info.isNotEmpty()) {
            item {
                GlassButton("Copy all", icon = Icons.Rounded.ContentCopy, filled = false, modifier = Modifier.fillMaxWidth()) {
                    val text = info.joinToString("\n\n") { s -> s.title + "\n" + s.rows.joinToString("\n") { "${it.first}: ${it.second}" } }
                    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Device info", text))
                    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

// =============================================================== PRIVACY
private data class PrivApp(val pkg: String, val label: String, val granted: List<String>)
private data class PrivGroup(val name: String, val icon: ImageVector, val color: Color, val apps: List<PrivApp>, val settingsAction: String? = null, val revocable: Boolean = true)

private val PERM_GROUPS = listOf(
    Triple("Camera", Icons.Rounded.CameraAlt, listOf("android.permission.CAMERA")),
    Triple("Microphone", Icons.Rounded.Mic, listOf("android.permission.RECORD_AUDIO")),
    Triple("Location", Icons.Rounded.LocationOn, listOf("android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION")),
    Triple("Location all the time", Icons.Rounded.Radar, listOf("android.permission.ACCESS_BACKGROUND_LOCATION")),
    Triple("SMS", Icons.Rounded.Sms, listOf("android.permission.READ_SMS", "android.permission.RECEIVE_SMS", "android.permission.SEND_SMS")),
    Triple("Contacts", Icons.Rounded.Contacts, listOf("android.permission.READ_CONTACTS")),
    Triple("Calls & call log", Icons.Rounded.Call, listOf("android.permission.READ_CALL_LOG", "android.permission.CALL_PHONE")),
    Triple("Photos & files", Icons.Rounded.Image, listOf("android.permission.READ_EXTERNAL_STORAGE", "android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO")),
    Triple("Body sensors", Icons.Rounded.MonitorHeart, listOf("android.permission.BODY_SENSORS")),
)

@Suppress("DEPRECATION")
private fun scanPrivacy(ctx: Context, includeSystem: Boolean): List<PrivGroup> {
    val pm = ctx.packageManager
    val pkgs = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
    fun label(pi: PackageInfo) = try { pi.applicationInfo?.loadLabel(pm)?.toString() ?: pi.packageName } catch (_: Exception) { pi.packageName }
    fun isSystem(pi: PackageInfo): Boolean {
        val f = pi.applicationInfo?.flags ?: 0
        return (f and ApplicationInfo.FLAG_SYSTEM) != 0 && (f and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
    }
    val colors = listOf(IOS.Red, IOS.Orange, IOS.Blue, IOS.Indigo, IOS.Green, IOS.Teal, IOS.Purple, IOS.Pink, IOS.Yellow)
    val out = PERM_GROUPS.mapIndexed { idx, (name, icon, perms) ->
        val apps = pkgs.mapNotNull { pi ->
            if (pi.packageName == ctx.packageName || (!includeSystem && isSystem(pi))) return@mapNotNull null
            val req = pi.requestedPermissions ?: return@mapNotNull null
            val flags = pi.requestedPermissionsFlags ?: return@mapNotNull null
            val granted = req.indices.filter { i -> req[i] in perms && (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0 }.map { req[it] }
            if (granted.isEmpty()) null else PrivApp(pi.packageName, label(pi), granted)
        }.sortedBy { it.label.lowercase() }
        PrivGroup(name, icon, colors[idx % colors.size], apps)
    }.toMutableList()

    fun byPkgs(pkgSet: Collection<String>) = pkgSet.distinct().map { p ->
        val l = try { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() } catch (_: Exception) { p }
        PrivApp(p, l, emptyList())
    }.sortedBy { it.label.lowercase() }

    val acc = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        .split(':').mapNotNull { ComponentName.unflattenFromString(it)?.packageName }
    val notif = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
        .split(':').mapNotNull { ComponentName.unflattenFromString(it)?.packageName }
    val admins = ctx.getSystemService(DevicePolicyManager::class.java)?.activeAdmins.orEmpty().map { it.packageName }

    out.add(0, PrivGroup("Can control your screen (Accessibility)", Icons.Rounded.Accessibility, IOS.Red, byPkgs(acc), Settings.ACTION_ACCESSIBILITY_SETTINGS, false))
    out.add(1, PrivGroup("Reads your notifications", Icons.Rounded.Notifications, IOS.Orange, byPkgs(notif), "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS", false))
    out.add(2, PrivGroup("Device admin apps", Icons.Rounded.AdminPanelSettings, IOS.Purple, byPkgs(admins), Settings.ACTION_SECURITY_SETTINGS, false))
    return out
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val state by Shell.state.collectAsState()
    val ready = state == Shell.State.READY
    var includeSystem by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val resume = rememberResumeTick()
    var groups by remember { mutableStateOf<List<PrivGroup>?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(includeSystem, tick, resume) { groups = withContext(Dispatchers.Default) { scanPrivacy(ctx, includeSystem) } }

    ToolScaffold("Privacy Check", "See exactly which apps can spy on what", onBack) {
        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.Security, IOS.Blue, "Include system apps", "Off = only apps you installed") {
                    IosSwitch(includeSystem, { includeSystem = it })
                }
            }
        }
        val list = groups
        if (list == null) {
            item { Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = IOS.Blue) } }
        } else {
            list.forEach { grp ->
                item(key = grp.name) {
                    val expanded = open == grp.name
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp, onClick = { open = if (expanded) null else grp.name }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(grp.icon, grp.color)
                            Spacer(Modifier.width(12.dp))
                            Text(grp.name, color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Chip("${grp.apps.size}", if (grp.apps.isEmpty()) IOS.Green else grp.color)
                            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = g.subtext)
                        }
                        AnimatedVisibility(expanded) {
                            Column(Modifier.padding(top = 8.dp)) {
                                if (grp.apps.isEmpty()) Text("No apps. 👍", color = g.subtext, fontSize = 13.sp)
                                grp.apps.forEach { app ->
                                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AppIcon(app.pkg, 34.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Text(app.label, color = g.text, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                        if (grp.revocable && ready) {
                                            Text(
                                                "Revoke", color = IOS.Red, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp).clickableNoRipple {
                                                    scope.launch {
                                                        app.granted.forEach { p -> Shell.exec("pm revoke ${app.pkg} $p") }
                                                        Toast.makeText(ctx, "Revoked for ${app.label}", Toast.LENGTH_SHORT).show()
                                                        tick++
                                                    }
                                                },
                                            )
                                        }
                                        Text(
                                            "Manage", color = IOS.Blue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                                            modifier = Modifier.padding(start = 6.dp).clickableNoRipple {
                                                val intent = if (grp.settingsAction != null) Intent(grp.settingsAction)
                                                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
                                                try { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    if (ready) "Revoke removes that permission instantly using Shizuku. The app asks again next time it needs it."
                    else "Tip: connect Shizuku to revoke permissions in one tap. Without it, Manage opens the app's settings.",
                    color = g.subtext, fontSize = 12.sp, lineHeight = 16.sp,
                )
            }
        }
    }
}

@Composable
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(
        Modifier.clickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        )
    )

// =============================================================== CLEANER
private data class JunkGroup(val name: String, val desc: String, val icon: ImageVector, val color: Color, val files: List<File>, val pickEach: Boolean) {
    val size: Long get() = files.sumOf { it.length() }
}

private val STANDARD_DIRS = setOf("Alarms", "DCIM", "Documents", "Download", "Movies", "Music", "Notifications", "Pictures", "Podcasts", "Ringtones", "Android", "Recordings", "Audiobooks")

private fun scanJunk(): List<JunkGroup> {
    val root = Environment.getExternalStorageDirectory()
    val skip = listOf(File(root, "Android/data").absolutePath, File(root, "Android/obb").absolutePath)
    val big = mutableListOf<File>()
    val apks = mutableListOf<File>()
    val thumbs = mutableListOf<File>()
    val logs = mutableListOf<File>()
    val empty = mutableListOf<File>()
    root.walkTopDown().onEnter { d -> skip.none { d.absolutePath.startsWith(it) } }.onFail { _, _ -> }.forEach { f ->
        if (f.isFile) {
            val n = f.name.lowercase()
            val len = f.length()
            when {
                f.absolutePath.contains("/.thumbnails/") -> thumbs += f
                n.endsWith(".apk") || n.endsWith(".apks") || n.endsWith(".xapk") -> apks += f
                n.endsWith(".log") || n.endsWith(".tmp") || n.endsWith(".temp") -> logs += f
            }
            if (len >= 100L * 1024 * 1024) big += f
        } else if (f.isDirectory && f != root && f.parentFile?.let { it == root && f.name in STANDARD_DIRS } != true) {
            if (f.list()?.isEmpty() == true && !f.absolutePath.startsWith(File(root, "Android").absolutePath)) empty += f
        }
    }
    return listOf(
        JunkGroup("Thumbnail cache", "Preview images your gallery rebuilds by itself", Icons.Rounded.Image, IOS.Blue, thumbs, false),
        JunkGroup("Logs & temp files", "Leftover .log and .tmp files", Icons.Rounded.Description, IOS.Orange, logs, false),
        JunkGroup("Empty folders", "Folders with nothing inside", Icons.Rounded.FolderOff, IOS.Teal, empty, false),
        JunkGroup("APK installers", "App installers you probably already installed", Icons.Rounded.Android, IOS.Green, apks.sortedByDescending { it.length() }, true),
        JunkGroup("Big files (100 MB+)", "Your largest files. Check before deleting", Icons.Rounded.InsertDriveFile, IOS.Red, big.sortedByDescending { it.length() }, true),
    )
}

@Composable
fun CleanerScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val resume = rememberResumeTick()
    val hasFiles = remember(resume) { Perms.hasAllFiles(ctx) }
    val requestFiles = rememberAllFilesRequester()
    val state by Shell.state.collectAsState()
    var groups by remember { mutableStateOf<List<JunkGroup>?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    fun scan() {
        scanning = true
        scope.launch {
            groups = withContext(Dispatchers.IO) { scanJunk() }
            scanning = false
        }
    }
    fun delete(files: List<File>) {
        scope.launch {
            var freed = 0L
            var count = 0
            withContext(Dispatchers.IO) {
                files.forEach { f ->
                    val len = if (f.isFile) f.length() else 0L
                    if (try { f.delete() } catch (_: Exception) { false }) { freed += len; count++ }
                }
            }
            Toast.makeText(ctx, "Deleted $count item(s), freed ${formatBytes(freed)}", Toast.LENGTH_SHORT).show()
            scan()
        }
    }
    LaunchedEffect(hasFiles) { if (hasFiles && groups == null) scan() }

    ToolScaffold("Storage Cleaner", null, onBack) {
        item {
            val stat = StatFs(Environment.getDataDirectory().path)
            val used = stat.totalBytes - stat.availableBytes
            GlassCard(Modifier.fillMaxWidth(), tint = IOS.Green) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Storage, IOS.Green, size = 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${formatBytes(stat.availableBytes)} free", color = g.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("${formatBytes(used)} used of ${formatBytes(stat.totalBytes)}", color = g.subtext, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                com.baryal.invention.ui.components.ProgressBar(used.toFloat() / stat.totalBytes, IOS.Green)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(if (scanning) "Scanning…" else "Scan", icon = Icons.Rounded.Radar, color = IOS.Green, enabled = hasFiles && !scanning) { scan() }
                    GlassButton("App caches", icon = Icons.Rounded.CleaningServices, filled = false, enabled = state == Shell.State.READY) {
                        scope.launch {
                            val before = StatFs(Environment.getDataDirectory().path).availableBytes
                            Shell.exec("pm trim-caches 999G")
                            val after = StatFs(Environment.getDataDirectory().path).availableBytes
                            Toast.makeText(ctx, "Freed ${formatBytes((after - before).coerceAtLeast(0))} of app cache", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
        if (!hasFiles) {
            item {
                GlassCard(Modifier.fillMaxWidth(), tint = IOS.Orange, contentPadding = 14.dp) {
                    SettingRow(Icons.Rounded.Folder, IOS.Orange, "Allow file access", "Needed to find junk files") {}
                    Spacer(Modifier.height(8.dp))
                    GlassButton("Allow", color = IOS.Orange, modifier = Modifier.fillMaxWidth()) { requestFiles() }
                }
            }
        }
        if (scanning) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = IOS.Green) } }
        }
        groups?.takeIf { !scanning }?.forEach { grp ->
            item(key = grp.name) {
                val expanded = open == grp.name
                GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp, onClick = { open = if (expanded) null else grp.name }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(grp.icon, grp.color)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(grp.name, color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text("${grp.files.size} · ${formatBytes(grp.size)}", color = g.subtext, fontSize = 12.sp)
                        }
                        if (grp.files.isNotEmpty()) {
                            GlassButton(if (grp.pickEach) "Delete all" else "Clean", color = if (grp.pickEach) IOS.Red else grp.color, filled = !grp.pickEach) {
                                confirm = Confirm(
                                    "Delete ${grp.files.size} item(s)?",
                                    "${grp.name}: ${formatBytes(grp.size)}. Deleted files can't be recovered.",
                                    "Delete",
                                ) { delete(grp.files) }
                            }
                        }
                    }
                    AnimatedVisibility(expanded && grp.files.isNotEmpty()) {
                        Column(Modifier.padding(top = 8.dp)) {
                            Text(grp.desc, color = g.subtext, fontSize = 12.sp)
                            grp.files.take(60).forEach { f ->
                                Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(f.name, color = g.text, fontSize = 13.sp, maxLines = 1)
                                        Text(f.parent ?: "", color = g.subtext, fontSize = 10.sp, maxLines = 1)
                                    }
                                    Text(if (f.isFile) formatBytes(f.length()) else "", color = g.subtext, fontSize = 12.sp)
                                    if (grp.pickEach) {
                                        Icon(
                                            Icons.Rounded.Delete, "Delete", tint = IOS.Red,
                                            modifier = Modifier.padding(start = 10.dp).clickableNoRipple {
                                                confirm = Confirm("Delete ${f.name}?", "${formatBytes(f.length())}. This can't be undone.", "Delete") { delete(listOf(f)) }
                                            },
                                        )
                                    }
                                }
                            }
                            if (grp.files.size > 60) Text("…and ${grp.files.size - 60} more", color = g.subtext, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
    confirm?.let { c -> ConfirmDialog(c) { confirm = null } }
}
