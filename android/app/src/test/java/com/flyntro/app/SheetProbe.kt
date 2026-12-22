package com.flyntro.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.flyntro.app.ui.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** the shared sheet from below (audit of 2026-12-22): it closes by dragging, a tap outside or a quick flick; what does not fit scrolls instead of being cut off */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class SheetProbe {
    private val open = mutableStateOf(false)
    private fun sheet(closable: Boolean = true, rows: Int, onLast: (Float) -> Unit = {}) = Frames.activity().also { a ->
        a.setContent { Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) {
            Sheet(open.value, { open.value = false }, closable = closable) {
                SheetIcon("bell"); SheetTitle("A sheet")
                repeat(rows) { Text("Row $it", Modifier.height(56.dp)) }
                Box(Modifier.onGloballyPositioned { onLast(it.positionInRoot().y + it.size.height) }) { SheetBtn("GOT IT") { open.value = false } }
            }
        } }
        open.value = true; Frames.run(640)
    }
    @Test fun shortSheetClosesFromAnywhere() {
        val a = sheet(rows = 2); val v = a.window.decorView; val x = v.width / 2f; val h = v.height.toFloat()
        assertTrue(open.value)
        Frames.drag(a, x, h - 60f, h - 100f); assertTrue("up: stays", open.value)
        Frames.drag(a, x, h - 300f, h - 260f, steps = 20); assertTrue("a small slow pull springs back", open.value)
        Frames.drag(a, x, h - 300f, h - 20f); assertFalse("a long pull closes it", open.value)
    }
    @Test fun quickFlickCloses() {
        val a = sheet(rows = 2); val v = a.window.decorView; val h = v.height.toFloat()
        Frames.drag(a, v.width / 2f, h - 400f, h - 260f, steps = 3); assertFalse("a quick flick closes it (the speed was always 0 before)", open.value)
    }
    @Test fun tapOutside() {
        val a = sheet(rows = 2); Frames.tap(a, 200f, 200f); assertFalse(open.value)
    }
    @Test fun mustBeAnswered() {
        val a = sheet(closable = false, rows = 2); val v = a.window.decorView; val h = v.height.toFloat()
        Frames.tap(a, 200f, 200f); Frames.drag(a, v.width / 2f, h - 300f, h - 20f); assertTrue("only its own button closes it", open.value)
    }
    @Test fun tallSheetScrolls() {
        var last = 0f; val a = sheet(rows = 30) { last = it }; val v = a.window.decorView; val x = v.width / 2f; val h = v.height.toFloat()
        assertTrue("the button starts below the screen", last > h)
        repeat(6) { Frames.drag(a, x, h * .85f, h * .3f, steps = 10, after = 400) }
        assertTrue("still open", open.value); assertTrue("scrolled to the button: $last of $h", last <= h)
        Frames.drag(a, x, 110f, 700f); assertFalse("the handle closes it", open.value)
    }
    /** a tap on a quote goes to the message it answers, also while the list is following the newest one */
    @Test fun jumpToQuotedMessage() {
        val a = Frames.activity(); val want = mutableStateOf<String?>(null); val lit = mutableStateOf<String?>(null); var list: LazyListState? = null; val seen = ArrayList<String>()
        a.setContent {
            val l = rememberLazyListState(79); list = l
            JumpTo(l, { want.value }, { want.value = null }, { id -> id.removePrefix("m").toInt() }, {}, { lit.value = it; if (it != null) seen += it })
            LazyColumn(Modifier.fillMaxSize(), state = l) { items(80, key = { "m:$it" }) { Text("message $it", Modifier.height(48.dp)) } }
        }
        Frames.run(320); want.value = "m5"; Frames.run(1000)
        val first = list!!.firstVisibleItemIndex
        assertTrue("near message 5: $first", first in 1..5); assertEquals("m5", lit.value)
        Thread.sleep(1500); Frames.run(160); assertNull("the light goes out", lit.value); assertEquals(listOf("m5"), seen)
        want.value = "m70"; Frames.run(1000); assertTrue("and to a later one", list!!.layoutInfo.visibleItemsInfo.any { it.index == 70 }); assertEquals("m70", lit.value)
    }
}
