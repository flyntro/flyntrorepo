package com.flyntro.app.ui

import android.content.res.AssetManager
import android.graphics.Typeface
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** The web app's fonts (Space Grotesk, DM Sans, Manrope – SIL Open Font License), bundled as variable fonts. */
object Fonts {
    const val GROTESK = "fonts/space_grotesk.ttf"
    const val DMSANS = "fonts/dm_sans.ttf"
    const val MANROPE = "fonts/manrope.ttf"
    private val cache = HashMap<String, Typeface>()
    lateinit var assets: AssetManager
    lateinit var grotesk: FontFamily
    lateinit var dmSans: FontFamily
    lateinit var manrope: FontFamily

    @OptIn(ExperimentalTextApi::class)
    fun init(a: AssetManager) {
        assets = a
        fun fam(path: String, vararg w: Int) = FontFamily(w.map { Font(path, a, FontWeight(it)) })
        grotesk = fam(GROTESK, 400, 500, 600, 700)
        dmSans = fam(DMSANS, 400, 500, 600, 700, 800)
        manrope = fam(MANROPE, 700, 800)
    }

    /** android.graphics typeface for canvas drawing (labels on the globe) */
    @Synchronized fun typeface(path: String, weight: Int): Typeface = cache.getOrPut("$path@$weight") {
        try { Typeface.Builder(assets, path).setFontVariationSettings("'wght' $weight").setWeight(weight).build() } catch (e: Exception) { Typeface.create(Typeface.DEFAULT, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL) }
    }
}
