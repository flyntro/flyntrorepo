package com.flyntro.app.data

import com.flyntro.app.ui.cut

/**
 * More about me (owner, 2026-12-12; profile page idea 5): where I am from, work, languages, interests, why I am here,
 * and what I like to talk about. All optional, stored in users/{uid}.
 * The keys are the same as LANGS / INTS / HERE in index.html: never rename one (they are stored).
 */
object About {
    /** en = the English name (stored nowhere, the key is stored); n = the name in the app language (kind 1 = a language, 2 = a country, else a translated label) */
    class Item(val k: String, val en: String, val nat: String = "", val flag: String = "", val e: String = "", val kind: Int = 0) {
        val n: String get() = when (kind) { 1 -> com.flyntro.app.I18n.langName(k, en); 2 -> com.flyntro.app.I18n.cName(en); else -> com.flyntro.app.T(en) }
    }

    val LANGS: List<Item> = ("sq Albanian|Shqip|al;en English||gb;de German|Deutsch|de;it Italian|Italiano|it;fr French|Français|fr;es Spanish|Español|es;pt Portuguese|Português|pt;tr Turkish|Türkçe|tr;ar Arabic|العربية|sa;ru Russian|Русский|ru;uk Ukrainian|Українська|ua;pl Polish|Polski|pl;nl Dutch|Nederlands|nl;sv Swedish|Svenska|se;no Norwegian|Norsk|no;da Danish|Dansk|dk;fi Finnish|Suomi|fi;el Greek|Ελληνικά|gr;sr Serbian|Srpski|rs;hr Croatian|Hrvatski|hr;bs Bosnian|Bosanski|ba;mk Macedonian|Македонски|mk;bg Bulgarian|Български|bg;ro Romanian|Română|ro;hu Hungarian|Magyar|hu;cs Czech|Čeština|cz;sk Slovak|Slovenčina|sk;sl Slovenian|Slovenščina|si;et Estonian|Eesti|ee;lv Latvian|Latviešu|lv;lt Lithuanian|Lietuvių|lt;is Icelandic|Íslenska|is;ga Irish|Gaeilge|ie;ca Catalan|Català|ad;zh Chinese|中文|cn;ja Japanese|日本語|jp;ko Korean|한국어|kr;hi Hindi|हिन्दी|in;bn Bengali|বাংলা|bd;pa Punjabi|ਪੰਜਾਬੀ|in;ta Tamil|தமிழ்|in;ur Urdu|اردو|pk;fa Persian|فارسی|ir;ps Pashto|پښتو|af;ku Kurdish|Kurdî|iq;he Hebrew|עברית|il;id Indonesian|Bahasa Indonesia|id;ms Malay|Bahasa Melayu|my;tl Filipino|Filipino|ph;th Thai|ไทย|th;vi Vietnamese|Tiếng Việt|vn;sw Swahili|Kiswahili|ke;am Amharic|አማርኛ|et;ha Hausa|Hausa|ng;yo Yoruba|Yorùbá|ng;ka Georgian|ქართული|ge;hy Armenian|Հայերեն|am;az Azerbaijani|Azərbaycan|az;kk Kazakh|Қазақ|kz;uz Uzbek|Oʻzbek|uz")
        .split(';').map { r -> val i = r.indexOf(' '); val (n, nat, f) = r.substring(i + 1).split('|'); Item(r.substring(0, i), n, nat, f, kind = 1) }
    val INTS: List<Item> = emoji("travel ✈️ Travel;football ⚽ Football;music 🎵 Music;photo 📷 Photography;cooking 🍳 Cooking;books 📚 Books;games 🎮 Games;fitness 🏋️ Fitness;movies 🎬 Movies;art 🎨 Art;hiking 🏔️ Hiking;tech 💻 Tech;animals 🐶 Animals;coffee ☕ Coffee;history 🏛️ History;languages 🗣️ Languages;dance 💃 Dance;nature 🌿 Nature;food 🍜 Food;fashion 👗 Fashion;cars 🚗 Cars;science 🔬 Science;basketball 🏀 Basketball;beach 🏖️ Beach")
    val HERE: List<Item> = emoji("friends 🤝 Make friends;practice 🗣️ Practice languages;cultures 🌍 Learn about cultures;tips 🧭 Travel tips;chat 💬 Just chat")
    private fun emoji(s: String) = s.split(';').map { r -> val p = r.split(' '); Item(p[0], p.drop(2).joinToString(" "), e = p[1]) }

    const val MAX_LANGS = 5; const val MAX_INTS = 6; const val MAX_HERE = 3

    data class Me(val from: String = "", val work: String = "", val next: String = "", val talk: String = "",
                  val langs: List<String> = emptyList(), val ints: List<String> = emptyList(), val here: List<String> = emptyList())

    fun byKey(list: List<Item>, ks: List<String>): List<Item> = ks.mapNotNull { k -> list.firstOrNull { it.k == k } }
    private fun keys(list: List<Item>, v: Any?, max: Int) = byKey(list, (v as? List<*>)?.mapNotNull { it as? String } ?: emptyList()).map { it.k }.take(max)

    /** from a users document (anything unknown or of the wrong type is left out) */
    fun of(d: Map<String, Any?>) = Me(d["from"] as? String ?: "", d["work"] as? String ?: "", d["next"] as? String ?: "", d["talk"] as? String ?: "",
        keys(LANGS, d["langs"], MAX_LANGS), keys(INTS, d["ints"], MAX_INTS), keys(HERE, d["here"], MAX_HERE))

    /** what is saved in users/{uid} (the rules check the sizes) */
    fun data(a: Me, myCountry: String): Map<String, Any> = mapOf(
        "from" to (if (a.from == myCountry) "" else a.from.take(60)), "work" to a.work.trim().cut(60), "next" to "",   // "Next place I want to see" was removed (owner, 2026-12-12): saving clears an old value
        "talk" to a.talk.trim().cut(80),
        "langs" to a.langs.take(MAX_LANGS), "ints" to a.ints.take(MAX_INTS), "here" to a.here.take(MAX_HERE))
}
