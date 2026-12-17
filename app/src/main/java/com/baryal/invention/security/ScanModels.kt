package com.baryal.invention.security

import org.json.JSONArray
import org.json.JSONObject

enum class Verdict { CLEAN, SUSPICIOUS, THREAT }
enum class TargetKind { APP, FILE }

data class Finding(
    val kind: TargetKind,
    val title: String,
    val target: String, // package name or file path
    val verdict: Verdict,
    val reasons: List<String>,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("kind", kind.name)
        .put("title", title)
        .put("target", target)
        .put("verdict", verdict.name)
        .put("reasons", JSONArray(reasons))

    companion object {
        fun fromJson(o: JSONObject): Finding {
            val r = o.optJSONArray("reasons") ?: JSONArray()
            return Finding(
                kind = TargetKind.valueOf(o.getString("kind")),
                title = o.getString("title"),
                target = o.getString("target"),
                verdict = Verdict.valueOf(o.getString("verdict")),
                reasons = List(r.length()) { r.getString(it) },
            )
        }
    }
}

data class ScanReport(
    val time: Long,
    val appsScanned: Int,
    val filesScanned: Int,
    val durationMs: Long,
    val filesIncluded: Boolean,
    val findings: List<Finding>,
) {
    val threats get() = findings.count { it.verdict == Verdict.THREAT }
    val suspicious get() = findings.count { it.verdict == Verdict.SUSPICIOUS }

    fun toJson(): String = JSONObject()
        .put("time", time)
        .put("apps", appsScanned)
        .put("files", filesScanned)
        .put("duration", durationMs)
        .put("filesIncluded", filesIncluded)
        .put("findings", JSONArray().apply { findings.forEach { put(it.toJson()) } })
        .toString()

    companion object {
        fun fromJson(s: String): ScanReport? = try {
            val o = JSONObject(s)
            val arr = o.optJSONArray("findings") ?: JSONArray()
            ScanReport(
                time = o.getLong("time"),
                appsScanned = o.optInt("apps"),
                filesScanned = o.optInt("files"),
                durationMs = o.optLong("duration"),
                filesIncluded = o.optBoolean("filesIncluded"),
                findings = List(arr.length()) { Finding.fromJson(arr.getJSONObject(it)) },
            )
        } catch (e: Exception) {
            null
        }
    }
}

data class ScanProgress(val phase: String, val detail: String, val fraction: Float?)
