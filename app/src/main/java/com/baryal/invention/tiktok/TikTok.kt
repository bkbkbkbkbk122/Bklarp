package com.baryal.invention.tiktok

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.baryal.invention.core.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Info about one TikTok post, read through tikwm.com (a public TikTok downloader service). */
data class TtPost(
    val id: String,
    val title: String,
    val author: String,
    val cover: String?,
    val video: String?,
    val music: String?,
    val musicTitle: String,
    val musicAuthor: String,
    val duration: Int,
    val images: List<String>,
)

enum class SaveKind { VIDEO, SONG, PHOTO }

data class SavedItem(
    val key: String,
    val kind: SaveKind,
    val title: String,
    val author: String,
    val path: String,
    val cover: String?,
    val time: Long,
    val duration: Int,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("key", key).put("kind", kind.name).put("title", title).put("author", author)
        .put("path", path).put("cover", cover ?: "").put("time", time).put("duration", duration)

    companion object {
        fun fromJson(o: JSONObject) = SavedItem(
            o.getString("key"), SaveKind.valueOf(o.getString("kind")), o.optString("title"), o.optString("author"),
            o.getString("path"), o.optString("cover").ifEmpty { null }, o.optLong("time"), o.optInt("duration"),
        )
    }
}

object TikTok {
    private const val API = "https://www.tikwm.com/api/"
    private const val BASE = "https://www.tikwm.com"
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private val linkRegex = Regex("""https?://(?:[\w-]+\.)*tiktok\.com/\S+""", RegexOption.IGNORE_CASE)

    fun findLink(text: String): String? = linkRegex.find(text)?.value?.trimEnd('.', ',', ')', '"', '\'')

    private val _items = MutableStateFlow<List<SavedItem>>(emptyList())
    val items: StateFlow<List<SavedItem>> = _items
    private var loaded = false

