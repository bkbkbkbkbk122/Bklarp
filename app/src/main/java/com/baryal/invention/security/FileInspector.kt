package com.baryal.invention.security

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Deep check of one file: real type, hashes, virus-list match and red flags. */
object FileInspector {
    data class Report(
        val name: String,
        val size: Long,
        val type: String,
        val sha256: String,
        val md5: String,
        val verdict: Verdict,
        val headline: String,
        val reasons: List<String>,
        val details: List<Pair<String, String>>,
    )

    private val DANGEROUS_PERMS = mapOf(
        "android.permission.READ_SMS" to "Read your texts",
        "android.permission.RECEIVE_SMS" to "Receive texts",
        "android.permission.SEND_SMS" to "Send texts",
        "android.permission.READ_CONTACTS" to "Read contacts",
        "android.permission.READ_CALL_LOG" to "Read call history",
        "android.permission.RECORD_AUDIO" to "Use the microphone",
        "android.permission.CAMERA" to "Use the camera",
        "android.permission.ACCESS_FINE_LOCATION" to "Exact location",
        "android.permission.ACCESS_BACKGROUND_LOCATION" to "Location in the background",
        "android.permission.SYSTEM_ALERT_WINDOW" to "Draw over other apps",
        "android.permission.REQUEST_INSTALL_PACKAGES" to "Install other apps",
        "android.permission.READ_PHONE_STATE" to "Read phone identity",
    )

