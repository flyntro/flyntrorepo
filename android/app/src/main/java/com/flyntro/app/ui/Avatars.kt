package com.flyntro.app.ui

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import androidx.core.graphics.PathParser
import coil.ImageLoader
import coil.request.ImageRequest
import com.flyntro.app.data.Person
import java.util.concurrent.ConcurrentHashMap

/** The web app's drawn avatar (SVG avatarSVG()) or the person's photo, as bitmaps. */
object Avatars {
    private val P_BACK_F = PathParser.createPathFromPathData("M18 30c0-12 6-19 14-19s14 7 14 19v15c-3 3-7 3-9 0V31H27v14c-2 3-6 3-9 0z")
    private val P_SHIRT = PathParser.createPathFromPathData("M8 66c2-15 12-21 24-21s22 6 24 21z")
    private val P_FRONT_F = PathParser.createPathFromPathData("M20.5 26c1.5-9 6.5-13 11.5-13s10 4 11.5 13c-4-4-8-5.5-11.5-5.5S24.5 22 20.5 26z")
    private val P_FRONT_M = PathParser.createPathFromPathData("M20.6 25c0-9 5-13.5 11.4-13.5S43.4 16 43.4 25c-2.5-3.5-6-5.2-11.4-5.2S23.1 21.5 20.6 25z")
    private val cache = ConcurrentHashMap<String, Bitmap>()
    private val photos = ConcurrentHashMap<String, Bitmap>()
    private val loading = ConcurrentHashMap.newKeySet<String>()
    lateinit var loader: ImageLoader
    lateinit var app: Context

    fun init(ctx: Context) { app = ctx.applicationContext; loader = ImageLoader(app) }

    fun col(hex: String) = Color.parseColor(hex)

    /** draw the avatar inside a circle of size s at (x, y) top-left */
    fun draw(c: Canvas, p: Person, x: Float, y: Float, s: Float) {
        val photo = if (p.photo.isNotEmpty()) photoBitmap(p.photo) else null
        c.save(); c.translate(x, y)
        val clip = Path().apply { addCircle(s / 2, s / 2, s / 2, Path.Direction.CW) }
        c.clipPath(clip)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        // linear-gradient(150deg, a, b)
        val ang = Math.toRadians(150.0 - 90.0); val dx = (Math.cos(ang) * s / 2).toFloat(); val dy = (Math.sin(ang) * s / 2).toFloat()
        bg.shader = if (p.g == "f") LinearGradient(s / 2 - dx, s / 2 - dy, s / 2 + dx, s / 2 + dy, col("#ffc69a"), col("#ff6fa8"), Shader.TileMode.CLAMP)
        else LinearGradient(s / 2 - dx, s / 2 - dy, s / 2 + dx, s / 2 + dy, col("#8fe0ff"), col("#4f6dff"), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, bg)
        if (photo != null) {
            val src = Rect(0, 0, photo.width, photo.height); val k = minOf(photo.width, photo.height)
            src.set((photo.width - k) / 2, (photo.height - k) / 2, (photo.width + k) / 2, (photo.height + k) / 2)
            c.drawBitmap(photo, src, RectF(0f, 0f, s, s), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        } else {
            c.scale(s / 64f, s / 64f)
            val pt = Paint(Paint.ANTI_ALIAS_FLAG)
            val hair = col(p.hair); val skin = col(p.skin)
            if (p.g == "f") { pt.color = hair; c.drawPath(P_BACK_F, pt) }
            pt.color = if (p.g == "f") col("#7b2a5a") else col("#1e3a73"); c.drawPath(P_SHIRT, pt)
            pt.color = skin; c.drawRoundRect(RectF(28f, 36f, 36f, 46f), 3f, 3f, pt); c.drawCircle(32f, 27f, 11f, pt)
            pt.color = hair; c.drawPath(if (p.g == "f") P_FRONT_F else P_FRONT_M, pt)
        }
        c.restore()
    }

    fun bitmap(p: Person, px: Int): Bitmap {
        val key = p.id + "|" + p.g + p.skin + p.hair + "|" + px + "|" + (if (p.photo.isNotEmpty() && photos.containsKey(p.photo)) p.photo else "")
        return cache.getOrPut(key) { Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), p, 0f, 0f, px.toFloat()) } }
    }

    /** photo from a URL (Google profile photo), loaded once in the background */
    fun photoBitmap(url: String): Bitmap? {
        photos[url]?.let { return it }
        if (loading.add(url)) {
            loader.enqueue(ImageRequest.Builder(app).data(url).allowHardware(false).size(128).target { d -> (d as? BitmapDrawable)?.bitmap?.let { photos[url] = it } }.build())
        }
        return null
    }
}
