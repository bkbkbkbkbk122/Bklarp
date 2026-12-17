package com.baryal.invention.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import kotlinx.coroutines.ensureActive
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * On-device scanner, built to avoid false alarms:
 *  - THREAT only for exact matches against the signature lists (hash or package name).
 *  - SUSPICIOUS only for apps installed outside a known app store that show
 *    at least two strong malware patterns at once. Store apps are never flagged by guesses.
 */
object Scanner {

    private val TRUSTED_STORES = setOf(
        "com.android.vending",            // Google Play
        "com.google.android.feedback",
        "com.sec.android.app.samsungapps", // Galaxy Store
        "com.huawei.appmarket",
        "com.amazon.venezia",
        "com.xiaomi.market", "com.xiaomi.mipicks",
        "com.heytap.market", "com.oppo.market",
        "com.vivo.appstore",
        "org.fdroid.fdroid",
        "com.aurora.store",
    )

    private val RISKY_EXT = setOf("apk", "apks", "xapk", "apkm", "dex", "jar", "so", "sh", "bin", "elf", "zip", "js")
    private val DISGUISED = Regex("""\.(pdf|jpe?g|png|gif|mp4|mp3|docx?|xlsx?|txt)\.(apk|apks|xapk|exe|scr|bat|js|sh)$""")
    private const val MAX_HASH_BYTES = 150L * 1024 * 1024

    private const val P_ACCESSIBILITY = "android.permission.BIND_ACCESSIBILITY_SERVICE"
    private const val P_DEVICE_ADMIN = "android.permission.BIND_DEVICE_ADMIN"
    private const val P_NOTIF_LISTENER = "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
    private val SMS_PERMS = setOf(
        "android.permission.READ_SMS", "android.permission.RECEIVE_SMS", "android.permission.SEND_SMS"
    )

    @Suppress("DEPRECATION")
    private val DETAIL_FLAGS = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS

    suspend fun scan(
        context: Context,
        includeFiles: Boolean,
        onProgress: (ScanProgress) -> Unit,
    ): ScanReport {
        val start = SystemClock.elapsedRealtime()
        val findings = mutableListOf<Finding>()
        val trusted = Prefs.trustedApps.value

        // ---------- Apps ----------
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val installed = pm.getInstalledPackages(0)
        var appsScanned = 0
        installed.forEachIndexed { i, basic ->
            coroutineContext.ensureActive()
            val ai = basic.applicationInfo ?: return@forEachIndexed
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            appsScanned++
            if (isSystem || basic.packageName == context.packageName || basic.packageName in trusted) return@forEachIndexed

            val label = try { ai.loadLabel(pm).toString() } catch (_: Exception) { basic.packageName }
            onProgress(ScanProgress("Checking apps", label, 0.4f * (i + 1) / installed.size.coerceAtLeast(1)))
            checkApp(context, pm, basic.packageName, label, ai)?.let { findings += it }
        }

        // ---------- Files ----------
        var filesScanned = 0
        val canFiles = includeFiles && Perms.hasAllFiles(context)
        if (canFiles) {
            val root = Environment.getExternalStorageDirectory()
            val skip = listOf(File(root, "Android/data").absolutePath, File(root, "Android/obb").absolutePath)
            val walker = root.walkTopDown()
                .onEnter { dir -> skip.none { dir.absolutePath.startsWith(it) } }
                .onFail { _, _ -> }
            for (f in walker) {
                coroutineContext.ensureActive()
                if (!f.isFile) continue
                filesScanned++
                if (filesScanned % 50 == 0) {
                    onProgress(ScanProgress("Checking files", f.name, null))
                }
                checkFile(context, pm, f)?.let { findings += it }
                if (filesScanned > 400_000) break
            }
        }

        onProgress(ScanProgress("Done", "", 1f))
        return ScanReport(
            time = System.currentTimeMillis(),
            appsScanned = appsScanned,
            filesScanned = filesScanned,
            durationMs = SystemClock.elapsedRealtime() - start,
            filesIncluded = canFiles,
            findings = findings.sortedByDescending { it.verdict.ordinal },
        )
    }

    /** Checks one installed app (used by Install Guard and App Manager). */
    fun scanOneApp(context: Context, pkg: String): Finding? {
        val pm = context.packageManager
        val ai = try { pm.getApplicationInfo(pkg, 0) } catch (_: Exception) { return null }
        val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        if (isSystem || pkg == context.packageName || pkg in Prefs.trustedApps.value) return null
        val label = try { ai.loadLabel(pm).toString() } catch (_: Exception) { pkg }
        return checkApp(context, pm, pkg, label, ai)
    }

    /** Checks one file (used by Install Guard). */
    fun scanOneFile(context: Context, f: File): Finding? = checkFile(context, context.packageManager, f)

    /** True when the app came from Google Play or another known store. */
    fun isFromStore(pm: PackageManager, pkg: String): Boolean = installerOf(pm, pkg)?.let { it in TRUSTED_STORES } == true

