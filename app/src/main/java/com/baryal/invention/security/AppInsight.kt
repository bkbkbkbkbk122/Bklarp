package com.baryal.invention.security

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import android.os.Process
import com.baryal.invention.core.Shell
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.zip.ZipFile

/** Everything Heros can find out about an installed app: risk, trackers, components, signature, usage. */
object AppInsight {

    data class Risk(val pkg: String, val label: String, val score: Int, val reasons: List<String>, val sideloaded: Boolean)

    private val RISK_PERMS = mapOf(
        "android.permission.READ_SMS" to (15 to "Reads texts"),
        "android.permission.RECEIVE_SMS" to (10 to "Receives texts"),
        "android.permission.SEND_SMS" to (12 to "Sends texts"),
        "android.permission.READ_CALL_LOG" to (8 to "Reads call history"),
        "android.permission.READ_CONTACTS" to (6 to "Reads contacts"),
        "android.permission.ACCESS_BACKGROUND_LOCATION" to (10 to "Location in the background"),
        "android.permission.ACCESS_FINE_LOCATION" to (4 to "Exact location"),
        "android.permission.RECORD_AUDIO" to (5 to "Microphone"),
        "android.permission.CAMERA" to (4 to "Camera"),
        "android.permission.SYSTEM_ALERT_WINDOW" to (8 to "Draws over other apps"),
        "android.permission.REQUEST_INSTALL_PACKAGES" to (12 to "Installs other apps"),
        "android.permission.QUERY_ALL_PACKAGES" to (3 to "Sees all your apps"),
        "android.permission.READ_PHONE_STATE" to (4 to "Reads phone identity"),
        "android.permission.MANAGE_EXTERNAL_STORAGE" to (6 to "All files access"),
    )

