package com.baryal.invention.tiktok

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baryal.invention.Inbox
import com.baryal.invention.MainActivity
import com.baryal.invention.core.Prefs
import com.baryal.invention.ui.components.GlassButton
import com.baryal.invention.ui.theme.BaryalTheme
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

/**
 * Appears as "Heros" in the share sheet. TikTok links get a quick save sheet (or save
 * straight away if you picked an automatic mode); any other link opens Link Checker.
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val tiktok = if (com.baryal.invention.BuildConfig.PLAY) null else TikTok.findLink(text)
        if (tiktok == null) {
            Inbox.sharedLink.value = Regex("https?://\\S+").find(text)?.value ?: text.trim()
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
            return
        }
        when (Prefs.ttAuto.value) {
            1, 2, 3 -> {
                val m = Prefs.ttAuto.value
                SaveWorker.enqueue(this, tiktok, video = m == 1 || m == 3, song = m == 2 || m == 3)
                Toast.makeText(this, "Saving to Heros…", Toast.LENGTH_SHORT).show()
                finish()
                return
            }
        }
        setContent {
            BaryalTheme {
                SaveSheet(tiktok, onDone = { finish() })
            }
        }
    }
}

@Composable
private fun SaveSheet(link: String, onDone: () -> Unit) {
    val g = LocalGlass.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var post by remember { mutableStateOf<TtPost?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var cover by remember { mutableStateOf<ImageBitmap?>(null) }
    var always by remember { mutableStateOf(false) }

    LaunchedEffect(link) {
        try {
            val p = TikTok.fetch(link)
            post = p
            cover = withContext(Dispatchers.IO) {
                try { p.cover?.let { android.graphics.BitmapFactory.decodeStream(URL(it).openStream())?.asImageBitmap() } } catch (_: Exception) { null }
            }
        } catch (e: Exception) {
            error = e.message ?: "Couldn't load this TikTok"
        }
    }

    fun save(video: Boolean, song: Boolean) {
        if (always) Prefs.ttAuto.value = when { video && song -> 3; song -> 2; else -> 1 }
        SaveWorker.enqueue(ctx, link, video, song)
        Toast.makeText(ctx, "Saving to Heros…", Toast.LENGTH_SHORT).show()
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = null, indication = null) { onDone() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(if (g.dark) Color(0xFF111113) else Color.White)
                .clickable(interactionSource = null, indication = null) { }
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 36.dp, height = 5.dp).clip(RoundedCornerShape(50)).background(g.chip))
            Spacer(Modifier.height(16.dp))
            Text("Save with Heros", color = g.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            val p = post
            when {
                error != null -> Text(error ?: "", color = IOS.Orange, fontSize = 14.sp)
                p == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = IOS.Blue) }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(width = 64.dp, height = 86.dp).clip(RoundedCornerShape(12.dp)).background(g.chip)) {
                            cover?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, color = g.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (p.author.isNotBlank()) Text("@${p.author}", color = g.subtext, fontSize = 13.sp)
                            Text("Song: ${p.musicTitle}", color = g.subtext, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    val isPhotos = p.images.isNotEmpty()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(if (isPhotos) "Photos" else "Video", icon = if (isPhotos) Icons.Rounded.Collections else Icons.Rounded.Movie, modifier = Modifier.weight(1f)) { save(true, false) }
                        GlassButton("Song", icon = Icons.Rounded.LibraryMusic, color = IOS.Pink, modifier = Modifier.weight(1f), enabled = p.music != null) { save(false, true) }
                    }
                    Spacer(Modifier.height(10.dp))
                    GlassButton("Both", filled = false, modifier = Modifier.fillMaxWidth(), enabled = p.music != null) { save(true, true) }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(10.dp)).clickable { always = !always }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (always) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, tint = if (always) IOS.Blue else g.subtext)
                        Spacer(Modifier.width(8.dp))
                        Text("Always do this and skip this sheet", color = g.text, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Only save videos you have the right to keep, and respect creators.",
                color = g.subtext, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
