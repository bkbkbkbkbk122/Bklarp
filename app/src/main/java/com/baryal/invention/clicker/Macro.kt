package com.baryal.invention.clicker

import com.baryal.invention.core.Prefs
import com.baryal.invention.core.ShellCmd
import org.json.JSONArray
import org.json.JSONObject

enum class StepType(val label: String) { TAP("Tap"), SWIPE("Swipe"), WAIT("Wait"), TEXT("Type text"), BACK("Back"), HOME("Home"), RECENTS("Recent apps"), APP("Open app") }

data class Step(
    val type: StepType,
    val x: Int = 0, val y: Int = 0, val x2: Int = 0, val y2: Int = 0,
    val ms: Int = 500,
    val text: String = "",
) {
    fun describe(): String = when (type) {
        StepType.TAP -> "Tap at $x, $y"
        StepType.SWIPE -> "Swipe $x,$y → $x2,$y2"
        StepType.WAIT -> "Wait ${ms} ms"
        StepType.TEXT -> "Type \"${text.take(24)}\""
        StepType.APP -> "Open $text"
        else -> type.label
    }

    /** The ADB shell command for this step (null for waits, handled by the runner). */
    fun command(): String? = when (type) {
        StepType.TAP -> "input tap $x $y"
        StepType.SWIPE -> "input swipe $x $y $x2 $y2 ${ms.coerceIn(50, 5000)}"
        StepType.WAIT -> null
        StepType.TEXT -> "input text ${ShellCmd.q(text.replace(" ", "%s"))}"
        StepType.BACK -> "input keyevent 4"
        StepType.HOME -> "input keyevent 3"
        StepType.RECENTS -> "input keyevent 187"
        StepType.APP -> "monkey -p ${ShellCmd.q(text)} -c android.intent.category.LAUNCHER 1"
    }

    fun toJson(): JSONObject = JSONObject().put("t", type.name).put("x", x).put("y", y).put("x2", x2).put("y2", y2).put("ms", ms).put("text", text)

    companion object {
        fun fromJson(o: JSONObject) = Step(
            StepType.valueOf(o.getString("t")), o.optInt("x"), o.optInt("y"), o.optInt("x2"), o.optInt("y2"), o.optInt("ms", 500), o.optString("text"),
        )
    }
}

data class Macro(val name: String, val steps: List<Step>, val repeat: Int = 1, val gapMs: Int = 300) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("repeat", repeat).put("gap", gapMs)
        .put("steps", JSONArray().apply { steps.forEach { put(it.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject): Macro {
            val a = o.optJSONArray("steps") ?: JSONArray()
            return Macro(o.optString("name", "Macro"), List(a.length()) { Step.fromJson(a.getJSONObject(it)) }, o.optInt("repeat", 1), o.optInt("gap", 300))
        }
    }
}

object Macros {
    fun load(): List<Macro> = try {
        val a = JSONArray(Prefs.macros.value.ifBlank { "[]" })
        List(a.length()) { Macro.fromJson(a.getJSONObject(it)) }
    } catch (_: Exception) { emptyList() }

    fun save(list: List<Macro>) {
        Prefs.macros.value = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()
    }
}
