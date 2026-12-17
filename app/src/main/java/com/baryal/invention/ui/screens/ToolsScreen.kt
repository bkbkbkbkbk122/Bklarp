package com.baryal.invention.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardCapslock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.BuildConfig
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import com.baryal.invention.core.Shell
import com.baryal.invention.text.FancyText
import com.baryal.invention.ui.components.Chip
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.LargeTitle
import com.baryal.invention.ui.components.ScreenPadding
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.Segmented
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.components.rememberResumeTick
import com.baryal.invention.ui.theme.AppFonts
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.launch

enum class ToolPage {
    HUB, SHIZUKU, TEXT, KEYBOARD, APPEARANCE,
    TOOLBOX, APPS, TERMINAL,
    DEVICE_INFO, PRIVACY, CLEANER, HW_TEST, NET_TEST, UTILITIES,
    SECURITY, LINK, GAMES, SCREEN_TIME, QR, DOC_TERMS, DOC_PRIVACY, DOC_LICENSES,
    FILE_CHECK, IPHONE, CODE, CLICKER, SPACE,
}

/** Standard tool page: back button, big title, scrolling content. */
@Composable
fun ToolScaffold(title: String, subtitle: String?, onBack: () -> Unit, backLabel: String = "Tools", content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { BackHeader(title, subtitle, onBack, backLabel) }
        content()
    }
}

@Composable
fun ToolsScreen(page: ToolPage, onPage: (ToolPage) -> Unit) {
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (targetState != ToolPage.HUB) {
                (slideInHorizontally(tween(240)) { it / 5 } + fadeIn(tween(200))) togetherWith fadeOut(tween(120))
            } else {
                (slideInHorizontally(tween(240)) { -it / 5 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(120)))
            }
        },
        label = "toolpage",
    ) { p ->
        val back = { onPage(ToolPage.HUB) }
        val toToolbox = { onPage(ToolPage.TOOLBOX) }
        when (p) {
            ToolPage.TOOLBOX -> ShizukuToolboxScreen(back, onPage)
            ToolPage.APPS -> AppManagerScreen(toToolbox)
            ToolPage.TERMINAL -> TerminalScreen(toToolbox)
            ToolPage.DEVICE_INFO -> DeviceInfoScreen(back)
            ToolPage.PRIVACY -> PrivacyScreen(back)
            ToolPage.CLEANER -> CleanerScreen(back)
            ToolPage.HW_TEST -> HardwareTestScreen(back)
            ToolPage.NET_TEST -> NetworkTestScreen(back)
            ToolPage.UTILITIES -> UtilitiesScreen(back)
            ToolPage.SECURITY -> SecurityCheckupScreen(back, onPage)
            ToolPage.LINK -> LinkCheckerScreen(back)
            ToolPage.GAMES -> GameBoosterScreen(back, onPage)
            ToolPage.SCREEN_TIME -> ScreenTimeScreen(back)
            ToolPage.QR -> QrScreen(back, onPage)
            ToolPage.FILE_CHECK -> FileCheckScreen(back)
            ToolPage.CODE -> CodeScreen(back)
            ToolPage.CLICKER -> ClickerScreen(back, onPage)
            ToolPage.SPACE -> SpaceScreen(back, onPage)
            ToolPage.IPHONE -> IphoneModeScreen(back, onPage)
            ToolPage.DOC_TERMS -> LegalScreen("TERMS.md", back)
            ToolPage.DOC_PRIVACY -> LegalScreen("PRIVACY.md", back)
            ToolPage.DOC_LICENSES -> LegalScreen("LICENSES.md", back)
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = ScreenPadding,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (p) {
                    ToolPage.SHIZUKU -> shizukuPage(back)
                    ToolPage.TEXT -> textPage(back)
                    ToolPage.KEYBOARD -> keyboardPage(back)
                    ToolPage.APPEARANCE -> appearancePage(back)
                    else -> hub(onPage)
                }
            }
        }
    }
}

@Composable
fun BackHeader(title: String, subtitle: String?, onBack: () -> Unit, backLabel: String = "Tools") {
    Column {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onBack)
                .padding(end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = IOS.Blue)
            Spacer(Modifier.width(4.dp))
            Text(backLabel, color = IOS.Blue, fontSize = 17.sp)
        }
        Spacer(Modifier.height(6.dp))
        LargeTitle(title, subtitle)
    }
}

