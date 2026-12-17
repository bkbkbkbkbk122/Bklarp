package com.baryal.invention.ui.screens

import android.content.ComponentName
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.baryal.invention.core.Prefs
import com.baryal.invention.tiktok.PlaybackService
import com.baryal.invention.tiktok.SaveKind
import com.baryal.invention.tiktok.SaveWorker
import com.baryal.invention.tiktok.SavedItem
import com.baryal.invention.tiktok.TikTok
import com.baryal.invention.ui.components.Confirm
import com.baryal.invention.ui.components.ConfirmDialog
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.IosSwitch
import com.baryal.invention.ui.components.LargeTitle
import com.baryal.invention.ui.components.ScreenPadding
import com.baryal.invention.ui.components.SectionLabel
import com.baryal.invention.ui.components.Segmented
import com.baryal.invention.ui.components.SettingRow
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun rememberController(): MediaController? {
    val ctx = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(Unit) {
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val future = MediaController.Builder(ctx, token).buildAsync()
        future.addListener({ controller = try { future.get() } catch (_: Exception) { null } }, ContextCompat.getMainExecutor(ctx))
        onDispose { MediaController.releaseFuture(future) }
    }
    return controller
}

@Composable
private fun Thumb(path: String?, kind: SaveKind, size: androidx.compose.ui.unit.Dp) {
    val g = LocalGlass.current
    val bmp by produceState<ImageBitmap?>(null, path) {
        value = if (path == null) null else withContext(Dispatchers.IO) {
            try {
                val o = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeFile(path, o)?.asImageBitmap()
            } catch (_: Exception) { null }
        }
    }
    Box(Modifier.size(width = size, height = size * 1.3f).clip(RoundedCornerShape(12.dp)).background(g.chip), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(if (kind == SaveKind.SONG) Icons.Rounded.LibraryMusic else Icons.Rounded.Movie, null, tint = g.subtext)
    }
}

private fun fmt(sec: Int) = if (sec <= 0) "" else "%d:%02d".format(sec / 60, sec % 60)

