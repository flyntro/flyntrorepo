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
 * Header idea 4 "title shrinks" (owner, 2026-12-15; same as the web `.cbar`): the back button stays in a small bar at the top,
 * the big title scrolls away with the page, and once it is gone the bar turns solid with the title small in the middle,
 * so nothing shows half cut under the header.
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
    val limit = with(LocalDensity.current) { 40.dp.toPx() }
    val shown by animateFloatAsState(if (scroll.value > limit) 1f else 0f, tween(180), label = "bar")
    Box(modifier) {
        Column(Modifier.fillMaxSize().let { if (nested != null) it.nestedScroll(nested) else it }.verticalScroll(scroll).padding(bottom = bottomPad)) {
            Spacer(Modifier.height(barH))
            Row(Modifier.padding(start = hpad + 4.dp, end = hpad, top = 2.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 30.sp, color = Ui.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                titleExtra?.invoke(this)
            }
            belowTitle?.invoke()
            Column(Modifier.padding(horizontal = hpad), content = content)
        }
        Box(Modifier.fillMaxWidth().height(barH).drawBehind {
            if (shown > 0f) {
                drawRect(barColor.copy(alpha = 0.97f * shown))
                drawLine(Color.White.copy(alpha = 0.08f * shown), Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
            }
        }) {
            Text(title, style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(700), fontSize = 17.sp, color = Ui.text), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 110.dp).graphicsLayer { alpha = shown })
            if (onBack != null) Box(Modifier.align(Alignment.CenterStart).padding(start = 16.dp).size(40.dp).clip(CircleShape).background(Color(0xFF142134)).tap(onClick = onBack), contentAlignment = Alignment.Center) { Ic("back", 20.dp, Ui.text) }
            if (right != null) Box(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)) { right() }
        }
    }
}
