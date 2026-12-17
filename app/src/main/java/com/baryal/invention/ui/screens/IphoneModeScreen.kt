package com.baryal.invention.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import com.baryal.invention.core.Shell
import com.baryal.invention.perf.IslandService
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.Segmented
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun IphoneModeScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val state by Shell.state.collectAsState()
    val ready = state == Shell.State.READY
    val islandOn by IslandService.running.collectAsState()
    val charge by Prefs.islandCharge.flow.collectAsState()
    val battery by Prefs.islandBattery.flow.collectAsState()
    var width by remember { mutableFloatStateOf(Prefs.islandWidth.value.toFloat()) }
    var yOff by remember { mutableFloatStateOf(Prefs.islandY.value.toFloat()) }
    var anim by remember { mutableIntStateOf(-1) }

    LaunchedEffect(ready) {
        if (ready) {
            val v = Shell.exec("settings get global window_animation_scale")?.trim()?.toFloatOrNull() ?: 1f
            anim = when {
                v < 0.6f -> 1
                v < 0.95f -> 0
                else -> 2
            }
        }
    }

    ToolScaffold("iPhone Mode", "Make your Android feel like an iPhone", onBack) {
        item {
            SectionLabel("Dynamic Island")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                SettingRow(Icons.Rounded.PhoneIphone, Color(0xFF1C1C1E), "Dynamic Island", "A black pill around your camera that springs open for charging and the time") {
                    IosSwitch(islandOn, { on ->
                        if (on) {
                            if (Perms.canOverlay(ctx)) IslandService.start(ctx) else Perms.requestOverlay(ctx)
                        } else IslandService.stop(ctx)
                    })
                }
                SettingRow(Icons.Rounded.BatteryChargingFull, IOS.Green, "Charging animation", "Opens when you plug in or unplug") {
                    IosSwitch(charge, { Prefs.islandCharge.value = it })
                }
                SettingRow(Icons.Rounded.BatteryAlert, IOS.Red, "Low battery alert", "Opens at 20%") {
                    IosSwitch(battery, { Prefs.islandBattery.value = it })
                }
                val autoAlign by Prefs.islandAutoAlign.flow.collectAsState()
                SettingRow(Icons.Rounded.PhoneIphone, IOS.Blue, "Line up with camera", "Finds your front camera and centres the island on it") {
                    IosSwitch(autoAlign, { Prefs.islandAutoAlign.value = it; if (islandOn) IslandService.start(ctx, IslandService.ACTION_UPDATE) })
                }
                Spacer(Modifier.height(8.dp))
                Text("Size: ${width.roundToInt()} dp", color = g.subtext, fontSize = 13.sp)
                Slider(
                    value = width, onValueChange = { width = it }, valueRange = 70f..180f,
                    onValueChangeFinished = { Prefs.islandWidth.value = width.roundToInt(); if (islandOn) IslandService.start(ctx, IslandService.ACTION_UPDATE) },
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = IOS.Blue, inactiveTrackColor = g.chip),
                )
                Text("Fine-tune height: ${yOff.roundToInt()} (10 = default)", color = g.subtext, fontSize = 13.sp)
                Slider(
                    value = yOff, onValueChange = { yOff = it }, valueRange = 0f..40f,
                    onValueChangeFinished = { Prefs.islandY.value = yOff.roundToInt(); if (islandOn) IslandService.start(ctx, IslandService.ACTION_UPDATE) },
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = IOS.Blue, inactiveTrackColor = g.chip),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton("Preview", filled = false, enabled = islandOn) { IslandService.start(ctx, IslandService.ACTION_PREVIEW) }
                }
                Text(
                    "Works best on phones with a centred punch-hole camera. Tap the island to see the time.",
                    color = g.subtext, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        item {
            SectionLabel("Animations")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                SettingRow(Icons.Rounded.Animation, IOS.Purple, "iOS-style motion", if (ready) "Opening and closing apps, every screen" else "Needs Shizuku") {}
                Spacer(Modifier.height(6.dp))
                Segmented(listOf("iOS smooth", "Snappy", "Android"), anim.coerceAtLeast(0), { i ->
                    if (!ready) {
                        Toast.makeText(ctx, "Connect Shizuku first", Toast.LENGTH_SHORT).show()
                        return@Segmented
                    }
                    anim = i
                    val s = listOf("0.8", "0.5", "1.0")[i]
                    scope.launch {
                        Shell.exec("settings put global window_animation_scale $s; settings put global transition_animation_scale $s; settings put global animator_duration_scale $s")
                    }
                })
                Text(
                    "iOS smooth shortens Android's animations so they feel quick and fluid, like an iPhone.",
                    color = g.subtext, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        item {
            SectionLabel("More iPhone")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.Keyboard, IOS.Blue, "iPhone keyboard", "iOS look, suggestions, space-bar cursor", onClick = { onPage(ToolPage.KEYBOARD) }) { Arrow() }
                SettingRow(Icons.Rounded.FormatBold, IOS.Indigo, "Bold text & font size", "Whole-phone text like iOS Bold Text", onClick = { onPage(ToolPage.TEXT) }) { Arrow() }
                SettingRow(Icons.Rounded.TextFields, IOS.Pink, "App font", "Inter is set by default (closest to iPhone's)", onClick = { onPage(ToolPage.APPEARANCE) }) { Arrow() }
            }
        }
    }
}
