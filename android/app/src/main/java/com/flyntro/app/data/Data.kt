package com.flyntro.app.data

import com.flyntro.app.gl.V3
import com.flyntro.app.gl.ll2v

/** A person on the globe: demo profile (TEST only) or a real user from Firestore. */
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
    val demo: Boolean = false,
    val real: Boolean = false,
    val uid: String = "",
    var photo: String = "",
    var seen: Long = 0L,
    var pics: List<Long> = listOf(0L, 0L, 0L, 0L),
    var vf: Boolean = false,   // the blue tick (users/{uid}.vf, set only by the administrator)
    var about: About.Me = About.Me(),   // more about me (from, work, languages, interests, here to, next place, talk about)
) {
    var v: V3 = ll2v(lat, lng)
    var markerVisible = true
    var highlighted = false
    fun place() { v = ll2v(lat, lng) }
}

object Demo {
    val SKIN = listOf("#f6d2b8", "#eab894", "#d39a6f", "#a86f47", "#7a4a2c", "#5b3720")
    val HAIR = listOf("#2a1a12", "#5a3420", "#8b5a2b", "#d9a24a", "#1b1b1f", "#b0422c")
    private val P = listOf(
        arrayOf<Any>("f", "Emma", 24, "Tokyo", "Japan", 35.68, 139.65, 0, 5, "Photographer who enjoys coffee and discovering new cultures."),
        arrayOf<Any>("f", "Aisha", 26, "London", "United Kingdom", 51.51, -0.13, 3, 0, "Designer who enjoys meeting people from all over the world."),
        arrayOf<Any>("f", "Mia", 23, "New York", "United States", 40.71, -74.01, 4, 4, "Bookstores, city walks, and good conversations."),
        arrayOf<Any>("f", "Sara", 25, "Marrakesh", "Morocco", 31.63, -7.98, 2, 0, "Stories, food, and travel inspiration."),
        arrayOf<Any>("f", "Arta", 22, "Tirana", "Albania", 41.33, 19.82, 1, 1, "Architecture student who is crazy about the Albanian coast."),
        arrayOf<Any>("f", "Priya", 27, "Mumbai", "India", 19.08, 72.88, 3, 4, "Bollywood dancing and spicy food."),
        arrayOf<Any>("f", "Chloe", 24, "Sydney", "Australia", -33.87, 151.21, 0, 3, "Surfing in the morning, coding during the day."),
        arrayOf<Any>("f", "Sofía", 25, "Mexico City", "Mexico", 19.43, -99.13, 2, 0, "Tacos, museums, and colorful murals."),
        arrayOf<Any>("f", "Yasmin", 28, "Cairo", "Egypt", 30.04, 31.24, 2, 4, "Pyramid historian, always full of questions."),
        arrayOf<Any>("f", "Valentina", 23, "Rome", "Italy", 41.90, 12.50, 1, 1, "Pizza, Vespas, and Roman history."),
        arrayOf<Any>("f", "Ingrid", 26, "Oslo", "Norway", 59.91, 10.75, 0, 3, "Fjords, skiing, and the northern lights."),
        arrayOf<Any>("f", "Camila", 24, "São Paulo", "Brazil", -23.55, -46.63, 3, 0, "Samba, Brazilian coffee, and live concerts."),
        arrayOf<Any>("f", "Elif", 25, "Istanbul", "Turkey", 41.01, 28.98, 1, 0, "Tea by the Bosphorus and old bazaars."),
        arrayOf<Any>("m", "Lucas", 25, "Rio de Janeiro", "Brazil", -22.91, -43.17, 3, 0, "Music, soccer, and sunsets on the beach."),
        arrayOf<Any>("m", "Noah", 27, "Berlin", "Germany", 52.52, 13.40, 0, 3, "Tech, travel, and home cooking."),
        arrayOf<Any>("m", "Leo", 26, "Paris", "France", 48.86, 2.35, 0, 1, "Art, cinema, and tiny cafés."),
        arrayOf<Any>("m", "Omar", 28, "Dubai", "United Arab Emirates", 25.20, 55.27, 3, 4, "Amateur pilot and desert explorer."),
        arrayOf<Any>("m", "Thabo", 24, "Cape Town", "South Africa", -33.92, 18.42, 5, 4, "Mountains, the ocean, and late-night jazz."),
        arrayOf<Any>("m", "Liam", 25, "Toronto", "Canada", 43.65, -79.38, 0, 2, "Hockey, long winters, and warm people."),
        arrayOf<Any>("m", "Wei", 27, "Shanghai", "China", 31.23, 121.47, 1, 4, "Night photography and street food."),
        arrayOf<Any>("m", "Mateo", 26, "Buenos Aires", "Argentina", -34.60, -58.38, 2, 0, "Tango and soccer, in that order."),
        arrayOf<Any>("m", "Dren", 23, "Prizren", "Kosovo", 42.21, 20.74, 1, 0, "Dokufest, the old fortress, and kebabs with friends."),
        arrayOf<Any>("m", "Kenji", 24, "Osaka", "Japan", 34.69, 135.50, 0, 4, "Anime, ramen, and video games."),
        arrayOf<Any>("m", "Diego", 27, "Madrid", "Spain", 40.42, -3.70, 2, 0, "Real Madrid, tapas, and long nights out."),
        arrayOf<Any>("m", "Jake", 25, "Los Angeles", "United States", 34.05, -118.24, 0, 3, "Skateboarding, the beach, and movies."),
        arrayOf<Any>("m", "Arjun", 26, "Bangalore", "India", 12.97, 77.59, 3, 4, "Programmer, cricket fan, and always up for masala chai."),
    )
    fun people(): List<Person> = P.mapIndexed { i, a ->
        Person("p$i", a[0] as String, a[1] as String, a[2] as Int, a[3] as String, a[4] as String, a[5] as Double, a[6] as Double,
            SKIN[a[7] as Int], HAIR[a[8] as Int], a[9] as String, demo = true)
    }
    val openers = listOf("Hey! I saw your jet land near me.", "Hi there! Welcome to {city}.", "Oh, a new traveler! Where are you from?", "Hiii, how is your day going?", "Welcome! Is this your first time in {country}?")
    val replies = listOf("Haha, that's awesome!", "Really? Tell me more!", "I've never been to Kosovo. What is it like?", "Same here!", "What do you like to do in your free time?", "Haha, you're funny.", "You should come visit {city} sometime!", "Where are you from?", "I'm good, how about you?")
    fun fill(s: String, p: Person) = s.replace("{city}", p.city).replace("{country}", p.country)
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
