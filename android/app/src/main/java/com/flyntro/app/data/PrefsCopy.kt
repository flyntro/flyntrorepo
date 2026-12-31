package com.flyntro.app.data

import org.json.JSONArray
import org.json.JSONObject

/** My settings as they are kept in my account (Firestore prefs/{uid}.s), the same shape as prefsSnap in index.html:
 *  {pref, filters {ageMin, ageMax, mode, countries}, friends, blocked, pinned, muted, set {hideonline: true …}}. */
class PrefsCopy(val pref: String, val filters: Filters, val lists: Map<String, List<String>>, val set: Set<String>) {
    fun map(): Map<String, Any> = mapOf("pref" to pref,
        "filters" to mapOf("ageMin" to filters.ageMin.toLong(), "ageMax" to filters.ageMax.toLong(), "mode" to filters.mode, "countries" to filters.countries.toList()),
        "set" to set.associateWith { true }) + LISTS.associateWith { list(it) }
    fun list(k: String): List<String> = lists[k] ?: emptyList()
    private val fk = listOf(filters.ageMin, filters.ageMax, filters.mode, filters.countries.toList())
    /** two copies with the same key say the same */
    val key: String = listOf(pref, fk, LISTS.map { list(it) }, set.sorted()).toString()
    fun json(): String = JSONObject().put("pref", pref).put("set", JSONArray(set.toList()))
        .put("filters", JSONObject().put("ageMin", filters.ageMin).put("ageMax", filters.ageMax).put("mode", filters.mode).put("countries", JSONArray(filters.countries.toList())))
        .also { o -> for (k in LISTS) o.put(k, JSONArray(list(k))) }.toString()

    companion object {
        val LISTS = listOf("friends", "blocked", "pinned", "muted")
        val SET = listOf("hideonline", "noreceipts", "noalerts", "novibrate", "km", "nocities", "clock24", "pushtext")

        private fun ids(v: Any?) = (v as? List<*>)?.filterIsInstance<String>() ?: emptyList()
        /** a copy from the account, whatever version of the app wrote it (what is missing or wrong: as in `mine`) */
        fun of(c: Map<*, *>, mine: PrefsCopy): PrefsCopy {
            val f = c["filters"] as? Map<*, *>; val set = c["set"] as? Map<*, *>
            fun age(k: String, d: Int) = (f?.get(k) as? Number)?.toInt()?.takeIf { it in 18..99 } ?: d
            return PrefsCopy((c["pref"] as? String)?.takeIf { it in listOf("all", "f", "m") } ?: mine.pref,
                if (f == null) mine.filters else Filters(age("ageMin", 18), age("ageMax", 99), (f["mode"] as? String)?.takeIf { it in listOf("all", "only", "except") } ?: "all", ArrayList(ids(f["countries"]))),
                LISTS.associateWith { k -> ids(c[k]).filter { it.startsWith("u_") } }, SET.filter { set?.get(it) == true }.toSet())
        }
        fun ofJson(s: String?, mine: PrefsCopy): PrefsCopy? = try {
            if (s == null) null else JSONObject(s).let { o ->
                fun arr(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getString(it) }
                val f = o.getJSONObject("filters")
                of(mapOf("pref" to o.getString("pref"), "filters" to mapOf("ageMin" to f.getInt("ageMin"), "ageMax" to f.getInt("ageMax"), "mode" to f.getString("mode"), "countries" to arr(f.optJSONArray("countries"))),
                    "set" to arr(o.optJSONArray("set")).associateWith { true }) + LISTS.associateWith { arr(o.optJSONArray(it)) }, mine)
            }
        } catch (e: Exception) { null }

        /** Two devices changed something: `theirs` (the copy in the account) plus what this phone changed since `base`, the copy both started from. Without it
         *  (base = null) nobody is lost from the lists and the rest is as in the account. Before, the newer copy simply replaced the other one: a person
         *  blocked on the phone was open again when the web app, still open in a tab, saved its own older list (2026-12-31; prefsMerge in index.html). */
        fun merge(base: PrefsCopy?, mine: PrefsCopy, theirs: PrefsCopy): PrefsCopy {
            val out = LISTS.associateWith { k ->
                val a = mine.list(k); val b = theirs.list(k); val was = base?.list(k)?.toSet() ?: a.filter { it in b }.toSet()
                b.filter { it in a || it !in was } + a.filter { it !in was && it !in b }
            }.toMutableMap()
            out["friends"] = out.getValue("friends").filter { it !in out.getValue("blocked") }
            if (base == null) return PrefsCopy(theirs.pref, theirs.filters, out, theirs.set)
            return PrefsCopy(if (mine.pref != base.pref) mine.pref else theirs.pref, if (mine.fk != base.fk) mine.filters else theirs.filters, out,
                SET.filter { if ((it in mine.set) != (it in base.set)) it in mine.set else it in theirs.set }.toSet())
        }
    }
}
