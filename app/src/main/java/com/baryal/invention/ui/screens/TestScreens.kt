package com.baryal.invention.ui.screens

import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.baryal.invention.R
import com.baryal.invention.security.Scanner
import com.baryal.invention.security.Signatures
import com.baryal.invention.tiles.AdblockTileService
import com.baryal.invention.tiles.BoostTileService
import com.baryal.invention.tiles.FpsTileService
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import kotlin.math.roundToInt

// =============================================================== HARDWARE TEST
@Suppress("DEPRECATION")
private fun vibrator(ctx: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
    else ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

private fun torchCamera(cm: CameraManager): String? = try {
    cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
} catch (_: Exception) {
    null
}

@Composable
fun HardwareTestScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    var screenTest by remember { mutableStateOf(false) }
    var touchTest by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    val cm = remember { ctx.getSystemService(CameraManager::class.java) }
    val camId = remember { cm?.let { torchCamera(it) } }
    val maxStrength = remember {
        if (Build.VERSION.SDK_INT >= 33 && cm != null && camId != null)
            (cm.getCameraCharacteristics(camId).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1)
        else 1
    }
    var strength by remember { mutableFloatStateOf(maxStrength.toFloat()) }
    val sensorValues = remember { mutableStateMapOf<Int, FloatArray>() }

    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { sensorValues[e.sensor.type] = e.values.clone() }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        listOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_LIGHT, Sensor.TYPE_PROXIMITY, Sensor.TYPE_MAGNETIC_FIELD).forEach { t ->
            sm?.getDefaultSensor(t)?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        }
        onDispose {
            sm?.unregisterListener(listener)
            if (torchOn && camId != null) try { cm?.setTorchMode(camId, false) } catch (_: Exception) {}
        }
    }

    fun setTorch(on: Boolean) {
        if (cm == null || camId == null) {
            Toast.makeText(ctx, "No flashlight found", Toast.LENGTH_SHORT).show(); return
        }
        try {
            if (on && Build.VERSION.SDK_INT >= 33 && maxStrength > 1) cm.turnOnTorchWithStrengthLevel(camId, strength.roundToInt().coerceIn(1, maxStrength))
            else cm.setTorchMode(camId, on)
            torchOn = on
        } catch (e: Exception) {
            Toast.makeText(ctx, "Flashlight busy: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    ToolScaffold("Hardware Test", "Check your screen, touch, speaker and sensors", onBack) {
        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                SettingRow(Icons.Rounded.Palette, IOS.Red, "Screen test", "Full-screen colours to spot dead pixels and burn-in", onClick = { screenTest = true }) { Arrow() }
                SettingRow(Icons.Rounded.TouchApp, IOS.Blue, "Multi-touch test", "See how many fingers your screen tracks", onClick = { touchTest = true }) { Arrow() }
            }
        }
        item {
            SectionLabel("Vibration & sound")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Vibration, IOS.Pink)
                    Spacer(Modifier.width(12.dp))
                    Text("Vibration", color = g.text, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton("Tap", filled = false) {
                        vibrator(ctx)?.let { v -> if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)) else v.vibrate(VibrationEffect.createOneShot(30, 255)) }
                    }
                    GlassButton("Buzz", filled = false) { vibrator(ctx)?.vibrate(VibrationEffect.createOneShot(600, 255)) }
                    GlassButton("Pattern", filled = false) {
                        vibrator(ctx)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 80, 80, 80, 80, 300), -1))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.VolumeUp, IOS.Orange)
                    Spacer(Modifier.width(12.dp))
                    Text("Speaker", color = g.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    GlassButton("Beep", filled = false) {
                        try {
                            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
                            tg.startTone(ToneGenerator.TONE_DTMF_9, 700)
                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tg.release() }, 900)
                        } catch (_: Exception) {}
                    }
                }
            }
        }
        item {
            SectionLabel("Flashlight")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                SettingRow(Icons.Rounded.FlashlightOn, IOS.Yellow, "Flashlight", if (camId == null) "Not available" else if (maxStrength > 1) "Brightness levels: $maxStrength" else null) {
                    IosSwitch(torchOn, { setTorch(it) }, enabled = camId != null)
                }
                if (maxStrength > 1) {
                    Slider(
                        value = strength,
                        onValueChange = { strength = it; if (torchOn) setTorch(true) },
                        valueRange = 1f..maxStrength.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = IOS.Yellow, inactiveTrackColor = g.chip),
                    )
                }
            }
        }
        item {
            SectionLabel("Sensors (live)")
            GlassCard(Modifier.fillMaxWidth()) {
                fun v(t: Int) = sensorValues[t]
                val acc = v(Sensor.TYPE_ACCELEROMETER)
                val gyro = v(Sensor.TYPE_GYROSCOPE)
                val mag = v(Sensor.TYPE_MAGNETIC_FIELD)
                val heading = if (acc != null && mag != null) {
                    val r = FloatArray(9)
                    val o = FloatArray(3)
                    if (SensorManager.getRotationMatrix(r, null, acc, mag)) {
                        SensorManager.getOrientation(r, o)
                        ((Math.toDegrees(o[0].toDouble()) + 360) % 360).roundToInt()
                    } else null
                } else null
                SensorLine("Accelerometer", acc?.let { "x %.1f  y %.1f  z %.1f".format(it[0], it[1], it[2]) })
                SensorLine("Gyroscope", gyro?.let { "x %.2f  y %.2f  z %.2f".format(it[0], it[1], it[2]) })
                SensorLine("Light", v(Sensor.TYPE_LIGHT)?.let { "${it[0].roundToInt()} lux" })
                SensorLine("Proximity", v(Sensor.TYPE_PROXIMITY)?.let { "${it[0]} cm" })
                if (acc != null) {
                    Spacer(Modifier.height(10.dp))
                    BubbleLevel(acc)
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Explore, IOS.Teal, size = 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (heading != null) "Compass: $heading° ${compassDir(heading)}" else "Compass: move your phone",
                        color = g.text, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (screenTest) ScreenColorTest { screenTest = false }
    if (touchTest) MultiTouchTest { touchTest = false }
}

@Composable
private fun BubbleLevel(acc: FloatArray) {
    val g = LocalGlass.current
    val tiltX = Math.toDegrees(kotlin.math.atan2(acc[0].toDouble(), acc[2].toDouble())).toFloat()
    val tiltY = Math.toDegrees(kotlin.math.atan2(acc[1].toDouble(), acc[2].toDouble())).toFloat()
    val level = kotlin.math.abs(tiltX) < 1.5f && kotlin.math.abs(tiltY) < 1.5f
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(120.dp)) {
            val r = size.minDimension / 2
            drawCircle(if (level) IOS.Green.copy(alpha = 0.25f) else g.chip, radius = r)
            drawCircle(g.subtext.copy(alpha = 0.4f), radius = r * 0.18f, style = Stroke(2f))
            val bx = center.x - (tiltX / 30f).coerceIn(-1f, 1f) * (r - r * 0.16f)
            val by = center.y + (tiltY / 30f).coerceIn(-1f, 1f) * (r - r * 0.16f)
            drawCircle(if (level) IOS.Green else IOS.Yellow, radius = r * 0.16f, center = Offset(bx, by))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(if (level) "Level ✓" else "Bubble level", color = if (level) IOS.Green else g.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Left/right ${"%.1f".format(tiltX)}°", color = g.subtext, fontSize = 13.sp)
            Text("Front/back ${"%.1f".format(tiltY)}°", color = g.subtext, fontSize = 13.sp)
            Text("Lay the phone flat on a surface", color = g.subtext, fontSize = 11.sp)
        }
    }
}

private fun compassDir(d: Int) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[((d + 22) % 360) / 45]

@Composable
private fun SensorLine(name: String, value: String?) {
    val g = LocalGlass.current
    Row(Modifier.padding(vertical = 4.dp)) {
        Text(name, color = g.subtext, fontSize = 13.sp, modifier = Modifier.width(110.dp))
        Text(value ?: "not available", color = g.text, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun ScreenColorTest(onDone: () -> Unit) {
    val colors = listOf(Color.Red, Color.Green, Color.Blue, Color.White, Color.Black, Color(0xFF808080))
    var i by remember { mutableIntStateOf(0) }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(colors[i])
                .clickable { if (i < colors.size - 1) i++ else onDone() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (i == 0) Text("Tap to go to the next colour", color = Color.White, modifier = Modifier.padding(48.dp))
        }
    }
}

@Composable
private fun MultiTouchTest(onDone: () -> Unit) {
    val points = remember { mutableStateMapOf<Long, Offset>() }
    var maxSeen by remember { mutableIntStateOf(0) }
    val palette = listOf(IOS.Red, IOS.Blue, IOS.Green, IOS.Orange, IOS.Purple, IOS.Pink, IOS.Teal, IOS.Yellow, IOS.Indigo, Color.White)
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF07070F))) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                points.clear()
                                event.changes.filter { it.pressed }.forEach { points[it.id.value] = it.position }
                                if (points.size > maxSeen) maxSeen = points.size
                            } while (event.changes.any { it.pressed })
                            points.clear()
                        }
                    }
            ) {
                points.values.forEachIndexed { idx, p ->
                    val c = palette[idx % palette.size]
                    drawCircle(c.copy(alpha = 0.25f), radius = 120f, center = p)
                    drawCircle(c, radius = 120f, center = p, style = Stroke(6f))
                    drawLine(c.copy(alpha = 0.4f), Offset(p.x, 0f), Offset(p.x, size.height), 2f)
                    drawLine(c.copy(alpha = 0.4f), Offset(0f, p.y), Offset(size.width, p.y), 2f)
                }
            }
            Column(Modifier.statusBarsPadding().padding(24.dp)) {
                Text("${points.size} touching", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text("Most at once: $maxSeen", color = Color.White.copy(alpha = 0.7f))
            }
            Text(
                "Close", color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.15f))
                    .clickable { onDone() }
                    .padding(horizontal = 28.dp, vertical = 12.dp),
            )
        }
    }
}

