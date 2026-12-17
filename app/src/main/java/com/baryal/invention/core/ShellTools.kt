package com.baryal.invention.core

import com.baryal.invention.BuildConfig

/** Helpers + definitions for the Shizuku Toolbox. */
object ShellCmd {
    /** Safely single-quotes a value for the shell. */
    fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    fun looksFailed(out: String?): Boolean =
        out == null || out.contains("Exception") || out.contains("Failure") ||
            out.contains("Error:", ignoreCase = true) || out.contains("not allowed", ignoreCase = true) ||
            out.contains("Permission denial", ignoreCase = true) || out.contains("Unknown command", ignoreCase = true)

    /** Packages we never let you freeze / remove / clear, because the phone would break. */
    val PROTECTED = setOf(
        "android", "com.android.systemui", "com.android.settings", "com.android.phone",
        "com.android.providers.settings", "com.android.shell", "moe.shizuku.privileged.api",
        "com.baryal.invention", "com.google.android.gms", "com.android.packageinstaller",
        "com.google.android.packageinstaller", "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
    )
}

data class ShellToggle(
    val key: String,
    val title: String,
    val subtitle: String,
    val read: String,
    val isOn: (String) -> Boolean,
    val on: String,
    val off: String,
)

/** One-tap removal lists for common pre-installed extras (restorable from App Manager → Removed). */
object DebloatPresets {
    data class Preset(val name: String, val desc: String, val packages: List<String>)

    val all = listOf(
        Preset("Facebook leftovers", "Hidden Facebook services that come pre-installed on many phones", listOf(
            "com.facebook.appmanager", "com.facebook.services", "com.facebook.system",
        )),
        Preset("Samsung extras", "Samsung Free, Global Goals, AR Zone and AR Doodle", listOf(
            "com.samsung.android.app.spage", "com.samsung.sree", "com.samsung.android.arzone", "com.samsung.android.ardrawing",
        )),
        Preset("Xiaomi ads & analytics", "MIUI system ads and usage analytics", listOf(
            "com.miui.msa.global", "com.miui.analytics",
        )),
        Preset("Microsoft preloads", "LinkedIn and Office stubs some phones ship with", listOf(
            "com.linkedin.android", "com.microsoft.appmanager",
        )),
    )
}

object ShellToggles {
    private fun setting(ns: String, name: String, onValue: String = "1", offValue: String = "0") =
        Triple("settings get $ns $name", "settings put $ns $name $onValue", "settings put $ns $name $offValue")

    private fun simple(key: String, title: String, subtitle: String, ns: String, name: String): ShellToggle {
        val (r, on, off) = setting(ns, name)
        return ShellToggle(key, title, subtitle, r, { it.trim() == "1" }, on, off)
    }

    val all: List<ShellToggle> = listOf(
        if (BuildConfig.PLAY) {
            ShellToggle(
                "adblock", "Safe DNS", "Blocks known malware & phishing sites in every app (Quad9 Private DNS)",
                "settings get global private_dns_mode; settings get global private_dns_specifier",
                { it.contains("hostname") && it.contains("quad9") },
                "settings put global private_dns_specifier dns.quad9.net; settings put global private_dns_mode hostname",
                "settings put global private_dns_mode opportunistic",
            )
        } else {
            ShellToggle(
                "adblock", "Ad blocker", "Blocks ads & trackers in every app (AdGuard Private DNS)",
                "settings get global private_dns_mode; settings get global private_dns_specifier",
                { it.contains("hostname") && it.contains("adguard") },
                "settings put global private_dns_specifier dns.adguard-dns.com; settings put global private_dns_mode hostname",
                "settings put global private_dns_mode opportunistic",
            )
        },
        ShellToggle(
            "wifi", "Wi-Fi", "Turn Wi-Fi on or off",
            "settings get global wifi_on", { it.trim() == "1" || it.trim() == "2" },
            "cmd wifi set-wifi-enabled enabled || svc wifi enable",
            "cmd wifi set-wifi-enabled disabled || svc wifi disable",
        ),
        ShellToggle(
            "bluetooth", "Bluetooth", "Turn Bluetooth on or off",
            "settings get global bluetooth_on", { it.trim() == "1" },
            "cmd bluetooth_manager enable || svc bluetooth enable",
            "cmd bluetooth_manager disable || svc bluetooth disable",
        ),
        ShellToggle(
            "data", "Mobile data", "Turn mobile data on or off",
            "settings get global mobile_data", { it.trim() == "1" },
            "svc data enable", "svc data disable",
        ),
        ShellToggle(
            "airplane", "Airplane mode", "All radios off in one tap",
            "settings get global airplane_mode_on", { it.trim() == "1" },
            "cmd connectivity airplane-mode enable", "cmd connectivity airplane-mode disable",
        ),
        ShellToggle(
            "saver", "Battery saver", "Force battery saver on or off",
            "settings get global low_power", { it.trim() == "1" },
            "settings put global low_power 1; cmd power set-mode 1",
            "settings put global low_power 0; cmd power set-mode 0",
        ),
        ShellToggle(
            "awake", "Stay awake while charging", "Screen never sleeps while plugged in",
            "settings get global stay_on_while_plugged_in", { val v = it.trim(); v.isNotEmpty() && v != "0" && v != "null" },
            "settings put global stay_on_while_plugged_in 7", "settings put global stay_on_while_plugged_in 0",
        ),
        ShellToggle(
            "dark", "Force dark mode in all apps", "Even apps without a dark theme (reopen apps to apply)",
            "getprop debug.hwui.force_dark", { it.trim() == "true" },
            "setprop debug.hwui.force_dark true", "setprop debug.hwui.force_dark false",
        ),
        simple("rotate", "Auto-rotate", "Rotate the screen with the phone", "system", "accelerometer_rotation"),
        simple("batterypct", "Battery percentage", "Show the battery % in the status bar", "system", "status_bar_show_battery_percent"),
        ShellToggle(
            "headsup", "Pop-up notifications", "Banners that drop down from the top",
            "settings get global heads_up_notifications_enabled", { it.trim() != "0" },
            "settings put global heads_up_notifications_enabled 1", "settings put global heads_up_notifications_enabled 0",
        ),
        simple("taps", "Show taps", "Draws a dot where you touch (great for recordings)", "system", "show_touches"),
        simple("pointer", "Pointer location", "Shows touch coordinates on screen", "system", "pointer_location"),
        ShellToggle(
            "bounds", "Show layout bounds", "Outlines every UI element (developer view)",
            "getprop debug.layout", { it.trim() == "true" },
            "setprop debug.layout true; service call activity 1599295570",
            "setprop debug.layout false; service call activity 1599295570",
        ),
    )

    val groups: List<Pair<String, List<String>>> = listOf(
        "Network" to listOf("adblock", "wifi", "bluetooth", "data", "airplane"),
        "Power" to listOf("saver", "awake"),
        "Display & system" to listOf("batterypct", "dark", "rotate", "headsup"),
        "Developer" to listOf("taps", "pointer", "bounds"),
    )

    fun byKey(key: String) = all.first { it.key == key }
}