@Composable
fun TikTokScreen() {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { TikTok.load(ctx) } }
    val items by TikTok.items.collectAsState()
    val auto by Prefs.ttAuto.flow.collectAsState()
    val playMode by Prefs.ttPlayMode.flow.collectAsState()
    val export by Prefs.ttExport.flow.collectAsState()
    var filter by remember { mutableIntStateOf(0) }
    var link by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var fullPlayer by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<SavedItem?>(null) }
    val controller = rememberController()

    var nowTitle by remember { mutableStateOf<String?>(null) }
    var nowArtist by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(controller) {
        val c = controller
        val l = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                nowTitle = player.mediaMetadata.title?.toString()
                nowArtist = player.mediaMetadata.artist?.toString().orEmpty()
                playing = player.isPlaying
            }
        }
        if (c != null) {
            c.addListener(l)
            nowTitle = c.mediaMetadata.title?.toString()
            playing = c.isPlaying
        }
        onDispose { c?.removeListener(l) }
    }

    fun applyMode(mode: Int) {
        controller?.repeatMode = if (mode == 0) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
    }

    fun play(list: List<SavedItem>, start: SavedItem) {
        val c = controller ?: run { Toast.makeText(ctx, "Player is starting, tap again", Toast.LENGTH_SHORT).show(); return }
        val media = list.map { s ->
            MediaItem.Builder()
                .setMediaId(s.key)
                .setUri(Uri.fromFile(File(s.path)))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(s.title)
                        .setArtist(if (s.author.isNotBlank()) "@${s.author}" else "TikTok")
                        .setArtworkUri(s.cover?.let { Uri.fromFile(File(it)) })
                        .build()
                )
                .build()
        }
        c.setMediaItems(media, list.indexOf(start).coerceAtLeast(0), 0L)
        applyMode(Prefs.ttPlayMode.value)
        c.prepare()
        c.play()
        if (start.kind == SaveKind.VIDEO) fullPlayer = true
    }

    fun saveLink(video: Boolean, song: Boolean) {
        val l = TikTok.findLink(link) ?: link.trim()
        if (!l.contains("tiktok.com")) {
            Toast.makeText(ctx, "Paste a TikTok link", Toast.LENGTH_SHORT).show(); return
        }
        SaveWorker.enqueue(ctx, l, video, song)
        Toast.makeText(ctx, "Saving… you'll get a notification", Toast.LENGTH_SHORT).show()
        link = ""
    }

    val kinds = listOf(SaveKind.VIDEO, SaveKind.SONG, SaveKind.PHOTO)
    val shown = items.filter { it.kind == kinds[filter] }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { LargeTitle("TikTok", "Save videos and songs") }

        nowTitle?.let { t ->
            item {
                GlassCard(Modifier.fillMaxWidth(), tint = IOS.Pink, contentPadding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { fullPlayer = true }) {
                            Text("Now playing", color = g.subtext, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(t, color = g.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (nowArtist.isNotBlank()) Text(nowArtist, color = g.subtext, fontSize = 12.sp, maxLines = 1)
                        }
                        IconButton(onClick = { controller?.seekToPreviousMediaItem() }) { Icon(Icons.Rounded.SkipPrevious, "Previous", tint = g.text) }
                        IconButton(onClick = { controller?.let { if (it.isPlaying) it.pause() else it.play() } }) {
                            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play", tint = g.text)
                        }
                        IconButton(onClick = { controller?.seekToNextMediaItem() }) { Icon(Icons.Rounded.SkipNext, "Next", tint = g.text) }
                        IconButton(onClick = {
                            val m = if (Prefs.ttPlayMode.value == 0) 1 else 0
                            Prefs.ttPlayMode.value = m
                            applyMode(m)
                        }) { Icon(if (playMode == 0) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Mode", tint = IOS.Pink) }
                    }
                }
            }
        }

        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                Text("Save from TikTok", color = g.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("In TikTok tap Share, then choose Heros. Or paste a link here.", color = g.subtext, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(g.chip).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        if (link.isEmpty()) Text("tiktok.com/…", color = g.subtext, fontSize = 15.sp)
                        BasicTextField(
                            value = link, onValueChange = { link = it }, singleLine = true,
                            textStyle = TextStyle(color = g.text, fontSize = 15.sp), cursorBrush = SolidColor(IOS.Blue),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    IconButton(onClick = {
                        val clip = ctx.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
                        link = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                    }) { Icon(Icons.Rounded.ContentPaste, "Paste", tint = g.subtext) }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton("Video", icon = Icons.Rounded.Movie, modifier = Modifier.weight(1f)) { saveLink(true, false) }
                    GlassButton("Song", icon = Icons.Rounded.LibraryMusic, color = IOS.Pink, modifier = Modifier.weight(1f)) { saveLink(false, true) }
                    GlassButton("Both", filled = false, modifier = Modifier.weight(1f)) { saveLink(true, true) }
                }
            }
        }

        item {
            SectionLabel("When I share to Heros")
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Segmented(listOf("Ask me", "Video", "Song", "Both"), auto, { Prefs.ttAuto.value = it })
                Text(
                    if (auto == 0) "A small sheet pops up over TikTok so you can pick." else "Saves right away and you stay in TikTok.",
                    color = g.subtext, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                )
                Text("Playback", color = g.subtext, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Segmented(listOf("Loop one", "Auto-play next"), playMode, { Prefs.ttPlayMode.value = it; applyMode(it) })
                Spacer(Modifier.height(6.dp))
                SettingRow(Icons.Rounded.Share, IOS.Green, "Also add to Gallery & Music", "Copies to Movies/Heros and Music/Heros") {
                    IosSwitch(export, { Prefs.ttExport.value = it })
                }
            }
        }

        item {
            Segmented(
                listOf("Videos", "Songs", "Photos").mapIndexed { i, s -> val n = items.count { it.kind == kinds[i] }; if (n > 0) "$s $n" else s },
                filter, { filter = it },
            )
        }
        if (shown.isEmpty()) {
            item {
                Text(
                    "Nothing saved yet. Share a TikTok to Heros to start.",
                    color = g.subtext, fontSize = 14.sp, modifier = Modifier.padding(12.dp),
                )
            }
        }
        items(shown, key = { it.key }) { s ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(g.fillBottom)
                    .clickable { if (s.kind == SaveKind.PHOTO) photo = s else play(shown, s) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumb(s.cover, s.kind, 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.title, color = g.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(s.author.takeIf { it.isNotBlank() }?.let { "@$it" }, fmt(s.duration).ifBlank { null }).joinToString(" · "),
                        color = g.subtext, fontSize = 12.sp, maxLines = 1,
                    )
                }
                IconButton(onClick = {
                    confirm = Confirm("Delete this?", "${s.title.take(60)} will be removed from Heros.", "Delete") { TikTok.delete(ctx, s) }
                }) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = g.subtext) }
            }
        }
        item {
            Text(
                "Downloads use tikwm.com, a public TikTok download service. Save only what you have the right to keep.",
                color = g.subtext, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }

    if (fullPlayer && controller != null) {
        Dialog(onDismissRequest = { fullPlayer = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = { c -> PlayerView(c).apply { player = controller; setShowNextButton(true); setShowPreviousButton(true); keepScreenOn = true } },
                    modifier = Modifier.fillMaxSize(),
                )
                Row(Modifier.statusBarsPadding().padding(8.dp)) {
                    IconButton(onClick = { fullPlayer = false }) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        val m = if (Prefs.ttPlayMode.value == 0) 1 else 0
                        Prefs.ttPlayMode.value = m
                        applyMode(m)
                        Toast.makeText(ctx, if (m == 0) "Loop one" else "Auto-play next", Toast.LENGTH_SHORT).show()
                    }) { Icon(if (playMode == 0) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Mode", tint = Color.White) }
                }
            }
        }
    }
    photo?.let { p ->
        Dialog(onDismissRequest = { photo = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { photo = null }, contentAlignment = Alignment.Center) {
                val bmp = remember(p.path) { BitmapFactory.decodeFile(p.path)?.asImageBitmap() }
                if (bmp != null) Image(bmp, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().navigationBarsPadding())
                Icon(Icons.Rounded.OpenInFull, null, tint = Color.Transparent)
            }
        }
    }
    confirm?.let { c -> ConfirmDialog(c) { confirm = null } }
}
