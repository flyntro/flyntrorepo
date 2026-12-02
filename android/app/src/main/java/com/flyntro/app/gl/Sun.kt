package com.flyntro.app.gl

import android.os.SystemClock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.*

/** Accurate world time (time.now -> Cloudflare -> Date header of the website) and the sun position from it. */
object Clock {
    @Volatile var offset = 0L   // real UTC minus this device's clock, ms
    @Volatile var synced = false
    fun now() = System.currentTimeMillis() + offset

    private fun get(url: String, method: String = "GET"): Pair<String, HttpURLConnection> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method; c.useCaches = false; c.connectTimeout = 4000; c.readTimeout = 4000
        c.setRequestProperty("Cache-Control", "no-store")
        val body = if (method == "HEAD") "" else c.inputStream.bufferedReader().use { it.readText() }
        if (method == "HEAD") c.responseCode
        return body to c
    }

    private val sources: List<() -> Double> = listOf(
        { parseIso(JSONObject(get("https://time.now/developer/api/timezone/Etc/UTC").first).getString("utc_datetime")) },
        { Regex("ts=([\\d.]+)").find(get("https://cloudflare.com/cdn-cgi/trace").first)!!.groupValues[1].toDouble() * 1000 },
        { val (_, c) = get("https://flyntro.github.io/flyntrorepo/version.json", "HEAD"); c.getHeaderFieldDate("Date", 0L).toDouble().takeIf { it > 0 } ?: throw Exception("no date") },
    )

    private fun parseIso(s: String): Double {
        // 2026-12-02T12:00:00.123456+00:00
        val m = Regex("(\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d)(\\.\\d+)?").find(s) ?: throw Exception("time")
        val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val base = f.parse(m.groupValues[1])!!.time.toDouble()
        val frac = m.groupValues[2].takeIf { it.isNotEmpty() }?.let { ("0$it").toDouble() * 1000 } ?: 0.0
        return base + frac
    }

    /** blocking: call from a background thread */
    fun sync() {
        for (src in sources) {
            var best: Pair<Double, Long>? = null
            for (k in 0 until 4) {
                try {
                    val t0 = SystemClock.elapsedRealtime(); val w0 = System.currentTimeMillis(); val t = src(); val rtt = SystemClock.elapsedRealtime() - t0
                    if (t.isFinite() && (best == null || rtt < best.first)) best = rtt.toDouble() to (t + rtt / 2.0 - (w0 + rtt)).roundToLong()
                } catch (e: Exception) { break }
            }
            if (best != null) { offset = best.second; synced = true; return }
        }
    }

    fun sunDirection(ms: Long): V3 {
        val n = ms / 86400000.0 + 2440587.5 - 2451545.0; val R = PI / 180
        val L = 280.460 + 0.9856474 * n; val g = (357.528 + 0.9856003 * n) * R
        val lam = (L + 1.915 * sin(g) + 0.020 * sin(2 * g)) * R; val eps = (23.439 - 0.0000004 * n) * R
        val decl = asin(sin(eps) * sin(lam)); val ra = atan2(cos(eps) * sin(lam), cos(lam))
        val gmst = (18.697374558 + 24.06570982441908 * n) * 15
        var lng = ra / R - gmst; lng = ((lng + 540) % 360 + 360) % 360 - 180
        return ll2v(decl / R, lng).normalize()
    }
}
