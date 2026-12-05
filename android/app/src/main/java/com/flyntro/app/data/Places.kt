package com.flyntro.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.flyntro.app.gl.angDist
import com.flyntro.app.gl.ll2v
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

class Place(val city: String, val country: String, val lat: Double, val lng: Double)

object Net {
    suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("Accept", "application/json")
        try { if (c.responseCode !in 200..299) throw Exception("http ${c.responseCode}"); c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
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
        } catch (e: Exception) { "" }
    }
    /** "Thu 3:42 PM" (or "Thu 15:42") in that zone, from the synced real time: summer / winter time is always right */
    fun localTime(zone: String, nowMs: Long, h24: Boolean): String {
        val t = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMs), java.time.ZoneId.of(zone))
        val f = java.time.format.DateTimeFormatter.ofPattern(if (h24) "EEE HH:mm" else "EEE h:mm a", java.util.Locale.US)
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

    @SuppressLint("MissingPermission")
    suspend fun position(ctx: Context, maxAgeMs: Long = 60000): Location {
        val fused = LocationServices.getFusedLocationProviderClient(ctx)
        try {
            val last = fused.lastLocation.await()
            if (last != null && System.currentTimeMillis() - last.time < maxAgeMs) return last
        } catch (e: SecurityException) { throw LocError(1) } catch (e: Exception) { }
        try {
            val cts = CancellationTokenSource()
            val loc = withTimeout(15000) { fused.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await() }
            return loc ?: throw LocError(2)
        } catch (e: SecurityException) { throw LocError(1) } catch (e: LocError) { throw e } catch (e: Exception) { throw LocError(2) }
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

    /** city, country and the city's centre (never the exact position) */
    suspend fun placeFromCoords(la: Double, lo: Double): Place? {
        val here = ll2v(la, lo); var place: Place? = null
        try {
            val j = JSONObject(Net.get("https://api.bigdatacloud.net/data/reverse-geocode-client?localityLanguage=en&latitude=$la&longitude=$lo"))
            val name = j.optString("city").ifEmpty { j.optString("locality") }; val cc = j.optString("countryCode").lowercase()
            if (name.isNotEmpty()) {
                val country = Geo.ISO_NAME[cc] ?: ""
                val cl = try { searchCities(name).filter { country.isEmpty() || it.country == country }.minByOrNull { angDist(here, ll2v(it.lat, it.lng)) } } catch (e: Exception) { null }
                place = if (cl != null && angDist(here, ll2v(cl.lat, cl.lng)) < 0.05) Place(cl.city, country.ifEmpty { cl.country }, cl.lat, cl.lng)
                else Place(name, country, (la * 10).roundToInt() / 10.0, (lo * 10).roundToInt() / 10.0)
            }
        } catch (e: Exception) { }
        if (place == null) {
            var best: City? = null; var bd = 0.2
            Geo.cities.forEach { c -> val d = angDist(here, ll2v(c.lat, c.lng)); if (d < bd) { bd = d; best = c } }
            best?.let { b -> place = Place(b.name, Geo.canon(Countries.countryAt(b.lat, b.lng) ?: ""), b.lat, b.lng) }
        }
        return place
    }
}
