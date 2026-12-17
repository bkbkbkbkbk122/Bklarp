package com.baryal.invention.ui.screens

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Dangerous
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.Inbox
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import com.baryal.invention.core.Shell
import com.baryal.invention.security.LinkAnalyzer
import com.baryal.invention.security.ScanRepository
import com.baryal.invention.security.Scanner
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.StatusRing
import com.baryal.invention.ui.components.rememberResumeTick
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// =============================================================== SECURITY CHECKUP
private enum class Status { GOOD, WARN, BAD, INFO }
private data class Check(val title: String, val detail: String, val status: Status, val fixLabel: String? = null, val fix: (() -> Unit)? = null)

private fun open(ctx: Context, action: String) {
    try { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {
        try { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
}

@Suppress("DEPRECATION")
private suspend fun runChecks(ctx: Context, goScan: () -> Unit, goLink: () -> Unit, goPrivacy: () -> Unit): List<Check> = withContext(Dispatchers.Default) {
    val out = mutableListOf<Check>()
    val km = ctx.getSystemService(KeyguardManager::class.java)
    out += if (km?.isDeviceSecure == true) Check("Screen lock", "PIN, pattern, password or biometrics is set", Status.GOOD)
    else Check("Screen lock", "Anyone who picks up your phone can open it", Status.BAD, "Set lock") { open(ctx, Settings.ACTION_SECURITY_SETTINGS) }

    val patch = try { LocalDate.parse(Build.VERSION.SECURITY_PATCH) } catch (_: Exception) { null }
    if (patch != null) {
        val days = ChronoUnit.DAYS.between(patch, LocalDate.now())
        val st = when { days <= 90 -> Status.GOOD; days <= 240 -> Status.WARN; else -> Status.BAD }
        out += Check("Security update", "Patch from ${Build.VERSION.SECURITY_PATCH} ($days days old)", st, if (st != Status.GOOD) "Check for updates" else null) {
            open(ctx, "android.settings.SYSTEM_UPDATE_SETTINGS")
        }
    }

    val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
    val enc = dpm?.storageEncryptionStatus
    out += if (enc == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE || enc == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER)
        Check("Storage encryption", "Your data is encrypted", Status.GOOD)
    else Check("Storage encryption", "Storage isn't reported as encrypted", Status.WARN)

    out += if (Build.VERSION.SDK_INT >= 33) Check("Android version", "Android ${Build.VERSION.RELEASE} still gets security features", Status.GOOD)
    else Check("Android version", "Android ${Build.VERSION.RELEASE} is old and may miss protections", Status.WARN)

    val report = ScanRepository.report.value
    out += when {
        report == null -> Check("Virus scan", "You haven't run a scan yet", Status.BAD, "Scan now", goScan)
        report.threats > 0 -> Check("Virus scan", "${report.threats} threat(s) found. Remove them", Status.BAD, "Review", goScan)
        System.currentTimeMillis() - report.time > 7L * 86_400_000 -> Check("Virus scan", "Last scan over a week ago", Status.WARN, "Scan now", goScan)
        else -> Check("Virus scan", "No threats in your last scan", Status.GOOD)
    }
    out += if (Prefs.installGuard.value) Check("Install Guard", "New apps and downloads are checked automatically", Status.GOOD)
    else Check("Install Guard", "New apps aren't checked automatically", Status.WARN, "Turn on") { Prefs.installGuard.value = true }

    val pm = ctx.packageManager
    val user = pm.getInstalledApplications(0).filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != ctx.packageName }
    val sideloaded = user.count { !Scanner.isFromStore(pm, it.packageName) }
    out += if (sideloaded == 0) Check("App sources", "All your apps came from an app store", Status.GOOD)
    else Check("App sources", "$sideloaded app(s) installed from outside an app store. Make sure you trust them", Status.INFO, "See apps", goPrivacy)

    val acc = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        .split(':').mapNotNull { ComponentName.unflattenFromString(it)?.packageName }.distinct()
    val riskyAcc = acc.filter { !Scanner.isFromStore(pm, it) && it != ctx.packageName }
    out += when {
        riskyAcc.isNotEmpty() -> Check("Screen control", "${riskyAcc.size} non-store app(s) can read and control your screen", Status.BAD, "Review") { open(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        acc.isNotEmpty() -> Check("Screen control", "${acc.size} app(s) can control your screen (from app stores)", Status.INFO, "Review") { open(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        else -> Check("Screen control", "No apps can control your screen", Status.GOOD)
    }
    val admins = dpm?.activeAdmins.orEmpty()
    out += if (admins.isEmpty()) Check("Device admin apps", "None", Status.GOOD)
    else Check("Device admin apps", "${admins.size} app(s) have admin rights (hard to uninstall)", Status.INFO, "Review") { open(ctx, Settings.ACTION_SECURITY_SETTINGS) }

    val dev = Settings.Global.getInt(ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    val adb = Settings.Global.getInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
    out += when {
        adb -> Check("USB / wireless debugging", "On. Needed for Shizuku, but turn it off when you don't need it", Status.WARN, "Settings") { open(ctx, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }
        dev -> Check("Developer options", "On (debugging is off, so that's fine)", Status.INFO)
        else -> Check("Developer options", "Off", Status.GOOD)
    }

    if (Shell.isReady) {
        val unknown = Shell.execBlocking("appops query-op REQUEST_INSTALL_PACKAGES allow 2>/dev/null").orEmpty()
            .lines().map { it.trim() }.filter { it.isNotEmpty() && !it.contains(' ') && it != ctx.packageName }
        out += if (unknown.isEmpty()) Check("Install unknown apps", "No apps are allowed to install other apps", Status.GOOD)
        else Check("Install unknown apps", "${unknown.size} app(s) can install other apps: ${unknown.take(3).joinToString { it.substringAfterLast('.') }}", Status.WARN, "Review") {
            open(ctx, "android.settings.MANAGE_UNKNOWN_APP_SOURCES")
        }
        val dns = Shell.execBlocking("settings get global private_dns_mode").orEmpty().trim()
        out += if (dns == "hostname") Check("Private DNS", "On: your lookups are encrypted and filtered", Status.GOOD)
        else Check("Private DNS", "Off. Turn on Safe DNS / Ad blocker in the Shizuku Toolbox", Status.INFO)
    }
    out += Check("Scam links", "Check suspicious links before opening them", Status.INFO, "Link Checker", goLink)
    out
}

@Composable
fun SecurityCheckupScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val resume = rememberResumeTick()
    var refresh by remember { mutableIntStateOf(0) }
    var checks by remember { mutableStateOf<List<Check>?>(null) }
    LaunchedEffect(resume, refresh) {
        ScanRepository.ensureLoaded()
        checks = runChecks(ctx, { ScanRepository.start(ctx, includeFiles = true) }, { onPage(ToolPage.LINK) }, { onPage(ToolPage.PRIVACY) })
    }

    ToolScaffold("Security Checkup", "How safe your phone is right now", onBack) {
        val list = checks
        item {
            val scored = list.orEmpty().filter { it.status != Status.INFO }
            val score = if (scored.isEmpty()) 0 else (scored.sumOf { c -> when (c.status) { Status.GOOD -> 100; Status.WARN -> 50; else -> 0 }.toInt() } / scored.size)
            val color = when { list == null -> IOS.Blue; score >= 85 -> IOS.Green; score >= 60 -> IOS.Orange; else -> IOS.Red }
            GlassCard(Modifier.fillMaxWidth(), tint = color) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        StatusRing(color, Icons.Rounded.GppGood, busy = list == null, fraction = if (list == null) null else score / 100f, size = 150.dp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(if (list == null) "Checking…" else "$score / 100", color = g.text, fontSize = 30.sp, fontWeight = FontWeight.Black)
                    Text(
                        when { list == null -> ""; score >= 85 -> "Great. Your phone is well protected"; score >= 60 -> "Good, but a few things need attention"; else -> "Your phone needs some fixes" },
                        color = g.subtext, fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassButton("Check again", filled = false) { checks = null; refresh++ }
                }
            }
        }
        list?.let { all ->
            val order = listOf(Status.BAD, Status.WARN, Status.INFO, Status.GOOD)
            order.forEach { st ->
                val group = all.filter { it.status == st }
                if (group.isNotEmpty()) item(key = "st_$st") {
                    SectionLabel(when (st) { Status.BAD -> "Fix now"; Status.WARN -> "Should fix"; Status.INFO -> "Good to know"; Status.GOOD -> "All good" })
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                        group.forEach { c -> CheckRow(c) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(c: Check) {
    val g = LocalGlass.current
    val (icon, color) = when (c.status) {
        Status.GOOD -> Icons.Rounded.CheckCircle to IOS.Green
        Status.WARN -> Icons.Rounded.Warning to IOS.Orange
        Status.BAD -> Icons.Rounded.Error to IOS.Red
        Status.INFO -> Icons.Rounded.GppGood to IOS.Blue
    }
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.title, color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(c.detail, color = g.subtext, fontSize = 13.sp, lineHeight = 17.sp)
        }
        if (c.fixLabel != null && c.fix != null) {
            Spacer(Modifier.width(8.dp))
            Text(c.fixLabel, color = IOS.Blue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.clickableNoRipple { c.fix.invoke() })
        }
    }
}

// =============================================================== LINK CHECKER
@Composable
fun LinkCheckerScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val shared by Inbox.sharedLink.collectAsState()
    var input by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<LinkAnalyzer.Result?>(null) }
    var chain by remember { mutableStateOf<List<String>?>(null) }
    var expanding by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun check(text: String) {
        input = text
        chain = null
        error = null
        result = LinkAnalyzer.analyze(text)
        if (result == null) error = "That doesn't look like a link"
    }
    LaunchedEffect(shared) {
        shared?.let { check(it); Inbox.sharedLink.value = null }
    }

    ToolScaffold("Link Checker", "Spot scam links before you tap them", onBack) {
        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(g.chip).padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Link, null, tint = g.subtext)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (input.isEmpty()) Text("Paste a link", color = g.subtext, fontSize = 15.sp)
                        BasicTextField(
                            value = input, onValueChange = { input = it }, singleLine = true,
                            textStyle = TextStyle(color = g.text, fontSize = 15.sp), cursorBrush = SolidColor(IOS.Blue),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton("Check", icon = Icons.Rounded.Search) { check(input) }
                    GlassButton("Paste", icon = Icons.Rounded.ContentPaste, filled = false) {
                        val clip = ctx.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
                        val t = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
                        if (t != null) check(t)
                    }
                }
                error?.let { Text(it, color = IOS.Orange, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
        result?.let { r ->
            item {
                val (color, title, icon) = when (r.level) {
                    LinkAnalyzer.Level.DANGER -> Triple(IOS.Red, "Dangerous", Icons.Rounded.Dangerous)
                    LinkAnalyzer.Level.CAUTION -> Triple(IOS.Orange, "Be careful", Icons.Rounded.Warning)
                    LinkAnalyzer.Level.SAFE -> Triple(IOS.Green, "Looks OK", Icons.Rounded.CheckCircle)
                }
                GlassCard(Modifier.fillMaxWidth(), tint = color) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(icon, color, size = 46.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = g.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text(r.host, color = g.subtext, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    (r.reasons.map { "⚠️  $it" } + r.good.map { "✓  $it" }).forEach {
                        Text(it, color = g.text, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(if (expanding) "…" else "Where does it go?", icon = Icons.Rounded.CallSplit, filled = false, enabled = !expanding) {
                            expanding = true
                            scope.launch {
                                chain = try { withContext(Dispatchers.IO) { LinkAnalyzer.expand(r.url) } } catch (e: Exception) { listOf("Couldn't reach it: ${e.message}") }
                                expanding = false
                                chain?.lastOrNull()?.let { last -> if (last != r.url && last.startsWith("http")) { val again = LinkAnalyzer.analyze(last); if (again != null && again.score > r.score) result = again } }
                            }
                        }
                        if (r.level != LinkAnalyzer.Level.DANGER) {
                            GlassButton("Open", icon = Icons.Rounded.OpenInBrowser, filled = false) { Perms.openUrl(ctx, r.url) }
                        }
                    }
                    chain?.let { c ->
                        Spacer(Modifier.height(10.dp))
                        Text("Redirect path", color = g.subtext, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        c.forEachIndexed { i, u -> Text("${i + 1}. $u", color = g.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 2.dp)) }
                        Text("We only asked each server where it points. No page was loaded.", color = g.subtext, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.QrCodeScanner, IOS.Blue, size = 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Tips", color = g.text, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "• Share any link to Baryals Invention from Messages, WhatsApp or your browser to check it.\n" +
                        "• This checks for scam patterns and known bad sites. It can't see inside the website, so stay careful with logins and payments.",
                    color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Suppress("unused")
private fun keep(p: PackageManager, u: Uri, c: Color) = Triple(p, u, c)
