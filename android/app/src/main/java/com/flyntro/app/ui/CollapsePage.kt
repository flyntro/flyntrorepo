package com.flyntro.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Page header 4b (owner, 2026-12-15; same as the web `.cbar`): the back button (a chevron) and the title sit in one bar at the top,
 * the title always in the middle (no big title under it). As soon as the page moves, the bar turns solid and its colour also
 * fills the status bar above it, so nothing shows through.
 */
@Composable
fun CollapsePage(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, scroll: ScrollState = rememberScrollState(),
    hpad: Dp = 16.dp, bottomPad: Dp = 0.dp, barColor: Color = Color(0xFF0A1830),
    right: (@Composable () -> Unit)? = null, titleExtra: (@Composable RowScope.() -> Unit)? = null,
    nested: androidx.compose.ui.input.nestedscroll.NestedScrollConnection? = null, belowTitle: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides rememberRoom()) {
            Column(Modifier.fillMaxSize().let { if (nested != null) it.nestedScroll(nested) else it }.verticalScroll(scroll).padding(bottom = bottomPad)) {
                Spacer(Modifier.height(BAR_H + 8.dp))
                belowTitle?.invoke()
                Column(Modifier.pageSides(hpad), content = content)
            }
        }
        CollapseBar(title, onBack, barColor, right, titleExtra, wide = PAGE_W) { scroll.value }
    }
}

/** the same page as a list: only the rows on the screen exist (Chats) */
@Composable
fun CollapseList(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, list: LazyListState = rememberLazyListState(), barColor: Color = Color(0xFF0A1830),
    nested: androidx.compose.ui.input.nestedscroll.NestedScrollConnection? = null, content: LazyListScope.() -> Unit,
) {
    Box(modifier) {
        LazyColumn(Modifier.fillMaxSize().let { if (nested != null) it.nestedScroll(nested) else it }, list, contentPadding = PaddingValues(top = BAR_H + 8.dp), content = content)
        CollapseBar(title, onBack, barColor, null, null) { if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset }
    }
}

private val BAR_H = 58.dp
/** a line I start typing in stands a little above the keyboard and never under the bar at the top (before, it touched the edge of the keyboard, 2026-12-23) */
@Composable
private fun rememberRoom(): BringIntoViewSpec {
    val d = LocalDensity.current
    return remember(d) { object : BringIntoViewSpec {
        val top = with(d) { (BAR_H + 16.dp).toPx() }; val bottom = with(d) { 30.dp.toPx() }
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
            if (containerSize - size < top + bottom) super.calculateScrollDistance(offset, size, containerSize)
            else if (offset < top) offset - top else (offset + size - (containerSize - bottom)).coerceAtLeast(0f)
    } }
}
/** on a wide screen (a tablet, a phone held sideways) a page stays this wide in the middle, like on the web (--px); before, its cards went from edge to edge (2026-12-23) */
private val PAGE_W = 520.dp
private fun sides(w: Int, min: Int, wide: Int) = maxOf(min, (w - wide) / 2)
private fun Modifier.pageSides(min: Dp, wide: Dp = PAGE_W) = layout { m, c ->
    val side = if (c.hasBoundedWidth) sides(c.maxWidth, min.roundToPx(), wide.roundToPx()) else min.roundToPx()
    val p = m.measure(c.offset(horizontal = -2 * side)); layout(c.constrainWidth(p.width + 2 * side), p.height) { p.place(side, 0) }
}

/** [moved]: how far the page is scrolled, in px. Only "moved or not" is composed, the fade is read while drawing (before, every frame of a scroll composed the whole page again, 2026-12-22) */
@Composable
private fun CollapseBar(title: String, onBack: (() -> Unit)?, barColor: Color, right: (@Composable () -> Unit)?, titleExtra: (@Composable RowScope.() -> Unit)?, wide: Dp? = null, moved: () -> Int) {
        val d = LocalDensity.current; val far = with(d) { 4.dp.roundToPx() }
        val topInset = WindowInsets.statusBars.union(WindowInsets.displayCutout).getTop(d).toFloat()   // (the status bar above: the parent pads it away)
        val pos by rememberUpdatedState(moved); val solid by remember(far) { derivedStateOf { pos() > far } }
        val shown = animateFloatAsState(if (solid) 1f else 0f, tween(180), label = "bar")
        Box(Modifier.fillMaxWidth().height(BAR_H).drawBehind {
            val k = shown.value
            if (k > 0f) {
                drawRect(barColor.copy(alpha = k), topLeft = Offset(0f, -topInset), size = androidx.compose.ui.geometry.Size(size.width, size.height + topInset))
                drawLine(Color.White.copy(alpha = 0.08f * k), Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
            }
        }) {
            // the centred title keeps clear of the buttons on both sides (a long Save, e.g. "Enregistrer", stood on top of "Modifier le profil")
            // and gets a little smaller when it still does not fit (the web's collapseHead fit). Worked out in one layout pass: the buttons are
            // measured first, then the title size is chosen, so a long title never shows on top of Save even for one frame.
            val tm = rememberTextMeasurer()
            SubcomposeLayout(Modifier.fillMaxSize()) { cs ->
                val w = cs.maxWidth; val h = cs.maxHeight; val loose = Constraints(maxWidth = w, maxHeight = h)
                val back = if (onBack == null) null else subcompose("back") {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF142134)).tap(onClick = onBack).named(iconName("back")), contentAlignment = Alignment.Center) { Ic("back", 22.dp, Ui.text) }
                }.first().measure(loose)
                val rt = if (right == null) null else subcompose("right") { Box { right() } }.first().measure(loose)
                val xw = if (titleExtra == null) 0 else subcompose("extra") { Row(verticalAlignment = Alignment.CenterVertically) { titleExtra() } }.first().measure(loose).width
                val pad = if (wide == null) 16.dp.roundToPx() else sides(w, 16.dp.roundToPx(), wide.roundToPx()); val gap = 12.dp.roundToPx()
                val lw = back?.width ?: 0; val rw = rt?.width ?: 0; val side = maxOf(lw, rw, 44.dp.roundToPx())
                fun tw(sp: Int) = tm.measure(title, Ui.title(sp.sp), maxLines = 1, softWrap = false).size.width + xw
                val mid = tw(20) <= w - 2 * (pad + gap + side)   // in the middle of the page when it fits there, else in the middle of the room between the buttons
                val s0 = pad + gap + if (mid) side else lw; val e0 = pad + gap + if (mid) side else rw
                val room = (w - s0 - e0).coerceAtLeast(0)
                val fs = if (mid) 20 else (20 downTo 15).firstOrNull { tw(it) <= room } ?: 15
                val tp = subcompose("title") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = Ui.title(fs.sp, color = Ui.text), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        titleExtra?.invoke(this)
                    }
                }.first().measure(Constraints(maxWidth = room, maxHeight = h))
                layout(w, h) {
                    back?.place(pad, (h - back.height) / 2)
                    rt?.place(w - pad - rw, (h - rt.height) / 2)
                    tp.place(s0 + (room - tp.width) / 2, (h - tp.height) / 2)
                }
            }
        }
}
