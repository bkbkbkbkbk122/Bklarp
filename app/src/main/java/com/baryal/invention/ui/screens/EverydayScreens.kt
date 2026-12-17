package com.baryal.invention.ui.screens

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.Inbox
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import com.baryal.invention.core.Shell
import com.baryal.invention.perf.FpsOverlayService
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.ProgressBar
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.Segmented
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.components.rememberResumeTick
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

// =============================================================== GAME BOOSTER
private data class Game(val pkg: String, val label: String)

@Suppress("DEPRECATION")
private fun loadGames(ctx: Context, all: Boolean): List<Game> {
    val pm = ctx.packageManager
    return pm.getInstalledApplications(0).filter { ai ->
        val launchable = pm.getLaunchIntentForPackage(ai.packageName) != null
        val game = (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0 || ai.category == ApplicationInfo.CATEGORY_GAME
        launchable && ai.enabled && ai.packageName != ctx.packageName && (game || (all && (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0))
    }.map { Game(it.packageName, it.loadLabel(pm).toString()) }.sortedBy { it.label.lowercase() }
}

@Composable
fun GameBoosterScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val state by Shell.state.collectAsState()
    val ready = state == Shell.State.READY
    var showAll by remember { mutableStateOf(false) }
    val games by produceState<List<Game>?>(null, showAll) { value = withContext(Dispatchers.IO) { loadGames(ctx, showAll) } }
    val clear by Prefs.gameClear.flow.collectAsState()
    val dnd by Prefs.gameDnd.flow.collectAsState()
    val hz by Prefs.gameHz.flow.collectAsState()
    val overlay by Prefs.gameOverlay.flow.collectAsState()
    val perf by Prefs.gamePerf.flow.collectAsState()
    var launching by remember { mutableStateOf<String?>(null) }

    fun launch(game: Game) {
        launching = game.pkg
        scope.launch {
            if (clear) {
                val r = com.baryal.invention.core.Booster.boost(ctx, exclude = game.pkg)
                Toast.makeText(ctx, com.baryal.invention.core.Booster.message(r), Toast.LENGTH_SHORT).show()
            }
            if (ready) {
                if (dnd) Shell.exec("cmd notification set_dnd priority")
                if (hz) {
                    @Suppress("DEPRECATION")
                    val max = (ctx.getSystemService(android.view.WindowManager::class.java).defaultDisplay.supportedModes.maxOfOrNull { it.refreshRate } ?: 60f)
                    Shell.exec("settings put system peak_refresh_rate $max; settings put system min_refresh_rate $max")
                }
                if (perf && Build.VERSION.SDK_INT >= 33) Shell.exec("cmd game mode performance ${game.pkg}")
            }
            if (overlay && Perms.canOverlay(ctx) && !FpsOverlayService.running.value) FpsOverlayService.start(ctx)
            ctx.packageManager.getLaunchIntentForPackage(game.pkg)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            launching = null
        }
    }

    ToolScaffold("Game Booster", "Boost, then play", onBack) {
        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.CleaningServices, IOS.Green, "Clear background apps", if (ready) "Frees RAM" else "Basic mode without Shizuku") { IosSwitch(clear, { Prefs.gameClear.value = it }) }
                SettingRow(Icons.Rounded.Visibility, IOS.Teal, "Max refresh rate", if (ready) "Smoothest screen" else "Needs Shizuku") { IosSwitch(hz, { Prefs.gameHz.value = it }, enabled = ready) }
                if (Build.VERSION.SDK_INT >= 33) SettingRow(Icons.Rounded.Bolt, IOS.Orange, "Game performance mode", if (ready) "Asks Android for full speed" else "Needs Shizuku") { IosSwitch(perf, { Prefs.gamePerf.value = it }, enabled = ready) }
                SettingRow(Icons.Rounded.DoNotDisturbOn, IOS.Indigo, "Do Not Disturb", if (ready) "No notifications while you play" else "Needs Shizuku") { IosSwitch(dnd, { Prefs.gameDnd.value = it }, enabled = ready) }
                SettingRow(Icons.Rounded.PictureInPicture, IOS.Pink, "FPS meter", "Floating FPS while you play") {
                    IosSwitch(overlay, { on -> Prefs.gameOverlay.value = on; if (on && !Perms.canOverlay(ctx)) Perms.requestOverlay(ctx) })
                }
                Spacer(Modifier.height(8.dp))
                GlassButton("End game session", icon = Icons.Rounded.Stop, filled = false, modifier = Modifier.fillMaxWidth()) {
                    scope.launch {
                        if (ready) {
                            Shell.exec("cmd notification set_dnd off; settings delete system min_refresh_rate")
                        }
                        FpsOverlayService.stop(ctx)
                        Toast.makeText(ctx, "Back to normal", Toast.LENGTH_SHORT).show()
                    }
                }
                if (!ready) {
                    Text(
                        "Set up Shizuku to unlock the full boost.", color = IOS.Blue, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp).clickable { onPage(ToolPage.SHIZUKU) },
                    )
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionLabel(if (showAll) "All apps" else "Your games") }
                Text(if (showAll) "Games only" else "Show all apps", color = IOS.Blue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { showAll = !showAll })
            }
        }
        val list = games
        if (list == null) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = IOS.Pink) } }
        } else if (list.isEmpty()) {
            item { Text("No games found. Tap \"Show all apps\" to boost any app.", color = g.subtext, fontSize = 14.sp, modifier = Modifier.padding(8.dp)) }
        }
        items(list.orEmpty(), key = { it.pkg }) { game ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(g.fillBottom).clickable { launch(game) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(game.pkg, 46.dp)
                Spacer(Modifier.width(12.dp))
                Text(game.label, color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1)
                if (launching == game.pkg) CircularProgressIndicator(Modifier.size(22.dp), color = IOS.Pink, strokeWidth = 2.dp)
                else Row(
                    Modifier.clip(RoundedCornerShape(50)).background(IOS.Pink).padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(Icons.Rounded.SportsEsports, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}

// =============================================================== SCREEN TIME
private data class Usage(val pkg: String, val label: String, val ms: Long)

@Suppress("DEPRECATION")
private fun hasUsageAccess(ctx: Context): Boolean {
    val aom = ctx.getSystemService(AppOpsManager::class.java) ?: return false
    val mode = if (Build.VERSION.SDK_INT >= 29) aom.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
    else aom.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
    return mode == AppOpsManager.MODE_ALLOWED
}

private fun usageSince(ctx: Context, start: Long): List<Usage> {
    val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
    val now = System.currentTimeMillis()
    val events = usm.queryEvents(start, now)
    val open = HashMap<String, Long>()
    val total = HashMap<String, Long>()
    val e = UsageEvents.Event()
    while (events.hasNextEvent()) {
        events.getNextEvent(e)
        when (e.eventType) {
            1 -> open[e.packageName] = e.timeStamp // resumed
            2, 23 -> open.remove(e.packageName)?.let { s -> total[e.packageName] = (total[e.packageName] ?: 0) + (e.timeStamp - s) } // paused / stopped
        }
    }
    open.forEach { (p, s) -> total[p] = (total[p] ?: 0) + (now - s) }
    val pm = ctx.packageManager
    val launcher = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
    return total.filter { it.value >= 60_000 && it.key != launcher }.map { (p, ms) ->
        val label = try { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() } catch (_: Exception) { p }
        Usage(p, label, ms)
    }.sortedByDescending { it.ms }
}

private fun fmtDuration(ms: Long): String {
    val m = ms / 60_000
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

@Composable
fun ScreenTimeScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val resume = rememberResumeTick()
    val state by Shell.state.collectAsState()
    val allowed = remember(resume) { hasUsageAccess(ctx) }
    var range by remember { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    val data by produceState<List<Usage>?>(null, allowed, range, refresh) {
        value = if (!allowed) emptyList() else withContext(Dispatchers.IO) {
            val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            if (range == 1) cal.add(Calendar.DAY_OF_YEAR, -6)
            usageSince(ctx, cal.timeInMillis)
        }
    }

    ToolScaffold("Screen Time", "Where your time goes", onBack) {
        if (!allowed) {
            item {
                GlassCard(Modifier.fillMaxWidth(), tint = IOS.Indigo) {
                    SettingRow(Icons.Rounded.HourglassBottom, IOS.Indigo, "Allow usage access", "Android needs your OK so the app can see how long you use each app. This stays on your phone.") {}
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("Open settings", color = IOS.Indigo) { Perms.openSettings(ctx, Settings.ACTION_USAGE_ACCESS_SETTINGS) }
                        if (state == Shell.State.READY) GlassButton("One tap (Shizuku)", filled = false) {
                            scope.launch { Shell.exec("appops set ${ctx.packageName} GET_USAGE_STATS allow"); refresh++ }
                        }
                    }
                }
            }
            return@ToolScaffold
        }
        item { Segmented(listOf("Today", "Last 7 days"), range, { range = it }) }
        val list = data
        if (list == null) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = IOS.Indigo) } }
        } else {
            val total = list.sumOf { it.ms }
            item {
                GlassCard(Modifier.fillMaxWidth(), tint = IOS.Indigo) {
                    Text(fmtDuration(if (range == 1) total / 7 else total), color = g.text, fontSize = 44.sp, fontWeight = FontWeight.Black)
                    Text(if (range == 1) "daily average · ${fmtDuration(total)} this week" else "on your phone today", color = g.subtext, fontSize = 14.sp)
                }
            }
            if (list.isEmpty()) item { Text("No app use recorded yet.", color = g.subtext, modifier = Modifier.padding(8.dp)) }
            val top = list.firstOrNull()?.ms ?: 1L
            items(list.take(40), key = { it.pkg }) { u ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(u.pkg, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(u.label, color = g.text, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
                            Text(fmtDuration(u.ms), color = g.subtext, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(5.dp))
                        ProgressBar(u.ms.toFloat() / top, IOS.Indigo)
                    }
                }
            }
        }
    }
}

