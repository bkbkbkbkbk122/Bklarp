package com.baryal.invention.security

import android.content.Context
import com.baryal.invention.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Known-bad lists. A THREAT verdict only ever comes from an exact match here,
 * which is why the scanner doesn't produce false "virus" alarms.
 */
object Signatures {
    @Volatile var hashes: Set<String> = emptySet()
        private set
    @Volatile var packages: Set<String> = emptySet()
        private set
    @Volatile var domains: Set<String> = emptySet()
        private set

    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count
    private val _lastUpdate = MutableStateFlow(0L)
    val lastUpdate: StateFlow<Long> = _lastUpdate

    /** EICAR test string, assembled at runtime so this APK itself never contains it. */
    val eicar: String by lazy {
        listOf("X5O!P%@AP[4\\PZX54(P^)7CC)7}", "\$EICAR-STANDARD-", "ANTIVIRUS-TEST-", "FILE!\$H+H*").joinToString("")
    }

    private fun parse(text: String): Set<String> =
        text.lineSequence()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toSet()

    fun load(context: Context) {
        val h = HashSet<String>()
        val p = HashSet<String>()
        try { h += parse(context.assets.open("signatures/sha256.txt").bufferedReader().use { it.readText() }) } catch (_: Exception) {}
        try { p += parse(context.assets.open("signatures/packages.txt").bufferedReader().use { it.readText() }) } catch (_: Exception) {}
        val d = HashSet<String>()
        try { d += parse(context.assets.open("signatures/domains.txt").bufferedReader().use { it.readText() }) } catch (_: Exception) {}
        val dd = File(context.filesDir, "sig_domains.txt")
        if (dd.exists()) d += parse(dd.readText())
        domains = d
        val dh = File(context.filesDir, "sig_sha256.txt")
        val dp = File(context.filesDir, "sig_packages.txt")
        if (dh.exists()) h += parse(dh.readText())
        if (dp.exists()) p += parse(dp.readText())
        hashes = h
        packages = p
        _count.value = h.size + p.size + d.size
        _lastUpdate.value = if (dh.exists()) dh.lastModified() else 0L
    }

    val canUpdate: Boolean get() = BuildConfig.SIGNATURE_URL.isNotBlank()

    /** Downloads the latest lists from the GitHub repo this APK was built from. */
    suspend fun update(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        val base = BuildConfig.SIGNATURE_URL
        if (base.isBlank()) return@withContext Result.failure(IllegalStateException("No update link: build the app on GitHub to enable updates"))
        try {
            val hashes = download(base + "sha256.txt")
            val pkgs = download(base + "packages.txt")
            File(context.filesDir, "sig_sha256.txt").writeText(hashes)
            File(context.filesDir, "sig_packages.txt").writeText(pkgs)
            try { File(context.filesDir, "sig_domains.txt").writeText(download(base + "domains.txt")) } catch (_: Exception) {}
            load(context)
            Result.success(_count.value)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun download(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.useCaches = false
        try {
            if (conn.responseCode != 200) throw IllegalStateException("Server answered ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
