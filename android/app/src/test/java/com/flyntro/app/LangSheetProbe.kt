package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.flyntro.app.ui.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** Settings > Display > Language on a phone (owner, 2026-12-22: the list did not scroll and the sheet ran under the status bar):
 *  a finger on the list scrolls it and leaves the sheet open; a finger on the top part drags the sheet closed */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class LangSheetProbe {
    private fun idle(n: Int = 25) = repeat(n) { ShadowLooper.idleMainLooper(32, TimeUnit.MILLISECONDS) }
    @Test fun scrollsAndCloses() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Fonts.init(a.assets)
        val open = mutableStateOf(false)
        a.setContent { Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) { LangSheet(open.value, { open.value = false }) { } } }
        open.value = true; idle()
        val v = a.window.decorView
        fun shot(n: String): Bitmap { val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("build/$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; return b }
        fun drag(y0: Float, y1: Float) {
            val t0 = SystemClock.uptimeMillis(); val x = v.width / 2f
            fun ev(act: Int, y: Float) { val e = MotionEvent.obtain(t0, SystemClock.uptimeMillis(), act, x, y, 0); v.dispatchTouchEvent(e); e.recycle(); ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS) }
            ev(MotionEvent.ACTION_DOWN, y0); for (i in 1..20) ev(MotionEvent.ACTION_MOVE, y0 + (y1 - y0) * i / 20); ev(MotionEvent.ACTION_UP, y1); idle(60)
        }
        val h = v.height.toFloat()
        val top = shot("lang-sheet-top")
        assertEquals("a gap is left above the sheet", top.getPixel(v.width / 2, 20), top.getPixel(v.width / 2, 40))
        repeat(3) { drag(h * .9f, h * .35f) }
        val end = shot("lang-sheet-end")
        assertTrue("still open after scrolling", open.value)
        assertFalse("the list moved", top.sameAs(end))
        repeat(4) { drag(h * .35f, h * .9f) }
        assertTrue("dragging the list down does not close it", open.value)
        assertTrue("back at the first language", shot("lang-sheet-back").sameAs(top))
        drag(80f + 80f, 80f + 80f + 500f)
        assertFalse("dragging the top part closes it", open.value)
    }
}
