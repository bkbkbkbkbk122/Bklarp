package com.baryal.invention.ui.screens

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.baryal.invention.core.Prefs
import com.baryal.invention.security.Finding
import com.baryal.invention.security.ScanRepository
import com.baryal.invention.security.ScanScheduler
import com.baryal.invention.security.Signatures
import com.baryal.invention.security.TargetKind
import com.baryal.invention.security.Verdict
import com.baryal.invention.ui.components.Chip
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.LargeTitle
import com.baryal.invention.ui.components.ScreenPadding
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.components.StatusRing
import com.baryal.invention.ui.components.rememberResumeTick
import com.baryal.invention.ui.components.timeAgo
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ShieldScreen(onFileCheck: () -> Unit = {}, onRisk: () -> Unit = {}) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { ScanRepository.ensureLoaded() }
    val report by ScanRepository.report.collectAsState()
    val progress by ScanRepository.progress.collectAsState()
    val daily by Prefs.dailyScan.flow.collectAsState()
    val sigCount by Signatures.count.collectAsState()
    val sigUpdated by Signatures.lastUpdate.collectAsState()
    val tick = rememberResumeTick()
    val hasFiles = remember(tick) { Perms.hasAllFiles(ctx) }
    val requestFiles = rememberAllFilesRequester()
    var updating by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Finding?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { LargeTitle("Shield", "Virus & malware scanner") }

        item {
            val r = report
            val p = progress
            val color = when {
                p != null -> IOS.Blue
                r == null -> IOS.Orange
                r.threats > 0 -> IOS.Red
                r.suspicious > 0 -> IOS.Orange
                else -> IOS.Green
            }
            GlassCard(Modifier.fillMaxWidth(), tint = color) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    StatusRing(
                        color = color,
                        icon = when {
                            p != null -> Icons.Rounded.Radar
                            r != null && r.threats > 0 -> Icons.Rounded.GppBad
                            r != null && r.suspicious == 0 -> Icons.Rounded.GppGood
                            else -> Icons.Rounded.GppMaybe
                        },
                        busy = p != null,
                        fraction = p?.fraction,
                        size = 140.dp,
                    )
                    Spacer(Modifier.height(14.dp))
                    val title = when {
                        p != null -> p.phase
                        r == null -> "Never scanned"
                        r.threats > 0 -> "${r.threats} threat${if (r.threats == 1) "" else "s"} found"
                        r.suspicious > 0 -> "${r.suspicious} to review"
                        else -> "No threats found"
                    }
                    Text(title, color = g.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    val sub = when {
                        p != null -> p.detail.ifEmpty { "Working…" }
                        r == null -> "Scan checks every installed app and all your files"
                        else -> "${timeAgo(r.time)} · ${r.appsScanned} apps · ${if (r.filesIncluded) "${r.filesScanned} files" else "files skipped"} · ${r.durationMs / 1000}s"
                    }
                    Text(sub, color = g.subtext, fontSize = 13.sp, maxLines = 2)
                    Spacer(Modifier.height(16.dp))
                    if (p != null) {
                        GlassButton("Stop", icon = Icons.Rounded.Stop, color = IOS.Red, filled = false) { ScanRepository.cancel() }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassButton("Full scan", icon = Icons.Rounded.Radar, color = color) {
                                ScanRepository.start(ctx, includeFiles = true)
                            }
                            GlassButton("Apps only", icon = Icons.Rounded.Apps, color = color, filled = false) {
                                ScanRepository.start(ctx, includeFiles = false)
                            }
                        }
                    }
                }
            }
        }

        if (!hasFiles) {
            item {
                GlassCard(Modifier.fillMaxWidth(), tint = IOS.Orange, contentPadding = 14.dp) {
                    SettingRow(Icons.Rounded.Folder, IOS.Orange, "Allow file access", "Needed to scan all your files, downloads and APKs") {}
                    Spacer(Modifier.height(8.dp))
                    GlassButton("Allow", color = IOS.Orange, modifier = Modifier.fillMaxWidth()) {
                        requestFiles()
                    }
                }
            }
        }

        val findings = report?.findings.orEmpty()
        if (findings.isNotEmpty() && progress == null) {
            item { SectionLabel("Results") }
            items(findings, key = { it.target }) { f ->
                FindingCard(
                    f,
                    onRemove = {
                        if (f.kind == TargetKind.APP) {
                            ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${f.target}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } else {
                            confirmDelete = f
                        }
                    },
                    onTrust = {
                        if (f.kind == TargetKind.APP) Prefs.trustedApps.add(f.target)
                        ScanRepository.dismiss(f.target)
                    },
                )
            }
        }

        item {
            var keyText by remember { mutableStateOf(Prefs.vtKey.value) }
            var testResult by remember { mutableStateOf<String?>(null) }
            SectionLabel("Stronger scanning")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                SettingRow(Icons.Rounded.CloudDownload, IOS.Blue, "VirusTotal check", if (Prefs.vtKey.value.isBlank()) "Add your free key to check apps against 70+ antivirus engines" else "On: apps from outside stores are checked with 70+ engines") {}
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = keyText, onValueChange = { keyText = it.trim() }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = g.text, fontSize = 13.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(IOS.Blue),
                        modifier = Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(g.chip).padding(12.dp),
                        decorationBox = { inner -> if (keyText.isEmpty()) Text("Paste API key", color = g.subtext, fontSize = 13.sp); inner() },
                    )
                    Spacer(Modifier.width(8.dp))
                    GlassButton("Save", filled = false) {
                        Prefs.vtKey.value = keyText
                        Toast.makeText(ctx, if (keyText.isBlank()) "Key removed" else "Saved. Run a scan to use it", Toast.LENGTH_SHORT).show()
                    }
                }
                Text(
                    "Get a free key: sign up at virustotal.com, then open your profile → API key. Only file fingerprints are sent, never your files.",
                    color = g.subtext, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp).clickableNoRipple { Perms.openUrl(ctx, "https://www.virustotal.com/gui/join-us") },
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton("Test the scanner", filled = false) {
                        testResult = try {
                            val bytes = com.baryal.invention.security.Signatures.eicar.toByteArray(Charsets.ISO_8859_1)
                            val f = java.io.File(ctx.cacheDir, "eicar-test.txt").apply { writeBytes(bytes) }
                            val found = com.baryal.invention.security.Scanner.scanOneFile(ctx, f)
                            f.delete()
                            if (found != null && found.verdict == Verdict.THREAT) "Working: the harmless EICAR test virus was detected."
                            else "The test file wasn't detected. Update signatures and try again."
                        } catch (e: Exception) { "Test failed: ${e.message}" }
                    }
                    GlassButton("App risk report", filled = false) { onRisk() }
                }
                testResult?.let { Text(it, color = if (it.startsWith("Working")) IOS.Green else IOS.Orange, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        }

        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp, onClick = { onFileCheck() }) {
                SettingRow(Icons.Rounded.Description, IOS.Teal, "Check a file", "Pick any file to see what it really is and if it's dangerous") {}
            }
        }

        item {
            SectionLabel("Protection")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.Schedule, IOS.Indigo, "Daily auto-scan", "Checks all apps and files once a day") {
                    IosSwitch(daily, { on ->
                        Prefs.dailyScan.value = on
                        if (on) ScanScheduler.schedule(ctx) else ScanScheduler.cancel(ctx)
                    })
                }
                val guard by Prefs.installGuard.flow.collectAsState()
                SettingRow(Icons.Rounded.VerifiedUser, IOS.Green, "Install Guard", "Checks new apps and downloads every 15 minutes") {
                    IosSwitch(guard, { on ->
                        Prefs.installGuard.value = on
                        if (on) com.baryal.invention.security.WatchWorker.primeGuard(ctx)
                    })
                }
                SettingRow(
                    Icons.Rounded.CloudDownload, IOS.Teal, "Virus signatures",
                    "$sigCount loaded" + if (sigUpdated > 0) " · updated ${timeAgo(sigUpdated)}" else "",
                ) {
                    GlassButton(if (updating) "…" else "Update", filled = false, enabled = !updating) {
                        updating = true
                        scope.launch {
                            val res = Signatures.update(ctx)
                            updating = false
                            Toast.makeText(
                                ctx,
                                res.fold({ "Signatures updated ($it)" }, { "Update failed: ${it.message}" }),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
                if (Prefs.trustedApps.value.isNotEmpty()) {
                    SettingRow(Icons.Rounded.VerifiedUser, IOS.Green, "Trusted apps", "${Prefs.trustedApps.value.size} ignored · tap to reset", onClick = {
                        Prefs.trustedApps.value = emptySet()
                        Toast.makeText(ctx, "Trusted list cleared", Toast.LENGTH_SHORT).show()
                    })
                }
            }
        }

        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Info, IOS.Blue, size = 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("How detection works", color = g.text, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Threat: only shown when an app or file exactly matches the virus signature list, so a red alert is never a guess.\n\n" +
                        "Review: an app installed from outside an app store that shows two or more strong malware patterns at once " +
                        "(for example screen reading plus fake overlays). Apps from Play Store and other stores are never flagged by guesses.\n\n" +
                        "Add new signatures to the signatures folder on GitHub and every phone picks them up.",
                    color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }
        }
    }

    confirmDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this file?") },
            text = { Text("${f.title}\n\nThis permanently deletes it from your phone. It can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    val ok = try { File(f.target).delete() } catch (_: Exception) { false }
                    if (ok) ScanRepository.dismiss(f.target)
                    Toast.makeText(ctx, if (ok) "Deleted" else "Couldn't delete it", Toast.LENGTH_SHORT).show()
                    confirmDelete = null
                }) { Text("Delete", color = IOS.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FindingCard(f: Finding, onRemove: () -> Unit, onTrust: () -> Unit) {
    val g = LocalGlass.current
    val color = if (f.verdict == Verdict.THREAT) IOS.Red else IOS.Orange
    GlassCard(Modifier.fillMaxWidth(), tint = color, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(if (f.kind == TargetKind.APP) Icons.Rounded.Apps else Icons.Rounded.Description, color)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(f.title, color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1)
                Text(f.target, color = g.subtext, fontSize = 12.sp, maxLines = 1)
            }
            Chip(if (f.verdict == Verdict.THREAT) "THREAT" else "REVIEW", color)
        }
        Spacer(Modifier.height(10.dp))
        f.reasons.forEach { reason ->
            Text("•  $reason", color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 1.dp))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(
                if (f.kind == TargetKind.APP) "Uninstall" else "Delete",
                icon = Icons.Rounded.Delete, color = IOS.Red,
                onClick = onRemove,
            )
            GlassButton(if (f.kind == TargetKind.APP) "Trust app" else "Ignore", filled = false, onClick = onTrust)
        }
    }
}
