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
 * Languages (owner, 2026-12-16 + 2026-12-17; the web app the same): English, Albanian, German, Spanish (Spain + Mexico), French,
 * Italian, Turkish, Serbian (Cyrillic + Latin), Russian, Polish, Greek, Finnish, Japanese, Chinese (Simplified + Traditional),
 * Portuguese (Brazil + Portugal), Indonesian, Dutch, Danish, Swedish, Norwegian Bokmål.
 * The texts in the code are English; T(text, "name" to x) gives them in the app language from
 * assets/i18n/<lang>.json (made by i18n/build.mjs from i18n/strings.jsonl, the same file as the web).
 * A text can have plural forms (Russian 1 / 2–4 / 5+…): T picks the form from the "n" value (ICU PluralRules).
 * The language: Settings > Display > Language (pref "lang"), else the first of the phone's languages that Flyntro has, else English.
 * The words live in Compose state, so a change of language redraws every screen at once.
 */
object I18n {
    val CODES = listOf("en", "sq", "de", "es", "es-MX", "fr", "it", "tr", "sr", "sr-Latn", "ru", "pl", "el", "fi", "ja", "zh-Hans", "zh-Hant", "pt-BR", "pt-PT", "id", "nl", "da", "sv", "nb")
    /** each language in its own name: English, Albanian, then by name (the web's LANG_NAMES the same) */
    val NAMES = listOf("en" to "English", "sq" to "Shqip", "id" to "Bahasa Indonesia", "da" to "Dansk", "de" to "Deutsch", "es" to "Español (España)",
        "es-MX" to "Español (México)", "fr" to "Français", "it" to "Italiano", "nl" to "Nederlands", "nb" to "Norsk bokmål", "pl" to "Polski",
        "pt-BR" to "Português (Brasil)", "pt-PT" to "Português (Portugal)", "sr-Latn" to "Srpski (latinica)", "fi" to "Suomi", "sv" to "Svenska",
        "tr" to "Türkçe", "el" to "Ελληνικά", "ru" to "Русский", "sr" to "Српски (ћирилица)", "ja" to "日本語", "zh-Hans" to "简体中文", "zh-Hant" to "繁體中文")
    /** the locale of each language (dates, numbers, country names, plural forms, capitals) */
    private val TAGS = mapOf("en" to "en-US", "sq" to "sq-AL", "de" to "de-DE", "es" to "es-ES", "es-MX" to "es-MX", "fr" to "fr-FR", "it" to "it-IT", "tr" to "tr-TR",
        "sr" to "sr-Cyrl-RS", "sr-Latn" to "sr-Latn-RS", "ru" to "ru-RU", "pl" to "pl-PL", "el" to "el-GR", "fi" to "fi-FI", "ja" to "ja-JP", "zh-Hans" to "zh-Hans-CN",
        "zh-Hant" to "zh-Hant-TW", "pt-BR" to "pt-BR", "pt-PT" to "pt-PT", "id" to "id-ID", "nl" to "nl-NL", "da" to "da-DK", "sv" to "sv-SE", "nb" to "nb-NO")
    private const val PREFS = "flyntro"
    var lang by mutableStateOf("en"); private set
    /** "" = the phone's language */
    var picked by mutableStateOf(""); private set
    /** text = String, or plural forms = Map("one" to …, "few" to …, "many" to …, "other" to …) */
    internal var dict by mutableStateOf<Map<String, Any>>(emptyMap()); private set
    var locale: Locale = Locale.US; private set
    private var plural: android.icu.text.PluralRules? = null
    private var app: Context? = null

    /** a phone locale to a Flyntro language ("" = none): zh-TW/HK/MO/Hant = Traditional, other zh = Simplified; pt-BR, other pt = Portugal;
     *  es-ES and plain es = Spain, every other es (es-419, es-MX, es-US…) = Mexico; sr Latn = Latin; no/nn = Bokmål; "in" (old Java code) = Indonesian */
    fun of(l: Locale): String {
        val c = l.country.uppercase(); val sc = l.script
        val r = when (val b = l.language.lowercase()) {
            "al" -> "sq"
            "in" -> "id"
            "no", "nn" -> "nb"
            "zh" -> if (sc == "Hant" || (sc != "Hans" && c in setOf("TW", "HK", "MO"))) "zh-Hant" else "zh-Hans"
            "pt" -> if (c == "BR") "pt-BR" else "pt-PT"
            "es" -> if (c.isEmpty() || c == "ES" || c == "GQ") "es" else "es-MX"
            "sr" -> if (sc == "Latn") "sr-Latn" else "sr"
            else -> b
        }
        return if (r in CODES) r else ""
    }
    /** the first of the phone's languages that Flyntro has, else English */
    fun phoneLang(): String {
        val ll = android.os.LocaleList.getDefault()
        for (i in 0 until ll.size()) of(ll[i]).let { if (it.isNotEmpty()) return it }
        return of(Locale.getDefault()).ifEmpty { "en" }
    }

    fun init(ctx: Context) {
        if (app != null) return
        app = ctx.applicationContext
        picked = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lang", "") ?: ""
        load()
    }