    private fun displayName(ctx: Context, uri: Uri): String =
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) { null } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"

    private fun sniff(head: ByteArray, f: File): String {
        fun startsWith(vararg b: Int) = head.size >= b.size && b.indices.all { head[it] == b[it].toByte() }
        val text = String(head, Charsets.ISO_8859_1)
        return when {
            startsWith(0x4D, 0x5A) -> "Windows program (EXE)"
            startsWith(0x7F, 0x45, 0x4C, 0x46) -> "Linux/Android program (ELF)"
            text.startsWith("dex\n") -> "Android code (DEX)"
            startsWith(0x50, 0x4B, 0x03, 0x04) -> zipKind(f)
            text.startsWith("%PDF") -> "PDF document"
            startsWith(0xFF, 0xD8, 0xFF) -> "JPEG image"
            startsWith(0x89, 0x50, 0x4E, 0x47) -> "PNG image"
            text.startsWith("GIF8") -> "GIF image"
            text.length >= 12 && text.startsWith("RIFF") && text.substring(8).startsWith("WEBP") -> "WebP image"
            text.length > 8 && text.substring(4).startsWith("ftyp") -> "Video / HEIC (MP4 family)"
            text.startsWith("ID3") || startsWith(0xFF, 0xFB) -> "MP3 audio"
            text.startsWith("OggS") -> "Ogg audio"
            text.startsWith("#!") -> "Script"
            startsWith(0x52, 0x61, 0x72, 0x21) -> "RAR archive"
            startsWith(0x37, 0x7A, 0xBC, 0xAF) -> "7-Zip archive"
            head.isNotEmpty() && head.all { it in 9..13 || it in 32..126 || it < 0 } -> "Text"
            else -> "Unknown binary"
        }
    }

    private fun zipKind(f: File): String = try {
        ZipFile(f).use { z ->
            val names = z.entries().asSequence().map { it.name }.take(4000).toList()
            when {
                "AndroidManifest.xml" in names && names.any { it.endsWith(".dex") } -> "Android app (APK)"
                names.any { it.endsWith(".apk") } -> "App bundle (APKS/XAPK)"
                names.any { it.startsWith("word/") } -> "Word document"
                names.any { it.startsWith("xl/") } -> "Excel spreadsheet"
                names.any { it.startsWith("ppt/") } -> "PowerPoint"
                names.any { it.startsWith("META-INF/") && it.endsWith(".class") } || names.any { it.endsWith(".class") } -> "Java archive (JAR)"
                else -> "ZIP archive"
            }
        }
    } catch (_: Exception) { "ZIP archive" }

    private fun extKind(ext: String): String? = when (ext) {
        "jpg", "jpeg" -> "JPEG image"; "png" -> "PNG image"; "gif" -> "GIF image"; "webp" -> "WebP image"
        "pdf" -> "PDF document"; "mp4", "mov", "heic" -> "Video / HEIC (MP4 family)"; "mp3" -> "MP3 audio"
        "txt" -> "Text"; "docx" -> "Word document"; "xlsx" -> "Excel spreadsheet"; "apk" -> "Android app (APK)"
        else -> null
    }

    @Suppress("DEPRECATION")
    fun inspect(ctx: Context, uri: Uri): Report {
        val name = displayName(ctx, uri)
        val tmp = File(ctx.cacheDir, "inspect.bin")
        ctx.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            ?: throw IllegalStateException("Couldn't open the file")
        try {
            val size = tmp.length()
            val sha = MessageDigest.getInstance("SHA-256")
            val md5 = MessageDigest.getInstance("MD5")
            tmp.inputStream().buffered(1 shl 16).use { s ->
                val buf = ByteArray(1 shl 16)
                while (true) { val n = s.read(buf); if (n <= 0) break; sha.update(buf, 0, n); md5.update(buf, 0, n) }
            }
            val sha256 = sha.digest().joinToString("") { "%02x".format(it) }
            val md5hex = md5.digest().joinToString("") { "%02x".format(it) }
            val head = tmp.inputStream().use { s -> ByteArray(minOf(size, 4096L).toInt()).also { s.read(it) } }
            val type = sniff(head, tmp)
            val ext = name.substringAfterLast('.', "").lowercase()

            val reasons = mutableListOf<String>()
            val details = mutableListOf<Pair<String, String>>()
            var verdict = Verdict.CLEAN

            if (sha256 in Signatures.hashes) { verdict = Verdict.THREAT; reasons += "Matches a known virus on the signature list" }
            if (size in 68..256 && String(head, Charsets.ISO_8859_1).startsWith(Signatures.eicar)) {
                verdict = Verdict.THREAT; reasons += "EICAR antivirus test file (harmless test)"
            }
            val expected = extKind(ext)
            val isProgram = type.contains("program") || type.contains("APK") || type.contains("DEX") || type.contains("APKS")
            if (expected != null && expected != type && isProgram) {
                if (verdict != Verdict.THREAT) verdict = Verdict.SUSPICIOUS
                reasons += "Named .$ext but it's really: $type. Disguised files are a common trick"
            }
            if (type == "PDF document") {
                val body = tmp.readBytes().toString(Charsets.ISO_8859_1)
                val flags = listOf("/JavaScript", "/JS", "/Launch", "/EmbeddedFile", "/OpenAction").filter { body.contains(it) }
                if (flags.any { it != "/OpenAction" }) {
                    if (verdict != Verdict.THREAT) verdict = Verdict.SUSPICIOUS
                    reasons += "PDF contains scripts or embedded files (${flags.joinToString(", ")})"
                }
            }
            if (type.startsWith("Word") || type.startsWith("Excel") || type.startsWith("PowerPoint")) {
                val macros = try { ZipFile(tmp).use { z -> z.getEntry("word/vbaProject.bin") != null || z.getEntry("xl/vbaProject.bin") != null || z.getEntry("ppt/vbaProject.bin") != null } } catch (_: Exception) { false }
                if (macros) {
                    if (verdict != Verdict.THREAT) verdict = Verdict.SUSPICIOUS
                    reasons += "Contains macros (programs inside the document)"
                }
            }
            if (type == "Android app (APK)") {
                val pm = ctx.packageManager
                var flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS
                if (Build.VERSION.SDK_INT >= 28) flags = flags or PackageManager.GET_SIGNING_CERTIFICATES
                val info = pm.getPackageArchiveInfo(tmp.absolutePath, flags)
                if (info != null) {
                    info.applicationInfo?.let { it.sourceDir = tmp.absolutePath; it.publicSourceDir = tmp.absolutePath }
                    val label = try { info.applicationInfo?.loadLabel(pm)?.toString() } catch (_: Exception) { null }
                    details += "App name" to (label ?: "?")
                    details += "Package" to info.packageName
                    details += "Version" to (info.versionName ?: "?")
                    val perms = info.requestedPermissions?.toList().orEmpty()
                    details += "Permissions" to "${perms.size}"
                    val risky = perms.mapNotNull { DANGEROUS_PERMS[it] }
                    if (risky.isNotEmpty()) details += "Can" to risky.joinToString(", ")
                    if (Build.VERSION.SDK_INT >= 28) {
                        val cert = info.signingInfo?.apkContentsSigners?.firstOrNull()
                        if (cert != null) {
                            val h = MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString(":") { "%02X".format(it) }
                            details += "Signed by" to h.take(23) + "…"
                        }
                    }
                    if (info.packageName.lowercase() in Signatures.packages) { verdict = Verdict.THREAT; reasons += "Installer for a known-malware app" }
                    val h = Scanner.heuristicReasons(info, hidden = false)
                    if (h.size >= 2) {
                        if (verdict != Verdict.THREAT) verdict = Verdict.SUSPICIOUS
                        reasons += h
                    } else if (h.size == 1) {
                        details += "Note" to h[0]
                    }
                    val installed = try { pm.getPackageInfo(info.packageName, 0) } catch (_: Exception) { null }
                    if (installed != null) details += "Installed" to "Yes, version ${installed.versionName}"
                }
            }

            val headline = when (verdict) {
                Verdict.THREAT -> "Dangerous: delete this file"
                Verdict.SUSPICIOUS -> "Suspicious: be careful"
                Verdict.CLEAN -> "Not on the virus list"
            }
            return Report(name, size, type, sha256, md5hex, verdict, headline, reasons, details)
        } finally {
            tmp.delete()
        }
    }
}
