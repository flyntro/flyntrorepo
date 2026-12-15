package com.flyntro.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
    val barH = 58.dp
    val d = LocalDensity.current
    val topInset = WindowInsets.statusBars.union(WindowInsets.displayCutout).getTop(d).toFloat()   // (the status bar above: the parent pads it away)
    val shown by animateFloatAsState(if (scroll.value > with(d) { 4.dp.toPx() }) 1f else 0f, tween(180), label = "bar")
    Box(modifier) {
        Column(Modifier.fillMaxSize().let { if (nested != null) it.nestedScroll(nested) else it }.verticalScroll(scroll).padding(bottom = bottomPad)) {
            Spacer(Modifier.height(barH + 8.dp))
            belowTitle?.invoke()
            Column(Modifier.padding(horizontal = hpad), content = content)
        }
        Box(Modifier.fillMaxWidth().height(barH).drawBehind {
            if (shown > 0f) {
                drawRect(barColor.copy(alpha = shown), topLeft = Offset(0f, -topInset), size = androidx.compose.ui.geometry.Size(size.width, size.height + topInset))
                drawLine(Color.White.copy(alpha = 0.08f * shown), Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
            }
        }) {
            Row(Modifier.align(Alignment.Center).padding(horizontal = 72.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 20.sp, color = Ui.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                titleExtra?.invoke(this)
            }
            if (onBack != null) Box(Modifier.align(Alignment.CenterStart).padding(start = 16.dp).size(40.dp).clip(CircleShape).background(Color(0xFF142134)).tap(onClick = onBack), contentAlignment = Alignment.Center) { Ic("back", 22.dp, Ui.text) }
            if (right != null) Box(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)) { right() }
        }
    }
}
