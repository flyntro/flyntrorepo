package com.flyntro.app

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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings > Display > Language on a phone (owner, 2026-12-22: the list did not scroll and the sheet ran under the status bar):
 *  a finger on the list scrolls it and leaves the sheet open; a finger on the top part drags the sheet closed */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class LangSheetProbe {
    @Test fun scrollsAndCloses() {
        val a = Frames.activity(); val open = mutableStateOf(false)
        a.setContent { Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) { LangSheet(open.value, { open.value = false }) { } } }
        open.value = true; Frames.run(800)
        val v = a.window.decorView; val x = v.width / 2f; val h = v.height.toFloat()
        fun drag(y0: Float, y1: Float) = Frames.drag(a, x, y0, y1)
        val top = Frames.save(a, "lang-sheet-top")
        assertEquals("a gap is left above the sheet", top.getPixel(v.width / 2, 20), top.getPixel(v.width / 2, 40))
        repeat(3) { drag(h * .9f, h * .35f) }
        val end = Frames.save(a, "lang-sheet-end")
        assertTrue("still open after scrolling", open.value)
        assertFalse("the list moved", top.sameAs(end))
        repeat(4) { drag(h * .35f, h * .9f) }
        assertTrue("dragging the list down does not close it", open.value)
        assertTrue("back at the first language", Frames.save(a, "lang-sheet-back").sameAs(top))
        drag(80f + 80f, 80f + 80f + 500f)
        assertFalse("dragging the top part closes it", open.value)
    }
}