@Composable
fun Arrow() {
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LocalGlass.current.subtext)
}

// ------------------------------------------------------------------ HUB
private fun LazyListScope.hub(onPage: (ToolPage) -> Unit) {
    item { LargeTitle("Tools", "Everything else, in one place") }
    item {
        SectionLabel("Security")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
            SettingRow(Icons.Rounded.VerifiedUser, IOS.Green, "Security Checkup", "Your phone's safety score and fixes", onClick = { onPage(ToolPage.SECURITY) }) { Arrow() }
            SettingRow(Icons.Rounded.FindInPage, IOS.Teal, "File Checker", "What a file really is, and if it's dangerous", onClick = { onPage(ToolPage.FILE_CHECK) }) { Arrow() }
            SettingRow(Icons.Rounded.Link, IOS.Red, "Link Checker", "Spot scam and phishing links before you tap", onClick = { onPage(ToolPage.LINK) }) { Arrow() }
            SettingRow(Icons.Rounded.PrivacyTip, IOS.Orange, "Privacy Check", "Which apps can use your camera, mic, location", onClick = { onPage(ToolPage.PRIVACY) }) { Arrow() }
        }
    }
    item {
        SectionLabel("Everyday")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
            SettingRow(Icons.Rounded.TouchApp, IOS.Orange, "Auto Clicker & Macros", "Tap and swipe for you, on repeat", onClick = { onPage(ToolPage.CLICKER) }) { Arrow() }
            SettingRow(Icons.Rounded.Layers, IOS.Indigo, "Heros Space", "A separate, isolated space for apps (second accounts, risky apps)", onClick = { onPage(ToolPage.SPACE) }) { Arrow() }
            SettingRow(Icons.Rounded.Code, IOS.Green, "Code Editor", "Write and run JavaScript and HTML", onClick = { onPage(ToolPage.CODE) }) { Arrow() }
            SettingRow(Icons.Rounded.PhoneIphone, IOS.Blue, "iPhone Mode", "Dynamic Island, iOS animations, keyboard, fonts", onClick = { onPage(ToolPage.IPHONE) }) { Arrow() }
            SettingRow(Icons.Rounded.SportsEsports, IOS.Pink, "Game Booster", "Boost and launch games in one tap", onClick = { onPage(ToolPage.GAMES) }) { Arrow() }
            SettingRow(Icons.Rounded.HourglassBottom, IOS.Indigo, "Screen Time", "How long you spend in each app", onClick = { onPage(ToolPage.SCREEN_TIME) }) { Arrow() }
            SettingRow(Icons.Rounded.QrCodeScanner, IOS.Blue, "QR Scanner & Maker", "Scan any code or make your own", onClick = { onPage(ToolPage.QR) }) { Arrow() }
            SettingRow(Icons.Rounded.CleaningServices, IOS.Green, "Storage Cleaner", "Junk, big files, old APKs", onClick = { onPage(ToolPage.CLEANER) }) { Arrow() }
            SettingRow(Icons.Rounded.NetworkCheck, IOS.Teal, "Speed Test", "Ping, download, upload", onClick = { onPage(ToolPage.NET_TEST) }) { Arrow() }
            SettingRow(Icons.Rounded.Keyboard, IOS.Blue, "iPhone Keyboard", "iOS-style keyboard for your whole phone", onClick = { onPage(ToolPage.KEYBOARD) }) { Arrow() }
            SettingRow(Icons.Rounded.TextFields, IOS.Purple, "Text & Font Changer", "Fancy fonts, system text size", onClick = { onPage(ToolPage.TEXT) }) { Arrow() }
        }
    }
    item {
        val state by Shell.state.collectAsState()
        SectionLabel("Shizuku power tools")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
            SettingRow(Icons.Rounded.Build, IOS.Orange, "Shizuku Toolbox", "Toggles, DNS, density, reboot menu and more", onClick = { onPage(ToolPage.TOOLBOX) }) { Arrow() }
            SettingRow(Icons.Rounded.Apps, IOS.Blue, "App Manager", "Freeze, debloat, force stop, block background", onClick = { onPage(ToolPage.APPS) }) { Arrow() }
            SettingRow(Icons.Rounded.Terminal, IOS.Green, "Terminal", "Run any ADB shell command", onClick = { onPage(ToolPage.TERMINAL) }) { Arrow() }
            SettingRow(
                Icons.Rounded.Usb, if (state == Shell.State.READY) IOS.Green else IOS.Orange,
                "Shizuku setup",
                if (state == Shell.State.READY) "Connected" else "Not connected · tap to set up",
                onClick = { onPage(ToolPage.SHIZUKU) },
            ) { Arrow() }
        }
    }
    item {
        SectionLabel("Device")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
            SettingRow(Icons.Rounded.PhoneAndroid, IOS.Indigo, "Device Info", "Specs, battery health, storage", onClick = { onPage(ToolPage.DEVICE_INFO) }) { Arrow() }
            SettingRow(Icons.Rounded.Sensors, IOS.Pink, "Hardware Test", "Screen, touch, vibration, flashlight, level", onClick = { onPage(ToolPage.HW_TEST) }) { Arrow() }
            SettingRow(Icons.Rounded.Handyman, IOS.Purple, "Utilities", "Passwords, file check, Quick Settings tiles", onClick = { onPage(ToolPage.UTILITIES) }) { Arrow() }
            SettingRow(Icons.Rounded.Palette, IOS.Pink, "Appearance", "Black, liquid or light theme and app font", onClick = { onPage(ToolPage.APPEARANCE) }) { Arrow() }
        }
    }
    item {
        val g = LocalGlass.current
        SectionLabel("About")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                IconBadge(Icons.Rounded.Info, IOS.Indigo)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Heros", color = g.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Version ${BuildConfig.VERSION_NAME}${if (BuildConfig.PLAY) " · Play" else ""}", color = g.subtext, fontSize = 13.sp)
                }
            }
            SettingRow(Icons.Rounded.Description, IOS.Blue, "Terms of Service", null, onClick = { onPage(ToolPage.DOC_TERMS) }) { Arrow() }
            SettingRow(Icons.Rounded.Lock, IOS.Green, "Privacy Policy", null, onClick = { onPage(ToolPage.DOC_PRIVACY) }) { Arrow() }
            SettingRow(Icons.Rounded.Code, IOS.Orange, "Open-source licenses", null, onClick = { onPage(ToolPage.DOC_LICENSES) }) { Arrow() }
        }
    }
}