    private fun dir(ctx: Context): File = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "tiktok").apply { mkdirs() }
    private fun indexFile(ctx: Context) = File(ctx.filesDir, "tiktok_library.json")

    @Synchronized
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val f = indexFile(ctx)
        if (!f.exists()) return
        _items.value = try {
            val arr = JSONArray(f.readText())
            List(arr.length()) { SavedItem.fromJson(arr.getJSONObject(it)) }.filter { File(it.path).exists() }
        } catch (_: Exception) { emptyList() }
    }

    @Synchronized
    private fun save(ctx: Context, list: List<SavedItem>) {
        _items.value = list
        indexFile(ctx).writeText(JSONArray().apply { list.forEach { put(it.toJson()) } }.toString())
    }

    @Synchronized
    fun add(ctx: Context, item: SavedItem) {
        load(ctx)
        save(ctx, listOf(item) + _items.value.filterNot { it.key == item.key })
    }

    @Synchronized
    fun delete(ctx: Context, item: SavedItem) {
        load(ctx)
        File(item.path).delete()
        save(ctx, _items.value.filterNot { it.key == item.key })
    }

    private fun abs(u: String?): String? = when {
        u.isNullOrBlank() -> null
        u.startsWith("http") -> u
        u.startsWith("/") -> BASE + u
        else -> "$BASE/$u"
    }

    /** Looks up a TikTok link. Throws with a readable message if it fails. */
    suspend fun fetch(link: String): TtPost = withContext(Dispatchers.IO) {
        val url = URL("$API?hd=1&url=" + URLEncoder.encode(link, "UTF-8"))
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 12_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", UA)
        val body = try {
            if (c.responseCode != 200) throw IllegalStateException("The download service answered ${c.responseCode}. Try again in a moment.")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
        val root = JSONObject(body)
        if (root.optInt("code", -1) != 0) {
            throw IllegalStateException(root.optString("msg").ifBlank { "This video couldn't be found. It may be private or deleted." })
        }
        val d = root.getJSONObject("data")
        val mi = d.optJSONObject("music_info")
        val imgs = d.optJSONArray("images")
        TtPost(
            id = d.optString("id").ifBlank { System.currentTimeMillis().toString() },
            title = d.optString("title").trim().ifBlank { "TikTok video" },
            author = d.optJSONObject("author")?.let { a -> a.optString("unique_id").ifBlank { a.optString("nickname") } } ?: "",
            cover = abs(d.optString("cover").ifBlank { d.optString("origin_cover") }),
            video = abs(d.optString("hdplay").ifBlank { d.optString("play") }),
            music = abs(d.optString("music").ifBlank { mi?.optString("play") ?: "" }),
            musicTitle = mi?.optString("title").orEmpty().ifBlank { "Original sound" },
            musicAuthor = mi?.optString("author") ?: "",
            duration = d.optInt("duration"),
            images = if (imgs == null) emptyList() else List(imgs.length()) { imgs.getString(it) }.mapNotNull { abs(it) },
        )
    }

    private fun download(url: String, dest: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Referer", "https://www.tikwm.com/")
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("Download failed (${c.responseCode})")
            c.inputStream.use { input -> dest.outputStream().use { input.copyTo(it, 1 shl 16) } }
        } finally { c.disconnect() }
        if (dest.length() < 1024) { dest.delete(); throw IllegalStateException("The file came back empty. Try again.") }
    }

    private fun safe(s: String) = s.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim().take(60).ifBlank { "tiktok" }

    /** Copies a saved file into the phone's Movies / Music / Pictures so it shows in Gallery and music apps. */
    private fun export(ctx: Context, file: File, kind: SaveKind, name: String) {
        if (Build.VERSION.SDK_INT < 29 || !Prefs.ttExport.value) return
        val (collection, mime, folder) = when (kind) {
            SaveKind.VIDEO -> Triple(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video/mp4", Environment.DIRECTORY_MOVIES + "/Heros")
            SaveKind.SONG -> Triple(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio/mpeg", Environment.DIRECTORY_MUSIC + "/Heros")
            SaveKind.PHOTO -> Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/jpeg", Environment.DIRECTORY_PICTURES + "/Heros")
        }
        try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            }
            val uri: Uri = ctx.contentResolver.insert(collection, values) ?: return
            ctx.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        } catch (_: Exception) {
        }
    }

    /** Downloads what you asked for. Returns how many files were saved. */
    suspend fun saveAll(ctx: Context, post: TtPost, video: Boolean, song: Boolean): Int = withContext(Dispatchers.IO) {
        load(ctx)
        val d = dir(ctx)
        var cover: String? = null
        post.cover?.let { c ->
            try {
                val f = File(d, "${post.id}_cover.jpg")
                if (!f.exists()) download(c, f)
                cover = f.absolutePath
            } catch (_: Exception) {
            }
        }
        var saved = 0
        val base = safe("${post.author} ${post.title}")
        if (video) {
            if (post.images.isNotEmpty()) {
                post.images.forEachIndexed { i, img ->
                    val f = File(d, "${post.id}_photo$i.jpg")
                    download(img, f)
                    export(ctx, f, SaveKind.PHOTO, "${base}_$i.jpg")
                    add(ctx, SavedItem("${post.id}_p$i", SaveKind.PHOTO, post.title, post.author, f.absolutePath, f.absolutePath, System.currentTimeMillis(), 0))
                    saved++
                }
            } else {
                val v = post.video ?: throw IllegalStateException("No video file found for this post")
                val f = File(d, "${post.id}.mp4")
                download(v, f)
                export(ctx, f, SaveKind.VIDEO, "$base.mp4")
                add(ctx, SavedItem("${post.id}_v", SaveKind.VIDEO, post.title, post.author, f.absolutePath, cover, System.currentTimeMillis(), post.duration))
                saved++
            }
        }
        if (song) {
            val m = post.music ?: throw IllegalStateException("This post has no song to save")
            val f = File(d, "${post.id}.mp3")
            download(m, f)
            val songName = safe("${post.musicTitle} ${post.musicAuthor}")
            export(ctx, f, SaveKind.SONG, "$songName.mp3")
            add(ctx, SavedItem("${post.id}_s", SaveKind.SONG, post.musicTitle, post.musicAuthor.ifBlank { post.author }, f.absolutePath, cover, System.currentTimeMillis(), 0))
            saved++
        }
        saved
    }
}
