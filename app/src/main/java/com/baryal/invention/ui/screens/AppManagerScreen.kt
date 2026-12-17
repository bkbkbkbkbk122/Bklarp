package com.baryal.invention.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Launch
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Whatshot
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Shell
import com.baryal.invention.core.ShellCmd
import com.baryal.invention.ui.components.Chip
import com.baryal.invention.ui.components.Confirm
import com.baryal.invention.ui.components.ConfirmDialog
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.OutputDialog
import com.baryal.invention.ui.components.Segmented
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class AppEntry(
    val pkg: String,
    val label: String,
    val system: Boolean,
    val enabled: Boolean,
    val installed: Boolean,
    val sourceDir: String?,
)

@Suppress("DEPRECATION")
suspend fun loadApps(ctx: Context): List<AppEntry> = withContext(Dispatchers.IO) {
    val pm = ctx.packageManager
    pm.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES).map { ai ->
        AppEntry(
            pkg = ai.packageName,
            label = try { ai.loadLabel(pm).toString() } catch (_: Exception) { ai.packageName },
            system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            enabled = ai.enabled,
            installed = (ai.flags and ApplicationInfo.FLAG_INSTALLED) != 0,
            sourceDir = ai.sourceDir,
        )
    }.sortedBy { it.label.lowercase() }
}

@Composable
fun AppIcon(pkg: String, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            try {
                ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
            } catch (_: Throwable) {
                null
            }
        }
    }
    val b = bmp
    if (b != null) {
        Image(b, null, Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)))
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(IOS.Green.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Android, null, tint = IOS.Green) }
    }
}

@Composable
fun AppManagerScreen(onBack: () -> Unit, onInspect: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val state by Shell.state.collectAsState()
    val ready = state == Shell.State.READY
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var filter by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<AppEntry?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadTick) { apps = loadApps(ctx) }

    val shown = remember(apps, filter, query) {
        apps.orEmpty().filter { a ->
            val f = when (filter) {
                0 -> a.installed && !a.system
                1 -> a.installed && a.system
                2 -> a.installed && !a.enabled
                else -> !a.installed
            }
            f && (query.isBlank() || a.label.contains(query, true) || a.pkg.contains(query, true))
        }
    }

    ToolScaffold("App Manager", if (ready) "${shown.size} apps" else "Shizuku needed for most actions", onBack, backLabel = "Toolbox") {
        item {
            Segmented(listOf("Apps", "System", "Frozen", "Removed"), filter, { filter = it })
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(g.chip)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = g.subtext)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search apps", color = g.subtext, fontSize = 15.sp)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = g.text, fontSize = 15.sp),
                        cursorBrush = SolidColor(IOS.Blue),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (apps == null) {
            item {
                Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = IOS.Blue) }
            }
        } else if (shown.isEmpty()) {
            item {
                Text(
                    when (filter) {
                        2 -> "No frozen apps. Freeze an app to stop it running without uninstalling it."
                        3 -> "No removed apps. System apps you remove show up here so you can restore them."
                        else -> "No apps match."
                    },
                    color = g.subtext, fontSize = 14.sp, modifier = Modifier.padding(8.dp),
                )
            }
        }
        items(shown, key = { it.pkg }) { a ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(g.fillBottom)
                    .clickable { selected = a }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(a.pkg)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.label, color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                    Text(a.pkg, color = g.subtext, fontSize = 11.sp, maxLines = 1)
                }
                when {
                    !a.installed -> Chip("Removed", IOS.Red)
                    !a.enabled -> Chip("Frozen", IOS.Teal)
                }
            }
        }
    }

    selected?.let { a ->
        AppActionsDialog(a, ready, onDismiss = { selected = null }, onChanged = { reloadTick++ }, onInspect = { selected = null; onInspect(a.pkg) })
    }
}

private data class AppAction(val label: String, val icon: ImageVector, val color: Color, val needsShell: Boolean = true, val run: () -> Unit)

