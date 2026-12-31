package com.flyntro.app.data

import com.flyntro.app.gl.V3
import com.flyntro.app.gl.ll2v

/** A person: a real user from Firestore. */
class Person(
    val id: String,
    var g: String,
    var name: String,
    var age: Int,
    var city: String,
    var country: String,
    var lat: Double,
    var lng: Double,
    var skin: String,
    var hair: String,
    var bio: String,
    val real: Boolean = false,
    val uid: String = "",
    photo: String = "",
    var seen: Long = 0L,
    var hid: Boolean = false,   // they turned "Online status" off: nothing they do says "Online"
    var pics: List<Long> = listOf(0L, 0L, 0L, 0L),
    var vf: Boolean = false,   // the blue tick (users/{uid}.vf, set only by the administrator)
    var about: About.Me = About.Me(),   // more about me (from, work, languages, interests, here to, next place, talk about)
) {
    /** only a Google account picture is shown from outside (any other address would tell that server who looks; same check on the web and in the rules) */
    var photo: String = okPhoto(photo)
        set(v) { field = okPhoto(v) }

    var v: V3 = ll2v(lat, lng)
    var markerVisible = true
    var highlighted = false
    fun place() { v = ll2v(lat, lng) }
}

/** colours of the drawn avatar for people without a photo (the demo profiles were removed, owner 2026-12-16) */
object Looks {
    val SKIN = listOf("#f6d2b8", "#eab894", "#d39a6f", "#a86f47", "#7a4a2c", "#5b3720")
    val HAIR = listOf("#2a1a12", "#5a3420", "#8b5a2b", "#d9a24a", "#1b1b1f", "#b0422c")
}

class City(val tier: Int, val name: String, val lat: Double, val lng: Double) { val lab: V3 = ll2v(lat, lng, 1.0012) }

object Geo {
    val cities: List<City> = WebData.CITY_DATA.split(';').map { r -> val a = r.split('|'); City(a[0].toInt(), a[1], a[2].toDouble(), a[3].toDouble()) }
    val ISO = HashMap<String, String>()        // country name -> iso code (lower case)
    val ISO_NAME = HashMap<String, String>()   // iso code -> country name
    init {
        WebData.COUNTRY_LIST.split(';').forEach { r -> val i = r.indexOf(' '); val c = r.substring(0, i).lowercase(); val n = r.substring(i + 1); ISO[n] = c; ISO_NAME[c] = n }
    }
    private val ATLAS_ALIAS = mapOf(
        "United States of America" to "United States", "Dem. Rep. Congo" to "DR Congo", "Congo" to "Republic of the Congo", "Bosnia and Herz." to "Bosnia and Herzegovina",
        "Central African Rep." to "Central African Republic", "Dominican Rep." to "Dominican Republic", "Eq. Guinea" to "Equatorial Guinea", "eSwatini" to "Eswatini",
        "Solomon Is." to "Solomon Islands", "S. Sudan" to "South Sudan", "W. Sahara" to "Western Sahara", "Falkland Is." to "Falkland Islands", "N. Cyprus" to "Cyprus",
        "Macedonia" to "North Macedonia", "Côte d'Ivoire" to "Ivory Coast", "Somaliland" to "Somalia", "Czech Republic" to "Czechia")
    fun canon(n: String) = ATLAS_ALIAS[n] ?: n
    fun flagUrl(country: String): String? = ISO[country]?.let { "https://flagcdn.com/w40/$it.png" }
    val sortedCountryNames: List<String> by lazy { ISO.keys.sortedWith(java.text.Collator.getInstance(java.util.Locale.US)) }
}

private val PHOTO_OK = Regex("^https://lh[0-9]+\\.googleusercontent\\.com/.*")
fun okPhoto(u: String): String = if (u.length <= 600 && PHOTO_OK.matches(u)) u else ""
