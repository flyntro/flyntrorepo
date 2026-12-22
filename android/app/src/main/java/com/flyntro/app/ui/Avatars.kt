package com.flyntro.app.ui

import android.content.Context
import android.graphics.*
import androidx.core.graphics.PathParser

/** The web app's drawn avatar (SVG avatarSVG()). A photo is drawn on top of it by [Avatar] in Widgets.kt. */
object Avatars {
    private val P_BACK_F = PathParser.createPathFromPathData("M18 30c0-12 6-19 14-19s14 7 14 19v15c-3 3-7 3-9 0V31H27v14c-2 3-6 3-9 0z")
    private val P_SHIRT = PathParser.createPathFromPathData("M8 66c2-15 12-21 24-21s22 6 24 21z")
    private val P_FRONT_F = PathParser.createPathFromPathData("M20.5 26c1.5-9 6.5-13 11.5-13s10 4 11.5 13c-4-4-8-5.5-11.5-5.5S24.5 22 20.5 26z")
    private val P_FRONT_M = PathParser.createPathFromPathData("M20.6 25c0-9 5-13.5 11.4-13.5S43.4 16 43.4 25c-2.5-3.5-6-5.2-11.4-5.2S23.1 21.5 20.6 25z")
    private lateinit var app: Context

    fun init(ctx: Context) { app = ctx.applicationContext }
    /** log out / account deleted: no photo of anyone stays in the picture cache of this phone */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun forget() { try { val l = coil.Coil.imageLoader(app); l.memoryCache?.clear(); l.diskCache?.clear() } catch (e: Exception) { } }

    private fun paint(hex: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }

    /** the drawing for one person at one size: shapes and colours are made once, then every draw only paints (lists redraw it while they scroll) */
    class Look(g: String, skinCol: String, hairCol: String, private val s: Float) {
        private val f = g == "f"
        private val clip = Path().apply { addCircle(s / 2, s / 2, s / 2, Path.Direction.CW) }
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {   // linear-gradient(150deg, a, b)
            val ang = Math.toRadians(150.0 - 90.0); val dx = (Math.cos(ang) * s / 2).toFloat(); val dy = (Math.sin(ang) * s / 2).toFloat()
            shader = LinearGradient(s / 2 - dx, s / 2 - dy, s / 2 + dx, s / 2 + dy, Color.parseColor(if (f) "#ffc69a" else "#8fe0ff"), Color.parseColor(if (f) "#ff6fa8" else "#4f6dff"), Shader.TileMode.CLAMP)
        }
        private val hair = paint(hairCol); private val skin = paint(skinCol); private val shirt = paint(if (f) "#7b2a5a" else "#1e3a73")
        private val neck = RectF(28f, 36f, 36f, 46f)
        fun draw(c: Canvas) {
            c.save(); c.clipPath(clip); c.drawRect(0f, 0f, s, s, bg)
            c.scale(s / 64f, s / 64f)
            if (f) c.drawPath(P_BACK_F, hair)
            c.drawPath(P_SHIRT, shirt); c.drawRoundRect(neck, 3f, 3f, skin); c.drawCircle(32f, 27f, 11f, skin)
            c.drawPath(if (f) P_FRONT_F else P_FRONT_M, hair)
            c.restore()
        }
    }
}
