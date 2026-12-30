package com.flyntro.app

import android.graphics.*
import com.flyntro.app.data.FaceCheck
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** profile photos: exactly one clear face (data/FaceCheck.kt); the example photos of the blue tick are the people */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [35]) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class FaceCheckTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private fun pose(n: String) = ctx.assets.open("poses/$n").use { BitmapFactory.decodeStream(it) }.copy(Bitmap.Config.ARGB_8888, false)
    @Test fun onePerson() { for (n in ctx.assets.list("poses")!!) assertEquals(n, "", FaceCheck.check(ctx, pose(n))) }
    @Test fun twoPeople() {
        val a = pose("m01.webp"); val b = pose("f01.webp"); val two = Bitmap.createBitmap(a.width + b.width, max(a.height, b.height), Bitmap.Config.ARGB_8888)
        Canvas(two).apply { drawBitmap(a, 0f, 0f, null); drawBitmap(b, a.width.toFloat(), 0f, null) }
        assertEquals("many", FaceCheck.check(ctx, two))
    }
    @Test fun noPerson() {
        val v = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888)
        Canvas(v).apply { drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 1200f, Color.rgb(90, 150, 230), Color.rgb(250, 190, 120), Shader.TileMode.CLAMP) })
            drawCircle(600f, 420f, 90f, Paint().apply { color = Color.YELLOW }); drawRect(0f, 800f, 900f, 1200f, Paint().apply { color = Color.rgb(40, 110, 60) }) }
        assertEquals("none", FaceCheck.check(ctx, v))
    }
    /** the same answer as the web for a folder of pictures (FACE_RAW = folder with raw RGBA files, list.json and js.json; not in the repository) */
    @Test fun likeTheWeb() {
        val dir = System.getenv("FACE_RAW") ?: return
        val l = org.json.JSONArray(File(dir, "list.json").readText()); val js = org.json.JSONArray(File(dir, "js.json").readText()); var worst = 0.0; var bad = 0
        for (i in 0 until l.length() step 3) {
            val w = l.getJSONArray(i).getInt(1); val h = l.getJSONArray(i).getInt(2); val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val raw = File(dir, "$i").readBytes()
            b.setPixels(IntArray(w * h) { k -> Color.rgb(raw[4 * k].toInt() and 255, raw[4 * k + 1].toInt() and 255, raw[4 * k + 2].toInt() and 255) }, 0, w, 0, 0, w, h)
            val f = FaceCheck.faces(ctx, b); val s = js.getJSONArray(i).getJSONArray(2)
            if (js.getJSONArray(i).getString(1) != FaceCheck.verdict(f, w, h) || s.length() != f.size) { bad++; println("differs: $i ${js.getJSONArray(i)} ${f.map { it.s }}"); continue }
            f.forEachIndexed { j, x -> worst = maxOf(worst, kotlin.math.abs(x.s - s.getDouble(j))) }
        }
        println("largest difference to the web: $worst, other answers: $bad"); assertEquals(0, bad); assertTrue(worst < 0.01)
    }
    private fun max(a: Int, b: Int) = if (a > b) a else b
}
