package com.baryal.invention.ui.screens

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import com.baryal.invention.ui.components.Confirm
import com.baryal.invention.ui.components.ConfirmDialog
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass

const val TERMS_VERSION = 1
const val PRIVACY_URL = "https://github.com/bkbkbkbkbk122/Bklarp/blob/main/PRIVACY.md"
const val TERMS_URL = "https://github.com/bkbkbkbkbk122/Bklarp/blob/main/TERMS.md"

private fun bold(line: String): AnnotatedString = buildAnnotatedString {
    val parts = line.split("**")
    parts.forEachIndexed { i, p -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(p) } else append(p) }
}

/** Renders the simple Markdown used by TERMS.md / PRIVACY.md. */
@Composable
fun MarkdownText(md: String) {
    val g = LocalGlass.current
    Column {
        md.lines().forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.startsWith("# ") -> Text(line.removePrefix("# "), color = g.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                line.startsWith("## ") -> Text(line.removePrefix("## "), color = g.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                line.startsWith("- ") -> Row(Modifier.padding(vertical = 2.dp)) {
                    Text("•  ", color = g.subtext, fontSize = 14.sp)
                    Text(bold(line.removePrefix("- ")), color = g.subtext, fontSize = 14.sp, lineHeight = 20.sp)
                }
                line.startsWith("|") -> {
                    val cells = line.trim('|').split("|").map { it.trim() }
                    if (cells.all { it.matches(Regex("-+")) } || cells.firstOrNull() == "Permission") Unit
                    else Text(bold("**${cells.getOrElse(0) { "" }}**: ${cells.getOrElse(1) { "" }}"), color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 2.dp))
                }
                line.isBlank() -> Spacer(Modifier.height(6.dp))
                else -> Text(bold(line), color = g.subtext, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

fun readAsset(ctx: android.content.Context, name: String): String =
    try { ctx.assets.open("legal/$name").bufferedReader().use { it.readText() } } catch (_: Exception) { "" }

@Composable
fun LegalScreen(file: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val text = remember(file) { readAsset(ctx, file) }
    ToolScaffold("", null, onBack) {
        item { GlassCard(Modifier.fillMaxWidth()) { MarkdownText(text) } }
    }
}

/** Full-screen reader used from the welcome screen. */
@Composable
fun LegalDialog(file: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val text = remember(file) { readAsset(ctx, file) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(g.base).statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { MarkdownText(text) }
            Spacer(Modifier.height(10.dp))
            GlassButton("Close", modifier = Modifier.fillMaxWidth()) { onDismiss() }
        }
    }
}

/** Google Play "prominent disclosure" shown before asking for All files access. */
@Composable
fun rememberAllFilesRequester(): () -> Unit {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf(false) }
    if (show) {
        ConfirmDialog(
            Confirm(
                "Allow access to all files?",
                "Heros reads the files on your storage to scan them for malware and find junk files. " +
                    "Files are checked on your phone and are never uploaded. Nothing is deleted unless you confirm it.\n\n" +
                    "On the next screen, turn on \"Allow access to manage all files\".",
                "Continue",
                danger = false,
            ) { (ctx as? Activity)?.let { Perms.requestAllFiles(it) } },
        ) { show = false }
    }
    return { show = true }
}

// =============================================================== WELCOME
private data class Point(val icon: ImageVector, val color: Color, val title: String, val text: String)

@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val g = LocalGlass.current
    var step by remember { mutableIntStateOf(0) }
    var agreed by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 18.dp)) {
            repeat(3) { i ->
                Box(Modifier.height(4.dp).width(if (i == step) 28.dp else 12.dp).clip(RoundedCornerShape(50)).background(if (i <= step) IOS.Blue else g.chip))
            }
        }
        AnimatedContent(targetState = step, label = "welcome", modifier = Modifier.weight(1f)) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (s) {
                    0 -> {
                        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(28.dp))) {
                            androidx.compose.foundation.Image(
                                androidx.compose.ui.res.painterResource(com.baryal.invention.R.drawable.hero), null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Spacer(Modifier.height(22.dp))
                        Text("Heros", color = g.text, fontSize = 40.sp, fontWeight = FontWeight.SemiBold)
                        Text("Security, speed and power tools for your Android.", color = g.subtext, fontSize = 17.sp, lineHeight = 23.sp)
                        Spacer(Modifier.height(26.dp))
                        listOf(
                            Point(Icons.Rounded.GppGood, IOS.Green, "Virus scanner", "Daily scans, Install Guard, link checker"),
                            Point(Icons.Rounded.Speed, IOS.Pink, "Performance", "Real FPS meter, game booster, device stats"),
                            Point(Icons.Rounded.Usb, IOS.Orange, "Shizuku tools", "App freezer, terminal, system toggles, no root"),
                            Point(Icons.Rounded.Widgets, IOS.Purple, "Everyday tools", "QR, screen time, cleaner, auto clicker, code editor"),
                        ).forEach { PointRow(it) }
                    }
                    1 -> {
                        Text("Your privacy", color = g.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text("Here's what the app looks at, and why.", color = g.subtext, fontSize = 16.sp)
                        Spacer(Modifier.height(20.dp))
                        listOf(
                            Point(Icons.Rounded.Apps, IOS.Blue, "Your installed apps", "Read to scan them for malware and show you their permissions. This list never leaves your phone."),
                            Point(Icons.Rounded.Folder, IOS.Orange, "Your files (only if you allow)", "Scanned on your phone for known malware and junk. Never uploaded."),
                            Point(Icons.Rounded.CloudOff, IOS.Green, "No accounts, ads or tracking", "The internet is used only for virus signature updates, the speed test and links you choose to check."),
                        ).forEach { PointRow(it) }
                    }
                    else -> {
                        Text("Terms & Privacy", color = g.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text("Please read and accept to continue.", color = g.subtext, fontSize = 16.sp)
                        Spacer(Modifier.height(20.dp))
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                            LinkRow("Terms of Service") { reading = "TERMS.md" }
                            LinkRow("Privacy Policy") { reading = "PRIVACY.md" }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp)).clickable { agreed = !agreed }.padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (agreed) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, tint = if (agreed) IOS.Blue else g.subtext)
                            Spacer(Modifier.width(10.dp))
                            Text("I've read and agree to the Terms of Service and Privacy Policy", color = g.text, fontSize = 15.sp, lineHeight = 20.sp)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Advanced tools can change system settings. You stay in control: risky actions always ask first.",
                            color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) GlassButton("Back", filled = false) { step-- }
            GlassButton(
                when (step) { 0 -> "Get started"; 1 -> "Continue"; else -> "Agree & start" },
                modifier = Modifier.weight(1f),
                enabled = step < 2 || agreed,
            ) {
                if (step < 2) step++ else {
                    Prefs.acceptedTerms.value = TERMS_VERSION
                    onDone()
                }
            }
        }
    }
    reading?.let { LegalDialog(it) { reading = null } }
}

@Composable
private fun PointRow(p: Point) {
    val g = LocalGlass.current
    Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(p.icon, p.color, size = 42.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(p.title, color = g.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(p.text, color = g.subtext, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    val g = LocalGlass.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = g.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text("Read", color = IOS.Blue, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.size(4.dp))
    }
}
