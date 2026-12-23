package com.flyntro.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.flyntro.app.gl.angDist
import com.flyntro.app.gl.ll2v
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

class Place(val city: String, val country: String, val lat: Double, val lng: Double)

object Net {
    class HttpError(val code: Int) : Exception("http $code")
    private val io = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    /** a small JSON request that never takes longer than [totalMs] (a slow name lookup or a stalled connection cannot hold the app up). No answer in time is an ordinary
     *  error: withTimeout's own error counts as "cancelled", went past every catch, and the start stood still at "Finding your location…" without TRY AGAIN (2026-12-23) */
    suspend fun get(url: String, totalMs: Long = 12000): String {
        val job = io.async {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("Accept", "application/json")
            try { if (c.responseCode !in 200..299) throw HttpError(c.responseCode); c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
        }
        return try { withTimeoutOrNull(totalMs) { job.await() } } finally { job.cancel() } ?: throw java.io.IOException("no answer in time")
    }
}

/** Time zone of a city (Open-Meteo, only the rounded city coordinates are sent, once per city; the answer is kept on the device). "" = unknown. */
object Tz {
    suspend fun zoneOf(ctx: Context, lat: Double, lng: Double): String {
        val sp = ctx.getSharedPreferences("flyntro", Context.MODE_PRIVATE)
        val k = "%.1f,%.1f".format(java.util.Locale.US, lat, lng)
        val cache = try { JSONObject(sp.getString("flyntro_tz", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
        cache.optString(k, "").let { if (it.isNotEmpty()) return it }
        return try {
            val j = JSONObject(Net.get("https://api.open-meteo.com/v1/forecast?forecast_days=1&timezone=auto&latitude=%.2f&longitude=%.2f".format(java.util.Locale.US, lat, lng)))
            val z = j.optString("timezone", ""); java.time.ZoneId.of(z)   // (throws when it is not a real zone)
            cache.put(k, z); sp.edit().putString("flyntro_tz", cache.toString()).apply(); z
        } catch (e: CancellationException) { throw e } catch (e: Exception) { "" }   // (another chat was opened meanwhile: its time must not be emptied by this one)
    }
    /** "Thu 3:42 PM" (or "Thu 15:42") in that zone, from the synced real time: summer / winter time is always right */
    fun localTime(zone: String, nowMs: Long, h24: Boolean): String {
        val t = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMs), java.time.ZoneId.of(zone))
        val f = java.time.format.DateTimeFormatter.ofPattern(if (h24) "EEE HH:mm" else "EEE h:mm a", com.flyntro.app.I18n.locale)
        return t.format(f)
    }
}

/** Location: required, read from the device; only the city (and the city centre) is ever kept. */
object Places {
    class LocError(val code: Int) : Exception()   // 1 = permission denied, 2 = no position, -1 = no city found

    fun gpsOn(ctx: Context): Boolean {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) } catch (e: Exception) { true }
    }

    /** true when the position comes from a fake GPS / mock location app */
    @Suppress("DEPRECATION")
    fun isMock(l: Location): Boolean = if (android.os.Build.VERSION.SDK_INT >= 31) l.isMock else l.isFromMockProvider

