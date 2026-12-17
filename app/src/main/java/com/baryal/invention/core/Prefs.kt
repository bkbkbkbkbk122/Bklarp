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

    /** 0 = follow system, 1 = dark, 2 = light */
    val themeMode = IntPref("theme_mode", 1)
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
