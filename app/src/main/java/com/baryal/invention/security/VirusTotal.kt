package com.baryal.invention.security

import com.baryal.invention.core.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Looks up a file fingerprint (SHA-256) on VirusTotal with your own free API key.
 * Only the fingerprint is sent, never the file.
 */
object VirusTotal {
    data class Result(val malicious: Int, val suspicious: Int, val total: Int, val label: String?, val known: Boolean)

    val hasKey: Boolean get() = Prefs.vtKey.value.isNotBlank()

    class RateLimited : Exception("VirusTotal limit reached (free keys allow 4 checks a minute). Try again shortly.")

    private fun cacheGet(hash: String): Result? = try {
        val o = JSONObject(Prefs.vtCache.value).optJSONObject(hash) ?: return null
        if (System.currentTimeMillis() - o.optLong("t") > 7L * 86_400_000) null
        else Result(o.optInt("m"), o.optInt("s"), o.optInt("n"), o.optString("l").ifBlank { null }, o.optBoolean("k"))
    } catch (_: Exception) { null }

    private fun cachePut(hash: String, r: Result) {
        try {
            val root = JSONObject(Prefs.vtCache.value)
            root.put(hash, JSONObject().put("m", r.malicious).put("s", r.suspicious).put("n", r.total).put("l", r.label ?: "").put("k", r.known).put("t", System.currentTimeMillis()))
            // keep the cache small
            if (root.length() > 400) root.keys().asSequence().take(100).toList().forEach { root.remove(it) }
            Prefs.vtCache.value = root.toString()
        } catch (_: Exception) {
        }
    }

    fun cached(hash: String): Result? = cacheGet(hash)

    suspend fun lookup(hash: String, useCache: Boolean = true): Result = withContext(Dispatchers.IO) {
        if (useCache) cacheGet(hash)?.let { return@withContext it }
        val key = Prefs.vtKey.value.trim()
        if (key.isEmpty()) throw IllegalStateException("Add your free VirusTotal API key first")
        val c = URL("https://www.virustotal.com/api/v3/files/$hash").openConnection() as HttpURLConnection
        c.setRequestProperty("x-apikey", key)
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        try {
            when (c.responseCode) {
                404 -> Result(0, 0, 0, null, false).also { cachePut(hash, it) }
                429 -> throw RateLimited()
                401, 403 -> throw IllegalStateException("VirusTotal rejected the API key. Check it in Shield settings.")
                200 -> {
                    val a = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONObject("data").getJSONObject("attributes")
                    val st = a.optJSONObject("last_analysis_stats") ?: JSONObject()
                    var total = 0
                    st.keys().forEach { total += st.optInt(it) }
                    val label = a.optJSONObject("popular_threat_classification")?.optString("suggested_threat_label")?.ifBlank { null }
                    Result(st.optInt("malicious"), st.optInt("suspicious"), total, label, true).also { cachePut(hash, it) }
                }
                else -> throw IllegalStateException("VirusTotal answered ${c.responseCode}")
            }
        } finally {
            c.disconnect()
        }
    }

    fun describe(r: Result): String = when {
        !r.known -> "VirusTotal has never seen this file"
        r.malicious == 0 && r.suspicious == 0 -> "Clean on VirusTotal (0 of ${r.total} engines)"
        else -> "${r.malicious} of ${r.total} engines flag it" + (r.label?.let { " as $it" } ?: "")
    }
}