    /**
     * The device position (only the city is used).
     * 0. GPS first (high accuracy, up to 10 s) when the person allowed the precise location,
     * 1. a fresh position from the network (Wi-Fi / mobile cells, balanced power), then low power,
     * 2. the Android location service directly, 3. the newest known position (up to 12 h: the city rarely changes).
     * Fails with LocError(2) only when all of them are empty.
     */
    @SuppressLint("MissingPermission")
    suspend fun position(ctx: Context): Location {
        val fused = LocationServices.getFusedLocationProviderClient(ctx)
        var old: Location? = null
        fun keep(l: Location?) { if (l != null && (old == null || l.time > old!!.time)) old = l }
        try { keep(withTimeoutOrNull(4000) { fused.lastLocation.await() }) } catch (e: SecurityException) { throw LocError(1) } catch (e: Exception) { }
        val precise = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val asks = listOfNotNull(
            if (precise) CurrentLocationRequest.Builder().setPriority(Priority.PRIORITY_HIGH_ACCURACY).setMaxUpdateAgeMillis(0).setDurationMillis(10000).build() to 10000L else null,
            CurrentLocationRequest.Builder().setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY).setMaxUpdateAgeMillis(0).setDurationMillis(12000).build() to 12000L,
            CurrentLocationRequest.Builder().setPriority(Priority.PRIORITY_LOW_POWER).setDurationMillis(8000).build() to 8000L)
        for ((req, ms) in asks) {
            try {
                val cts = CancellationTokenSource()
                val loc = try { withTimeoutOrNull(ms) { fused.getCurrentLocation(req, cts.token).await() } } finally { cts.cancel() }
                if (loc != null) return loc
            } catch (e: SecurityException) { throw LocError(1) } catch (e: Exception) { }
        }
        // without Google Play services (or when they give nothing): ask Android's own location service
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = try { lm.getProviders(true).filter { it == LocationManager.NETWORK_PROVIDER || it == LocationManager.FUSED_PROVIDER || it == LocationManager.PASSIVE_PROVIDER || it == LocationManager.GPS_PROVIDER } } catch (e: Exception) { emptyList() }
        for (p in providers) try { keep(lm.getLastKnownLocation(p)) } catch (e: Exception) { }
        val lmEnd = System.currentTimeMillis() + 10000   // at most 10 s for all of them together
        if (android.os.Build.VERSION.SDK_INT >= 30) for (p in providers.filter { it != LocationManager.PASSIVE_PROVIDER }) {
            val left = lmEnd - System.currentTimeMillis(); if (left < 500) break
            try {
                val loc = withTimeoutOrNull(left) {
                    kotlinx.coroutines.suspendCancellableCoroutine<Location?> { c ->
                        val sig = android.os.CancellationSignal(); c.invokeOnCancellation { sig.cancel() }
                        lm.getCurrentLocation(p, sig, ctx.mainExecutor) { l -> if (c.isActive) c.resumeWith(Result.success(l)) }
                    }
                }
                if (loc != null) return loc
            } catch (e: Exception) { }
        }
        old?.let { if (System.currentTimeMillis() - it.time < 12 * 3600_000L) return it }
        throw LocError(2)
    }

    suspend fun searchCities(q: String): List<Place> {
        val j = JSONObject(Net.get("https://geocoding-api.open-meteo.com/v1/search?count=10&language=en&format=json&name=" + URLEncoder.encode(q, "UTF-8")))
        val a = j.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Place>()
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            if (!Regex("^PPL").containsMatchIn(x.optString("feature_code", "PPL"))) continue
            out.add(Place(x.getString("name"), Geo.ISO_NAME[x.optString("country_code").lowercase()] ?: x.optString("country", ""), x.getDouble("latitude"), x.getDouble("longitude")))
        }
        return out
    }

    /** a point on a 0.02° grid (about 2 km): the exact GPS position never leaves the phone */
    fun blur(x: Double) = (x * 50).roundToInt() / 50.0

    /** the last ~2 km cell that was looked up and its city, kept on the phone: opening the app again in the same place asks no service
     *  (BigDataCloud refuses an address that asks too often) */
    private const val CELL_KEY = "geo_cell"
    fun forgetCell(ctx: Context) { ctx.getSharedPreferences("flyntro", Context.MODE_PRIVATE).edit().remove(CELL_KEY).apply() }

    /** when the phone gives no position (no GPS fix, network location off or slow): the city from the internet connection
     *  (BigDataCloud without coordinates looks at the connection's address) */
    suspend fun ipPlace(): Place? = try {
        val j = JSONObject(Net.get("https://api.bigdatacloud.net/data/reverse-geocode-client?localityLanguage=en"))
        val name = j.optString("city").ifEmpty { j.optString("locality") }; val cc = j.optString("countryCode").lowercase()
        val la = j.optDouble("latitude", Double.NaN); val lo = j.optDouble("longitude", Double.NaN)
        if (name.isEmpty() || la.isNaN() || lo.isNaN() || (la == 0.0 && lo == 0.0)) null else {
            val country = Geo.ISO_NAME[cc] ?: ""; val here = ll2v(la, lo)
            val cl = try { searchCities(name).filter { country.isEmpty() || it.country == country }.minByOrNull { angDist(here, ll2v(it.lat, it.lng)) } } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            if (cl != null && angDist(here, ll2v(cl.lat, cl.lng)) < 0.08) Place(cl.city, country.ifEmpty { cl.country }, cl.lat, cl.lng)
            else Place(name, country, (la * 10).roundToInt() / 10.0, (lo * 10).roundToInt() / 10.0)
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    /** city, country and the city's centre (never the exact position) */
    suspend fun placeFromCoords(ctx: Context, la: Double, lo: Double): Place? {
        val here = ll2v(la, lo); var place: Place? = null
        val sp = ctx.getSharedPreferences("flyntro", Context.MODE_PRIVATE); val cell = "${blur(la)},${blur(lo)}"
        fun last(near: Double): Place? = try {   // the city of the last time: the same cell, or not farther than [near] from it
            val c = JSONObject(sp.getString(CELL_KEY, null) ?: "{}"); val (a, b) = c.getString("c").split(',').map { it.toDouble() }
            if (c.getString("city").isNotEmpty() && (c.getString("c") == cell || angDist(here, ll2v(a, b)) < near)) Place(c.getString("city"), c.optString("country"), c.getDouble("lat"), c.getDouble("lng")) else null
        } catch (e: Exception) { null }
        last(0.0)?.let { return it }
        try {
            val url = "https://api.bigdatacloud.net/data/reverse-geocode-client?localityLanguage=en&latitude=${blur(la)}&longitude=${blur(lo)}"
            val j = JSONObject(try { Net.get(url) } catch (e: Net.HttpError) {
                if (e.code != 429 && e.code < 500) throw e
                kotlinx.coroutines.delay(1500); Net.get(url)   // busy for a moment: once more
            })
            val name = j.optString("city").ifEmpty { j.optString("locality") }; val cc = j.optString("countryCode").lowercase()
            if (name.isNotEmpty()) {
                val country = Geo.ISO_NAME[cc] ?: ""
                val cl = try { searchCities(name).filter { country.isEmpty() || it.country == country }.minByOrNull { angDist(here, ll2v(it.lat, it.lng)) } } catch (e: Exception) { null }
                val pl = if (cl != null && angDist(here, ll2v(cl.lat, cl.lng)) < 0.05) Place(cl.city, country.ifEmpty { cl.country }, cl.lat, cl.lng)
                    else Place(name, country, (la * 10).roundToInt() / 10.0, (lo * 10).roundToInt() / 10.0)
                place = pl
                sp.edit().putString(CELL_KEY, JSONObject().put("c", cell).put("city", pl.city).put("country", pl.country).put("lat", pl.lat).put("lng", pl.lng).toString()).apply()
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        // the service does not answer: still my city when I am near it (about 25 km). The nearest listed city can even be in another country, and the profile followed it (2026-12-23)
        if (place == null) last(0.004)?.let { return it }
        if (place == null) {
            var best: City? = null; var bd = 0.2
            Geo.cities.forEach { c -> val d = angDist(here, ll2v(c.lat, c.lng)); if (d < bd) { bd = d; best = c } }
            best?.let { b -> place = Place(b.name, Geo.canon(Countries.countryAt(b.lat, b.lng) ?: ""), b.lat, b.lng) }
        }
        return place
    }
}
