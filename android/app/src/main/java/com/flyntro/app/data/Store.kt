package com.flyntro.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Filters(var ageMin: Int = 18, var ageMax: Int = 99, var mode: String = "all", var countries: MutableList<String> = ArrayList()) {
    fun copy() = Filters(ageMin, ageMax, mode, ArrayList(countries))
}
class Msg(val w: String, val t: String, val at: Long = 0L)
class SavedView(val yaw: Double, val pitch: Double, val zoom: Double)

/** Data kept on this device for each account (same shape as the web app's `save`). */
class Store(ctx: Context, uid: String) {
    private val sp = ctx.getSharedPreferences("flyntro", Context.MODE_PRIVATE)
    private val key = "worldfly_v05_$uid"
    private val recentKey = "flyntro_recent_$uid"

    var pref = "all"
    val countries = LinkedHashSet<String>()
    val friends = ArrayList<String>()
    var flights = 0
    val chats = LinkedHashMap<String, MutableList<Msg>>()
    val blocked = ArrayList<String>()
    val reports = JSONArray()
    var filters = Filters()
    val read = HashMap<String, Long>()
    val pinned = ArrayList<String>(); val muted = ArrayList<String>(); val munread = ArrayList<String>()   // chat menu: pinned, no alerts, marked unread (person ids)
    var view: SavedView? = null

    init { load() }

    private fun load() {
        val s = sp.getString(key, null) ?: return
        try {
            val o = JSONObject(s)
            pref = o.optString("pref", "all")
            o.optJSONArray("countries")?.let { for (i in 0 until it.length()) countries.add(it.getString(i)) }
            o.optJSONArray("friends")?.let { for (i in 0 until it.length()) friends.add(it.getString(i)) }
            flights = o.optInt("flights", 0)
            o.optJSONObject("chats")?.let { c -> c.keys().forEach { id -> val a = c.getJSONArray(id); chats[id] = MutableList(a.length()) { i -> val m = a.getJSONObject(i); Msg(m.getString("w"), m.getString("t"), m.optLong("at", 0L)) } } }
            o.optJSONArray("blocked")?.let { for (i in 0 until it.length()) blocked.add(it.getString(i)) }
            o.optJSONArray("reports")?.let { for (i in 0 until it.length()) reports.put(it.get(i)) }
            o.optJSONObject("filters")?.let { f -> filters = Filters(f.optInt("ageMin", 18), f.optInt("ageMax", 99), f.optString("mode", "all"), ArrayList<String>().also { l -> f.optJSONArray("countries")?.let { for (i in 0 until it.length()) l.add(it.getString(i)) } }) }
            for ((k, l) in listOf("pinned" to pinned, "muted" to muted, "munread" to munread)) o.optJSONArray(k)?.let { for (i in 0 until it.length()) l.add(it.getString(i)) }
            o.optJSONObject("read")?.let { r -> r.keys().forEach { read[it] = r.getLong(it) } }
            o.optJSONObject("view")?.let { v -> if (v.has("yaw")) view = SavedView(v.getDouble("yaw"), v.getDouble("pitch"), v.getDouble("zoom")) }
        } catch (e: Exception) { }
    }

    fun persist() {
        val o = JSONObject()
        o.put("pref", pref); o.put("countries", JSONArray(countries.toList())); o.put("friends", JSONArray(friends)); o.put("flights", flights)
        val c = JSONObject(); chats.forEach { (id, l) -> c.put(id, JSONArray(l.map { JSONObject().put("w", it.w).put("t", it.t).also { o -> if (it.at > 0) o.put("at", it.at) } })) }; o.put("chats", c)
        o.put("blocked", JSONArray(blocked)); o.put("reports", reports)
        o.put("filters", JSONObject().put("ageMin", filters.ageMin).put("ageMax", filters.ageMax).put("mode", filters.mode).put("countries", JSONArray(filters.countries)))
        val r = JSONObject(); read.forEach { (k, v) -> r.put(k, v) }; o.put("read", r)
        o.put("pinned", JSONArray(pinned)); o.put("muted", JSONArray(muted)); o.put("munread", JSONArray(munread))
        view?.let { o.put("view", JSONObject().put("yaw", it.yaw).put("pitch", it.pitch).put("zoom", it.zoom)) }
        sp.edit().putString(key, o.toString()).apply()
    }

    fun wipe() { sp.edit().remove(key).remove(recentKey).remove(unfKey).apply() }

    // people met in the last hour (never paired again during that hour)
    fun recentUids(): List<String> {
        val t = System.currentTimeMillis(); val a = JSONArray(sp.getString(recentKey, "[]")); val out = ArrayList<String>()
        for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (t - x.getLong("t") < 3600_000) out.add(x.getString("uid")) }
        return out + unfUids()
    }
    // after an unfriend (by either person) FLY does not pair the two for a day; after that they can meet again
    private val unfKey = "flyntro_unf_$uid"
    private val UNF_MS = 24 * 3600_000L
    fun unfUids(): List<String> {
        val t = System.currentTimeMillis(); val a = JSONArray(sp.getString(unfKey, "[]")); val out = ArrayList<String>()
        for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (t - x.getLong("t") < UNF_MS) out.add(x.getString("uid")) }
        return out
    }
    fun addUnf(uid: String, at: Long = 0L) {
        val t = System.currentTimeMillis(); val a = JSONArray(sp.getString(unfKey, "[]")); val l = ArrayList<JSONObject>()
        for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (t - x.getLong("t") < UNF_MS && x.getString("uid") != uid) l.add(x) }
        l.add(JSONObject().put("uid", uid).put("t", if (at > 0) minOf(t, at) else t))
        sp.edit().putString(unfKey, JSONArray(l.takeLast(50)).toString()).apply()
    }
    fun addRecent(uid: String) {
        val t = System.currentTimeMillis(); val a = JSONArray(sp.getString(recentKey, "[]")); val l = ArrayList<JSONObject>()
        for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (t - x.getLong("t") < 3600_000 && x.getString("uid") != uid) l.add(x) }
        l.add(JSONObject().put("uid", uid).put("t", t))
        sp.edit().putString(recentKey, JSONArray(l.takeLast(30)).toString()).apply()
    }

    companion object {
        fun global(ctx: Context) = ctx.getSharedPreferences("flyntro", Context.MODE_PRIVATE)
    }
}
