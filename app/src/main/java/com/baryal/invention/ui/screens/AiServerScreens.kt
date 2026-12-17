package com.baryal.invention.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.baryal.invention.ai.Ai
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import com.baryal.invention.server.PhoneServer
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.Segmented
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private fun copy(ctx: Context, label: String, text: String) {
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
}

@Composable
private fun Field(label: String, value: String, mono: Boolean = false, onChange: (String) -> Unit) {
    val g = LocalGlass.current
    Text(label, color = g.subtext, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = TextStyle(color = g.text, fontSize = 14.sp, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default),
        cursorBrush = SolidColor(IOS.Blue),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(g.chip).padding(12.dp),
    )
}

// =============================================================== AI SETTINGS (shared)
@Composable
private fun AiSettingsCard(onDone: (() -> Unit)? = null) {
    val g = LocalGlass.current
    var provider by remember { mutableStateOf(Prefs.aiProvider.value) }
    var base by remember { mutableStateOf(Prefs.aiBase.value) }
    var key by remember { mutableStateOf(Prefs.aiKey.value) }
    var model by remember { mutableStateOf(Prefs.aiModel.value) }
    var account by remember { mutableStateOf(Prefs.cfAccount.value) }
    var system by remember { mutableStateOf(Prefs.aiSystem.value) }
    GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Text("Your AI", color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Segmented(Ai.providers.map { it.name.substringBefore(" /") }, provider, { i ->
            provider = i
            val p = Ai.providers[i]
            base = p.base
            model = p.model
        })
        Text(Ai.providers[provider].hint, color = g.subtext, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        if (provider == 1) Field("Cloudflare Account ID", account, mono = true) { account = it.trim() }
        Field("Server URL", base, mono = true) { base = it }
        Field("API key / token" + if (!Ai.providers[provider].needsKey) " (optional)" else "", key, mono = true) { key = it.trim() }
        Field("Model", model, mono = true) { model = it }
        Field("Instructions for the AI", system) { system = it }
        Spacer(Modifier.height(12.dp))
        GlassButton("Save", modifier = Modifier.fillMaxWidth()) {
            Prefs.aiProvider.value = provider; Prefs.aiBase.value = base; Prefs.aiKey.value = key
            Prefs.aiModel.value = model; Prefs.cfAccount.value = account; Prefs.aiSystem.value = system
            onDone?.invoke()
        }
        Text("Your key is stored only on this phone.", color = g.subtext, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

// =============================================================== AI CHAT
@Composable
fun AiChatScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val messages = remember { mutableStateListOf<Ai.Msg>() }
    var input by remember { mutableStateOf("") }
    var streaming by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(Prefs.aiModel.value.isBlank() || (Prefs.aiKey.value.isBlank() && Ai.providers.getOrNull(Prefs.aiProvider.value)?.needsKey == true)) }
    var job by remember { mutableStateOf<Job?>(null) }
    val list = rememberLazyListState()

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || streaming) return
        input = ""
        messages += Ai.Msg("user", text)
        messages += Ai.Msg("assistant", "")
        streaming = true
        job = scope.launch {
            val history = messages.dropLast(1).toList()
            try {
                val sb = StringBuilder()
                Ai.chat(history) { piece ->
                    sb.append(piece)
                    val t = sb.toString()
                    scope.launch { messages[messages.lastIndex] = Ai.Msg("assistant", t) }
                }
                messages[messages.lastIndex] = Ai.Msg("assistant", sb.toString().ifBlank { "(empty reply)" })
            } catch (e: Exception) {
                messages[messages.lastIndex] = Ai.Msg("assistant", "⚠ ${e.message ?: "Something went wrong"}")
            }
            streaming = false
        }
    }
    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) list.scrollToItem(messages.lastIndex)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BackHeader("AI Chat", Prefs.aiModel.value.ifBlank { "Set up your AI" }, onBack) }
            IconButton(onClick = { messages.clear() }) { Icon(Icons.Rounded.DeleteSweep, "Clear", tint = g.subtext) }
            IconButton(onClick = { settings = !settings }) { Icon(Icons.Rounded.Settings, "Settings", tint = g.subtext) }
        }
        if (settings) {
            LazyColumn(Modifier.weight(1f)) { item { AiSettingsCard { settings = false } } }
        } else {
            LazyColumn(state = list, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (messages.isEmpty()) item {
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                        Icon(Icons.Rounded.SmartToy, null, tint = IOS.Purple)
                        Text("Ask anything", color = g.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("Uses ${Ai.providers.getOrNull(Prefs.aiProvider.value)?.name ?: "your AI"}. Change it with the gear icon.", color = g.subtext, fontSize = 13.sp)
                    }
                }
                itemsIndexed(messages) { _, m ->
                    val mine = m.role == "user"
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                        SelectionContainer {
                            Text(
                                m.content.ifEmpty { "…" },
                                color = if (mine) Color.White else g.text, fontSize = 15.sp, lineHeight = 21.sp,
                                modifier = Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(18.dp))
                                    .background(if (mine) IOS.Blue else g.fillTop)
                                    .clickable { copy(ctx, "message", m.content) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(g.chip).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    if (input.isEmpty()) Text("Message", color = g.subtext, fontSize = 15.sp)
                    BasicTextField(value = input, onValueChange = { input = it }, textStyle = TextStyle(color = g.text, fontSize = 15.sp), cursorBrush = SolidColor(IOS.Blue), maxLines = 5, modifier = Modifier.fillMaxWidth())
                }
                if (streaming) IconButton(onClick = { job?.cancel(); streaming = false }) { Icon(Icons.Rounded.Stop, "Stop", tint = IOS.Red) }
                else IconButton(onClick = { send() }) { Icon(Icons.AutoMirrored.Rounded.Send, "Send", tint = IOS.Blue) }
            }
        }
    }
}