// =============================================================== NETWORK TEST
private data class NetInfo(val type: String, val ips: List<String>, val dns: List<String>, val privateDns: String?, val downKbps: Int, val upKbps: Int)

private fun readNet(ctx: Context): NetInfo? {
    val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
    val n = cm.activeNetwork ?: return null
    val caps = cm.getNetworkCapabilities(n)
    val lp = cm.getLinkProperties(n)
    val type = when {
        caps == null -> "Unknown"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Other"
    }
    return NetInfo(
        type = type,
        ips = lp?.linkAddresses?.map { it.address.hostAddress ?: "" }.orEmpty(),
        dns = lp?.dnsServers?.map { it.hostAddress ?: "" }.orEmpty(),
        privateDns = if (Build.VERSION.SDK_INT >= 28) lp?.privateDnsServerName else null,
        downKbps = caps?.linkDownstreamBandwidthKbps ?: 0,
        upKbps = caps?.linkUpstreamBandwidthKbps ?: 0,
    )
}

@Composable
fun NetworkTestScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    val net by produceState<NetInfo?>(null, refresh) { value = withContext(Dispatchers.IO) { readNet(ctx) } }
    var phase by remember { mutableStateOf("") }
    var ping by remember { mutableStateOf<Int?>(null) }
    var down by remember { mutableStateOf<Double?>(null) }
    var up by remember { mutableStateOf<Double?>(null) }
    var live by remember { mutableStateOf(0.0) }
    var running by remember { mutableStateOf(false) }

    fun startTest() {
        running = true; ping = null; down = null; up = null; live = 0.0
        scope.launch {
            try {
                phase = "Ping"
                ping = withContext(Dispatchers.IO) {
                    val times = (1..5).mapNotNull {
                        try {
                            val t0 = SystemClock.elapsedRealtime()
                            val c = URL("https://speed.cloudflare.com/__down?bytes=0").openConnection() as HttpURLConnection
                            c.connectTimeout = 5000; c.readTimeout = 5000; c.useCaches = false
                            c.inputStream.use { it.readBytes() }
                            c.disconnect()
                            (SystemClock.elapsedRealtime() - t0).toInt()
                        } catch (_: Exception) { null }
                    }
                    times.sorted().getOrNull(times.size / 2)
                }
                phase = "Download"
                down = withContext(Dispatchers.IO) {
                    val c = URL("https://speed.cloudflare.com/__down?bytes=50000000").openConnection() as HttpURLConnection
                    c.connectTimeout = 8000; c.readTimeout = 8000; c.useCaches = false
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    val t0 = SystemClock.elapsedRealtime()
                    c.inputStream.use { input ->
                        while (isActive) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            total += n
                            val dt = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1)
                            live = total * 8.0 / dt / 1000.0
                            if (dt > 10_000) break
                        }
                    }
                    c.disconnect()
                    total * 8.0 / (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1) / 1000.0
                }
                phase = "Upload"
                live = 0.0
                up = withContext(Dispatchers.IO) {
                    val size = 10_000_000
                    val c = URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection
                    c.doOutput = true; c.requestMethod = "POST"; c.connectTimeout = 8000; c.readTimeout = 15000
                    c.setFixedLengthStreamingMode(size)
                    val chunk = ByteArray(64 * 1024)
                    var sent = 0
                    val t0 = SystemClock.elapsedRealtime()
                    c.outputStream.use { out ->
                        while (sent < size) {
                            val n = minOf(chunk.size, size - sent)
                            out.write(chunk, 0, n)
                            sent += n
                            val dt = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1)
                            live = sent * 8.0 / dt / 1000.0
                        }
                    }
                    c.responseCode
                    c.disconnect()
                    sent * 8.0 / (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1) / 1000.0
                }
                phase = "Done"
            } catch (e: Exception) {
                phase = "Failed: ${e.message ?: "no connection"}"
            }
            running = false
        }
    }

    ToolScaffold("Network", "Connection info & speed test", onBack) {
        item {
            GlassCard(Modifier.fillMaxWidth(), tint = IOS.Teal) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (running && (phase == "Download" || phase == "Upload")) "%.1f".format(live) else down?.let { "%.1f".format(it) } ?: "--",
                        color = g.text, fontSize = 60.sp, fontWeight = FontWeight.Black,
                    )
                    Text(if (running) "$phase · Mbps" else if (phase.startsWith("Failed")) phase else "Mbps download", color = g.subtext, fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        SpeedStat(Icons.Rounded.Speed, "Ping", ping?.let { "$it ms" })
                        SpeedStat(Icons.Rounded.Download, "Down", down?.let { "%.1f".format(it) })
                        SpeedStat(Icons.Rounded.Upload, "Up", up?.let { "%.1f".format(it) })
                    }
                    Spacer(Modifier.height(16.dp))
                    GlassButton(if (running) "Testing…" else "Start test", icon = Icons.Rounded.Bolt, color = IOS.Teal, enabled = !running) { startTest() }
                    Spacer(Modifier.height(6.dp))
                    Text("Uses about 60 MB of data", color = g.subtext, fontSize = 11.sp)
                }
            }
        }
        item {
            val n = net
            SectionLabel("Connection")
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Router, IOS.Blue)
                    Spacer(Modifier.width(12.dp))
                    Text(n?.type ?: "Offline", color = g.text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Text("Refresh", color = IOS.Blue, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { refresh++ })
                }
                if (n != null) {
                    Spacer(Modifier.height(8.dp))
                    SensorLine("IP", n.ips.joinToString("\n").ifEmpty { "-" })
                    SensorLine("DNS", n.dns.joinToString("\n").ifEmpty { "-" })
                    SensorLine("Private DNS", n.privateDns ?: "off")
                    if (n.downKbps > 0) SensorLine("Link speed", "↓ ${n.downKbps / 1000} / ↑ ${n.upKbps / 1000} Mbps (estimate)")
                }
            }
        }
    }
}