// ------------------------------------------------------------------ SHIZUKU
private fun LazyListScope.shizukuPage(onBack: () -> Unit) {
    item { BackHeader("Shizuku", "ADB powers without root", onBack) }
    item {
        val ctx = LocalContext.current
        val g = LocalGlass.current
        val state by Shell.state.collectAsState()
        rememberResumeTick()
        val (color, label) = when (state) {
            Shell.State.READY -> IOS.Green to "Connected"
            Shell.State.NO_PERMISSION -> IOS.Orange to "Needs permission"
            Shell.State.CONNECTING -> IOS.Blue to "Connecting…"
            Shell.State.NOT_INSTALLED -> IOS.Red to "Shizuku not installed"
            Shell.State.NOT_RUNNING -> IOS.Orange to "Shizuku not running"
        }
        GlassCard(Modifier.fillMaxWidth(), tint = color) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Usb, color, size = 44.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, color = g.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Status", color = g.subtext, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            when (state) {
                Shell.State.NOT_INSTALLED -> GlassButton("Get Shizuku", modifier = Modifier.fillMaxWidth(), color = color) {
                    Perms.openUrl(ctx, "https://play.google.com/store/apps/details?id=${Shell.SHIZUKU_PACKAGE}")
                }
                Shell.State.NOT_RUNNING -> GlassButton("Open Shizuku to start it", modifier = Modifier.fillMaxWidth(), color = color) {
                    ctx.packageManager.getLaunchIntentForPackage(Shell.SHIZUKU_PACKAGE)?.let { ctx.startActivity(it) }
                }
                Shell.State.NO_PERMISSION -> GlassButton("Allow access", modifier = Modifier.fillMaxWidth(), color = color) { Shell.requestPermission() }
                Shell.State.CONNECTING -> GlassButton("Retry", modifier = Modifier.fillMaxWidth(), filled = false) { Shell.refresh() }
                Shell.State.READY -> {
                    val scope = rememberCoroutineScope()
                    var test by remember { mutableStateOf<String?>(null) }
                    GlassButton("Test connection", modifier = Modifier.fillMaxWidth(), filled = false) {
                        test = "Testing…"
                        scope.launch {
                            val out = Shell.exec("id")
                            test = if (out != null && out.contains("uid=")) "Works. ${out.trim().substringBefore(" groups")}\nRoute: ${Shell.route}"
                            else "No answer from Shizuku. ${Shell.lastError ?: ""}\nOpen Shizuku and make sure it says Running."
                        }
                    }
                    test?.let { Text(it, color = g.subtext, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp)) }
                }
            }
        }
    }
    item {
        val ctx = LocalContext.current
        val g = LocalGlass.current
        SectionLabel("Start it with Wireless debugging")
        GlassCard(Modifier.fillMaxWidth()) {
            val steps = listOf(
                "Install Shizuku from the Play Store (or its GitHub page).",
                "Turn on Developer options: Settings → About phone → tap Build number 7 times.",
                "Connect to Wi-Fi, then turn on Developer options → Wireless debugging.",
                "Open Shizuku → Start via Wireless debugging → Pairing, and enter the pairing code from the notification.",
                "Tap Start in Shizuku, come back here and tap Allow access.",
            )
            steps.forEachIndexed { i, s ->
                Row(Modifier.padding(vertical = 6.dp)) {
                    Text(
                        "${i + 1}",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.size(24.dp).clip(CircleShape).background(IOS.Blue).padding(top = 3.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(s, color = g.text, fontSize = 14.sp, lineHeight = 19.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton("Developer options", icon = Icons.Rounded.DeveloperMode, filled = false) {
                    Perms.openSettings(ctx, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                }
                GlassButton("Wi-Fi", icon = Icons.Rounded.Wifi, filled = false) {
                    Perms.openSettings(ctx, Settings.ACTION_WIFI_SETTINGS)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Wireless debugging turns off when you restart the phone, so start Shizuku again after a reboot.", color = g.subtext, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
    item {
        val g = LocalGlass.current
        SectionLabel("What it unlocks")
        GlassCard(Modifier.fillMaxWidth()) {
            listOf(
                "Real FPS in any game or app",
                "CPU speed on phones that hide it",
                "Boost: clear background apps",
                "Lock max refresh rate, animation speed",
                "System-wide text size",
                "One-tap iPhone keyboard setup",
            ).forEach {
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = IOS.Green, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(it, color = g.text, fontSize = 14.sp)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ TEXT
private fun LazyListScope.textPage(onBack: () -> Unit) {
    item { BackHeader("Text Changer", "Fonts that paste anywhere", onBack) }
    item {
        val ctx = LocalContext.current
        val g = LocalGlass.current
        var input by remember { mutableStateOf("Heros") }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
            Text("Type something", color = g.subtext, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                textStyle = TextStyle(color = g.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(IOS.Blue),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(g.chip)
                    .padding(14.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 8.dp) {
            FancyText.styles.forEach { style ->
                val out = remember(input, style) { style.convert(input.ifEmpty { "Baryal" }) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { copy(ctx, out) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(style.name, color = g.subtext, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(out, color = g.text, fontSize = 18.sp, maxLines = 2)
                    }
                    Icon(Icons.Rounded.ContentCopy, "Copy", tint = IOS.Blue, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    item {
        val ctx = LocalContext.current
        val g = LocalGlass.current
        val scope = rememberCoroutineScope()
        val state by Shell.state.collectAsState()
        val current = remember { Settings.System.getFloat(ctx.contentResolver, Settings.System.FONT_SCALE, 1f) }
        var scale by remember { mutableFloatStateOf(current) }
        SectionLabel("System text size")
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.FormatSize, IOS.Orange)
                Spacer(Modifier.width(12.dp))
                Text("Text size ${"%.2f".format(scale)}×", color = g.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Chip(if (state == Shell.State.READY) "Shizuku" else "Needs Shizuku")
            }
            Text("Aa  The quick brown fox", color = g.text, fontSize = (16 * scale).sp, modifier = Modifier.padding(vertical = 10.dp))
            Slider(
                value = scale,
                onValueChange = { scale = it },
                valueRange = 0.8f..1.6f,
                steps = 15,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = IOS.Blue, inactiveTrackColor = g.chip),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton("Apply to phone", enabled = state == Shell.State.READY) {
                    scope.launch {
                        Shell.exec("settings put system font_scale $scale")
                        Toast.makeText(ctx, "Text size set to ${"%.2f".format(scale)}×", Toast.LENGTH_SHORT).show()
                    }
                }
                GlassButton("Reset", filled = false, enabled = state == Shell.State.READY) {
                    scale = 1f
                    scope.launch { Shell.exec("settings put system font_scale 1.0") }
                }
            }
        }
    }
    item {
        val ctx = LocalContext.current
        val g = LocalGlass.current
        val scope = rememberCoroutineScope()
        val state by Shell.state.collectAsState()
        val ready = state == Shell.State.READY
        var bold by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(ready) {
            if (ready) bold = (Shell.exec("settings get secure font_weight_adjustment")?.trim()?.toIntOrNull() ?: 0) > 0
        }
        SectionLabel("Whole-phone font")
        GlassCard(Modifier.fillMaxWidth()) {
            SettingRow(Icons.Rounded.FormatBold, IOS.Blue, "Bold text everywhere", if (Build.VERSION.SDK_INT >= 31) "Makes every app's text heavier, like iPhone Bold Text" else "Needs Android 12 or newer") {
                IosSwitch(bold, { on ->
                    bold = on
                    scope.launch { Shell.exec("settings put secure font_weight_adjustment ${if (on) 300 else 0}") }
                }, enabled = ready && Build.VERSION.SDK_INT >= 31)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.FontDownload, IOS.Purple)
                Spacer(Modifier.width(12.dp))
                Text("Change the font style", color = g.text, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Android doesn't let any app swap the system typeface, even with Shizuku (only root can). " +
                    "Your phone's own settings can: Samsung → Display → Font size and style; Xiaomi, Oppo, Vivo → Themes app; Pixel → Wallpaper & style. " +
                    "Heros itself uses Inter, the closest free font to the iPhone's.",
                color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton("Open font settings", filled = false) { openFontSettings(ctx) }
            }
        }
    }
}

/** Opens the phone's font picker where one exists (Samsung), otherwise Display settings. */
private fun openFontSettings(ctx: android.content.Context) {
    val tries = listOf(
        android.content.Intent().setClassName("com.android.settings", "com.android.settings.Settings\$FontStyleSettingsActivity"),
        android.content.Intent().setClassName("com.android.settings", "com.android.settings.Settings\$FontSizeSettingsActivity"),
        android.content.Intent(Settings.ACTION_DISPLAY_SETTINGS),
    )
    for (i in tries) {
        try {
            ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return
        } catch (_: Exception) {
        }
    }
}

private fun copy(ctx: android.content.Context, text: String) {
    val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("text", text))
    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
}

// ------------------------------------------------------------------ KEYBOARD
private fun LazyListScope.keyboardPage(onBack: () -> Unit) {
    item { BackHeader("iPhone Keyboard", "iOS look on your Android", onBack) }
    item {
        val ctx = LocalContext.current
        val g = LocalGlass.current
        val scope = rememberCoroutineScope()
        val tick = rememberResumeTick()
        val state by Shell.state.collectAsState()
        val enabled = remember(tick) { Perms.isKeyboardEnabled(ctx) }
        val isDefault = remember(tick) { Perms.isKeyboardDefault(ctx) }
        GlassCard(Modifier.fillMaxWidth(), tint = if (isDefault) IOS.Green else IOS.Blue) {
            StepRow(1, "Turn on Heros Keyboard", enabled) { Perms.openSettings(ctx, Settings.ACTION_INPUT_METHOD_SETTINGS) }
            StepRow(2, "Switch to it", isDefault) {
                ctx.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
            }
            if (state == Shell.State.READY && !isDefault) {
                Spacer(Modifier.height(8.dp))
                GlassButton("One-tap setup (Shizuku)", icon = Icons.Rounded.AutoAwesome, modifier = Modifier.fillMaxWidth()) {
                    scope.launch {
                        val id = Perms.keyboardId(ctx)
                        Shell.exec("ime enable $id; ime set $id")
                        Toast.makeText(ctx, "Heros Keyboard is on", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            var test by remember { mutableStateOf("") }
            TextField(
                value = test,
                onValueChange = { test = it },
                placeholder = { Text("Tap here to try it") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = g.chip, unfocusedContainerColor = g.chip,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = g.text, unfocusedTextColor = g.text,
                ),
            )
        }
    }
    item {
        val kbTheme by Prefs.kbTheme.flow.collectAsState()
        val haptics by Prefs.kbHaptics.flow.collectAsState()
        val sound by Prefs.kbSound.flow.collectAsState()
        val autoCap by Prefs.kbAutoCap.flow.collectAsState()
        val dbl by Prefs.kbDoubleSpace.flow.collectAsState()
        SectionLabel("Keyboard style")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
            Segmented(listOf("Auto", "Light", "Dark"), kbTheme, { Prefs.kbTheme.value = it })
            Spacer(Modifier.height(10.dp))
            SettingRow(Icons.Rounded.Vibration, IOS.Pink, "Haptic feedback") { IosSwitch(haptics, { Prefs.kbHaptics.value = it }) }
            SettingRow(Icons.Rounded.VolumeUp, IOS.Orange, "Key clicks") { IosSwitch(sound, { Prefs.kbSound.value = it }) }
            SettingRow(Icons.Rounded.KeyboardCapslock, IOS.Blue, "Auto-capitalization") { IosSwitch(autoCap, { Prefs.kbAutoCap.value = it }) }
            SettingRow(Icons.Rounded.TouchApp, IOS.Green, "\".\" shortcut", "Double-tap space for a period") { IosSwitch(dbl, { Prefs.kbDoubleSpace.value = it }) }
            val sug by Prefs.kbSuggest.flow.collectAsState()
            val ac by Prefs.kbAutoCorrect.flow.collectAsState()
            SettingRow(Icons.Rounded.AutoAwesome, IOS.Purple, "Predictive text", "Word suggestions above the keys") { IosSwitch(sug, { Prefs.kbSuggest.value = it }) }
            SettingRow(Icons.Rounded.Spellcheck, IOS.Teal, "Auto-correction", "Fixes dont → don't, i → I and common typos") { IosSwitch(ac, { Prefs.kbAutoCorrect.value = it }) }
        }
    }
    item {
        val g = LocalGlass.current
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Text(
                "Hold the space bar and slide to move the cursor, just like iPhone. Double-tap shift for caps lock, hold delete to erase fast, and slide your finger to fix a key before letting go. " +
                    "The smiley opens emojis, the globe switches keyboards, and the arrow hides the keyboard. Nothing you type is stored or sent anywhere.",
                color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun StepRow(n: Int, text: String, done: Boolean, onClick: () -> Unit) {
    val g = LocalGlass.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
            tint = if (done) IOS.Green else g.subtext, modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text("$n. $text", color = g.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (!done) Text("Open", color = IOS.Blue, fontWeight = FontWeight.SemiBold)
    }
}

// ------------------------------------------------------------------ APPEARANCE
private fun LazyListScope.appearancePage(onBack: () -> Unit) {
    item { BackHeader("Appearance", null, onBack) }
    item {
        val mode by Prefs.themeMode.flow.collectAsState()
        SectionLabel("Theme")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.DarkMode, IOS.Indigo)
                Spacer(Modifier.width(12.dp))
                val modes = listOf(3, 1, 2, 0)
                Segmented(listOf("Black", "Liquid", "Light", "Auto"), modes.indexOf(mode).coerceAtLeast(0), { Prefs.themeMode.value = modes[it] })
            }
        }
    }
    item { SectionLabel("App font") }
    items(AppFonts.size) { i ->
        val g = LocalGlass.current
        val font by Prefs.appFont.flow.collectAsState()
        val f = AppFonts[i]
        GlassCard(
            Modifier.fillMaxWidth(), contentPadding = 16.dp,
            tint = if (font == i) IOS.Blue else null,
            onClick = { Prefs.appFont.value = i },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.name, color = g.text, fontFamily = f.family, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("The quick brown fox jumps", color = g.subtext, fontFamily = f.family, fontSize = 13.sp)
                }
                if (font == i) Icon(Icons.Rounded.CheckCircle, null, tint = IOS.Blue)
            }
        }
    }
}