    /** the phone's language may have changed since the app started (the process lives on); true = the app language changed with it */
    fun refresh(): Boolean {
        if (app == null || picked.isNotEmpty() || phoneLang() == lang) return false
        load(); return true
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
        locale = Locale.forLanguageTag(TAGS[l] ?: "en-US")
        plural = try { android.icu.text.PluralRules.forLocale(locale) } catch (e: Throwable) { null }
        val d = HashMap<String, Any>()
        if (l != "en") try {
            val j = org.json.JSONObject(app!!.assets.open("i18n/$l.json").bufferedReader().use { it.readText() })
            for (k in j.keys()) when (val v = j.get(k)) {
                is org.json.JSONObject -> d[k] = v.keys().asSequence().associateWith { v.getString(it) }
                else -> d[k] = v.toString()
            }
        } catch (e: Exception) { android.util.Log.w("flyntro", "i18n $l", e) }
        dict = d; lang = l; countries = null
    }

    /** the plural form ("one", "few", "many", "other") of a number in the app language */
    fun pluralOf(n: Any?): String {
        val x = (n as? Number)?.toDouble() ?: n?.toString()?.toDoubleOrNull() ?: return "other"
        return try { plural?.select(x) ?: "other" } catch (e: Throwable) { "other" }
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
    /** "Dec 3" in the app language (de "3. Dez.", fr "3 déc.", tr "3 Ara", ja "12月3日"), like the web's Intl month: short, day: numeric; year adds ", 2026" / " 2026" */
    fun day(t: java.time.temporal.TemporalAccessor, year: Boolean = false): String {
        val p = when (lang) {
            "en" -> "MMM d" + if (year) ", yyyy" else ""
            "de" -> "d. MMM" + if (year) " yyyy" else ""
            "sq", "es", "fr", "it", "tr" -> "d MMM" + if (year) " yyyy" else ""
            else -> try { android.text.format.DateFormat.getBestDateTimePattern(locale, if (year) "yMMMd" else "MMMd") } catch (e: Throwable) { "d MMM" + if (year) " yyyy" else "" }
        }
        return java.time.format.DateTimeFormatter.ofPattern(p, locale).format(t)
    }
    /** capital letters in the app language (Greek ones lose their accents: Πτήσεις = ΠΤΗΣΕΙΣ) */
    fun up(s: String): String = if (lang == "el") greekUp(s) else s.uppercase(locale)
    private fun greekUp(s: String): String = try { android.icu.lang.UCharacter.toUpperCase(android.icu.util.ULocale("el"), s) } catch (e: Throwable) { s.uppercase(Locale("el")) }
    /** a big title or button never breaks inside a word with a hyphen (de "BESTÄTIGE DEINE E-" / "MAIL"): a word joiner after the hyphen (web: the .intro h1 titles) */
    fun keepHy(s: String): String = s.replace(Regex("(\\S)-(?=\\S)"), "$1-\u2060")
    /** a whole number with the app language's grouping: 1,234 / 1.234 / 1 234 */
    fun num(n: Long): String = String.format(locale, "%,d", n)
    /** capital letters for a name or a place, which are not in the app language: Turkish and Azerbaijani ones get their dotted İ,
     *  everything else the plain rules (so in a Turkish app "Mike" never turns into "MİKE") */
    fun upName(s: String, country: String = ""): String =
        if (s.any { it in '\u0370'..'\u03FF' || it in '\u1F00'..'\u1FFF' }) greekUp(s)
        else s.uppercase(if (country == "Turkey" || s.any { it in "ıİğĞşŞ" }) Locale("tr") else if (country == "Azerbaijan") Locale("az") else Locale.ROOT)
    private var countries: List<String>? = null
    /** all country names (English, as stored), in the order of their names in the app language */
    fun sortedCountries(): List<String> = countries ?: Geo.ISO.keys.sortedWith(compareBy(java.text.Collator.getInstance(locale)) { cName(it) }).also { countries = it }
}

/** the text in the app language; {name} placeholders are filled from the pairs */
fun T(s: String, vararg a: Pair<String, Any?>): String {
    val r = when (val v = I18n.dict[s]) {   // ("All##people": a second key for the same English word, where other languages need another word)
        is String -> v
        is Map<*, *> -> (v[I18n.pluralOf(a.firstOrNull { it.first == "n" }?.second)] ?: v["other"]) as? String ?: s.substringBefore("##")   // plural forms, chosen by "n"
        else -> s.substringBefore("##")
    }
    if (a.isEmpty()) return r
    val cjk = I18n.lang.startsWith("ja") || I18n.lang.startsWith("zh")
    return PH.replace(r) { m ->
        val v = (a.firstOrNull { it.first == m.groupValues[2] } ?: return@replace m.value).second.toString()
        var s1 = m.groupValues[1]; var s2 = m.groupValues[3]
        // Chinese, Japanese: no space between a filled-in CJK word and the CJK text next to it ("此用户已被暂停"; a Latin name keeps its spaces: "Ana 已被暂停")
        if (cjk && v.isNotEmpty()) {
            if (s1.isNotEmpty() && isCjk(v.first()) && isCjk(r.getOrNull(m.range.first - 1))) s1 = ""
            if (s2.isNotEmpty() && isCjk(v.last()) && isCjk(r.getOrNull(m.range.last + 1))) s2 = ""
        }
        s1 + v + s2
    }
}
private val PH = Regex("""(\s*)\{(\w+)\}(\s*)""")
private fun isCjk(c: Char?) = c != null && (c in '\u3000'..'\u30ff' || c in '\u3400'..'\u9fff' || c in '\uf900'..'\ufaff' || c in '\uff00'..'\uffef')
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
