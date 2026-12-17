package com.baryal.invention.ui.screens

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import com.baryal.invention.core.Shell
import com.baryal.invention.space.Space
import com.baryal.invention.ui.components.Confirm
import com.baryal.invention.ui.components.ConfirmDialog
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IconBadge
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.rememberResumeTick
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.launch

@Composable
fun SpaceScreen(onBack: () -> Unit, onPage: (ToolPage) -> Unit) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    val state by Shell.state.collectAsState()
    val ready = state == Shell.State.READY
    val resume = rememberResumeTick()
    var tick by remember { mutableIntStateOf(0) }
    val profile = remember(resume, tick) { Space.profile(ctx) }
    val apps = remember(resume, tick, profile) { profile?.let { Space.appsIn(ctx, it) }.orEmpty() }
    var adding by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }

    ToolScaffold("Heros Space", "A separate, isolated space on your phone", onBack) {
        item {
            GlassCard(Modifier.fillMaxWidth(), tint = IOS.Indigo) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Layers, IOS.Indigo, size = 46.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (profile != null) "Your space is ready" else "Create your space", color = g.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Apps inside have their own data, logins and storage. Use it for a second account of an app, or to try an app without letting it see your stuff.",
                            color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (profile == null) {
                    GlassButton("Create Heros Space", color = IOS.Indigo, modifier = Modifier.fillMaxWidth()) {
                        if (!Space.canCreate(ctx)) {
                            Toast.makeText(ctx, "Your phone already has a work profile or doesn't allow a new one.", Toast.LENGTH_LONG).show()
                        } else {
                            try { create.launch(Space.createIntent(ctx)) } catch (e: Exception) {
                                Toast.makeText(ctx, "This phone can't create a space: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                    Text(
                        "Android shows a few setup screens, then the space appears. Apps in it get a small briefcase badge.",
                        color = g.subtext, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("Add apps", icon = Icons.Rounded.Add, color = IOS.Indigo) {
                            if (ready) adding = true
                            else Toast.makeText(ctx, "Adding your existing apps needs Shizuku. You can also open Play Store inside the space and install from there.", Toast.LENGTH_LONG).show()
                        }
                        GlassButton("Delete space", filled = false) {
                            confirm = Confirm(
                                "Delete Heros Space?",
                                "Every app and all data inside the space will be erased. Your main apps aren't touched.",
                                "Delete",
                            ) {
                                val id = Space.userId(profile)
                                if (ready) scope.launch { Shell.exec("pm remove-user $id"); tick++ }
                                else ctx.startActivity(Intent(Settings.ACTION_SYNC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                    }
                }
            }
        }
        if (profile != null) {
            item { SectionLabel("Apps in your space (${apps.size})") }
            if (apps.isEmpty()) {
                item { Text("No apps yet. Tap Add apps, or open Play Store from the space.", color = g.subtext, fontSize = 13.sp, modifier = Modifier.padding(6.dp)) }
            }
            items(apps, key = { it.componentName.flattenToString() }) { info ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(g.fillBottom)
                        .clickable { try { Space.launch(ctx, info) } catch (e: Exception) { Toast.makeText(ctx, "Couldn't open: ${e.message}", Toast.LENGTH_SHORT).show() } }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = remember(info.componentName) { try { info.getBadgedIcon(0).toBitmap(96, 96).asImageBitmap() } catch (_: Exception) { null } }
                    if (icon != null) Image(icon, null, Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)))
                    Spacer(Modifier.width(12.dp))
                    Text(info.label.toString(), color = g.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    if (ready && info.componentName.packageName != ctx.packageName) {
                        IconButton(onClick = {
                            confirm = Confirm("Remove ${info.label} from the space?", "Its data inside the space will be deleted. The copy in your main apps stays.", "Remove") {
                                scope.launch { Shell.exec("pm uninstall --user ${Space.userId(profile)} ${info.componentName.packageName}"); tick++ }
                            }
                        }) { Icon(Icons.Rounded.DeleteOutline, "Remove", tint = g.subtext) }
                    }
                }
            }
        }
        item {
            Text(
                "Heros Space uses Android's built-in work profile, the same isolation companies use. It isn't a full virtual phone, but apps in it can't see your main apps' data.",
                color = g.subtext, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }

    if (adding && profile != null) {
        @Suppress("DEPRECATION")
        val all = remember {
            val pm = ctx.packageManager
            val inSpace = apps.map { it.componentName.packageName }.toSet()
            pm.getInstalledApplications(0)
                .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName !in inSpace && it.packageName != ctx.packageName && pm.getLaunchIntentForPackage(it.packageName) != null }
                .map { it.packageName to it.loadLabel(pm).toString() }.sortedBy { it.second.lowercase() }
        }
        Dialog(onDismissRequest = { adding = false }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (g.dark) Color(0xFF151517) else Color.White).padding(14.dp)) {
                Text("Add to Heros Space", color = g.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("A fresh copy is added. You'll sign in again inside the space.", color = g.subtext, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 480.dp)) {
                    items(all) { (pkg, label) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                scope.launch {
                                    val out = Shell.exec("pm install-existing --user ${Space.userId(profile)} $pkg").orEmpty()
                                    Toast.makeText(ctx, if (out.contains("installed", true) || out.contains("Success")) "$label added" else "Couldn't add $label: ${out.trim().take(80)}", Toast.LENGTH_SHORT).show()
                                    tick++
                                }
                                adding = false
                            }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(pkg, 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(label, color = g.text, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
    confirm?.let { c -> ConfirmDialog(c) { confirm = null } }
}
