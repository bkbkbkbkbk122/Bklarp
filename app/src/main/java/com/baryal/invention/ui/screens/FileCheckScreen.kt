package com.baryal.invention.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dangerous
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.core.Perms
import com.baryal.invention.security.FileInspector
import com.baryal.invention.security.Verdict
import com.baryal.invention.ui.components.Confirm
import com.baryal.invention.ui.components.ConfirmDialog
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FileCheckScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<FileInspector.Report?>(null) }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    fun copy(t: String) {
        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("hash", t))
        Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked == null) return@rememberLauncherForActivityResult
        uri = picked
        busy = true
        error = null
        report = null
        scope.launch {
            try {
                report = withContext(Dispatchers.IO) { FileInspector.inspect(ctx, picked) }
            } catch (e: Exception) {
                error = e.message ?: "Couldn't read that file"
            }
            busy = false
        }
    }

    ToolScaffold("File Checker", "Find out what a file really is", onBack) {
        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.FindInPage, IOS.Teal, size = 42.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Check any file", color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Text("APKs, downloads, documents, archives. Checked on your phone, never uploaded.", color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                GlassButton(if (busy) "Checking…" else "Choose a file", color = IOS.Teal, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    picker.launch(arrayOf("*/*"))
                }
                error?.let { Text(it, color = IOS.Orange, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
        report?.let { r ->
            item {
                val (color, icon) = when (r.verdict) {
                    Verdict.THREAT -> IOS.Red to Icons.Rounded.Dangerous
                    Verdict.SUSPICIOUS -> IOS.Orange to Icons.Rounded.Warning
                    Verdict.CLEAN -> IOS.Green to Icons.Rounded.CheckCircle
                }
                GlassCard(Modifier.fillMaxWidth(), tint = color) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(icon, color, size = 46.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.headline, color = g.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text(r.name, color = g.subtext, fontSize = 13.sp, maxLines = 2)
                        }
                    }
                    if (r.reasons.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        r.reasons.forEach { Text("•  $it", color = g.text, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                    }
                    if (r.verdict != Verdict.CLEAN) {
                        Spacer(Modifier.height(12.dp))
                        GlassButton("Delete file", icon = Icons.Rounded.Delete, color = IOS.Red) {
                            confirm = Confirm("Delete ${r.name}?", "This permanently deletes the file. It can't be undone.", "Delete") {
                                val ok = try { uri?.let { DocumentsContract.deleteDocument(ctx.contentResolver, it) } == true } catch (_: Exception) { false }
                                Toast.makeText(ctx, if (ok) "Deleted" else "Couldn't delete it here. Delete it in your Files app", Toast.LENGTH_LONG).show()
                                if (ok) report = null
                            }
                        }
                    }
                }
            }
            item {
                SectionLabel("Details")
                GlassCard(Modifier.fillMaxWidth()) {
                    (listOf("Real type" to r.type, "Size" to formatBytes(r.size)) + r.details).forEach { (k, v) ->
                        Row(Modifier.padding(vertical = 5.dp)) {
                            Text(k, color = g.subtext, fontSize = 14.sp, modifier = Modifier.width(100.dp))
                            Text(v, color = g.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("SHA-256 (tap to copy)", color = g.subtext, fontSize = 12.sp)
                    Text(r.sha256, color = g.text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.clickableNoRipple { copy(r.sha256) })
                    Spacer(Modifier.height(6.dp))
                    Text("MD5", color = g.subtext, fontSize = 12.sp)
                    Text(r.md5, color = g.text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.clickableNoRipple { copy(r.md5) })
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("Look up on VirusTotal", icon = Icons.Rounded.OpenInBrowser, filled = false) {
                            Perms.openUrl(ctx, "https://www.virustotal.com/gui/file/${r.sha256}")
                        }
                    }
                    Text(
                        "This only sends the file's fingerprint to VirusTotal in your browser, never the file.",
                        color = g.subtext, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
    confirm?.let { c -> ConfirmDialog(c) { confirm = null } }
}
