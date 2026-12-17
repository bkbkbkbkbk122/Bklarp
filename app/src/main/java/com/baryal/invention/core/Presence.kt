package com.baryal.invention.core

import com.baryal.invention.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Live "people using Heros right now" counter. While the app is open it sends a random,
 * anonymous ID once a minute; the server counts IDs seen in the last 2 minutes.
 */
object Presence {
    private val _online = MutableStateFlow<Int?>(null)
    val online: StateFlow<Int?> = _online

    val available: Boolean get() = BuildConfig.PRESENCE_URL.isNotBlank()

    private fun id(): String {
        if (Prefs.installId.value.isBlank()) Prefs.installId.value = UUID.randomUUID().toString()
        return Prefs.installId.value
    }

    suspend fun ping() = withContext(Dispatchers.IO) {
        if (!available || !Prefs.showOnline.value) { _online.value = null; return@withContext }
        try {
            val c = URL(BuildConfig.PRESENCE_URL).openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(JSONObject().put("id", id()).toString().toByteArray()) }
            if (c.responseCode == 200) {
                _online.value = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optInt("online", 0).coerceAtLeast(1)
            }
            c.disconnect()
        } catch (_: Exception) {
        }
    }
}