@Composable
private fun AppActionsDialog(a: AppEntry, ready: Boolean, onDismiss: () -> Unit, onChanged: () -> Unit, onInspect: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var output by remember { mutableStateOf<Pair<String, String>?>(null) }
    val bgBlocked by produceState(false, a.pkg, ready) {
        if (ready) value = Shell.exec("cmd appops get ${a.pkg} RUN_ANY_IN_BACKGROUND")?.contains("ignore") == true
    }
    val protected = a.pkg in ShellCmd.PROTECTED

    fun shell(cmd: String, done: String, refresh: Boolean = true) {
        if (!ready) {
            Toast.makeText(ctx, "Connect Shizuku first (Tools → Shizuku)", Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        scope.launch {
            val out = Shell.exec(cmd)
            busy = false
            if (out == null || ShellCmd.looksFailed(out)) output = "Didn't work" to (out ?: "No response")
            else {
                Toast.makeText(ctx, done, Toast.LENGTH_SHORT).show()
                if (refresh) {
                    onChanged()
                    onDismiss()
                }
            }
        }
    }

    val actions = buildList {
        if (a.installed && a.enabled) {
            ctx.packageManager.getLaunchIntentForPackage(a.pkg)?.let { intent ->
                add(AppAction("Open", Icons.Rounded.Launch, IOS.Blue, needsShell = false) { ctx.startActivity(intent); onDismiss() })
            }
        }
        if (a.installed) add(AppAction("Inspect deeply", Icons.Rounded.Search, IOS.Purple, needsShell = false) { onInspect() })
        add(AppAction("App info", Icons.Rounded.Info, IOS.Indigo, needsShell = false) {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        if (a.installed) {
            add(AppAction("Force stop", Icons.Rounded.StopCircle, IOS.Orange) { shell("am force-stop ${a.pkg}", "Stopped", refresh = false) })
            if (!protected) {
                if (a.enabled) add(AppAction("Freeze (disable)", Icons.Rounded.AcUnit, IOS.Teal) { shell("pm disable-user --user 0 ${a.pkg}", "Frozen") })
                else add(AppAction("Unfreeze", Icons.Rounded.Whatshot, IOS.Orange) { shell("pm enable ${a.pkg}", "Unfrozen") })
            }
            if (bgBlocked) add(AppAction("Allow background", Icons.Rounded.LockOpen, IOS.Green) { shell("cmd appops set ${a.pkg} RUN_ANY_IN_BACKGROUND allow", "Background allowed", refresh = false); onDismiss() })
            else add(AppAction("Block background (save battery)", Icons.Rounded.Block, IOS.Red) { shell("cmd appops set ${a.pkg} RUN_ANY_IN_BACKGROUND ignore", "Can't run in background now", refresh = false); onDismiss() })
            add(AppAction("Optimize for speed", Icons.Rounded.Bolt, IOS.Purple) {
                Toast.makeText(ctx, "Optimizing… this can take a minute", Toast.LENGTH_SHORT).show()
                shell("cmd package compile -m speed -f ${a.pkg}", "Optimized", refresh = false)
            })
            if (Build.VERSION.SDK_INT >= 33) {
                add(AppAction("Game mode: performance", Icons.Rounded.SportsEsports, IOS.Pink) { shell("cmd game mode performance ${a.pkg}", "Performance mode set", refresh = false) })
            }
            add(AppAction("Never kill in background (battery whitelist)", Icons.Rounded.BatteryChargingFull, IOS.Green) {
                shell("dumpsys deviceidle whitelist +${a.pkg}", "Android won't put this app to sleep now", refresh = false)
            })
            add(AppAction("Allow battery saving again", Icons.Rounded.BatterySaver, IOS.Orange) {
                shell("dumpsys deviceidle whitelist -${a.pkg}", "Back to normal battery rules", refresh = false)
            })
            if (Build.VERSION.SDK_INT >= 33) {
                add(AppAction("Turn off notifications", Icons.Rounded.NotificationsOff, IOS.Red) {
                    shell("pm revoke ${a.pkg} android.permission.POST_NOTIFICATIONS", "Notifications off", refresh = false)
                })
            }
            add(AppAction("Grant every permission it asks for", Icons.Rounded.VerifiedUser, IOS.Indigo) {
                @Suppress("DEPRECATION")
                val perms = try { ctx.packageManager.getPackageInfo(a.pkg, PackageManager.GET_PERMISSIONS).requestedPermissions?.toList().orEmpty() } catch (_: Exception) { emptyList() }
                val runtime = perms.filter { p ->
                    try { (ctx.packageManager.getPermissionInfo(p, 0).protectionLevel and android.content.pm.PermissionInfo.PROTECTION_MASK_BASE) == android.content.pm.PermissionInfo.PROTECTION_DANGEROUS } catch (_: Exception) { false }
                }
                if (runtime.isEmpty()) Toast.makeText(ctx, "It doesn't ask for any", Toast.LENGTH_SHORT).show()
                else shell(runtime.joinToString("; ") { "pm grant ${a.pkg} $it 2>/dev/null" } + "; echo done", "Granted ${runtime.size} permission(s)", refresh = false)
            })
            add(AppAction("Grant WRITE_SECURE_SETTINGS", Icons.Rounded.LockOpen, IOS.Blue) {
                shell("pm grant ${a.pkg} android.permission.WRITE_SECURE_SETTINGS", "Granted", refresh = false)
            })
            a.sourceDir?.let { src ->
                add(AppAction("Save APK to Downloads", Icons.Rounded.Download, IOS.Green, needsShell = false) {
                    scope.launch {
                        val name = a.label.replace(Regex("[^A-Za-z0-9 _.-]"), "").ifBlank { a.pkg } + ".apk"
                        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "HerosAPKs")
                        val dest = File(dir, name)
                        val ok = withContext(Dispatchers.IO) {
                            if (Perms.hasAllFiles(ctx)) {
                                try { dir.mkdirs(); File(src).copyTo(dest, overwrite = true); true } catch (_: Exception) { false }
                            } else {
                                val out = Shell.exec("mkdir -p ${ShellCmd.q(dir.absolutePath)} && cp ${ShellCmd.q(src)} ${ShellCmd.q(dest.absolutePath)} && echo OK")
                                out?.contains("OK") == true
                            }
                        }
                        Toast.makeText(ctx, if (ok) "Saved to Download/HerosAPKs" else "Allow file access or connect Shizuku", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            if (!protected) {
                add(AppAction("Clear all data", Icons.Rounded.DeleteSweep, IOS.Red) {
                    confirm = Confirm("Clear all data for ${a.label}?", "This deletes its logins, settings and files. It can't be undone.", "Clear data") {
                        shell("pm clear ${a.pkg}", "Data cleared", refresh = false)
                    }
                })
                if (a.system) {
                    add(AppAction("Remove (debloat)", Icons.Rounded.DeleteForever, IOS.Red) {
                        confirm = Confirm(
                            "Remove ${a.label}?",
                            "This removes the system app for your user. Removing the wrong system app can break features. You can bring it back any time from the Removed tab.",
                            "Remove",
                        ) { shell("pm uninstall -k --user 0 ${a.pkg}", "Removed. Restore it from the Removed tab") }
                    })
                } else {
                    add(AppAction("Uninstall", Icons.Rounded.DeleteForever, IOS.Red, needsShell = false) {
                        ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        onDismiss()
                    })
                }
            }
        } else {
            add(AppAction("Restore app", Icons.Rounded.Restore, IOS.Green) { shell("cmd package install-existing ${a.pkg}", "Restored") })
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(if (g.dark) Color(0xFF1A1A26) else Color(0xFFF7F8FC))
                .border(1.dp, g.strokeHi.copy(alpha = 0.4f), RoundedCornerShape(28.dp))
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a.pkg, 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.label, color = g.text, fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 1)
                    Text(a.pkg, color = g.subtext, fontSize = 12.sp, maxLines = 1)
                }
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = IOS.Blue, strokeWidth = 2.dp)
            }
            if (protected) {
                Spacer(Modifier.height(8.dp))
                Text("Core system app: freezing or removing it is blocked so your phone can't break.", color = IOS.Orange, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                actions.forEach { act ->
                    val disabled = act.needsShell && !ready
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !busy) { act.run() }
                            .padding(vertical = 11.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(act.icon, null, tint = if (disabled) g.subtext else act.color, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(act.label, color = if (disabled) g.subtext else g.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        if (disabled) Text("Shizuku", color = g.subtext, fontSize = 11.sp)
                    }
                }
            }
        }
    }

    confirm?.let { c -> ConfirmDialog(c) { confirm = null } }
    output?.let { (t, o) -> OutputDialog(t, o) { output = null } }
}
