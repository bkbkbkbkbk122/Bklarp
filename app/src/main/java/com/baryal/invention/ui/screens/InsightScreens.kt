package com.baryal.invention.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.core.Perms
import com.baryal.invention.security.AppInsight
import com.baryal.invention.security.VirusTotal
import com.baryal.invention.ui.components.Chip
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.ProgressBar
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which app the inspector shows. */
object Inspect {
    val target = MutableStateFlow<String?>(null)
}

private fun riskColor(score: Int) = when {
    score >= 50 -> IOS.Red
    score >= 25 -> IOS.Orange
    else -> IOS.Green
}

// =============================================================== RISK REPORT
@Composable
fun RiskReportScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val list by produceState<List<AppInsight.Risk>?>(null) { value = withContext(Dispatchers.IO) { AppInsight.riskReport(ctx) } }
    ToolScaffold("App Risk Report", "Every app you installed, scored by what it can do", onBack) {
        val l = list
        if (l == null) {
            item { Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = IOS.Blue) } }
        } else {
            item {
                val high = l.count { it.score >= 50 }
                val med = l.count { it.score in 25..49 }
                GlassCard(Modifier.fillMaxWidth(), tint = if (high > 0) IOS.Orange else IOS.Green, contentPadding = 16.dp) {
                    Text("${l.size} apps checked", color = g.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("$high high risk · $med medium · ${l.size - high - med} low", color = g.subtext, fontSize = 13.sp)
                    Text(
                        "A high score isn't a virus: it means the app can do a lot. Check that you trust the apps at the top.",
                        color = g.subtext, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            items(l, key = { it.pkg }) { r ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(g.fillBottom)
                        .clickable { Inspect.target.value = r.pkg; onPage(ToolPage.INSPECT) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(r.pkg, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(r.label, color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
                            Text("${r.score}", color = riskColor(r.score), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        ProgressBar(r.score / 100f, riskColor(r.score))
                        if (r.reasons.isNotEmpty()) Text(r.reasons.take(4).joinToString(" · "), color = g.subtext, fontSize = 11.sp, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

// =============================================================== INSPECTOR
@Composable
fun InspectorScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val pkg by Inspect.target.collectAsState()
    var pickerQuery by remember { mutableStateOf("") }
    var vt by remember { mutableStateOf<String?>(null) }
    val info by produceState<Result<AppInsight.Info>?>(null, pkg) {
        val p = pkg
        value = if (p == null) null else withContext(Dispatchers.IO) { runCatching { AppInsight.inspect(ctx, p) } }
    }

    if (pkg == null) {
        // choose an app first
        @Suppress("DEPRECATION")
        val apps by produceState<List<Pair<String, String>>>(emptyList()) {
            value = withContext(Dispatchers.IO) {
                val pm = ctx.packageManager
                pm.getInstalledApplications(0).map { it.packageName to it.loadLabel(pm).toString() }.sortedBy { it.second.lowercase() }
            }
        }
        ToolScaffold("App Inspector", "See deep inside any app", onBack) {
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(g.chip).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = g.subtext)
                    Spacer(Modifier.width(8.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = pickerQuery, onValueChange = { pickerQuery = it }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = g.text, fontSize = 15.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(IOS.Blue), modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(apps.filter { pickerQuery.isBlank() || it.second.contains(pickerQuery, true) || it.first.contains(pickerQuery, true) }, key = { it.first }) { (p, label) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { Inspect.target.value = p }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(p, 36.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(label, color = g.text, fontSize = 15.sp)
                        Text(p, color = g.subtext, fontSize = 11.sp)
                    }
                }
            }
        }
        return
    }

    ToolScaffold("App Inspector", null, { if (Inspect.target.value != null) Inspect.target.value = null else onBack() }) {
        val res = info
        when {
            res == null -> item { Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = IOS.Blue) } }
            res.isFailure -> item { Text("Couldn't read this app: ${res.exceptionOrNull()?.message}", color = IOS.Orange) }
            else -> {
                val i = res.getOrThrow()
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(i.pkg, 54.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(i.label, color = g.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Text(i.pkg, color = g.subtext, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassButton("App info", filled = false) {
                                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${i.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                            GlassButton(if (vt == "…") "Checking…" else "VirusTotal", filled = false) {
                                if (!VirusTotal.hasKey) {
                                    AppInsight.apkHash(ctx, i.pkg)?.let { Perms.openUrl(ctx, "https://www.virustotal.com/gui/file/$it") }
                                } else {
                                    vt = "…"
                                    scope.launch {
                                        vt = try {
                                            val h = withContext(Dispatchers.IO) { AppInsight.apkHash(ctx, i.pkg) } ?: throw IllegalStateException("Couldn't read the APK")
                                            VirusTotal.describe(VirusTotal.lookup(h))
                                        } catch (e: Exception) { e.message }
                                    }
                                }
                            }
                        }
                        vt?.takeIf { it != "…" }?.let { Text(it, color = g.text, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                    }
                }
                item { KeyValues("Overview", i.overview) }
                item {
                    SectionLabel("Trackers & ad SDKs (${i.trackers.size})")
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                        if (i.trackers.isEmpty()) Text("No known trackers found in its code.", color = IOS.Green, fontSize = 14.sp)
                        else Text(i.trackers.joinToString("\n") { "•  $it" }, color = g.text, fontSize = 14.sp, lineHeight = 20.sp)
                        if (i.frameworks.isNotEmpty()) Text("Built with: ${i.frameworks.joinToString()}", color = g.subtext, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                if (i.usage.isNotEmpty()) item { KeyValues("What it actually used (Shizuku)", i.usage) }
                item {
                    val dangerous = i.perms.filter { it.dangerous }
                    Expandable("Permissions (${i.perms.size}, ${dangerous.count { it.granted }} sensitive allowed)") {
                        i.perms.forEach { p ->
                            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(p.name.removePrefix("android.permission."), color = g.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                                if (p.dangerous) Chip(if (p.granted) "allowed" else "denied", if (p.granted) IOS.Orange else IOS.Green)
                            }
                        }
                    }
                }
                item { CompList("Screens (activities)", i.activities) }
                item { CompList("Background services", i.services) }
                item { CompList("Event receivers", i.receivers) }
                item { CompList("Data providers", i.providers) }
                if (i.nativeLibs.isNotEmpty()) item {
                    Expandable("Native libraries (${i.nativeLibs.size})") {
                        Text(i.nativeLibs.joinToString("\n"), color = g.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                i.sha256?.let { s ->
                    item {
                        Expandable("Signing certificate") {
                            Text("SHA-256", color = g.subtext, fontSize = 12.sp)
                            Text(s, color = g.text, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.clickableNoRipple {
                                ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("cert", s))
                                Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyValues(title: String, rows: List<Pair<String, String>>) {
    val g = LocalGlass.current
    SectionLabel(title)
    GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
        rows.forEach { (k, v) ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text(k, color = g.subtext, fontSize = 13.sp, modifier = Modifier.width(118.dp))
                Text(v, color = g.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Expandable(title: String, content: @Composable () -> Unit) {
    val g = LocalGlass.current
    var open by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp, onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = g.subtext)
        }
        AnimatedVisibility(open) { Column(Modifier.padding(top = 8.dp)) { content() } }
    }
}

@Composable
private fun CompList(title: String, list: List<AppInsight.Comp>) {
    val g = LocalGlass.current
    Expandable("$title (${list.size}, ${list.count { it.exported }} open to other apps)") {
        if (list.isEmpty()) Text("None", color = g.subtext, fontSize = 13.sp)
        list.take(300).forEach { c ->
            Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, color = g.text, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                if (c.exported) Text("open", color = IOS.Orange, fontSize = 11.sp)
            }
        }
    }
}

@Suppress("unused")
private val keepColor = Color.Unspecified