// =============================================================== QR
private fun makeQr(text: String, size: Int = 720): Bitmap {
    val hints = mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8")
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
    val px = IntArray(size * size) { i -> if (m[i % size, i / size]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

private fun saveToPictures(ctx: Context, bmp: Bitmap): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "QR_${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Heros")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } == true
}

@Composable
fun QrScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    var scanned by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    val qr = remember(text) { if (text.isBlank()) null else try { makeQr(text) } catch (_: Exception) { null } }

    fun copy(t: String) {
        ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("qr", t))
        Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
    }

    ToolScaffold("QR Codes", "Scan or create", onBack) {
        item {
            GlassCard(Modifier.fillMaxWidth(), tint = IOS.Blue) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.QrCodeScanner, IOS.Blue, size = 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Scan a code", color = g.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("QR codes and barcodes", color = g.subtext, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                GlassButton("Scan", icon = Icons.Rounded.QrCodeScanner, modifier = Modifier.fillMaxWidth()) {
                    try {
                        GmsBarcodeScanning.getClient(ctx).startScan()
                            .addOnSuccessListener { b -> scanned = b.rawValue ?: b.displayValue }
                            .addOnFailureListener { e -> Toast.makeText(ctx, "Scanner unavailable: ${e.message}", Toast.LENGTH_LONG).show() }
                    } catch (e: Exception) {
                        Toast.makeText(ctx, "Scanner needs Google Play services", Toast.LENGTH_LONG).show()
                    }
                }
                scanned?.let { s ->
                    Spacer(Modifier.height(12.dp))
                    Text("Result", color = g.subtext, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(s, color = g.text, fontSize = 15.sp, modifier = Modifier.padding(vertical = 4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("Copy", icon = Icons.Rounded.ContentCopy, filled = false) { copy(s) }
                        if (s.startsWith("http", true) || s.contains("://")) {
                            GlassButton("Check link", icon = Icons.Rounded.Link, color = IOS.Orange) {
                                Inbox.sharedLink.value = s
                                onPage(ToolPage.LINK)
                            }
                        }
                    }
                }
            }
        }
        item {
            SectionLabel("Make a QR code")
            GlassCard(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(g.chip).padding(12.dp)) {
                    if (text.isEmpty()) Text("Link, text, Wi-Fi password…", color = g.subtext, fontSize = 15.sp)
                    BasicTextField(
                        value = text, onValueChange = { text = it },
                        textStyle = TextStyle(color = g.text, fontSize = 15.sp), cursorBrush = SolidColor(IOS.Blue),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                qr?.let { bmp ->
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Image(
                            bmp.asImageBitmap(), "QR code",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxWidth(0.75f).aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(10.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    GlassButton("Save to Photos", icon = Icons.Rounded.Save, filled = false) {
                        Toast.makeText(ctx, if (saveToPictures(ctx, bmp)) "Saved to Pictures/Heros" else "Couldn't save on this Android version", Toast.LENGTH_SHORT).show()
                    }
                }
                if (qr == null) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.QrCode, IOS.Purple, size = 28.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Type above and your code appears here", color = g.subtext, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Suppress("unused")
private fun keepUri(u: Uri) = u
