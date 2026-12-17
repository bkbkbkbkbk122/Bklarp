package com.baryal.invention.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.core.Shell
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.launch

private val presets = listOf(
    "Device props" to "getprop ro.product.model; getprop ro.build.version.release; getprop ro.build.version.security_patch",
    "Storage" to "df -h /data /sdcard 2>/dev/null",
    "Top CPU" to "top -b -n 1 -m 15",
    "Memory" to "cat /proc/meminfo | head -8",
    "Battery" to "dumpsys battery",
    "My apps" to "pm list packages -3",
    "Errors log" to "logcat -d -t 200 *:E",
    "Network" to "ip addr show wlan0 2>/dev/null; getprop net.dns1",
    "Uptime" to "uptime",
    "Thermal" to "dumpsys thermalservice | head -30",
    "Screen" to "wm size; wm density",
)

private class TermEntry(val cmd: String, output: String) {
    var output by mutableStateOf(output)
}

@Composable
fun TerminalScreen(onBack: () -> Unit) {
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val state by Shell.state.collectAsState()
    val ready = state == Shell.State.READY
    val entries = remember { mutableStateListOf<TermEntry>() }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val history = remember { mutableStateListOf<String>() }

    fun execute(cmd: String) {
        val c = cmd.trim()
        if (c.isEmpty()) return
        if (c == "clear") { entries.clear(); input = ""; return }
        val e = TermEntry(c, if (ready) "…" else "Shizuku isn't connected. Set it up in Tools → Shizuku.")
        entries.add(e)
        history.remove(c); history.add(0, c)
        input = ""
        if (!ready) return
        scope.launch {
            val out = Shell.exec("$c 2>&1") ?: "No response"
            e.output = if (out.length > 30_000) out.take(30_000) + "\n… (cut)" else out.ifBlank { "(done, no output)" }
        }
    }

    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty()) listState.animateScrollToItem(entries.size - 1)
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BackHeader("Terminal", if (ready) "ADB shell via Shizuku" else "Needs Shizuku", onBack, backLabel = "Toolbox") }
            IconButton(onClick = { entries.clear() }) { Icon(Icons.Rounded.DeleteSweep, "Clear", tint = g.subtext) }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (presets.map { it.first to it.second } + history.take(5).map { it.take(18) to it }).forEach { (label, cmd) ->
                Text(
                    label,
                    color = g.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(g.chip)
                        .clickable { execute(cmd) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        GlassCard(Modifier.fillMaxWidth().weight(1f), corner = 22.dp, contentPadding = 0.dp) {
            Box(Modifier.fillMaxSize().background(Color(0xE60B0B12))) {
                if (entries.isEmpty()) {
                    Text(
                        "Type a command below or tap a preset.\nExamples: pm list packages, settings list global, dumpsys wifi",
                        color = Color(0xFF7F8C98), fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                        modifier = Modifier.padding(14.dp),
                    )
                }
                SelectionContainer {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        itemsIndexed(entries) { _, e ->
                            Column(Modifier.padding(bottom = 12.dp)) {
                                Text("$ ${e.cmd}", color = Color(0xFF30D158), fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(e.output, color = Color(0xFFE6E6F0), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(g.chip)
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$", color = IOS.Green, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                textStyle = TextStyle(color = g.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                cursorBrush = SolidColor(IOS.Green),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { execute(input) }),
                modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            )
            IconButton(onClick = { execute(input) }) { Icon(Icons.Rounded.PlayArrow, "Run", tint = IOS.Green) }
        }
    }
}