    @Suppress("DEPRECATION")
    fun riskReport(ctx: Context): List<Risk> {
        val pm = ctx.packageManager
        val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS
        return pm.getInstalledApplications(0)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != ctx.packageName }
            .mapNotNull { ai ->
                val pi = try { pm.getPackageInfo(ai.packageName, flags) } catch (_: Exception) { return@mapNotNull null }
                val reasons = mutableListOf<String>()
                var score = 0
                val side = !Scanner.isFromStore(pm, ai.packageName)
                if (side) { score += 25; reasons += "Installed from outside an app store" }
                val perms = pi.requestedPermissions?.toSet().orEmpty()
                RISK_PERMS.forEach { (p, v) -> if (p in perms) { score += v.first; reasons += v.second } }
                if (pi.services?.any { it.permission == "android.permission.BIND_ACCESSIBILITY_SERVICE" } == true) { score += 18; reasons += "Can control your screen (accessibility)" }
                if (pi.services?.any { it.permission == "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE" } == true) { score += 8; reasons += "Can read notifications" }
                if (pi.receivers?.any { it.permission == "android.permission.BIND_DEVICE_ADMIN" } == true) { score += 12; reasons += "Device admin" }
                if (pm.getLaunchIntentForPackage(ai.packageName) == null) { score += 6; reasons += "No app icon" }
                Risk(ai.packageName, ai.loadLabel(pm).toString(), score.coerceAtMost(100), reasons, side)
            }.sortedByDescending { it.score }
    }

    // ------------------------------------------------------------------ inspector
    private val TRACKERS = listOf(
        "AppsFlyer" to "Lcom/appsflyer/", "Adjust" to "Lcom/adjust/sdk/", "Branch" to "Lio/branch/",
        "Facebook Analytics" to "Lcom/facebook/appevents/", "Facebook Ads" to "Lcom/facebook/ads/",
        "Google Firebase Analytics" to "Lcom/google/firebase/analytics/", "Google AdMob" to "Lcom/google/android/gms/ads/",
        "Google Analytics" to "Lcom/google/android/gms/analytics/", "Firebase Crashlytics" to "Lcom/google/firebase/crashlytics/",
        "Mixpanel" to "Lcom/mixpanel/", "Amplitude" to "Lcom/amplitude/", "Segment" to "Lcom/segment/analytics/",
        "Flurry" to "Lcom/flurry/", "OneSignal" to "Lcom/onesignal/", "Unity Ads" to "Lcom/unity3d/ads/",
        "AppLovin" to "Lcom/applovin/", "ironSource" to "Lcom/ironsource/", "Vungle / Liftoff" to "Lcom/vungle/",
        "Chartboost" to "Lcom/chartboost/", "InMobi" to "Lcom/inmobi/", "Pangle (TikTok ads)" to "Lcom/bytedance/sdk/openadsdk/",
        "Mintegral" to "Lcom/mbridge/", "Yandex Metrica" to "Lcom/yandex/metrica/", "Huawei Ads" to "Lcom/huawei/hms/ads/",
        "Sentry" to "Lio/sentry/", "Bugsnag" to "Lcom/bugsnag/", "Braze" to "Lcom/braze/", "CleverTap" to "Lcom/clevertap/",
        "MoEngage" to "Lcom/moengage/", "Kochava" to "Lcom/kochava/", "Singular" to "Lcom/singular/sdk/", "Tapjoy" to "Lcom/tapjoy/",
        "AdColony" to "Lcom/adcolony/", "Criteo" to "Lcom/criteo/", "Taboola" to "Lcom/taboola/", "Microsoft App Center" to "Lcom/microsoft/appcenter/",
        "New Relic" to "Lcom/newrelic/", "Instabug" to "Lcom/instabug/", "Start.io" to "Lcom/startapp/", "Smaato" to "Lcom/smaato/",
    )
    private val FRAMEWORKS = listOf(
        "Flutter" to "libflutter.so", "React Native" to "libreactnativejni.so", "Unity" to "libunity.so",
        "Unreal Engine" to "libUE4.so", "Xamarin / .NET" to "libmonodroid.so", "Cocos" to "libcocos2d", "Godot" to "libgodot_android.so",
    )

    data class Comp(val name: String, val exported: Boolean)
    data class Perm(val name: String, val granted: Boolean, val dangerous: Boolean)
    data class Info(
        val pkg: String,
        val label: String,
        val overview: List<Pair<String, String>>,
        val perms: List<Perm>,
        val activities: List<Comp>,
        val services: List<Comp>,
        val receivers: List<Comp>,
        val providers: List<Comp>,
        val trackers: List<String>,
        val frameworks: List<String>,
        val nativeLibs: List<String>,
        val usage: List<Pair<String, String>>,
        val sha256: String?,
    )

    private fun fmtBytes(b: Long): String {
        if (b < 1024) return "$b B"
        val u = listOf("KB", "MB", "GB"); var v = b / 1024.0; var i = 0
        while (v >= 1024 && i < u.size - 1) { v /= 1024; i++ }
        return String.format(java.util.Locale.US, "%.1f %s", v, u[i])
    }

    private fun date(t: Long) = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(t))

    @Suppress("DEPRECATION")
    fun inspect(ctx: Context, pkg: String): Info {
        val pm = ctx.packageManager
        var flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or PackageManager.GET_DISABLED_COMPONENTS
        flags = flags or if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val pi: PackageInfo = pm.getPackageInfo(pkg, flags)
        val ai = pi.applicationInfo ?: pm.getApplicationInfo(pkg, 0)
        val label = ai.loadLabel(pm).toString()

        val overview = mutableListOf<Pair<String, String>>()
        overview += "Package" to pkg
        overview += "Version" to "${pi.versionName ?: "?"} (${if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()})"
        val installer = try {
            if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName else pm.getInstallerPackageName(pkg)
        } catch (_: Exception) { null }
        overview += "Installed from" to when (installer) {
            null -> "Unknown / sideloaded"
            "com.android.vending" -> "Google Play"
            "com.sec.android.app.samsungapps" -> "Galaxy Store"
            else -> installer
        }
        overview += "First installed" to date(pi.firstInstallTime)
        overview += "Last updated" to date(pi.lastUpdateTime)
        overview += "Target Android" to "API ${ai.targetSdkVersion}"
        if (Build.VERSION.SDK_INT >= 24) overview += "Minimum Android" to "API ${ai.minSdkVersion}"
        overview += "User ID" to "${ai.uid}"
        val apk = File(ai.sourceDir)
        val splits = ai.splitSourceDirs?.size ?: 0
        overview += "App size (APK)" to fmtBytes(apk.length() + (ai.splitSourceDirs?.sumOf { File(it).length() } ?: 0L)) + if (splits > 0) " · $splits split APKs" else ""
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                val ssm = ctx.getSystemService(StorageStatsManager::class.java)
                val st = ssm.queryStatsForPackage(ai.storageUuid, pkg, Process.myUserHandle())
                overview += "Data" to fmtBytes(st.dataBytes)
                overview += "Cache" to fmtBytes(st.cacheBytes)
            } catch (_: Exception) {
                overview += "Data" to "Allow usage access (Screen Time) to see"
            }
        }
        val tags = mutableListOf<String>()
        if ((ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) tags += "system app"
        if ((ai.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) tags += "debuggable"
        if (!ai.enabled) tags += "frozen"
        if ((ai.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0) tags += "allows backup"
        if ((ai.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0) tags += "allows unencrypted traffic"
        if (tags.isNotEmpty()) overview += "Flags" to tags.joinToString(", ")

        // signature
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= 28) pi.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        else pi.signatures?.firstOrNull()?.toByteArray()
        var sha: String? = null
        if (certBytes != null) {
            sha = MessageDigest.getInstance("SHA-256").digest(certBytes).joinToString(":") { "%02X".format(it) }
            try {
                val x = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(certBytes)) as X509Certificate
                overview += "Signed by" to x.subjectX500Principal.name.split(",").firstOrNull { it.trim().startsWith("CN=") || it.trim().startsWith("O=") }?.substringAfter("=").orEmpty().ifBlank { x.subjectX500Principal.name.take(60) }
                overview += "Certificate valid until" to java.text.DateFormat.getDateInstance().format(x.notAfter)
            } catch (_: Exception) {
            }
        }

        // permissions
        val req = pi.requestedPermissions.orEmpty()
        val reqFlags = pi.requestedPermissionsFlags
        val perms = req.indices.map { i ->
            val name = req[i]
            val granted = reqFlags != null && (reqFlags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
            val dangerous = try { (pm.getPermissionInfo(name, 0).protectionLevel and PermissionInfo.PROTECTION_MASK_BASE) == PermissionInfo.PROTECTION_DANGEROUS } catch (_: Exception) { false }
            Perm(name, granted, dangerous)
        }.sortedWith(compareByDescending<Perm> { it.dangerous }.thenBy { it.name })

        fun comps(list: Array<out android.content.pm.ComponentInfo>?, exported: (android.content.pm.ComponentInfo) -> Boolean) =
            list.orEmpty().map { Comp(it.name.removePrefix(pkg), exported(it)) }.sortedByDescending { it.exported }
        val activities = comps(pi.activities) { it.exported }
        val services = comps(pi.services) { it.exported }
        val receivers = comps(pi.receivers) { it.exported }
        val providers = comps(pi.providers) { it.exported }

        // trackers + frameworks from the APK
        val trackers = linkedSetOf<String>()
        val libs = sortedSetOf<String>()
        val apks = listOf(ai.sourceDir) + ai.splitSourceDirs.orEmpty()
        for (path in apks) {
            try {
                ZipFile(path).use { z ->
                    val entries = z.entries().asSequence().toList()
                    entries.filter { it.name.startsWith("lib/") && it.name.endsWith(".so") }.forEach { libs += it.name.substringAfterLast('/') }
                    entries.filter { it.name.matches(Regex("classes\\d*\\.dex")) && it.size in 1..80_000_000 }.take(8).forEach { e ->
                        val text = z.getInputStream(e).use { it.readBytes() }.toString(Charsets.ISO_8859_1)
                        TRACKERS.forEach { (name, sig) -> if (name !in trackers && text.contains(sig)) trackers += name }
                    }
                }
            } catch (_: Exception) {
            }
        }
        val frameworks = FRAMEWORKS.filter { (_, lib) -> libs.any { it.startsWith(lib.removeSuffix(".so")) } }.map { it.first }

        // what it actually used recently (Shizuku)
        val usage = mutableListOf<Pair<String, String>>()
        if (Shell.isReady) {
            val out = Shell.execBlocking("appops get $pkg").orEmpty()
            val names = mapOf(
                "CAMERA" to "Camera", "RECORD_AUDIO" to "Microphone", "FINE_LOCATION" to "Exact location", "COARSE_LOCATION" to "Location",
                "READ_CLIPBOARD" to "Clipboard", "READ_CONTACTS" to "Contacts", "READ_SMS" to "Texts", "READ_CALL_LOG" to "Call log",
                "GET_USAGE_STATS" to "App usage", "READ_EXTERNAL_STORAGE" to "Files", "READ_MEDIA_IMAGES" to "Photos",
                "SYSTEM_ALERT_WINDOW" to "Drawing over apps", "RUN_ANY_IN_BACKGROUND" to "Running in background",
            )
            out.lines().forEach { line ->
                val op = line.substringBefore(':').trim()
                val nice = names[op] ?: return@forEach
                val time = Regex("time=\\+?([0-9dhms+]+)").find(line)?.groupValues?.get(1)
                val mode = line.substringAfter(':').trim().substringBefore(';').trim()
                usage += nice to (if (time != null) "last used ${time.replace("+", "")} ago" else "never used") + " · $mode"
            }
        }

        return Info(pkg, label, overview, perms, activities, services, receivers, providers, trackers.toList(), frameworks, libs.toList(), usage, sha)
    }

    /** SHA-256 of the app's main APK file (for VirusTotal). */
    fun apkHash(ctx: Context, pkg: String): String? = try {
        Scanner.sha256(File(ctx.packageManager.getApplicationInfo(pkg, 0).sourceDir))
    } catch (_: Exception) { null }
}
