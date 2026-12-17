package com.baryal.invention.security

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Looks for the patterns scam and phishing links use. It never opens the page. */
object LinkAnalyzer {
    enum class Level { SAFE, CAUTION, DANGER }
    data class Result(val url: String, val host: String, val level: Level, val score: Int, val reasons: List<String>, val good: List<String>)

    private val SHORTENERS = setOf("bit.ly", "tinyurl.com", "t.co", "goo.gl", "is.gd", "cutt.ly", "ow.ly", "rb.gy", "shorturl.at", "tiny.cc", "rebrand.ly", "s.id", "t.ly")
    private val RISKY_TLDS = setOf("zip", "mov", "xyz", "top", "click", "tk", "ml", "ga", "cf", "gq", "work", "support", "rest", "cam", "icu", "buzz", "monster", "cyou", "sbs", "lol", "quest", "beauty", "hair", "skin", "bond")
    private val BRANDS = listOf(
        "paypal", "apple", "icloud", "google", "microsoft", "outlook", "office365", "amazon", "netflix", "instagram", "facebook",
        "whatsapp", "roblox", "steam", "discord", "tiktok", "snapchat", "binance", "coinbase", "metamask", "chase", "wellsfargo",
        "bankofamerica", "usps", "fedex", "dhl", "ups", "irs", "spotify", "epicgames", "fortnite", "samsung",
    )
    private val BAIT = listOf("login", "signin", "verify", "verification", "secure", "account", "update", "unlock", "suspend", "confirm",
        "free", "gift", "prize", "winner", "claim", "bonus", "wallet", "airdrop", "nitro", "robux", "vbucks", "giveaway", "reward")
    private val LOOKALIKE = Regex("(paypa1|g00gle|go0gle|app1e|amaz0n|micr0soft|netf1ix|faceb00k|1nstagram|disc0rd|rob1ox|stearn)")

    /** The domain people actually register, e.g. "secure.paypal.com.evil.xyz" → "evil.xyz". */
    private fun registrable(host: String): String {
        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return host
        val twoPartTld = parts.takeLast(2).joinToString(".") in setOf("co.uk", "com.au", "co.in", "com.br", "co.jp", "com.mx", "co.za", "com.tr")
        return parts.takeLast(if (twoPartTld) 3 else 2).joinToString(".")
    }

    fun analyze(input: String): Result? {
        var raw = input.trim()
        if (raw.isEmpty()) return null
        if (!raw.contains("://")) raw = "https://$raw"
        val uri = try { URI(raw.replace(" ", "%20")) } catch (_: Exception) { return null }
        val host = (uri.host ?: return null).lowercase().trimEnd('.')
        val reg = registrable(host)
        val reasons = mutableListOf<String>()
        val good = mutableListOf<String>()
        var score = 0

        if (Signatures.domains.any { host == it || host.endsWith(".$it") }) {
            return Result(raw, host, Level.DANGER, 10, listOf("This site is on the known scam/malware list"), emptyList())
        }
        if (uri.scheme.equals("http", true)) { score += 1; reasons += "Not encrypted (http, not https)" } else good += "Uses a secure connection (https)"
        if (host.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}")) || host.contains(':')) { score += 3; reasons += "Uses a raw IP address instead of a name" }
        if (host.split('.').any { it.startsWith("xn--") }) { score += 3; reasons += "Uses lookalike letters from other alphabets (punycode)" }
        if (raw.substringAfter("://").substringBefore('/').contains('@')) { score += 3; reasons += "Has an @ that hides the real site address" }
        if (uri.port != -1 && uri.port != 80 && uri.port != 443) { score += 1; reasons += "Uses an unusual port (${uri.port})" }
        val tld = host.substringAfterLast('.')
        if (tld in RISKY_TLDS) { score += 2; reasons += "Ends in .$tld, a domain often used by scams" }
        if (host.count { it == '.' } >= 4) { score += 1; reasons += "Very long chain of subdomains" }
        if (host.count { it == '-' } >= 3) { score += 1; reasons += "Lots of hyphens in the site name" }
        if (raw.length > 120) { score += 1; reasons += "Unusually long link" }
        if (reg in SHORTENERS) { score += 1; reasons += "Short link: the real destination is hidden. Expand it first" }
        if (LOOKALIKE.containsMatchIn(host)) { score += 3; reasons += "Spelled to look like a famous brand (numbers instead of letters)" }

        val regName = reg.substringBefore('.')
        val brandElsewhere = BRANDS.firstOrNull { b -> (host.contains(b) || uri.path.orEmpty().lowercase().contains(b)) && !regName.contains(b) }
        if (brandElsewhere != null) { score += 3; reasons += "Mentions \"$brandElsewhere\" but the real site is $reg" }
        val bait = BAIT.filter { raw.lowercase().contains(it) }.take(3)
        if (bait.isNotEmpty()) { score += minOf(2, bait.size); reasons += "Bait words: ${bait.joinToString(", ")}" }

        if (reasons.isEmpty()) good += "No common scam patterns found"
        val level = when {
            score >= 3 -> Level.DANGER
            score >= 1 -> Level.CAUTION
            else -> Level.SAFE
        }
        return Result(raw, host, level, score, reasons, good)
    }

    /** Follows redirects without loading the page, to show where a short link really goes. */
    fun expand(url: String): List<String> {
        val chain = mutableListOf<String>()
        var current = if (url.contains("://")) url else "https://$url"
        repeat(8) {
            chain += current
            val c = URL(current).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.requestMethod = "HEAD"
            c.connectTimeout = 6000
            c.readTimeout = 6000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) BaryalLinkCheck")
            val code = try { c.responseCode } finally { }
            val loc = c.getHeaderField("Location")
            c.disconnect()
            if (code !in 300..399 || loc.isNullOrBlank()) return chain
            current = URL(URL(current), loc).toString()
        }
        return chain
    }
}