@Composable
private fun SpeedStat(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String?) {
    val g = LocalGlass.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.material3.Icon(icon, null, tint = IOS.Teal)
        Text(value ?: "--", color = g.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(label, color = g.subtext, fontSize = 12.sp)
    }
}

// =============================================================== UTILITIES
private fun generatePassword(len: Int, symbols: Boolean, numbers: Boolean): String {
    val chars = buildString {
        append("abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ")
        if (numbers) append("23456789")
        if (symbols) append("!@#\$%^&*-_=+?")
    }
    val r = SecureRandom()
    return (1..len).map { chars[r.nextInt(chars.length)] }.joinToString("")
}

private data class FileCheck(val name: String, val size: Long, val sha256: String, val verdict: String, val bad: Boolean)

@Composable
fun UtilitiesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    var len by remember { mutableFloatStateOf(16f) }
    var symbols by remember { mutableStateOf(true) }
    var numbers by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf(generatePassword(16, true, true)) }
    var check by remember { mutableStateOf<FileCheck?>(null) }
    var checking by remember { mutableStateOf(false) }

    fun copy(text: String) {
        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("copy", text))
        Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        checking = true
        scope.launch {
            check = withContext(Dispatchers.IO) {
                try {
                    val tmp = File(ctx.cacheDir, "check.bin")
                    ctx.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    val hash = Scanner.sha256(tmp) ?: ""
                    val head = if (tmp.length() in 68..256) tmp.readBytes().toString(Charsets.ISO_8859_1) else ""
                    val name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
                    val size = tmp.length()
                    tmp.delete()
                    when {
                        hash in Signatures.hashes -> FileCheck(name, size, hash, "Known virus! Delete this file.", true)
                        head.startsWith(Signatures.eicar) -> FileCheck(name, size, hash, "EICAR test virus (harmless test file)", true)
                        else -> FileCheck(name, size, hash, "Not on the virus list", false)
                    }
                } catch (e: Exception) {
                    FileCheck("Error", 0, "", e.message ?: "Couldn't read file", true)
                }
            }
            checking = false
        }
    }

    ToolScaffold("Utilities", null, onBack) {
        item {
            SectionLabel("Password generator")
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Password, IOS.Purple)
                    Spacer(Modifier.width(12.dp))
                    Text(password, color = g.text, fontFamily = FontFamily.Monospace, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text("Length ${len.roundToInt()}", color = g.subtext, fontSize = 13.sp)
                Slider(
                    value = len, onValueChange = { len = it; password = generatePassword(it.roundToInt(), symbols, numbers) },
                    valueRange = 8f..40f,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = IOS.Purple, inactiveTrackColor = g.chip),
                )
                SettingRow(Icons.Rounded.Key, IOS.Orange, "Symbols") { IosSwitch(symbols, { symbols = it; password = generatePassword(len.roundToInt(), it, numbers) }) }
                SettingRow(Icons.Rounded.Fingerprint, IOS.Blue, "Numbers") { IosSwitch(numbers, { numbers = it; password = generatePassword(len.roundToInt(), symbols, it) }) }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton("New", icon = Icons.Rounded.Refresh, filled = false) { password = generatePassword(len.roundToInt(), symbols, numbers) }
                    GlassButton("Copy", icon = Icons.Rounded.ContentCopy, color = IOS.Purple) { copy(password) }
                }
            }
        }
        item {
            SectionLabel("File virus check")
            GlassCard(Modifier.fillMaxWidth()) {
                SettingRow(Icons.Rounded.Shield, IOS.Green, "Check any file", "Gets its SHA-256 fingerprint and checks it against the virus list") {}
                Spacer(Modifier.height(8.dp))
                GlassButton(if (checking) "Checking…" else "Pick a file", icon = Icons.Rounded.GppGood, color = IOS.Green, enabled = !checking) { picker.launch(arrayOf("*/*")) }
                check?.let { c ->
                    Spacer(Modifier.height(12.dp))
                    Text(c.verdict, color = if (c.bad) IOS.Red else IOS.Green, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("${c.name} · ${formatBytes(c.size)}", color = g.subtext, fontSize = 12.sp)
                    if (c.sha256.isNotEmpty()) {
                        Text(c.sha256, color = g.text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp).clickable { copy(c.sha256) })
                        Text("Tap the hash to copy it", color = g.subtext, fontSize = 11.sp)
                    }
                }
            }
        }
        item {
            SectionLabel("Quick Settings tiles")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                Text(
                    "Add Baryal tiles to your swipe-down panel." + if (Build.VERSION.SDK_INT < 33) " Swipe down → edit (pencil) → drag them in." else "",
                    color = g.subtext, fontSize = 13.sp, modifier = Modifier.padding(6.dp),
                )
                TileRow(ctx, Icons.Rounded.Speed, IOS.Pink, "FPS meter", FpsTileService::class.java, R.drawable.ic_tile_fps)
                TileRow(ctx, Icons.Rounded.Bolt, IOS.Green, "Boost", BoostTileService::class.java, R.drawable.ic_tile_boost)
                TileRow(ctx, Icons.Rounded.Shield, IOS.Red, "Ad blocker", AdblockTileService::class.java, R.drawable.ic_notification)
            }
        }
    }
}

@Composable
private fun TileRow(ctx: Context, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, label: String, cls: Class<*>, iconRes: Int) {
    SettingRow(icon, color, label, null) {
        if (Build.VERSION.SDK_INT >= 33) {
            GlassButton("Add", filled = false) {
                val sbm = ctx.getSystemService(StatusBarManager::class.java)
                sbm?.requestAddTileService(
                    ComponentName(ctx, cls), label, Icon.createWithResource(ctx, iconRes), ctx.mainExecutor,
                ) { result ->
                    val msg = when (result) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Tile added ✓"
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Already added"
                        else -> "Not added"
                    }
                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Suppress("unused")
private val keepWidgetsIcon = Icons.Rounded.Widgets