    @Suppress("DEPRECATION")
    private fun installerOf(pm: PackageManager, pkg: String): String? = try {
        if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName
        else pm.getInstallerPackageName(pkg)
    } catch (_: Exception) {
        null
    }

    private fun checkApp(context: Context, pm: PackageManager, pkg: String, label: String, ai: ApplicationInfo): Finding? {
        // 1) Exact blocklist match = threat
        if (pkg.lowercase() in Signatures.packages) {
            return Finding(TargetKind.APP, label, pkg, Verdict.THREAT, listOf("On the known-malware list"))
        }

        val installer = installerOf(pm, pkg)
        val fromStore = installer != null && installer in TRUSTED_STORES

        // 2) Hash of sideloaded APKs
        if (!fromStore) {
            val apk = File(ai.sourceDir ?: "")
            if (apk.isFile && apk.length() <= MAX_HASH_BYTES && Signatures.hashes.isNotEmpty()) {
                val h = sha256(apk)
                if (h != null && h in Signatures.hashes) {
                    return Finding(TargetKind.APP, label, pkg, Verdict.THREAT, listOf("App file matches a known virus signature"))
                }
            }
        } else {
            return null // store apps: no guessing
        }

        // 3) Strong-pattern heuristics, sideloaded only
        @Suppress("DEPRECATION")
        val info = try { pm.getPackageInfo(pkg, DETAIL_FLAGS) } catch (_: Exception) { return null }
        val hidden = pm.getLaunchIntentForPackage(pkg) == null
        val reasons = heuristicReasons(info, hidden)
        return if (reasons.size >= 2) {
            Finding(TargetKind.APP, label, pkg, Verdict.SUSPICIOUS, listOf("Installed from outside an app store") + reasons)
        } else null
    }

    private fun heuristicReasons(info: PackageInfo, hidden: Boolean): List<String> {
        val perms = info.requestedPermissions?.toSet() ?: emptySet()
        val accessibility = info.services?.any { it.permission == P_ACCESSIBILITY } == true
        val notifListener = info.services?.any { it.permission == P_NOTIF_LISTENER } == true
        val deviceAdmin = info.receivers?.any { it.permission == P_DEVICE_ADMIN } == true
        val sms = perms.any { it in SMS_PERMS }
        val overlay = "android.permission.SYSTEM_ALERT_WINDOW" in perms
        val installs = "android.permission.REQUEST_INSTALL_PACKAGES" in perms

        val out = mutableListOf<String>()
        if (accessibility && overlay) out += "Can read your screen and draw fake screens over other apps (banking-trojan pattern)"
        if (sms && (accessibility || notifListener)) out += "Can read your SMS codes and your notifications or screen"
        if (deviceAdmin && hidden) out += "Hidden app with device-admin rights (hard to uninstall)"
        if (hidden && (accessibility || sms)) out += "Has no app icon but asks for sensitive access"
        if (installs && accessibility) out += "Can install other apps and control your screen (dropper pattern)"
        return out
    }

    private fun checkFile(context: Context, pm: PackageManager, f: File): Finding? {
        val name = f.name.lowercase()
        val ext = name.substringAfterLast('.', "")
        val len = f.length()

        // EICAR test file (tiny, safe test virus)
        if (len in 68..256) {
            val head = try { f.readBytes().toString(Charsets.ISO_8859_1) } catch (_: Exception) { "" }
            if (head.startsWith(Signatures.eicar)) {
                return Finding(TargetKind.FILE, f.name, f.absolutePath, Verdict.THREAT, listOf("EICAR antivirus test file (harmless test, proves detection works)"))
            }
        }

        if (ext in RISKY_EXT && len <= MAX_HASH_BYTES && Signatures.hashes.isNotEmpty()) {
            val h = sha256(f)
            if (h != null && h in Signatures.hashes) {
                return Finding(TargetKind.FILE, f.name, f.absolutePath, Verdict.THREAT, listOf("Matches a known virus signature"))
            }
        }

        if (ext == "apk") {
            @Suppress("DEPRECATION")
            val info = try { pm.getPackageArchiveInfo(f.absolutePath, DETAIL_FLAGS) } catch (_: Exception) { null }
            if (info != null) {
                if (info.packageName.lowercase() in Signatures.packages) {
                    return Finding(TargetKind.FILE, f.name, f.absolutePath, Verdict.THREAT, listOf("Installer for a known-malware app (${info.packageName})"))
                }
                val reasons = heuristicReasons(info, hidden = false)
                if (reasons.size >= 2) {
                    return Finding(TargetKind.FILE, f.name, f.absolutePath, Verdict.SUSPICIOUS, listOf("App installer file not from a store") + reasons)
                }
            }
        }

        if (DISGUISED.containsMatchIn(name)) {
            return Finding(TargetKind.FILE, f.name, f.absolutePath, Verdict.SUSPICIOUS, listOf("File pretends to be a document or picture but is a program"))
        }
        return null
    }

    fun sha256(f: File): String? = try {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().buffered(1 shl 16).use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        null
    }
}