// =============================================================== PHONE SERVER
private fun qr(text: String): androidx.compose.ui.graphics.ImageBitmap? = try {
    val size = 480
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size, mapOf(com.google.zxing.EncodeHintType.MARGIN to 1))
    val px = IntArray(size * size) { k -> if (m[k % size, k / size]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    android.graphics.Bitmap.createBitmap(px, size, size, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
} catch (_: Exception) { null }

@Composable
fun ServerScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val running by PhoneServer.running.collectAsState()
    val log by PhoneServer.log.collectAsState()
    val files by Prefs.serverFiles.flow.collectAsState()
    val ai by Prefs.serverAi.flow.collectAsState()
    val resume = com.baryal.invention.ui.components.rememberResumeTick()
    val token = remember { PhoneServer.token() }
    val ip = remember(running, resume) { PhoneServer.ip(ctx) }
    val port = Prefs.serverPort.value
    val url = "http://${ip ?: "PHONE-IP"}:$port/?k=$token"
    val termux = remember(resume) { com.baryal.invention.core.Termux.installed(ctx) }
    val termuxPerm = remember(resume) { com.baryal.invention.core.Termux.hasPermission(ctx) }
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    var tab by remember { mutableStateOf(0) }

    fun termuxRun(script: String) {
        val T = com.baryal.invention.core.Termux
        when {
            !T.installed(ctx) -> Perms.openUrl(ctx, "https://f-droid.org/packages/com.termux/")
            !T.hasPermission(ctx) -> permLauncher.launch(T.PERMISSION)
            !T.run(ctx, script) -> Toast.makeText(ctx, "Termux blocked it. Do step 2 (copy the line into Termux) first.", Toast.LENGTH_LONG).show()
        }
    }

    ToolScaffold("Phone Server", "Share files, run opencode, go public", onBack) {
        item { Segmented(listOf("Share files", "opencode", "Go public"), tab, { tab = it }) }

        if (tab == 0) {
            item {
                GlassCard(Modifier.fillMaxWidth(), tint = if (running) IOS.Green else IOS.Teal) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (running) {
                            val code = remember(url) { qr(url) }
                            if (code != null) androidx.compose.foundation.Image(code, "QR", modifier = Modifier.padding(4.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(8.dp).widthIn(max = 200.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("Scan with your PC/phone camera, or open:", color = g.subtext, fontSize = 13.sp)
                            Text(url, color = g.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp).clickableNoRipple { copy(ctx, "url", url) })
                            Text("Tap the link to copy. Both devices must be on the same Wi-Fi.", color = g.subtext, fontSize = 12.sp)
                        } else {
                            Icon(Icons.Rounded.Dns, null, tint = IOS.Teal)
                            Text("Share your phone's files with any computer", color = g.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (ip == null) "Connect to Wi-Fi first" else "One tap, then open the link on your computer", color = g.subtext, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(14.dp))
                        GlassButton(if (running) "Stop sharing" else "Start sharing", color = if (running) IOS.Red else IOS.Green, modifier = Modifier.fillMaxWidth()) {
                            if (running) PhoneServer.stop(ctx) else { Prefs.serverFiles.value = true; PhoneServer.start(ctx) }
                        }
                    }
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                    SettingRow(Icons.Rounded.Folder, IOS.Blue, "Share files", if (Perms.hasAllFiles(ctx)) "Whole phone storage" else "Only the Heros Server folder (allow all files access to share everything)") {
                        IosSwitch(files, { Prefs.serverFiles.value = it })
                    }
                    SettingRow(Icons.Rounded.SmartToy, IOS.Purple, "AI relay", "Lets opencode and other tools use the AI from AI Chat at /v1") {
                        IosSwitch(ai, { Prefs.serverAi.value = it })
                    }
                }
            }
        }

        if (tab == 1) {
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    Text("opencode on this phone", color = g.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("Three taps. Heros types the commands into Termux for you.", color = g.subtext, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    SetupStep(1, "Get Termux", if (termux) "Installed" else "Free, from F-Droid", termux) { Perms.openUrl(ctx, "https://f-droid.org/packages/com.termux/") }
                    SetupStep(2, "Let Heros use Termux", if (termuxPerm) "Allowed" else "Tap to copy one line, paste it in Termux, press Enter, then come back", termuxPerm) {
                        copy(ctx, "termux setup", com.baryal.invention.core.Termux.SETUP_LINE)
                        ctx.packageManager.getLaunchIntentForPackage("com.termux")?.let { ctx.startActivity(it) }
                        if (!termuxPerm) permLauncher.launch(com.baryal.invention.core.Termux.PERMISSION)
                    }
                    SetupStep(3, "Install opencode", "Takes a few minutes the first time", false) { termuxRun(com.baryal.invention.core.Termux.INSTALL_OPENCODE) }
                    Spacer(Modifier.height(10.dp))
                    GlassButton("Start opencode", color = IOS.Purple, modifier = Modifier.fillMaxWidth()) { termuxRun(com.baryal.invention.core.Termux.START_OPENCODE) }
                    Text(
                        "In opencode, type /connect to sign in to a provider, or use your Heros AI below.",
                        color = g.subtext, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            item {
                SectionLabel("Use your Heros AI in opencode")
                GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                    Text("Turn on the AI relay (Share files tab) and start sharing, then copy this into ~/.config/opencode/opencode.json:", color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp)
                    val host = if (tab == 1) "127.0.0.1" else (ip ?: "PHONE-IP")
                    val cfg = """{
  "${'$'}schema": "https://opencode.ai/config.json",
  "provider": {
    "heros": {
      "npm": "@ai-sdk/openai-compatible",
      "name": "Heros phone",
      "options": { "baseURL": "http://$host:$port/v1", "apiKey": "$token" },
      "models": { "${Prefs.aiModel.value}": {} }
    }
  }
}"""
                    CodeBox(cfg) { copy(ctx, "opencode config", cfg) }
                    Text("Running opencode on a PC instead? Replace 127.0.0.1 with ${ip ?: "your phone's IP"}.", color = g.subtext, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }

        if (tab == 2) {
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    Text("Reach your phone from anywhere", color = g.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "A free Cloudflare quick tunnel gives your Phone Server a public https link. No account needed.",
                        color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    SetupStep(1, "Start the Phone Server", if (running) "Running" else "Tap to start", running) { PhoneServer.start(ctx) }
                    SetupStep(2, "Termux ready", if (termux && termuxPerm) "Ready" else "Do steps 1 and 2 in the opencode tab", termux && termuxPerm) { tab = 1 }
                    Spacer(Modifier.height(10.dp))
                    GlassButton("Create public link", icon = Icons.Rounded.Dns, color = IOS.Orange, modifier = Modifier.fillMaxWidth()) {
                        if (!running) PhoneServer.start(ctx)
                        termuxRun(com.baryal.invention.core.Termux.tunnel(port))
                    }
                    Text(
                        "Termux shows a https://….trycloudflare.com link. Open it with ?k=$token on the end. Anyone with the link and code can open your files, so stop the server when you're done.",
                        color = g.subtext, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 10.dp),
                    )
                    GlassButton("Copy access code", filled = false, modifier = Modifier.padding(top = 8.dp)) { copy(ctx, "code", token) }
                }
            }
        }

        if (log.isNotEmpty()) item {
            SectionLabel("Activity")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                Text(log.takeLast(12).joinToString("\n"), color = g.subtext, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun SetupStep(n: Int, title: String, sub: String, done: Boolean, onClick: () -> Unit) {
    val g = LocalGlass.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(if (done) IOS.Green else IOS.Blue).padding(horizontal = 10.dp, vertical = 4.dp),
        ) { Text(if (done) "✓" else "$n", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = g.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = g.subtext, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun CodeBox(text: String, onCopy: () -> Unit) {
    val g = LocalGlass.current
    Text(
        text, color = g.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 17.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF0B0B10)).clickable(onClick = onCopy).padding(12.dp),
    )
}
