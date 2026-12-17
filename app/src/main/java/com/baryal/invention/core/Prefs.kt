package com.baryal.invention.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Tiny reactive settings store. Every value is a StateFlow so the UI updates live. */
object Prefs {
    internal lateinit var sp: SharedPreferences

    fun init(context: Context) {
        if (!::sp.isInitialized) {
            sp = context.applicationContext.getSharedPreferences("baryal", Context.MODE_PRIVATE)
        }
    }

    /** 3 = black (default), 1 = liquid, 2 = light, 0 = follow system */
    val themeMode = IntPref("theme_v2", 3)

    /** Version of the Terms/Privacy the user accepted (0 = not yet). */
    val acceptedTerms = IntPref("accepted_terms", 0)

    val installGuard = BoolPref("install_guard", true)
    val guardSeq = IntPref("guard_seq", -1)
    val guardLastFileCheck = StringPref("guard_last_files", "0")
    val chargeAlert = BoolPref("charge_alert", false)
    val chargeLimit = IntPref("charge_limit", 80)
    val chargeNotified = BoolPref("charge_notified", false)
    val heatAlert = BoolPref("heat_alert", true)

    val islandWidth = IntPref("island_w", 118)
    val islandY = IntPref("island_y", 10)
    val islandCharge = BoolPref("island_charge", true)
    val islandBattery = BoolPref("island_battery", true)
    val kbAutoCorrect = BoolPref("kb_autocorrect", true)
    val kbSuggest = BoolPref("kb_suggest", true)

    /** TikTok share: 0 = ask, 1 = video, 2 = song, 3 = both */
    val ttAuto = IntPref("tt_auto", 0)
    /** 0 = loop one, 1 = auto-play next */
    val ttPlayMode = IntPref("tt_play_mode", 1)
    val ttExport = BoolPref("tt_export", true)

    val clickInterval = IntPref("click_interval", 300)
    val clickRepeat = IntPref("click_repeat", 0)
    val clickPoints = StringPref("click_points", "")
    val macros = StringPref("macros", "")
    val islandAutoAlign = BoolPref("island_auto", true)

    val vtKey = StringPref("vt_key", "")
    val vtCache = StringPref("vt_cache", "{}")

    val aiProvider = IntPref("ai_provider", 0)
    val aiBase = StringPref("ai_base", "https://openrouter.ai/api/v1")
    val aiKey = StringPref("ai_key", "")
    val aiModel = StringPref("ai_model", "openrouter/auto")
    val aiSystem = StringPref("ai_system", "You are a helpful assistant inside the Heros app. Be clear and concise.")
    val cfAccount = StringPref("cf_account", "")

    val serverPort = IntPref("server_port", 8080)
    val serverToken = StringPref("server_token", "")
    val serverFiles = BoolPref("server_files", true)
    val serverAi = BoolPref("server_ai", false)

    val installId = StringPref("install_id", "")
    val showOnline = BoolPref("show_online", true)

    val gameClear = BoolPref("game_clear", true)
    val gameDnd = BoolPref("game_dnd", false)
    val gameHz = BoolPref("game_hz", true)
    val gameOverlay = BoolPref("game_overlay", false)
    val gamePerf = BoolPref("game_perf", true)
    /** index into AppFonts */
    val appFont = IntPref("app_font", 0)

    val dailyScan = BoolPref("daily_scan", true)
    val lastReport = StringPref("last_report", "")
    val trustedApps = StringSetPref("trusted_apps")

    /** 0 = auto, 1 = light, 2 = dark */
    val kbTheme = IntPref("kb_theme", 0)
    val kbHaptics = BoolPref("kb_haptics", true)
    val kbSound = BoolPref("kb_sound", false)
    val kbAutoCap = BoolPref("kb_autocap", true)
    val kbDoubleSpace = BoolPref("kb_double_space", true)

    val overlayX = IntPref("overlay_x", 40)
    val overlayY = IntPref("overlay_y", 160)

    val codeText = StringPref("code_text", "")
    val codeLang = IntPref("code_lang", 3)
}

class BoolPref(private val key: String, private val def: Boolean) {
    private val state by lazy { MutableStateFlow(Prefs.sp.getBoolean(key, def)) }
    val flow: StateFlow<Boolean> get() = state
    var value: Boolean
        get() = state.value
        set(v) {
            state.value = v
            Prefs.sp.edit().putBoolean(key, v).apply()
        }
}

class IntPref(private val key: String, private val def: Int) {
    private val state by lazy { MutableStateFlow(Prefs.sp.getInt(key, def)) }
    val flow: StateFlow<Int> get() = state
    var value: Int
        get() = state.value
        set(v) {
            state.value = v
            Prefs.sp.edit().putInt(key, v).apply()
        }
}

class StringPref(private val key: String, private val def: String) {
    private val state by lazy { MutableStateFlow(Prefs.sp.getString(key, def) ?: def) }
    val flow: StateFlow<String> get() = state
    var value: String
        get() = state.value
        set(v) {
            state.value = v
            Prefs.sp.edit().putString(key, v).apply()
        }
}

class StringSetPref(private val key: String) {
    private val state by lazy { MutableStateFlow(Prefs.sp.getStringSet(key, emptySet())?.toSet() ?: emptySet()) }
    val flow: StateFlow<Set<String>> get() = state
    var value: Set<String>
        get() = state.value
        set(v) {
            state.value = v
            Prefs.sp.edit().putStringSet(key, v).apply()
        }

    fun add(item: String) { value = value + item }
    fun remove(item: String) { value = value - item }
}
