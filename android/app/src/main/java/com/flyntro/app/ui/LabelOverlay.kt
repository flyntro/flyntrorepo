package com.flyntro.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.view.View
import com.flyntro.app.gl.LabelFrame

/** Country / city names and the yellow name tag of the person you fly to, drawn over the globe (the web app's .clabel and #tlabel). */
@SuppressLint("ViewConstructor")
class LabelOverlay(ctx: Context) : View(ctx) {
    @Volatile var frame: LabelFrame? = null
    private val d = resources.displayMetrics.density
    private val country = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; letterSpacing = 1f / 10.5f; color = Color.parseColor("#e9f6ff"); textAlign = Paint.Align.CENTER }
    private val countryShadow = Paint(country)
    private val city = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; letterSpacing = 0.2f / 11f; color = Color.WHITE }
    private val cityShadow = Paint(city)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val tagBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#eeffd34d") }
    private val tagText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.parseColor("#1b1400") }
    private var ready = false

    init { setWillNotDraw(false); isClickable = false; isFocusable = false }

    private fun setup() {
        if (ready) return; ready = true
        country.typeface = Fonts.typeface(Fonts.GROTESK, 700); countryShadow.typeface = country.typeface
        city.typeface = Fonts.typeface(Fonts.DMSANS, 600); cityShadow.typeface = city.typeface
        tagText.typeface = Fonts.typeface(Fonts.DMSANS, 800)
        countryShadow.setShadowLayer(4f, 0f, 1f, Color.BLACK); countryShadow.color = Color.argb(1, 0, 0, 0)
        cityShadow.setShadowLayer(4f, 0f, 1f, Color.BLACK); cityShadow.color = Color.argb(1, 0, 0, 0)
        dot.setShadowLayer(3f, 0f, 0f, Color.argb(250, 0, 0, 0))
    }

    override fun onDraw(c: Canvas) {
        setup()
        val f = frame ?: return
        c.save(); c.scale(d, d)
        for (l in f.labels) {
            val a = (l.alpha.coerceIn(0f, 1f) * 255).toInt()
            if (!l.city) {
                val lines = l.text.uppercase().split('\n')
                val fm = country.fontMetrics; val lh = country.fontSpacing
                c.save(); c.translate(l.x, l.y); c.scale(l.scale, l.scale)
                val top = -lh * lines.size / 2
                lines.forEachIndexed { i, s ->
                    val base = top + lh * i - fm.ascent + (lh - (fm.descent - fm.ascent)) / 2
                    countryShadow.setShadowLayer(4f, 0f, 1f, Color.argb(minOf(a, 250), 0, 0, 0)); c.drawText(s, 0f, base, countryShadow)
                    countryShadow.setShadowLayer(10f, 0f, 0f, Color.argb((a * 0.67).toInt().coerceAtMost(250), 0, 0, 0)); c.drawText(s, 0f, base, countryShadow)
                    country.alpha = a; c.drawText(s, 0f, base, country)
                }
                c.restore()
            } else {
                val tw = city.measureText(l.text); val w = 10 + tw; val fm = city.fontMetrics; val lh = city.fontSpacing
                c.save(); c.translate(l.x, l.y); c.scale(l.scale, l.scale)
                val x0 = -w / 2; val base = -lh / 2 - fm.ascent + (lh - (fm.descent - fm.ascent)) / 2
                dot.alpha = a; c.drawCircle(x0 + 2.5f, base - 4f, 2.5f, dot)
                cityShadow.setShadowLayer(4f, 0f, 1f, Color.argb(minOf(a, 250), 0, 0, 0)); c.drawText(l.text, x0 + 10, base, cityShadow)
                city.alpha = a; c.drawText(l.text, x0 + 10, base, city)
                c.restore()
            }
        }
        f.target?.let { t ->
            val p = t.p
            val txt = "${p.name}, ${p.age} · ${p.city}"
            val tw = tagText.measureText(txt); val h = 30f; val w = 4f + 22f + 6f + tw + 9f
            val left = t.x - w / 2; val top = t.y - h * 1.25f
            c.drawRoundRect(RectF(left, top, left + w, top + h), 20f, 20f, tagBg)
            val path = Path().apply { moveTo(t.x - 5, top + h); lineTo(t.x + 5, top + h); lineTo(t.x, top + h + 5); close() }
            c.drawPath(path, tagBg)
            Avatars.draw(c, p, left + 4f, top + 4f, 22f)
            val fm = tagText.fontMetrics
            c.drawText(txt, left + 32f, top + h / 2 - (fm.ascent + fm.descent) / 2, tagText)
        }
        c.restore()
    }
}
