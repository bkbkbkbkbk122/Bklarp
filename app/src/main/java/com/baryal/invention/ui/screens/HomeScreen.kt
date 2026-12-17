package com.baryal.invention.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.baryal.invention.R
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.Tabs
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Shell
import com.baryal.invention.perf.DeviceStats
import com.baryal.invention.perf.FpsOverlayService
import com.baryal.invention.perf.Stats
import com.baryal.invention.security.ScanRepository
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.LargeTitle
import com.baryal.invention.ui.components.ProgressBar
import com.baryal.invention.ui.components.ScreenPadding
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.components.StatusRing
import com.baryal.invention.ui.components.timeAgo
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(onTab: (Int) -> Unit, onTool: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    LaunchedEffect(Unit) { ScanRepository.ensureLoaded() }
    val report by ScanRepository.report.collectAsState()
    val progress by ScanRepository.progress.collectAsState()
    val shell by Shell.state.collectAsState()
    val overlayOn by FpsOverlayService.running.collectAsState()
    var stats by remember { mutableStateOf(Stats()) }
    LaunchedEffect(Unit) {
        while (true) {
            stats = DeviceStats.read(ctx)
            delay(2000)
        }
    }
    val today = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date()).uppercase() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(28.dp))
            ) {
                Image(
                    painterResource(R.drawable.hero), null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))
                    )
                )
                Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                    Text(today, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    Text("Heros", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp)
                }
            }
        }

        // ---- Live users ----
        item {
            val online by com.baryal.invention.core.Presence.online.collectAsState()
            online?.let { n ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(g.fillBottom).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(IOS.Green))
                    Spacer(Modifier.width(10.dp))
                    Text(if (n == 1) "Just you using Heros right now" else "$n people using Heros right now", color = g.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // ---- Protection hero ----
        item {
            val r = report
            val p = progress
            val (color, title, sub) = when {
                p != null -> Triple(IOS.Blue, "Scanning…", p.phase + if (p.detail.isNotEmpty()) " · ${p.detail}" else "")
                r == null -> Triple(IOS.Orange, "Not scanned yet", "Run your first scan to check every app and file")
                r.threats > 0 -> Triple(IOS.Red, "${r.threats} threat${if (r.threats == 1) "" else "s"} found", "Tap to remove them now")
                r.suspicious > 0 -> Triple(IOS.Orange, "${r.suspicious} app${if (r.suspicious == 1) "" else "s"} to review", "Nothing confirmed as a virus")
                else -> Triple(IOS.Green, "You're protected", "Last scan ${timeAgo(r.time)} · ${r.appsScanned} apps · ${r.filesScanned} files")
            }
            GlassCard(Modifier.fillMaxWidth(), tint = color, onClick = { onTab(Tabs.SHIELD) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusRing(
                        color = color,
                        icon = if (r != null && r.threats + r.suspicious == 0 && p == null) Icons.Rounded.GppGood else Icons.Rounded.GppMaybe,
                        busy = p != null,
                        fraction = p?.fraction,
                    )
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, color = g.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(sub, color = g.subtext, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 3)
                        Spacer(Modifier.height(12.dp))
                        GlassButton(
                            text = if (p != null) "View scan" else "Scan now",
                            icon = Icons.Rounded.Radar,
                            color = color,
                        ) {
                            if (p == null) ScanRepository.start(ctx, includeFiles = true)
                            onTab(Tabs.SHIELD)
                        }
                    }
                }
            }
        }

        // ---- Live stats ----
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                StatTile(
                    Modifier.weight(1f), Icons.Rounded.Memory, IOS.Purple, "RAM",
                    "${"%.1f".format(stats.ramUsedMb / 1024f)} / ${"%.1f".format(stats.ramTotalMb / 1024f)} GB",
                    stats.ramUsedMb.toFloat() / stats.ramTotalMb,
                ) { onTab(Tabs.SPEED) }
                StatTile(
                    Modifier.weight(1f), Icons.Rounded.BatteryChargingFull,
                    if (stats.batteryTempC > 42) IOS.Red else IOS.Green, "Battery",
                    "${stats.batteryLevel}% · ${"%.1f".format(stats.batteryTempC)}°C",
                    stats.batteryLevel / 100f,
                ) { onTab(Tabs.SPEED) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val maxMhz = stats.cpuMhz.maxOrNull()
                StatTile(
                    Modifier.weight(1f), Icons.Rounded.MonitorHeart, IOS.Orange, "CPU",
                    if (maxMhz != null) "${"%.2f".format(maxMhz / 1000f)} GHz" else "Locked",
                    if (maxMhz != null) (maxMhz / 3200f) else 0f,
                ) { onTab(Tabs.SPEED) }
                StatTile(
                    Modifier.weight(1f), Icons.Rounded.Speed, IOS.Teal, "Display",
                    "${stats.refreshHz.toInt()} Hz",
                    stats.refreshHz / stats.maxRefreshHz.coerceAtLeast(1f),
                ) { onTab(Tabs.SPEED) }
            }
        }

        // ---- Quick actions ----
        item {
            SectionLabel("Quick actions")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.Speed, IOS.Pink, "Floating FPS meter", "Shows FPS over games") {
                    IosSwitch(checked = overlayOn, onCheckedChange = { on ->
                        if (on) {
                            if (Perms.canOverlay(ctx)) FpsOverlayService.start(ctx) else Perms.requestOverlay(ctx)
                        } else FpsOverlayService.stop(ctx)
                    })
                }
                QuickRow(Icons.Rounded.VerifiedUser, IOS.Green, "Security Checkup", "Your phone's safety score") { onTool(ToolPage.SECURITY) }
                QuickRow(Icons.Rounded.SportsEsports, IOS.Pink, "Game Booster", "Boost and launch games") { onTool(ToolPage.GAMES) }
                QuickRow(Icons.Rounded.QrCodeScanner, IOS.Blue, "QR Scanner", "Scan codes, check links") { onTool(ToolPage.QR) }
                QuickRow(Icons.Rounded.Build, IOS.Orange, "Shizuku Toolbox", "Ad blocker, app freezer, terminal & more") { onTool(ToolPage.TOOLBOX) }
                QuickRow(Icons.Rounded.TextFields, IOS.Purple, "Text & font changer", "Fancy fonts that paste anywhere") { onTool(ToolPage.TEXT) }
                QuickRow(Icons.Rounded.Code, IOS.Green, "Code editor", "Write and run code") { onTool(ToolPage.CODE) }
            }
        }

        // ---- Shizuku ----
        item {
            val (c, t) = when (shell) {
                Shell.State.READY -> IOS.Green to "Connected · pro features unlocked"
                Shell.State.NO_PERMISSION -> IOS.Orange to "Running · tap to allow access"
                Shell.State.CONNECTING -> IOS.Blue to "Connecting…"
                Shell.State.NOT_INSTALLED -> IOS.Red to "Not installed · tap to set up"
                Shell.State.NOT_RUNNING -> IOS.Orange to "Not running · start it with Wireless debugging"
            }
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp, onClick = { onTool(ToolPage.SHIZUKU) }) {
                SettingRow(Icons.Rounded.Usb, c, "Shizuku", t) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = g.subtext)
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    modifier: Modifier,
    icon: ImageVector,
    color: Color,
    label: String,
    value: String,
    fraction: Float,
    onClick: () -> Unit,
) {
    val g = LocalGlass.current
    GlassCard(modifier, contentPadding = 16.dp, onClick = onClick) {
        IconBadge(icon, color, size = 30.dp)
        Spacer(Modifier.height(10.dp))
        Text(label, color = g.subtext, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(value, color = g.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(10.dp))
        ProgressBar(fraction, color)
    }
}

@Composable
private fun QuickRow(icon: ImageVector, color: Color, title: String, subtitle: String, onClick: () -> Unit) {
    val g = LocalGlass.current
    SettingRow(icon, color, title, subtitle, onClick = onClick) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = g.subtext)
    }
}
