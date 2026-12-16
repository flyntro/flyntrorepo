package com.flyntro.app.gl

import android.graphics.*
import android.opengl.GLES30.*
import android.opengl.GLUtils
import com.flyntro.app.data.Person
import kotlin.math.max
import com.flyntro.app.ui.Avatars
import com.flyntro.app.ui.Fonts

/** Country / city names and the yellow name tag, drawn inside OpenGL in the same frame as the globe,
 *  so they stay glued to the map (an Android view on top of the GL surface lags a frame behind and looks jumpy). */
class LabelSprites(private val density: Float) {
    private class Tex(val id: Int, val wDp: Float, val hDp: Float, val ox: Float, val oy: Float)
    private val RES = density * 1.6f   // texture pixels per dp: sharp up to the biggest label scale
    private val PAD = 8f
    /** one texture per name (least recently used ones are deleted); country, city and landing names are kept apart */
    private class Cache(val max: Int) : LinkedHashMap<String, Tex>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Tex>?): Boolean {
            if (size > max && e != null) { glDeleteTextures(1, intArrayOf(e.value.id), 0); return true }; return false
        }
    }
    private val countries = Cache(300); private val cities = Cache(200); private val landings = Cache(8)
    /** new textures made in this frame: at most a few per frame, so zooming out never stalls a frame (the others come in the next frames) */
    private var made = 0
    private fun budget(): Boolean = made++ < 6
    private val country = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = Labels.COUNTRY_SIZE; letterSpacing = Labels.COUNTRY_TRACKING; color = Color.parseColor("#dceaf8"); textAlign = Paint.Align.CENTER; typeface = Fonts.typeface(Fonts.DMSANS, 600) }   // one calm size for every country (idea 2)
    private val city = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = Labels.CITY_SIZE; letterSpacing = Labels.CITY_TRACKING; color = Color.WHITE; typeface = Fonts.typeface(Fonts.DMSANS, 600) }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; setShadowLayer(3f, 0f, 0f, Color.argb(250, 0, 0, 0)) }
    private val tagBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#eeffd34d") }
    private val tagText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.parseColor("#1b1400"); typeface = Fonts.typeface(Fonts.DMSANS, 800) }
    private fun shadowPaint(src: Paint, blur: Float, dy: Float, a: Int) = Paint(src).apply { color = Color.argb(1, 0, 0, 0); setShadowLayer(blur, 0f, dy, Color.argb(a, 0, 0, 0)) }
    private val cShadow1 = shadowPaint(country, 3f, 1f, 204)
    private val ctShadow = shadowPaint(city, 4f, 1f, 250)

    private val prog = GlUtil.program("""#version 300 es
layout(location=0) in vec2 aQ; uniform vec4 uRect; out vec2 vUv;
void main() { vUv = vec2(aQ.x * 0.5 + 0.5, 0.5 - aQ.y * 0.5); vec2 p = mix(uRect.xy, uRect.zw, aQ * 0.5 + 0.5); gl_Position = vec4(p, 0.0, 1.0); }""", """#version 300 es
precision mediump float; in vec2 vUv; out vec4 o; uniform sampler2D uTex; uniform float uA;
void main() { o = texture(uTex, vUv) * uA; }""")
    private val locRect = glGetUniformLocation(prog, "uRect"); private val locA = glGetUniformLocation(prog, "uA"); private val locTex = glGetUniformLocation(prog, "uTex")

    private fun make(wDp: Float, hDp: Float, ox: Float, oy: Float, draw: (Canvas) -> Unit): Tex {
        val bw = ((wDp + 2 * PAD) * RES).toInt().coerceAtLeast(1); val bh = ((hDp + 2 * PAD) * RES).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.scale(RES, RES); c.translate(PAD, PAD); draw(c)
        val t = IntArray(1); glGenTextures(1, t, 0); glBindTexture(GL_TEXTURE_2D, t[0])
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bmp, 0); bmp.recycle()
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glGenerateMipmap(GL_TEXTURE_2D)
        return Tex(t[0], wDp + 2 * PAD, hDp + 2 * PAD, ox + PAD, oy + PAD)
    }

    private fun countryTex(text: String): Tex? = countries[text] ?: if (!budget()) null else countries.getOrPut(text) {
        val lines = text.uppercase().split('\n'); val lh = country.fontSpacing; val fm = country.fontMetrics
        val w = lines.maxOf { country.measureText(it) }; val h = lh * lines.size
        make(w, h, w / 2, h / 2) { c ->
            lines.forEachIndexed { i, s ->
                val base = lh * i - fm.ascent + (lh - (fm.descent - fm.ascent)) / 2
                c.drawText(s, w / 2, base, cShadow1); c.drawText(s, w / 2, base, country)
            }
        }
    }

    private fun cityTex(text: String): Tex? = cities[text] ?: if (!budget()) null else cities.getOrPut(text) {
        val tw = city.measureText(text); val w = 10 + tw; val lh = city.fontSpacing; val fm = city.fontMetrics
        make(w, lh, w / 2, lh / 2) { c ->
            val base = -fm.ascent + (lh - (fm.descent - fm.ascent)) / 2
            c.drawCircle(2.5f, base - 4f, 2.5f, dot); c.drawText(text, 10f, base, ctShadow); c.drawText(text, 10f, base, city)
        }
    }

    private val landName = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26f; letterSpacing = 5f / 26f; color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Fonts.typeface(Fonts.GROTESK, 700) }
    private val landCountry = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; letterSpacing = 2.5f / 11f; color = Color.parseColor("#d6ecff"); textAlign = Paint.Align.CENTER; typeface = Fonts.typeface(Fonts.DMSANS, 600) }
    private val landShadow1 = Paint(landName).apply { color = Color.argb(1, 0, 0, 0); setShadowLayer(10f, 0f, 2f, Color.argb(250, 0, 0, 0)) }
    private val landShadow2 = Paint(landName).apply { color = Color.argb(1, 0, 0, 0); setShadowLayer(22f, 0f, 0f, Color.argb(235, 0, 0, 0)) }
    private val landShadow3 = Paint(landName).apply { color = Color.argb(1, 0, 0, 0); setShadowLayer(6f, 0f, 0f, Color.argb(255, 0, 0, 0)) }
    private val landCShadow = Paint(landCountry).apply { color = Color.argb(1, 0, 0, 0); setShadowLayer(9f, 0f, 1f, Color.argb(255, 0, 0, 0)) }

    /** city name above the jet after touchdown: big spaced capitals and the country under it (the web app's .citylabel) */
    private fun landingTex(city: String, country: String): Tex = landings.getOrPut("$city|$country") {
        val name = city; val sub = country   // already in capitals (Labels.landing: the city by its own rules, the country in the app language)
        val w = max(landName.measureText(name), landCountry.measureText(sub)) + 30f
        val h1 = landName.fontSpacing; val h2 = landCountry.fontSpacing; val h = h1 + h2 + 2f
        make(w, h, w / 2, h / 2) { c ->
            val f1 = landName.fontMetrics; val base1 = -f1.ascent + (h1 - (f1.descent - f1.ascent)) / 2
            c.drawText(name, w / 2, base1, landShadow2); c.drawText(name, w / 2, base1, landShadow3); c.drawText(name, w / 2, base1, landShadow1); c.drawText(name, w / 2, base1, landName)
            if (sub.isNotEmpty()) { val f2 = landCountry.fontMetrics; val base2 = h1 + 2f - f2.ascent + (h2 - (f2.descent - f2.ascent)) / 2
                c.drawText(sub, w / 2, base2, landCShadow); c.drawText(sub, w / 2, base2, landCountry) }
        }
    }

    /** draws this frame's labels; positions in dp, the quad VBO is a [-1,1] triangle strip on attribute 0.
     *  Returns how many names wait for their texture (made in the next frames). */
    fun draw(f: LabelFrame, wPx: Int, hPx: Int, quadVbo: Int): Int {
        made = 0; var waiting = 0
        glDisable(GL_DEPTH_TEST); glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glUseProgram(prog); glActiveTexture(GL_TEXTURE0); glUniform1i(locTex, 0)
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo); glEnableVertexAttribArray(0); glVertexAttribPointer(0, 2, GL_FLOAT, false, 8, 0)
        val Wd = wPx / density; val Hd = hPx / density
        fun quad(t: Tex, x: Float, y: Float, s: Float, a: Float) {
            val x0 = x - t.ox * s; val y0 = y - t.oy * s; val x1 = x0 + t.wDp * s; val y1 = y0 + t.hDp * s
            glUniform4f(locRect, x0 / Wd * 2 - 1, 1 - y1 / Hd * 2, x1 / Wd * 2 - 1, 1 - y0 / Hd * 2)
            glUniform1f(locA, a); glBindTexture(GL_TEXTURE_2D, t.id); glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        }
        for (l in f.labels) { val t = if (l.city) cityTex(l.text) else countryTex(l.text); if (t == null) waiting++ else quad(t, l.x, l.y, l.scale, l.alpha.coerceIn(0f, 1f)) }
        f.landing?.let { quad(landingTex(it.city, it.country), it.x, it.y, 1f, it.alpha.coerceIn(0f, 1f)) }
        glDisable(GL_BLEND); glEnable(GL_DEPTH_TEST)
        return waiting
    }
}
