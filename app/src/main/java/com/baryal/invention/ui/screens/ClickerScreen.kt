package com.baryal.invention.ui.screens

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.baryal.invention.clicker.ClickerService
import com.baryal.invention.clicker.Macro
import com.baryal.invention.clicker.Macros
import com.baryal.invention.clicker.Step
import com.baryal.invention.clicker.StepType
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import com.baryal.invention.core.Shell
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.Segmented
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlin.math.roundToInt

@Composable
fun ClickerScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val state by Shell.state.collectAsState()
    val ready = state == Shell.State.READY
    val running by ClickerService.running.collectAsState()
    var interval by remember { mutableFloatStateOf(Prefs.clickInterval.value.toFloat()) }
    val repeat by Prefs.clickRepeat.flow.collectAsState()
    var macros by remember { mutableStateOf(Macros.load()) }
    var editing by remember { mutableStateOf<Pair<Int, Macro>?>(null) }

    val resume = com.baryal.invention.ui.components.rememberResumeTick()
    val a11y = remember(resume) { com.baryal.invention.clicker.TapService.enabled }
    var showA11yInfo by remember { mutableStateOf(false) }

    fun needs(): Boolean {
        if (!ready && !a11y) {
            Toast.makeText(ctx, "Connect Shizuku or turn on Accessibility mode first", Toast.LENGTH_LONG).show()
            return false
        }
        if (!Perms.canOverlay(ctx)) { Perms.requestOverlay(ctx); return false }
        return true
    }

    ToolScaffold("Auto Clicker", "Taps and swipes for you, on repeat", onBack) {
        item {
            GlassCard(Modifier.fillMaxWidth(), tint = if (ready || a11y) IOS.Green else IOS.Orange, contentPadding = 14.dp) {
                Text(
                    when {
                        a11y -> "Ready: Accessibility mode (fastest)"
                        ready -> "Ready: Shizuku mode"
                        else -> "Pick how Heros taps for you"
                    },
                    color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                )
                Text(
                    "Accessibility mode works without Shizuku and taps fastest. Shizuku mode uses ADB taps.",
                    color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!com.baryal.invention.BuildConfig.PLAY && !a11y) GlassButton("Accessibility mode", color = IOS.Green) { showA11yInfo = true }
                    if (!ready) GlassButton("Shizuku", filled = false) { onPage(ToolPage.SHIZUKU) }
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SettingRow(Icons.Rounded.TouchApp, IOS.Blue, "Floating auto clicker", "Drag the numbered circles onto what you want tapped") {}
                Spacer(Modifier.height(8.dp))
                Text(
                    if (interval.roundToInt() == 0) "Speed: 0 ms (turbo, as fast as your phone can tap)" else "Speed: a tap every ${interval.roundToInt()} ms",
                    color = g.subtext, fontSize = 13.sp,
                )
                Slider(
                    value = interval, onValueChange = { interval = if (it < 20f) 0f else it }, valueRange = 0f..2000f,
                    onValueChangeFinished = { Prefs.clickInterval.value = interval.roundToInt() },
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = IOS.Blue, inactiveTrackColor = g.chip),
                )
                Text("Stop after", color = g.subtext, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                val counts = listOf(0, 10, 50, 100, 500)
                Segmented(counts.map { if (it == 0) "Never" else "$it" }, counts.indexOf(repeat).coerceAtLeast(0), { Prefs.clickRepeat.value = counts[it] })
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 50, 100, 500, 1000).forEach { v ->
                        Text(
                            if (v == 0) "0 ms" else "$v",
                            color = if (interval.roundToInt() == v) androidx.compose.ui.graphics.Color.White else g.text,
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(if (interval.roundToInt() == v) IOS.Blue else g.chip)
                                .clickable { interval = v.toFloat(); Prefs.clickInterval.value = v }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(if (running) "Showing" else "Show clicker", icon = Icons.Rounded.PlayArrow, enabled = !running) {
                        if (needs()) {
                            ClickerService.start(ctx, ClickerService.ACTION_PANEL)
                            (ctx as? Activity)?.moveTaskToBack(true)
                        }
                    }
                    if (running) GlassButton("Close", filled = false) { ClickerService.stop(ctx) }
                }
                Text(
                    "▶ starts, ■ stops, + adds a point, − removes one, drag ⠿ to move the panel. Points are tapped in order. At 0 ms Accessibility mode reaches roughly 30 to 60 taps a second; Shizuku mode about 10 to 30.",
                    color = g.subtext, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionLabel("Macros") }
                Text("New macro", color = IOS.Blue, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.clickable {
                    editing = -1 to Macro("Macro ${macros.size + 1}", emptyList())
                })
            }
        }
        if (macros.isEmpty()) {
            item { Text("A macro is a list of taps, swipes, waits and keys that plays back on its own. Tap New macro to make one.", color = g.subtext, fontSize = 13.sp, modifier = Modifier.padding(6.dp)) }
        }
        items(macros.size) { i ->
            val m = macros[i]
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name, color = g.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("${m.steps.size} steps · ${if (m.repeat == 0) "repeats forever" else "runs ${m.repeat}×"}", color = g.subtext, fontSize = 12.sp)
                    }
                    IconButton(onClick = { editing = i to m }) { Icon(Icons.Rounded.Edit, "Edit", tint = g.subtext) }
                    IconButton(onClick = { macros = macros.filterIndexed { j, _ -> j != i }; Macros.save(macros) }) { Icon(Icons.Rounded.Delete, "Delete", tint = g.subtext) }
                    GlassButton("Run", icon = Icons.Rounded.PlayArrow, enabled = m.steps.isNotEmpty()) {
                        if (needs()) {
                            ClickerService.start(ctx, ClickerService.ACTION_MACRO, i)
                            (ctx as? Activity)?.moveTaskToBack(true)
                        }
                    }
                }
            }
        }
    }

    if (showA11yInfo) {
        AlertDialog(
            onDismissRequest = { showA11yInfo = false },
            title = { Text("Turn on Accessibility mode?") },
            text = {
                Text(
                    "Heros uses Android's Accessibility service only to tap, swipe and type where you set your auto clicker points and macros. " +
                        "It doesn't read, save or send anything on your screen.\n\nOn the next screen, open \"Heros auto clicker\" (it may be under Installed apps or Downloaded apps) and turn it on."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showA11yInfo = false
                    Perms.openSettings(ctx, android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { showA11yInfo = false }) { Text("Not now") } },
        )
    }

    editing?.let { (index, macro) ->
        MacroEditor(
            macro,
            onPickRequest = { swipe ->
                if (needs()) {
                    ClickerService.picked.value = null
                    ClickerService.start(ctx, if (swipe) ClickerService.ACTION_PICK_SWIPE else ClickerService.ACTION_PICK)
                    (ctx as? Activity)?.moveTaskToBack(true)
                }
            },
            onSave = { m ->
                macros = if (index < 0) macros + m else macros.mapIndexed { j, old -> if (j == index) m else old }
                Macros.save(macros)
                editing = null
            },
            onCancel = { editing = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MacroEditor(start: Macro, onPickRequest: (Boolean) -> Unit, onSave: (Macro) -> Unit, onCancel: () -> Unit) {
    val g = LocalGlass.current
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(start.name) }
    var steps by remember { mutableStateOf(start.steps) }
    var repeat by remember { mutableStateOf(start.repeat) }
    var pending by remember { mutableStateOf<StepType?>(null) }
    var askText by remember { mutableStateOf<StepType?>(null) }
    var textValue by remember { mutableStateOf("") }
    var pickApp by remember { mutableStateOf(false) }
    val picked by ClickerService.picked.collectAsState()

    LaunchedEffect(picked) {
        val p = picked ?: return@LaunchedEffect
        when (pending) {
            StepType.TAP -> if (p.size >= 2) steps = steps + Step(StepType.TAP, p[0], p[1])
            StepType.SWIPE -> if (p.size >= 4) steps = steps + Step(StepType.SWIPE, p[0], p[1], p[2], p[3], ms = 300)
            else -> Unit
        }
        pending = null
        ClickerService.picked.value = null
    }

    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 640.dp).clip(RoundedCornerShape(26.dp))
                .background(if (g.dark) Color(0xFF151517) else Color.White).padding(18.dp)
        ) {
            BasicTextField(
                value = name, onValueChange = { name = it }, singleLine = true,
                textStyle = TextStyle(color = g.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(IOS.Blue),
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Steps run top to bottom", color = g.subtext, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 260.dp)) {
                items(steps.size) { i ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}.", color = g.subtext, fontSize = 13.sp, modifier = Modifier.width(26.dp))
                        Text(steps[i].describe(), color = g.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("Remove", color = IOS.Red, fontSize = 12.sp, modifier = Modifier.clickable { steps = steps.filterIndexed { j, _ -> j != i } })
                    }
                }
                if (steps.isEmpty()) item { Text("No steps yet. Add some below.", color = g.subtext, fontSize = 13.sp) }
            }
            Spacer(Modifier.height(10.dp))
            Text("Add a step", color = g.subtext, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StepChip("Tap") { pending = StepType.TAP; onPickRequest(false) }
                StepChip("Swipe") { pending = StepType.SWIPE; onPickRequest(true) }
                StepChip("Wait") { askText = StepType.WAIT; textValue = "1000" }
                StepChip("Type text") { askText = StepType.TEXT; textValue = "" }
                StepChip("Back") { steps = steps + Step(StepType.BACK) }
                StepChip("Home") { steps = steps + Step(StepType.HOME) }
                StepChip("Recents") { steps = steps + Step(StepType.RECENTS) }
                StepChip("Open app") { pickApp = true }
            }
            Spacer(Modifier.height(12.dp))
            Text("Repeat", color = g.subtext, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            val reps = listOf(1, 5, 20, 100, 0)
            Segmented(reps.map { if (it == 0) "∞" else "$it×" }, reps.indexOf(repeat).coerceAtLeast(0), { repeat = reps[it] })
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton("Cancel", filled = false, modifier = Modifier.weight(1f)) { onCancel() }
                GlassButton("Save", modifier = Modifier.weight(1f)) { onSave(Macro(name.ifBlank { "Macro" }, steps, repeat)) }
            }
        }
    }

    askText?.let { type ->
        AlertDialog(
            onDismissRequest = { askText = null },
            title = { Text(if (type == StepType.WAIT) "Wait how long? (ms)" else "Text to type") },
            text = {
                BasicTextField(
                    value = textValue, onValueChange = { textValue = it },
                    textStyle = TextStyle(color = g.text, fontSize = 17.sp), cursorBrush = SolidColor(IOS.Blue),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(g.chip).padding(12.dp),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    steps = steps + if (type == StepType.WAIT) Step(StepType.WAIT, ms = textValue.toIntOrNull()?.coerceIn(10, 600_000) ?: 1000)
                    else Step(StepType.TEXT, text = textValue)
                    askText = null
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { askText = null }) { Text("Cancel") } },
        )
    }

    if (pickApp) {
        @Suppress("DEPRECATION")
        val apps = remember {
            val pm = ctx.packageManager
            pm.getInstalledApplications(0).filter { pm.getLaunchIntentForPackage(it.packageName) != null && (it.flags and ApplicationInfo.FLAG_SYSTEM == 0 || it.packageName.contains("camera") || it.packageName.contains("chrome")) }
                .map { it.packageName to it.loadLabel(pm).toString() }.sortedBy { it.second.lowercase() }
        }
        Dialog(onDismissRequest = { pickApp = false }) {
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).clip(RoundedCornerShape(24.dp))
                    .background(if (g.dark) Color(0xFF151517) else Color.White).padding(12.dp)
            ) {
                items(apps) { (pkg, label) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                            steps = steps + Step(StepType.APP, text = pkg)
                            pickApp = false
                        }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(pkg, 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(label, color = g.text, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StepChip(label: String, onClick: () -> Unit) {
    val g = LocalGlass.current
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(g.chip).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Add, null, tint = IOS.Blue, modifier = Modifier.padding(end = 4.dp))
        Text(label, color = g.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
