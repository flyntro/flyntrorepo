package com.flyntro.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.flyntro.app.data.Geo
import java.util.Locale

/**
 * Languages (owner, 2026-12-16; the web app the same): English, Albanian, German, Spanish, French, Italian, Turkish.
 * The texts in the code are English; T(text, "name" to x) gives them in the app language from
 * assets/i18n/<lang>.json (made by i18n/build.mjs from i18n/strings.jsonl, the same file as the web).
 * The language: Settings > Display > Language (pref "lang"), else the phone's language when Flyntro has it, else English.
 * The words live in Compose state, so a change of language redraws every screen at once.
 */
object I18n {
    val CODES = listOf("en", "sq", "de", "es", "fr", "it", "tr")
    val NAMES = listOf("en" to "English", "sq" to "Shqip", "de" to "Deutsch", "es" to "Español", "fr" to "Français", "it" to "Italiano", "tr" to "Türkçe")
    private const val PREFS = "flyntro"
    var lang by mutableStateOf("en"); private set
    /** "" = the phone's language */
    var picked by mutableStateOf(""); private set
    internal var dict by mutableStateOf<Map<String, String>>(emptyMap()); private set
    var locale: Locale = Locale.US; private set
    private var app: Context? = null

    fun phoneLang(): String = Locale.getDefault().language.lowercase().let { if (it == "al") "sq" else it }

    fun init(ctx: Context) {
        if (app != null) return
        app = ctx.applicationContext
        picked = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lang", "") ?: ""
        load()
    }

    /** "" = follow the phone */
    fun pick(code: String) {
        val c = app ?: return
        picked = if (code in CODES) code else ""
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("lang", picked).apply()
        load()
    }

    private fun load() {
        val l = picked.ifEmpty { phoneLang() }.let { if (it in CODES) it else "en" }
        locale = when (l) { "en" -> Locale.US; "sq" -> Locale("sq", "AL"); "de" -> Locale.GERMANY; "es" -> Locale("es", "ES"); "fr" -> Locale.FRANCE; "it" -> Locale.ITALY; else -> Locale("tr", "TR") }
        val d = HashMap<String, String>()
        if (l != "en") try {
            val j = org.json.JSONObject(app!!.assets.open("i18n/$l.json").bufferedReader().use { it.readText() })
            for (k in j.keys()) d[k] = j.getString(k)
        } catch (e: Exception) { android.util.Log.w("flyntro", "i18n $l", e) }
        dict = d; lang = l; countries = null
    }

    /** a country name (stored in English) in the app language */
    fun cName(c: String): String {
        if (c.isEmpty() || lang == "en") return c
        val iso = Geo.ISO[c] ?: return c
        return Locale("", iso.uppercase()).getDisplayCountry(locale).ifBlank { c }
    }
    /** a language name in the app language (the English name when Android does not know it) */
    fun langName(code: String, en: String): String {
        if (lang == "en") return en
        val d = Locale.forLanguageTag(code).getDisplayLanguage(locale)
        return if (d.isBlank() || d.equals(code, true)) en else d.replaceFirstChar { it.titlecase(locale) }
    }
    /** "Dec 3" in the app language (de "3. Dez.", fr "3 déc.", tr "3 Ara"), like the web's Intl month: short, day: numeric; year adds ", 2026" / " 2026" */
    fun day(t: java.time.temporal.TemporalAccessor, year: Boolean = false): String {
        val p = when (lang) { "en" -> "MMM d"; "de" -> "d. MMM"; else -> "d MMM" } + if (!year) "" else if (lang == "en") ", yyyy" else " yyyy"
        return java.time.format.DateTimeFormatter.ofPattern(p, locale).format(t)
    }
    /** a big title or button never breaks inside a word with a hyphen (de "BESTÄTIGE DEINE E-" / "MAIL"): a word joiner after the hyphen (web: the .intro h1 titles) */
    fun keepHy(s: String): String = s.replace(Regex("(\\S)-(?=\\S)"), "$1-\u2060")
    /** a whole number with the app language's grouping: 1,234 / 1.234 / 1 234 */
    fun num(n: Long): String = String.format(locale, "%,d", n)
    /** capital letters for a name or a place, which are not in the app language: Turkish and Azerbaijani ones get their dotted İ,
     *  everything else the plain rules (so in a Turkish app "Mike" never turns into "MİKE") */
    fun upName(s: String, country: String = ""): String =
        s.uppercase(if (country == "Turkey" || s.any { it in "ıİğĞşŞ" }) Locale("tr") else if (country == "Azerbaijan") Locale("az") else Locale.ROOT)
    private var countries: List<String>? = null
    /** all country names (English, as stored), in the order of their names in the app language */
    fun sortedCountries(): List<String> = countries ?: Geo.ISO.keys.sortedWith(compareBy(java.text.Collator.getInstance(locale)) { cName(it) }).also { countries = it }
}

/** the text in the app language; {name} placeholders are filled from the pairs */
fun T(s: String, vararg a: Pair<String, Any?>): String {
    var r = I18n.dict[s] ?: s.substringBefore("##")   // ("All##people": a second key for the same English word, where other languages need another word)
    for ((k, v) in a) r = r.replace("{$k}", v.toString())
    return r
}
/** marks a text that is translated where it is shown (warning presets, refusal reasons, poses) */
fun TK(s: String) = s
/** a chat photo is stored as "📷 Photo" (other apps read it): shown in the app language */
fun msgText(t: String) = if (t == "📷 Photo") T("📷 Photo") else t

/** a translated text with one placeholder in its own style, e.g. bold: Tb(text with {t}, "t", left, bold) */
fun Tb(s: String, key: String, value: String, style: SpanStyle): AnnotatedString {
    val full = T(s); val tag = "{$key}"; val i = full.indexOf(tag)
    return buildAnnotatedString {
        if (i < 0) append(full) else { append(full.substring(0, i)); pushStyle(style); append(value); pop(); append(full.substring(i + tag.length)) }
    }
}

/** a translated text with the small markup the web uses too: <b>…</b>, <i>…</i>, <a href="terms">…</a>
 *  (a link gets the annotation "l" = the first letter of its href: t = terms, p = privacy) */
fun Th(s: String, vararg a: Pair<String, Any?>, bold: SpanStyle = SpanStyle(fontWeight = FontWeight.Bold), link: SpanStyle? = null): AnnotatedString {
    val src = T(s, *a)
    return buildAnnotatedString {
        var i = 0
        for (m in Regex("<(/?)(b|i|a)\\b([^>]*)>").findAll(src)) {
            append(src.substring(i, m.range.first)); i = m.range.last + 1
            val close = m.groupValues[1] == "/"
            when (m.groupValues[2]) {
                "b" -> if (close) pop() else pushStyle(bold)
                "i" -> if (close) pop() else pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                else -> if (close) { pop(); pop() } else {
                    val href = Regex("href=\"([^\"]*)\"").find(m.groupValues[3])?.groupValues?.get(1) ?: ""
                    pushStringAnnotation("l", href.take(1)); pushStyle(link ?: SpanStyle(textDecoration = TextDecoration.Underline))
                }
            }
        }
        append(src.substring(i))
    }
}
