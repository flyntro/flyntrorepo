package com.flyntro.app.data

import android.content.Context
import com.flyntro.app.gl.V3
import com.flyntro.app.gl.ll2v
import org.json.JSONArray

/** Country shapes and label metrics, generated from the web app's code (android/tools/make-assets.js). */
class Country(
    val name: String, val lat: Double, val lng: Double, val area: Double, val bw: Double, val bh: Double,
    val bbox: DoubleArray, val polys: List<List<DoubleArray>>,
) { val lab: V3 = ll2v(lat, lng, 1.0012) }

object Countries {
    @Volatile var list: List<Country> = emptyList()

    fun load(ctx: Context) {
        if (list.isNotEmpty()) return
        val txt = ctx.assets.open("countries.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(txt); val out = ArrayList<Country>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val bb = o.getJSONArray("bbox"); val bbox = DoubleArray(4) { bb.getDouble(it) }
            val ps = o.getJSONArray("polys"); val polys = ArrayList<List<DoubleArray>>(ps.length())
            for (p in 0 until ps.length()) {
                val rings = ps.getJSONArray(p); val rl = ArrayList<DoubleArray>(rings.length())
                for (r in 0 until rings.length()) {
                    val ring = rings.getJSONArray(r); val flat = DoubleArray(ring.length() * 2)
                    for (k in 0 until ring.length()) { val q = ring.getJSONArray(k); flat[k * 2] = q.getDouble(0); flat[k * 2 + 1] = q.getDouble(1) }
                    rl.add(flat)
                }
                polys.add(rl)
            }
            out.add(Country(o.getString("name"), o.getDouble("lat"), o.getDouble("lng"), o.getDouble("area"), o.getDouble("bw"), o.getDouble("bh"), bbox, polys))
        }
        list = out
    }

    private fun pointInRing(lng: Double, lat: Double, ring: DoubleArray): Boolean {
        var inside = false; val n = ring.size / 2; var j = n - 1
        for (i in 0 until n) {
            val xi = ring[i * 2]; val yi = ring[i * 2 + 1]; val xj = ring[j * 2]; val yj = ring[j * 2 + 1]
            if (((yi > lat) != (yj > lat)) && (lng < (xj - xi) * (lat - yi) / (yj - yi) + xi)) inside = !inside
            j = i
        }
        return inside
    }

    fun countryAt(lat: Double, lng: Double): String? {
        for (c in list) {
            val b = c.bbox; if (lng < b[0] || lng > b[2] || lat < b[1] || lat > b[3]) continue
            for (poly in c.polys) if (pointInRing(lng, lat, poly[0])) {
                var hole = false; for (k in 1 until poly.size) if (pointInRing(lng, lat, poly[k])) { hole = true; break }
                if (!hole) return c.name
            }
        }
        return null
    }
}
