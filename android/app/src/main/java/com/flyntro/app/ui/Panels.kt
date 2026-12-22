package com.flyntro.app.ui

import com.flyntro.app.T
import com.flyntro.app.Tb
import com.flyntro.app.I18n

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.background
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flyntro.app.AppModel
import com.flyntro.app.ChatItem
import com.flyntro.app.Quote
import com.flyntro.app.ChatRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import coil.compose.AsyncImage
import com.flyntro.app.data.Filters
import com.flyntro.app.data.Geo
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import androidx.compose.ui.layout.layout
import com.flyntro.app.data.Tz
import com.flyntro.app.data.Person

/** a distance in the app language and the chosen unit: "1,234 mi", "1 234 км", "1.234 χλμ.", "1,234 公里" (web distTxt) */
internal fun distText(useKm: Boolean, km: Double) =
    if (useKm) T("{n} km", "n" to I18n.num(km.roundToLong())) else T("{n} mi", "n" to I18n.num((km * 0.621371).roundToLong()))

/** bottom panel like the web app's .panel */
@Composable
fun BoxScope.Panel(open: Boolean, title: String, onClose: (() -> Unit)?, maxFrac: Float = 0.7f, full: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    // full: a whole opaque page (profile, settings) that fades in, instead of a sheet from the bottom
    if (full) AnimatedVisibility(open, Modifier.fillMaxSize(), enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(Color(0xFF081321)).eatTouches(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = Ui.grotesk(20.sp), modifier = Modifier.weight(1f))
                    if (onClose != null) RoundX(onClick = onClose)
                }
                content()
            }
        }
    } else AnimatedVisibility(open, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(350)) { it }, exit = slideOutVertically(tween(350)) { it }) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            val maxH = maxHeight
            Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().heightIn(max = maxH * maxFrac).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Color(0xF6091727)).border(1.dp, Ui.line, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).eatTouches()
                .imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = Ui.grotesk(16.sp), modifier = Modifier.weight(1f))
                    if (onClose != null) RoundX(onClick = onClose)
                }
                content()
            }
        }
    }
}

/** drag a sheet down to close it (owner, 2026-12-08): the sheet follows the finger, closes past 110 dp or on a quick flick, else springs back */
class SwipeDown(val off: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, val scope: kotlinx.coroutines.CoroutineScope, val limit: Float, val close: () -> Unit)
@Composable
fun rememberSwipeDown(open: Boolean, close: () -> Unit): SwipeDown {
    val off = remember { androidx.compose.animation.core.Animatable(0f) }; val scope = rememberCoroutineScope()
    val limit = with(androidx.compose.ui.platform.LocalDensity.current) { 110.dp.toPx() }
    LaunchedEffect(open) { if (open) off.snapTo(0f) }
    val cl by rememberUpdatedState(close)
    return remember(off, scope) { SwipeDown(off, scope, limit) { cl() } }
}
fun Modifier.swipeDownGrip(s: SwipeDown): Modifier = pointerInput(s) {
    val vt = androidx.compose.ui.input.pointer.util.VelocityTracker()
    detectVerticalDragGestures(
        onDragStart = { vt.resetTracking() },
        onDragEnd = {
            val v = vt.calculateVelocity().y
            if (s.off.value > s.limit || (v > 1400f && s.off.value > 20f)) { s.close(); s.scope.launch { kotlinx.coroutines.delay(450); s.off.snapTo(0f) } }
            else s.scope.launch { s.off.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.8f)) }
        },
        onDragCancel = { s.scope.launch { s.off.animateTo(0f) } }
    ) { ch, dy -> ch.consume(); vt.addPosition(ch.uptimeMillis, ch.position); s.scope.launch { s.off.snapTo((s.off.value + dy).coerceAtLeast(0f)) } }
}
fun Modifier.swipeDownMove(s: SwipeDown): Modifier = graphicsLayer { translationY = s.off.value }
/** like swipeDownMove, but the sheet sinks into the bar under it: the part that moves below its start is cut off (Filters panel over the capsule) */
fun Modifier.swipeDownSink(s: SwipeDown, r: androidx.compose.ui.unit.Dp): Modifier = graphicsLayer {
    val o = s.off.value; translationY = o; clip = true
    shape = androidx.compose.foundation.shape.GenericShape { sz, _ ->
        val rr = r.toPx(); val h = (sz.height - o).coerceAtLeast(0f)
        addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, sz.width, h, topLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(rr), topRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(rr)))
    }
}

/** the strip under the chat header: their city · their local time · how far away they are (like a travel card) */
@Composable
fun LocalStrip(m: AppModel, p: Person) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val zone by produceState("", p.id) { value = if (p.lat != 0.0 || p.lng != 0.0) Tz.zoneOf(ctx, p.lat, p.lng) else "" }
    var now by remember { mutableLongStateOf(com.flyntro.app.gl.Clock.now()) }
    LaunchedEffect(p.id) { while (true) { kotlinx.coroutines.delay(15_000); now = com.flyntro.app.gl.Clock.now() } }
    val tint = Color(0xFF9FE6FF)
    Row(Modifier.layout { me, c -> val ex = 28.dp.roundToPx(); val pl = me.measure(c.copy(minWidth = c.maxWidth + ex, maxWidth = c.maxWidth + ex)); layout(c.maxWidth, pl.height) { pl.place(-ex / 2, 0) } }
        .background(Color(0x1228D3FF)).padding(horizontal = 10.dp, vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        val st = Ui.sans(12.sp, 500, tint); val dot = @Composable { Text("  ·  ", style = Ui.sans(12.sp, 400, tint.copy(alpha = 0.4f))) }
        Ic("pin", 13.dp, tint); Spacer(Modifier.width(5.dp))
        Text(p.city + (if (p.country.isNotEmpty()) ", " + I18n.cName(p.country) else ""), style = st, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
        if (zone.isNotEmpty()) runCatching { Tz.localTime(zone, now, m.clock24).substringAfter(' ') }.getOrNull()?.let { t -> dot(); Ic("clock", 13.dp, tint); Spacer(Modifier.width(5.dp)); Text(t, style = st, maxLines = 1) }
        m.myPlace?.let { me ->
            val km = com.flyntro.app.gl.ll2v(me.lat, me.lng, 1.0).let { a -> val b = com.flyntro.app.gl.ll2v(p.lat, p.lng, 1.0); kotlin.math.acos((a.x * b.x + a.y * b.y + a.z * b.z).coerceIn(-1.0, 1.0)) * 6371.0 }
            dot(); Ic("plane", 13.dp, tint); Spacer(Modifier.width(5.dp))
            Text(distText(m.km, km), style = st, maxLines = 1)
        }
    }
}

/**
 * Keeps a chat at its newest message while [stick] is on (fix 2026-12-15: a person reopened a chat and it was not at the end).
 * When a chat opens, toEnd() ran before the list was measured, saw 0 items and did nothing, so the chat stayed at the top or in the middle.
 * Now every layout change (first measure, more messages, a bubble that grows, the ticks or the friend card) brings it to the end again,
 * except while the person scrolls by hand.
 */
@Composable
fun FollowEnd(list: androidx.compose.foundation.lazy.LazyListState, stick: () -> Boolean, toEnd: suspend () -> Unit) {
    LaunchedEffect(list) {
        snapshotFlow { val li = list.layoutInfo; val l = li.visibleItemsInfo.lastOrNull(); Triple(li.totalItemsCount, l?.index ?: -1, if (l == null) 0 else l.offset + l.size - li.viewportEndOffset) }
            .collect { (n, _, below) -> if (n > 0 && stick() && !list.isScrollInProgress && (below > 0 || list.canScrollForward)) toEnd() }
    }
}

@Composable
fun BoxScope.ChatSheet(m: AppModel) {
    AnimatedVisibility(m.chatOpen && m.active != null, Modifier.fillMaxSize(), enter = slideInHorizontally(tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it }, exit = slideOutHorizontally(tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it }) {
        val p = m.active ?: return@AnimatedVisibility
        androidx.activity.compose.BackHandler { m.backToChats() }
        val list = remember(p.id) { androidx.compose.foundation.lazy.LazyListState() }   // (a new chat starts fresh, also when one chat replaces another)
        val online = m.headerOnline; m.headerTick   // (read here so the header is drawn again when the profile or "Online" changes)
        // The chat follows the newest message by itself (owner, 2026-12-15): "stick" is true while you are at the end; it only turns off when
        // you scroll up to read, and on again when you scroll back down. New messages, the keyboard and the reply bar keep you at the end.
        var stick by remember(p.id) { mutableStateOf(true) }
        val autoScroll = remember(p.id) { mutableStateOf(false) }
        fun nearEnd(): Boolean { val li = list.layoutInfo; val l = li.visibleItemsInfo.lastOrNull() ?: return true; return l.index >= li.totalItemsCount - 1 && l.offset + l.size <= li.viewportEndOffset + 120 }
        LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress to nearEnd() }.collect { (moving, end) -> if (moving && !autoScroll.value) stick = end } }
        suspend fun toEnd() { val n = list.layoutInfo.totalItemsCount; if (n > 0) { autoScroll.value = true; try { list.scrollToItem(n - 1, 100_000) } finally { autoScroll.value = false } } }
        LaunchedEffect(m.scrollToEnd, m.replyTo) { if (stick && m.messages.isNotEmpty()) toEnd() }
        LaunchedEffect(m.forceEnd) { if (m.forceEnd > 0) { stick = true; toEnd() } }
        FollowEnd(list, { stick }) { toEnd() }
        val imeB = WindowInsets.ime.getBottom(LocalDensity.current)
        LaunchedEffect(imeB) { if (stick) toEnd() }
        LaunchedEffect(m.jumpTo) {   // a tap on a quote: to the message it answers, which lights up for a moment
            val id = m.jumpTo ?: return@LaunchedEffect; m.jumpTo = null
            val lastMine = m.messages.indexOfLast { it.who == "me" && !it.id.startsWith("#") && !it.pending }
            var idx = 0; var found = -1
            for ((i, x) in m.messages.withIndex()) { if (x.id == id) { found = idx; break }; idx++; if (i == lastMine) idx++; if (i == 0 && m.moreBtn) idx++ }
            if (found < 0) return@LaunchedEffect
            stick = false; list.animateScrollToItem(found, -200); m.flashId = id; kotlinx.coroutines.delay(1400); if (m.flashId == id) m.flashId = null
        }
        Column(Modifier.fillMaxSize().background(Color(0xFF081321)).eatTouches().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {   // no handle: the chat closes only with X
                RoundX("back", size = 40.dp, bg = Color(0xFF142134)) { m.backToChats() }   // back to the Chats page (not straight to the globe)
                Box(Modifier.tap { m.gallery = p }) { Avatar(p, 44.dp, false) }   // (no green dot on the photo: the status is under the name)
                Column(Modifier.weight(1f).tap { m.gallery = p }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${p.name}, ${p.age}", style = Ui.grotesk(17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                        if (!isFounder(p.uid)) NameTick({ m.tickInfo = it }, p.uid, p.vf, p.name, 16.dp)
                        if (Geo.flagUrl(p.country) != null) { Spacer(Modifier.width(6.dp)); Flag(p.country, 13.dp) }
                        if (isFounder(p.uid)) NameTick({ m.tickInfo = it }, p.uid, p.vf, p.name, 16.dp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val dot = when (online) { 2 -> Color(0xFF3DDC84); 1 -> Color(0xFFFFA63D); else -> Color(0xFF5C6F84) }
                        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                        Spacer(Modifier.width(5.dp))
                        Text(when (online) { 2 -> T("Online"); 1 -> T("Active recently"); else -> T("Offline") }, style = Ui.sans(12.sp, 400, when (online) { 2 -> Color(0xFF7EE8A6); 1 -> Color(0xFFFFB566); else -> Ui.muted }), maxLines = 1)
                    }
                }
                // Add friend (owner chose idea 1, 2026-12-09): person + plus; a friend = person + check (same color); tapping it then asks "Unfriend …?"
                Box(Modifier.alpha(if (m.frSt == "sent") 0.55f else 1f)) { RoundX(if (m.isFriend) "ucheck" else "uplus", Ui.text, 40.dp, Color(0xFF142134)) { if (m.isFriend) m.chatMenu = AppModel.ChatMenu(p, "unf") else m.addFriend() } }
                RoundX("flag", Color(0xFFFF8A8A), 40.dp, Color(0xFF142134)) { m.reportOpen = true }
            }
            LocalStrip(m, p)
            LazyColumn(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF071120))
                .drawBehind { drawRect(Brush.radialGradient(listOf(Color(0xFF1D4D8F), Color(0xFF0D2547), Color(0x00071120)), center = Offset(size.width * 0.7f, size.height * 1.18f), radius = size.height * 0.62f)) }, state = list,
                contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val lastMine = m.messages.indexOfLast { it.who == "me" && !it.id.startsWith("#") && !it.pending }   // ticks are shown once, under the last message I sent
                m.messages.forEachIndexed { i, it ->
                    item(key = it.id) { Bubble(it, m) }
                    if (i == lastMine) item(key = "__ticks") {
                        val seen = m.receipts && m.seenOther > 0 && it.at > 0 && it.at <= m.seenOther   // (read receipts off in Settings: not shown for others either)
                        val dl = seen || (m.dlOther > 0 && it.at > 0 && it.at <= m.dlOther)   // ✓ sent, ✓✓ delivered, ✓✓ blue seen (owner, 2026-12-15)
                        Box(Modifier.fillMaxWidth().padding(end = 6.dp).offset(y = (-3).dp), contentAlignment = Alignment.CenterEnd) {
                            Ic(if (dl) "ticks" else "check", 16.dp, if (seen) Color(0xFF3D9BFF) else Ui.text, Modifier.alpha(if (seen) 1f else if (dl) 0.6f else 0.55f).padding(end = 2.dp))   // (the same icon as Read receipts in Settings)
                        }
                    }
                    if (i == 0 && m.moreBtn) item(key = "__more") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(T("Load earlier messages"), style = Ui.sans(12.sp, 400, Ui.soft), modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0x12FFFFFF)).border(1.dp, Ui.line, RoundedCornerShape(999.dp))
                                .alpha(if (m.moreBusy) 0.5f else 1f).tap(!m.moreBusy) { m.loadEarlier() }.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
                if (m.frSt == "got" || m.frSt == "sent") item(key = "__fr" + m.frSt) { FriendCard(m, p) }
                if (m.chatLeft.isNotEmpty()) item(key = "__left") {   // the other person deleted (left) the chat
                    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                        Text(T("{name} left the chat", "name" to m.chatLeft), style = Ui.sans(12.5.sp, 400, Color(0xFFFFC9C9)), modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x14FF8A8A)).border(1.dp, Color(0x44FF8A8A), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
            val rq = m.replyTo
            if (rq != null && m.chatLeft.isEmpty()) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0D1D31)), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(Ui.acc))
                Spacer(Modifier.width(10.dp)); Ic("reply", 18.dp, Ui.acc); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(if (rq.w == m.uid) T("Replying to yourself") else T("Replying to {name}", "name" to m.qName(rq.w)), style = Ui.sans(12.sp, 700, Ui.acc), maxLines = 1)
                    Text(rq.t, style = Ui.sans(12.5.sp, 400, Color(0xFFC9D8E6)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.padding(6.dp).size(32.dp).clip(CircleShape).background(Color(0x10FFFFFF)).tap { m.replyTo = null }, contentAlignment = Alignment.Center) { Ic("x", 16.dp, Color(0xFFC9D8E6)) }
            }
            if (m.chatLeft.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.size(46.dp).align(Alignment.CenterVertically).clip(CircleShape).background(Color(0x12FFFFFF)).border(1.dp, Ui.line, CircleShape).tap { m.snapButton() }, contentAlignment = Alignment.Center) {   // round, like the web (owner, 2026-12-15)
                    Ic("camera", 20.dp, if (m.snapOk) Color(0xFFDCEFFF) else Color(0xFF7F93A8))
                }
                Field(m.msgInput, { m.msgInput = it }, T("Write a message…"), Modifier.weight(1f), maxLen = 300, onDone = { m.send() }, radius = 23.dp)
                Box(Modifier.size(46.dp).align(Alignment.CenterVertically).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF5FF0FF), Color(0xFF3A6DFF)))).tap { m.send() }, contentAlignment = Alignment.Center) { Ic("send", 18.dp, Color(0xFF04121F)) }
            }
        }
    }
}

/** swipe a message to the right to answer it (owner, 2026-12-15): it follows the finger up to 90 dp, a reply icon fades in, past 60 dp = reply */
@Composable
fun SwipeReply(it: ChatItem, m: AppModel, content: @Composable () -> Unit) {
    val on = it.who != "sys" && m.active?.real == true && m.chatLeft.isEmpty()
    if (!on) { content(); return }
    val dx = remember { androidx.compose.animation.core.Animatable(0f) }; val scope = rememberCoroutineScope(); val dens = LocalDensity.current
    val max = with(dens) { 90.dp.toPx() }; val need = with(dens) { 60.dp.toPx() }; var buzzed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().pointerInput(it.id) {
        detectHorizontalDragGestures(
            onDragEnd = { if (dx.value >= need) m.replyOf(it); buzzed = false; scope.launch { dx.animateTo(0f, tween(200)) } },
            onDragCancel = { buzzed = false; scope.launch { dx.animateTo(0f, tween(200)) } }
        ) { ch, d -> val v = (dx.value + d).coerceIn(0f, max); if (v > 0f || d > 0f) ch.consume(); scope.launch { dx.snapTo(v) }; if (v >= need && !buzzed) { buzzed = true; if (m.vibrate) Haptic.tick(m.act) } }
    }) {
        val k = (dx.value / need).coerceIn(0f, 1f)
        if (k > 0f) Box(Modifier.align(Alignment.CenterStart).padding(start = 2.dp).graphicsLayer { alpha = k; scaleX = 0.6f + 0.4f * k; scaleY = 0.6f + 0.4f * k }.size(30.dp).clip(CircleShape).background(Color(0x225FE3FF)), contentAlignment = Alignment.Center) { Ic("reply", 17.dp, Ui.acc) }
        Box(Modifier.graphicsLayer { translationX = dx.value }) { content() }
    }
}

/** the quoted message inside a reply; a tap jumps to it */
@Composable
fun QuoteBox(q: Quote, m: AppModel) {
    Row(Modifier.padding(bottom = 6.dp).height(IntrinsicSize.Min).clip(RoundedCornerShape(10.dp)).background(Color(0x38000000)).tap { m.jumpTo = q.i }) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(Ui.acc))
        Column(Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) {
            Text(m.qName(q.w), style = Ui.sans(12.sp, 700, Ui.acc), maxLines = 1)
            Text(q.t, style = Ui.sans(12.5.sp, 400, Color(0xFFC9D8E6)).copy(lineHeight = 16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Bubble(it: ChatItem, m: AppModel) = SwipeReply(it, m) { BubbleBody(it, m) }

/** a friend request at the end of the chat: theirs with Decline / Accept, mine as a small line (owner, 2026-12-15) */
@Composable
fun FriendCard(m: AppModel, p: Person) {
    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
        if (m.frSt == "sent") Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x08FFFFFF)).border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic("uplus", 15.dp, Color(0xFF7F9AB4)); Spacer(Modifier.width(7.dp)); Text(T("Friend request sent"), style = Ui.sans(12.sp, 400, Color(0xFF9FB6CC)))
        } else Column(Modifier.fillMaxWidth(0.92f).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0x1F28D3FF), Color(0x1F3A6DF0)))).border(1.dp, Color(0x555FE3FF), RoundedCornerShape(16.dp)).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ic("uplus", 20.dp, Color(0xFF5FE3FF)); Spacer(Modifier.width(9.dp))
                Text(Tb("{name} wants to add you as a friend", "name", p.name, androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight(700))), style = Ui.sans(13.5.sp, 400, Color(0xFFE6F6FF)))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(19.dp)).background(Color(0x0DFFFFFF)).border(1.dp, Color(0x2AFFFFFF), RoundedCornerShape(19.dp)).tap { m.friendAnswer(p, false) }, contentAlignment = Alignment.Center) {
                    Text(T("Decline"), style = Ui.sans(13.sp, 700, Color(0xFFDCE9F6)))
                }
                Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(19.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF28D3FF), Color(0xFF3A6DF0)))).tap { m.friendAnswer(p, true) }, contentAlignment = Alignment.Center) {
                    Text(T("Accept"), style = Ui.sans(13.sp, 700, Color(0xFF04121F)))
                }
            }
        }
    }
}

@Composable
fun BubbleBody(it: ChatItem, m: AppModel) {
    when {
        it.who == "sys" -> Text(it.text, style = Ui.sans(11.sp, 400, Ui.muted), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        it.snap != null -> {   // a chat photo: view once
            val mine = it.who == "me"; val gone = !mine && it.snap in m.snapSeen; val op = mine && it.snap in m.snapOpened
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                val shape = RoundedCornerShape(18.dp)
                var mod = Modifier.widthIn(max = maxWidth * 0.82f).alpha(if (it.pending || gone || op) 0.6f else 1f).clip(shape)
                val fresh = !mine && !gone   // a photo I have not opened yet: the LED light runs around it (owner, 2026-12-15), gone once it is opened
                if (fresh) {
                    val spin by rememberInfiniteTransition(label = "snapLed").animateFloat(0f, 360f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "snapLedA")
                    val dim = Color(0xFF1B2A44); val led = remember { Brush.sweepGradient(listOf(dim, dim, Color(0xFF3A6DF0), Color(0xFF28D3FF), Color.White, Color(0xFF28D3FF), dim, dim, Color(0xFF3A6DF0), Color(0xFF28D3FF), Color.White, Color(0xFF28D3FF), dim)) }
                    mod = mod.background(dim).drawBehind { rotate(spin) { drawCircle(led, radius = kotlin.math.hypot(size.width, size.height), center = center) } }.padding(2.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF0F2B47), Color(0xFF13284F)))).tap { m.openSnap(it) }
                } else mod = if (mine) mod.background(Color(0x2228D3FF)).border(1.dp, Color(0x885FE3FF), shape) else mod.background(Color(0x14FFFFFF))
                Row(mod.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ic("camera", 17.dp, Color.White); Spacer(Modifier.width(8.dp))
                    Text(if (mine) (if (op) T("Opened") else T("Photo · {n} s · view once", "n" to it.secs)) else if (gone) T("Opened") else T("Tap to view photo"), style = Ui.sans(13.sp, if (gone || op) 400 else 600))
                }
            }
        }
        else -> {
            val mine = it.who == "me"
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                val shape = RoundedCornerShape(18.dp)   // idea 10 "Frosted glass" (owner, 2026-12-09): see-through, mine with a cyan edge
                val flash = m.flashId == it.id
                Column(Modifier.widthIn(max = maxWidth * 0.82f).alpha(if (it.pending) 0.6f else 1f).clip(shape).background(if (flash) Color(0x405FE3FF) else if (mine) Color(0x2228D3FF) else Color(0x10FFFFFF))
                    .border(1.dp, if (flash) Ui.acc else if (mine) Color(0x885FE3FF) else Color(0x22FFFFFF), shape).padding(horizontal = 13.dp, vertical = 9.dp)) {
                    it.q?.let { q -> QuoteBox(q, m) }
                    Text(it.text, style = Ui.sans(14.sp, 400, if (mine) Color(0xFFE6FBFF) else Ui.text).copy(lineHeight = 19.sp))
                }
            }
        }
    }
}

@Composable
fun BoxScope.ChatsPanel(m: AppModel) {
    // full screen and opaque, back button at the top left; search, filter chips (All / Unread / Friends / Online), one row per chat;
    // press and hold a chat: Delete chat / Unfriend
    // opens as a circle growing out of the Chats button (bottom left of the capsule) and closes back into it
    val rev by animateFloatAsState(if (m.chatsOpen) 1f else 0f, if (m.chatsInstant) androidx.compose.animation.core.snap() else tween(if (m.chatsOpen) 500 else 420, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "rev")
    LaunchedEffect(m.chatsOpen) { if (m.chatsOpen) { kotlinx.coroutines.delay(60); m.chatsInstant = false } }
    // while a chat is open over the list, the list moves a little to the left and gets darker (like going one page deeper)
    val under by animateFloatAsState(if (m.chatOpen && m.chatsOpen) 1f else 0f, tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "under")
    if (m.chatsOpen && !m.chatOpen) androidx.activity.compose.BackHandler { m.chatsOpen = false }
    val navB = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    if (rev > 0f) Box(Modifier.fillMaxSize().graphicsLayer { translationX = -0.25f * size.width * under }.clip(RevealShape(rev, navB))
        .drawWithContent { drawContent(); if (under > 0f) drawRect(Color.Black.copy(alpha = 0.5f * under)) }) {
        val bg = Color(0xFF06101D); val box = Color(0xFF111D2E)
        Column(Modifier.fillMaxSize().background(bg).eatTouches().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).navigationBarsPadding()) {
          val (ptr, ptrConn) = rememberPullRefresh { m.refreshChats() }   // pull the list down = refresh (owner, 2026-12-15)
          CollapsePage(T("Chats"), { m.chatsOpen = false }, Modifier.weight(1f), hpad = 0.dp, barColor = Color(0xFF0A1626), nested = ptrConn, belowTitle = { PullIndicator(ptr) }) {
            // search
            Row(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).background(box).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Ic("search", 18.dp, Color(0xFF6F86A0)); Spacer(Modifier.width(10.dp))
                BasicTextField(m.chatSearch, { m.chatSearch = it.take(60) }, Modifier.weight(1f), textStyle = Ui.sans(16.sp, 400, Color(0xFFE8F1FB)), singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search), cursorBrush = SolidColor(Ui.acc),
                    decorationBox = { inner -> Box { if (m.chatSearch.isEmpty()) Text(T("Search people or cities"), style = Ui.sans(16.sp, 400, Color(0xFF6F86A0))); inner() } })
                if (m.chatSearch.isNotEmpty()) Box(Modifier.size(28.dp).clip(CircleShape).tap { m.chatSearch = "" }, contentAlignment = Alignment.Center) { Ic("x", 16.dp, Color(0xFF6F86A0)) }
            }
            // chips
            val nUnread = m.chatRows.count { it.new }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to T("All"), "unread" to (if (nUnread > 0) T("Unread") + " · $nUnread" else T("Unread")), "friends" to T("Friends"), "online" to T("Online")).forEach { (k, label) ->
                    val on = m.chatFilter == k
                    Box(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Color(0xFFE8F1FB) else box).tap { m.chatFilter = k }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(label, style = Ui.sans(13.sp, 600, if (on) bg else Color(0xFF9FB3C9)))
                    }
                }
            }
            val q = m.chatSearch.trim().lowercase()
            val rows = m.chatRows.filter { r ->
                (m.chatFilter == "all" || (m.chatFilter == "unread" && r.new) || (m.chatFilter == "friends" && r.friend) || (m.chatFilter == "online" && r.online)) &&
                    (q.isEmpty() || "${r.p.name} ${r.p.city} ${r.p.country} ${I18n.cName(r.p.country)}".lowercase().contains(q))
            }
            Column {
                if (rows.isEmpty()) Text(when {
                    m.chatRows.isEmpty() -> T("No chats yet. Tap FLY to meet someone.")
                    q.isNotEmpty() -> T("No one found for \u201C{q}\u201D.", "q" to m.chatSearch.trim())
                    m.chatFilter == "unread" -> T("No new messages.")
                    m.chatFilter == "friends" -> T("No friends yet. Open a chat and tap Add friend.")
                    else -> T("Nobody is online right now.")
                }, style = Ui.sans(14.sp, 400, Ui.muted), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 40.dp))
                rows.forEachIndexed { i, r -> ChatRowView(r, m.chatWhen(r.t), i == rows.lastIndex, { m.chatMenu = AppModel.ChatMenu(r.p, "", r) }, { m.tickInfo = it }) { m.openChat(r.p, false) } }
                if (rows.isNotEmpty()) Text(T("Press and hold a chat for more options."), style = Ui.sans(11.5.sp, 400, Ui.muted), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp))
            }
          }
        }
    }
}

@Composable
fun ChatRowView(r: ChatRow, time: String, last: Boolean, onHold: () -> Unit, onTick: (Pair<String, String>) -> Unit = {}, onTap: () -> Unit) {
    val cyan = Color(0xFF28D3FF); val soft = Color(0xFF8AA0B8); val dim = Color(0xFF6F86A0); val new = r.new
    Row(Modifier.fillMaxWidth().tapHold(onHold, onTap).padding(start = 18.dp, end = 18.dp, top = 12.dp)) {
        Box(Modifier.size(50.dp)) {
            Avatar(r.p, 50.dp)
            Geo.flagUrl(r.p.country)?.let { url ->
                var ok by remember(url) { mutableStateOf(false) }   // (the dark frame only around a flag that loaded)
                AsyncImage(url, r.p.country, Modifier.align(Alignment.BottomStart).offset(x = (-3).dp, y = 1.dp).size(23.dp, 17.dp).clip(RoundedCornerShape(4.dp)).background(if (ok) Color(0xFF06101D) else Color.Transparent).padding(1.5.dp).clip(RoundedCornerShape(3.dp)),
                    contentScale = ContentScale.Crop, onSuccess = { ok = true })
            }
            if (r.online) Box(Modifier.align(Alignment.BottomEnd).offset(y = (-1).dp).size(13.dp).clip(CircleShape).background(Color(0xFF06101D)).padding(2.5.dp).clip(CircleShape).background(Color(0xFF2FD37A)))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.p.name, style = Ui.sans(16.sp, 600, Color(0xFFE8F1FB)), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
                    NameTick(onTick, r.p.uid, r.p.vf, r.p.name, 15.dp, 2.dp)
                    if (r.p.city.isNotEmpty()) Text(" · " + r.p.city, style = Ui.sans(14.sp, 500, soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(6.dp))
                Text(time, style = Ui.sans(12.sp, 500, if (new) cyan else dim))
                if (r.pin) { Spacer(Modifier.width(5.dp)); Ic("tack", 13.dp, dim) }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (r.mine && !r.gone) { Ic(if (r.seen || r.dl) "ticks" else "check", 17.dp, if (r.seen) Color(0xFF3D9BFF) else dim); Spacer(Modifier.width(5.dp)) }
                    Text(r.text, style = Ui.sans(14.sp, if (new) 600 else 400, if (r.gone) Color(0xFFFFB0B0) else if (new) Color(0xFFE8F1FB) else soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (r.friend) { Spacer(Modifier.width(8.dp)); Ic("users", 14.dp, soft) }
                if (r.mute) { Spacer(Modifier.width(8.dp)); Ic("bellx", 13.dp, dim) }
                if (r.mu) { Spacer(Modifier.width(8.dp)); Box(Modifier.size(10.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(cyan, Color(0xFF3A6DF0))))) }
                else if (new) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.height(22.dp).widthIn(min = 22.dp).clip(RoundedCornerShape(11.dp)).background(Brush.horizontalGradient(listOf(cyan, Color(0xFF3A6DF0)))).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                        Text(if (r.n > 99) "99+" else r.n.toString(), style = Ui.sans(12.sp, 700, Color(0xFF04101E)))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF13202F)))
        }
    }
}

@Composable
fun BoxScope.SettingsPanel(m: AppModel) {
    // owner chose idea 5 "glass" (2026-12-08): my profile on top (tap = Edit profile), quick switches, then every setting in groups
    AnimatedVisibility(m.settingsOpen, Modifier.fillMaxSize(), enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
        androidx.activity.compose.BackHandler(m.settingsOpen && !m.blockedOpen && !m.admin.open) { m.settingsOpen = false }
        val bg = Color(0xFF06101D)
        Box(Modifier.fillMaxSize().background(bg).background(Brush.radialGradient(listOf(Color(0xFF173566), Color.Transparent), center = androidx.compose.ui.geometry.Offset(1400f, 0f), radius = 1400f)).eatTouches()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).navigationBarsPadding()) {
                CollapsePage(T("Settings"), { m.settingsOpen = false }, Modifier.weight(1f)) { SettingsBody(m) }
            }
        }
    }
    if (m.blockedOpen) BlockedModal(m)
}

@Composable
private fun SettingsBody(m: AppModel) {
    val acc = Color(0xFF28D3FF); val soft = Color(0xFF8AA0B8)
    val me = m.meState.value; val p = remember(me) { m.mePerson() }
    LedFrame {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(Color(0xFF0B1626)).tap { m.previewMe() }.padding(16.dp)) {   // the card: my profile as others see it; the pencil: edit (owner, 2026-12-09)
            if (p != null) Avatar(p, 68.dp) else Box(Modifier.size(68.dp).clip(CircleShape).background(Color(0xFF162740)), contentAlignment = Alignment.Center) { Ic("user", 30.dp, soft) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val name = (me?.get("name") as? String) ?: m.sessionName; val age = (me?.get("age") as? Number)?.toInt()
                    Text(name + if (age != null) ", $age" else "", style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 20.sp, color = Ui.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                    if (!isFounder(m.uid)) NameTick({ m.tickInfo = it }, m.uid, me?.get("vf") == true, name, 18.dp)
                    if (p != null && p.country.isNotEmpty()) { Spacer(Modifier.width(6.dp)); Flag(p.country, 14.dp) }
                    if (isFounder(m.uid)) NameTick({ m.tickInfo = it }, m.uid, me?.get("vf") == true, name, 18.dp)
                }
                val city = me?.get("city") as? String ?: ""; val country = me?.get("country") as? String ?: ""
                Text(if (city.isNotEmpty()) city + (if (country.isNotEmpty()) ", $country" else "") else T("Your profile"), style = Ui.sans(13.sp, 400, soft), modifier = Modifier.padding(top = 3.dp))
                val bio = me?.get("bio") as? String ?: ""
                if (bio.isNotEmpty()) Text("\u201C$bio\u201D", style = Ui.sans(13.sp, 400, Color(0xFFB5C6D8)).copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            }
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF162740)).tap { m.openProfile(false) }, contentAlignment = Alignment.Center) { Ic("pen", 18.dp, acc) }
        }
    }
    Spacer(Modifier.height(16.dp))
    val f = remember(m.filtersOpen) { m.store?.filters?.copy() ?: Filters() }   // (read again when the filters window closes)
    if (m.admin.isMe) SGroup(T("Administrator")) { SRow("shield", T("Admin panel"), sub = T("Reports, warnings, closed accounts")) { m.admin.openPage() } }
    SGroup(T("Account")) {
        val vf = me?.get("vf") == true
        SRow("vcheck", T("Verified profile"), sub = if (vf) T("You have the blue tick") else if (me?.get("vr") != null) T("In review: you changed your photos") else T("Get the blue tick with one quick selfie"), right = if (vf) ({ VTick(20.dp) }) else null) { m.openVerify() }
        SRow("mail", T("Email"), value = m.sessionEmail, chevron = false)
        if (m.usesPassword()) SRow("key", T("Change password"), sub = T("We email you a link to set a new one")) { m.changePassword() }
        else SRow("google", T("Signed in with Google"), chevron = false, tint = Color.Unspecified)
        SRow("out", T("Log out")) { m.logout() }
    }
    SGroup(T("Meeting people")) {
        SRow("users", T("Interested in"), right = { SSeg(listOf("f" to T("Women"), "m" to T("Men"), "all" to T("All##people")), m.pref) { m.choosePref(it) } })
        SRow("sliders", T("Age range"), value = "${f.ageMin}\u2013${f.ageMax}") { m.filtersOpen = true }
        SRow("globe", T("Countries"), value = when (f.mode) { "only" -> T("Only {n}", "n" to f.countries.size); "except" -> T("All but {n}", "n" to f.countries.size); else -> T("All##countries") }) { m.filtersOpen = true }
    }
    SGroup(T("Privacy"), note = T("If you turn these off, you also won't see them for other people.")) {
        SRow("eye", T("Online status"), right = { SSwitch(m.showOnline) }) { m.setting("online", !m.showOnline) }
        SRow("ticks", T("Read receipts"), right = { SSwitch(m.receipts) }) { m.setting("receipts", !m.receipts) }
        val nb = remember(m.blockedOpen) { m.store?.blocked?.size ?: 0 }
        SRow("ban", T("Blocked people"), value = if (nb > 0) nb.toString() else T("None")) { m.openBlocked() }
    }
    SGroup(T("Notifications"), note = if (m.pushText) T("Message text is shown only between two people who both turned it on. Otherwise: “Name sent you a message”.") else T("Notifications only say who wrote to you, never what they wrote.")) {
        val pOn = m.push && m.pushAllowed
        SRow("bell", T("Notifications"), sub = if (m.push && !m.pushAllowed) T("Turned off in your phone's settings") else T("Even when Flyntro is closed"), right = { SSwitch(pOn) }) { m.setting("push", !pOn) }
        SRow("eye", T("Show message text"), sub = T("Only when you both turn it on"), right = { SSwitch(m.pushText) }) { m.setting("pushtext", !m.pushText) }
        SRow("chat", T("In-app alerts"), sub = T("While Flyntro is open"), right = { SSwitch(m.alerts) }) { m.setting("alerts", !m.alerts) }
        SRow("vib", T("Vibrate"), right = { SSwitch(m.vibrate) }) { m.setting("vibrate", !m.vibrate) }
    }
    SGroup(T("Display")) {
        SRow("clock", T("Clock"), right = { SSeg(listOf("12" to T("{n}h##clock", "n" to 12), "24" to T("{n}h##clock", "n" to 24)), if (m.clock24) "24" else "12") { m.chooseClock24(it == "24") } })
        SRow("ruler", T("Distance"), right = { SSeg(listOf("mi" to T("mi##unit"), "km" to T("km##unit")), if (m.km) "km" else "mi") { m.setting("km", it == "km") } })
        SRow("map", T("City names on the map"), right = { SSwitch(m.cities) }) { m.setting("cities", !m.cities) }
        SRow("globe", T("Language"), value = I18n.NAMES.firstOrNull { it.first == I18n.lang }?.second ?: "English") { m.langOpen = true }
    }
    SGroup(T("Help and info")) {
        SRow("help", T("Help and contact")) { m.act.openUrl("mailto:mendurb@gmail.com?subject=Flyntro%20help") }
        SRow("flag", T("Community rules")) { m.act.openUrl(AppModel.SITE + "terms#rules") }
        SRow("star", T("Rate Flyntro on Google Play")) { m.act.openUrl("https://play.google.com/store/apps/details?id=com.flyntro.app") }
        SRow("share", T("Invite friends")) { m.share() }
        SRow("bug", T("Report a problem or send feedback")) { m.openFeedback() }
        SRow("doc", T("Terms of Service")) { m.act.openUrl(AppModel.SITE + "terms") }
        SRow("shield", T("Privacy Policy")) { m.act.openUrl(AppModel.SITE + "privacy") }
    }
    SGroup(null) { SRow("trash", T("Delete account"), chevron = false, danger = true) { m.confirmDelete = true } }
    MadeIn(com.flyntro.app.BuildConfig.VERSION_NAME)
}

/** my profile card's frame: like an LED strip, two lights run around it (owner, 2026-12-08) */
@Composable
internal fun LedFrame(content: @Composable BoxScope.() -> Unit) {
    val acc = Color(0xFF28D3FF); val dim = Color(0xFF1B2A44); val blue = Color(0xFF3A6DF0)
    val spin by rememberInfiniteTransition(label = "led").animateFloat(0f, 360f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "ledA")
    val led = remember { Brush.sweepGradient(listOf(dim, dim, blue, acc, Color.White, acc, dim, dim, blue, acc, Color.White, acc, dim)) }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(dim).drawBehind {
        rotate(spin) { drawCircle(led, radius = kotlin.math.hypot(size.width, size.height), center = center) }
    }.padding(2.dp), content = content)
}

/** bottom of Settings: "Made with (heart) in Kosovo" and the version under it, smaller */
@Composable
internal fun MadeIn(version: String) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        val mi = T("Made with {heart} in Kosovo").split("{heart}")
        Text(mi[0], style = Ui.sans(14.sp, 500, Color(0xFF8AA0B8)))
        Ic("heart", 15.dp, Color(0xFFFF4D6D))
        Text(mi.getOrElse(1) { "" }, style = Ui.sans(14.sp, 500, Color(0xFF8AA0B8)))
    }
    Text(T("Flyntro for Android {v}", "v" to version), style = Ui.sans(11.sp, 400, Color(0xFF4D6683)), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp))
}

@Composable
internal fun SGroup(title: String?, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) Text(title, style = Ui.sans(13.sp, 600, Color(0xFF8AA0B8)), modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x08FFFFFF)).border(1.dp, Color(0x10FFFFFF), RoundedCornerShape(18.dp)), content = content)
    if (note != null) Text(note, style = Ui.sans(12.sp, 400, Color(0xFF6F86A0)), modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp))
    Spacer(Modifier.height(18.dp))
}

@Composable
internal fun SRow(icon: String, label: String, sub: String? = null, value: String? = null, chevron: Boolean = true, danger: Boolean = false, tint: Color? = null,
                 right: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val col = if (danger) Color(0xFFFF8A8A) else Color(0xFFE8F1FB)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).then(if (onClick != null) Modifier.tap(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(icon, 18.dp, tint ?: if (danger) col else Color(0xFF28D3FF))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = Ui.sans(15.sp, 400, col))
            if (sub != null) Text(sub, style = Ui.sans(12.sp, 400, Color(0xFF6F86A0)), modifier = Modifier.padding(top = 2.dp))
        }
        if (right != null) { Spacer(Modifier.width(8.dp)); right() }
        else {
            if (value != null) { Spacer(Modifier.width(8.dp)); Text(value, style = Ui.sans(14.sp, 400, Color(0xFF8AA0B8)), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)) }
            if (chevron && onClick != null) { Spacer(Modifier.width(6.dp)); Ic("chev", 16.dp, Color(0xFF4D6683)) }
        }
    }
}

@Composable
internal fun SSwitch(on: Boolean) {
    Box(Modifier.size(44.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(if (on) Brush.horizontalGradient(listOf(Color(0xFF28D3FF), Color(0xFF3A6DF0))) else Brush.horizontalGradient(listOf(Color(0xFF24364D), Color(0xFF24364D)))).padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(if (on) Color.White else Color(0xFF9FB3C9)))
    }
}

@Composable
internal fun SSeg(opts: List<Pair<String, String>>, cur: String, onPick: (String) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF0B1626)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        opts.forEach { (v, l) ->
            val on = v == cur
            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Color(0xFFE8F1FB) else Color.Transparent).tap { onPick(v) }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(l, style = Ui.sans(12.sp, 600, if (on) Color(0xFF06101D) else Color(0xFF8AA0B8)))
            }
        }
    }
}

@Composable
fun BlockedModal(m: AppModel) {
    androidx.activity.compose.BackHandler { m.blockedOpen = false }
    Modal({ m.blockedOpen = false }) {
        Text(T("Blocked people"), style = Ui.grotesk(17.sp))
        Text(T("People you blocked are never met again. Unblock someone to let FLY connect you two again."), style = Ui.sans(12.5.sp, 400, Ui.soft).copy(lineHeight = 19.sp))
        if (m.blockedList.isEmpty()) Text(if ((m.store?.blocked?.size ?: 0) == 0) T("You have not blocked anyone.") else T("Loading\u2026"), style = Ui.sans(13.sp, 400, Ui.muted), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(14.dp))
        m.blockedList.toList().forEach { p ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x0FFFFFFF)).padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(p, 40.dp); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = Ui.sans(14.sp, 700), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (p.city.isNotEmpty()) Text(p.city + if (p.country.isNotEmpty()) ", ${I18n.cName(p.country)}" else "", style = Ui.sans(11.sp, 400, Ui.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x0CFFFFFF)).border(1.dp, Ui.line, RoundedCornerShape(10.dp)).tap { m.unblock(p) }.padding(horizontal = 12.dp, vertical = 7.dp)) { Text(T("Unblock"), style = Ui.sans(13.sp, 600)) }
            }
        }
        Btn(T("Close"), Modifier.fillMaxWidth()) { m.blockedOpen = false }
    }
}

@Composable
fun PLabel(t: String) = Text(I18n.up(t), style = Ui.sans(11.sp, 400, Ui.muted, 1.sp))

@Composable
fun FiltersModal(m: AppModel) {
    val s = m.store ?: return
    var draft by remember { mutableStateOf(s.filters.copy()) }
    var ver by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    Modal({ m.filtersOpen = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(T("Who do you want to meet?"), style = Ui.grotesk(17.sp))
            H4(T("Age"))
            Text("${draft.ageMin} – " + if (draft.ageMax >= 99) "99+" else "${draft.ageMax}", style = Ui.grotesk(22.sp, 700, Color.White), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            key(ver) {
                RangeSlider(draft.ageMin.toFloat()..draft.ageMax.toFloat(), { r -> draft = draft.copy().also { it.ageMin = r.start.roundToInt(); it.ageMax = r.endInclusive.roundToInt() } }, valueRange = 18f..99f, steps = 80,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Ui.acc, inactiveTrackColor = Color(0x1CFFFFFF), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
            }
            H4(T("Countries"))
            Toggle3(listOf(Triple("all", T("All countries"), null), Triple("only", T("Only these"), null), Triple("except", T("All except"), null)), draft.mode, { Color(0x2254E1FF) to Ui.acc }, 12.sp, 10.dp) { mode -> draft = draft.copy().also { it.mode = mode } }
            if (draft.mode != "all") {
                Field(q, { q = it }, T("Search countries"), radius = 10.dp, pad = 9.dp)
                Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    I18n.sortedCountries().filter { q.isBlank() || (it + " " + I18n.cName(it)).lowercase().contains(q.trim().lowercase()) }.forEach { n ->
                        val on = draft.countries.contains(n)
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, Ui.line, RoundedCornerShape(12.dp))
                            .tap { draft = draft.copy().also { if (on) it.countries.remove(n) else it.countries.add(n) } }.padding(horizontal = 11.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(16.dp).clip(RoundedCornerShape(3.dp)).background(if (on) Ui.acc else Color.White), contentAlignment = Alignment.Center) { if (on) Ic("check", 12.dp, Color(0xFF03111B)) }
                            Spacer(Modifier.width(10.dp)); Flag(n, 12.dp); Spacer(Modifier.width(10.dp))
                            Text(I18n.cName(n), style = Ui.sans(14.sp, 400), maxLines = 1)
                        }
                    }
                }
            }
            Text(err, style = Ui.sans(12.5.sp, 400, Ui.err), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(T("Reset"), Modifier.weight(1f)) { draft = Filters(); q = ""; err = ""; ver++ }
                Btn(T("Save"), Modifier.weight(1f), primary = true) {
                    if (draft.mode != "all" && draft.countries.isEmpty()) { err = T("Pick at least one country, or choose \"All countries\"."); return@Btn }
                    m.saveFilters(draft); m.filtersOpen = false
                }
            }
        }
    }
}

@Composable fun H4(t: String) = Text(I18n.up(t), style = Ui.sans(11.sp, 700, Ui.muted, 1.6.sp), modifier = Modifier.padding(top = 8.dp))

@Composable
fun ReportModal(m: AppModel) {
    val p = m.active ?: run { m.reportOpen = false; return }
    var reason by remember { mutableStateOf("") }
    Modal({ m.reportOpen = false }) {
        Text(T("Report and block {name}", "name" to p.name), style = Ui.grotesk(17.sp))
        Text(T("The person will be blocked: you won't meet them again and the chat is deleted. Why are you reporting?"), style = Ui.sans(12.5.sp, 400, Ui.soft).copy(lineHeight = 19.sp))
        for ((k, t) in listOf("spam" to T("Spam or fake profile"), "inappropriate" to T("Inappropriate or sexual content"), "harassment" to T("Harassment or hate"), "underage" to T("Seems under 18"), "other" to T("Something else"))) {
            val on = reason == k
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Color(0x18FF8A8A) else Color.Transparent).border(1.dp, if (on) Color(0xFFFF8A8A) else Ui.line, RoundedCornerShape(12.dp)).tap { reason = k }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(16.dp).clip(CircleShape).border(2.dp, if (on) Color(0xFFFF6B6B) else Color(0xFF767676), CircleShape).padding(3.dp)) { if (on) Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFFFF6B6B))) }
                Spacer(Modifier.width(10.dp)); Text(t, style = Ui.sans(14.sp, 400))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            Btn(T("Cancel"), Modifier.weight(1f)) { m.reportOpen = false }
            Btn(T("Report & block"), Modifier.weight(1f), danger = true, enabled = reason.isNotEmpty()) { m.reportAndBlock(reason) }
        }
    }
}

/** full-screen photos of a person (tap the photo or the name in the chat header): tap left/right or swipe */
@Composable
fun Gallery(m: AppModel) {
    // profile as others see it = idea 8 "Big name" (owner, 2026-12-10): the photo fills the page, the name in big letters on top,
    // details on thin lines; a tap makes the photo grow to full screen, a swipe shows the next one, "1 of 4" says there are more
    val p = m.gallery ?: return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val list = remember(p, p.pics) { p.pics.mapIndexedNotNull { i, v -> if (v > 0) i to v else null } }
    var idx by remember(p) { mutableStateOf(0) }
    var big by remember(p) { mutableStateOf(false) }
    val mine = p.uid == m.uid
    val inChat = p.real && !mine && m.active === p && m.chatOpen
    val zone by produceState("", p.id) { value = if (p.lat != 0.0 || p.lng != 0.0) Tz.zoneOf(ctx, p.lat, p.lng) else "" }
    var now by remember { mutableLongStateOf(com.flyntro.app.gl.Clock.now()) }
    LaunchedEffect(p.id) { while (true) { kotlinx.coroutines.delay(15_000); now = com.flyntro.app.gl.Clock.now() } }
    val step = { d: Int -> if (list.size > 1) idx = (idx + d + list.size) % list.size }
    androidx.activity.compose.BackHandler { if (big) big = false else m.gallery = null }
    Box(Modifier.fillMaxSize().background(Color(0xFF020710)).eatTouches()) {
        Box(Modifier.fillMaxSize().pointerInput(list) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (kotlin.math.abs(dx) > 60f) step(if (dx < 0) 1 else -1) }) { _, d -> dx += d }
        }.pointerInput(list) {
            detectTapGestures { o -> val w = size.width; when { list.size > 1 && o.x < w * 0.16f -> step(-1); list.size > 1 && o.x > w * 0.84f -> step(1); list.isNotEmpty() -> big = true } }
        }) {
            if (list.isEmpty()) Box(Modifier.align(Alignment.Center).padding(bottom = 160.dp).size(220.dp)) { Avatar(p, 220.dp) }
            else { val (slot, ver) = list[idx.coerceIn(0, list.size - 1)]; PicImage(p.uid, slot, ver, Modifier.fillMaxSize(), ContentScale.Crop) }
        }
        val longInfo = p.about.let { a -> listOf(a.from.isNotEmpty() && a.from != p.country, a.work.isNotEmpty(), a.langs.isNotEmpty(), a.here.isNotEmpty(), a.ints.isNotEmpty(), a.talk.isNotEmpty()).count { it } >= 2 }
        Box(Modifier.fillMaxSize().background(if (longInfo) Brush.verticalGradient(0f to Color(0xB0020710), 0.26f to Color(0x00020710), 0.34f to Color(0x00020710), 0.56f to Color(0xD9020710), 0.78f to Color(0xFF020710))
            else Brush.verticalGradient(0f to Color(0xB0020710), 0.30f to Color(0x00020710), 0.46f to Color(0x00020710), 0.72f to Color(0xE6020710), 0.88f to Color(0xFF020710))))
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
            Row(Modifier.fillMaxWidth().height(58.dp).padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f)); RoundX("x") { m.gallery = null }
            }
            val n = p.name.trim(); val fs = (330f / (n.length.coerceAtLeast(1) * 0.66f)).coerceIn(38f, 76f)
            Text(I18n.upName(n, p.country), modifier = Modifier.padding(horizontal = 18.dp),
                style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = fs.sp, lineHeight = (fs * 0.92f).sp, letterSpacing = (-2).sp, color = Color(0xFFF4F8FC)))
            // under the name: small labels over the values, so "30" reads as the age (owner chose idea 6, 2026-12-12; no online status here)
            Row(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                listOf(T("AGE") to (if (p.age > 0) p.age.toString() else ""), T("LOCATED IN") to I18n.cName(p.country)).filter { it.second.isNotEmpty() }.forEach { (l, v) ->
                    Column {
                        Text(l, style = Ui.sans(10.sp, 600, Color(0xFF8AA3BF)).copy(letterSpacing = 2.sp))
                        Text(v, maxLines = 1, modifier = Modifier.padding(top = 3.dp), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 22.sp, lineHeight = 25.sp, color = Color(0xFFF4F8FC),
                            shadow = androidx.compose.ui.graphics.Shadow(Color(0xAA000000), Offset(0f, 1f), 10f)))
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.46f).wrapContentHeight(Alignment.Bottom, unbounded = false).verticalScroll(rememberScrollState(), reverseScrolling = false).navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 20.dp)) {
            // bottom left: the blue tick + "Verified" (owner, 2026-12-11); bottom right: "1 of 4"
            val fo = isFounder(p.uid)
            if (p.vf || fo || list.size > 1) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (p.vf || fo) Row(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0xCC0B1626)).border(1.dp, if (fo) Color(0x77E0A21B) else Color(0x551D9BF0), RoundedCornerShape(99.dp))
                    .tap { m.tickInfo = (if (fo) "f" else "v") to p.name }.height(28.dp).padding(start = 6.dp, end = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (fo) GTick(16.dp) else VTick(16.dp); Spacer(Modifier.width(6.dp)); Text(if (fo) T("Founder") else T("Verified"), style = Ui.sans(12.sp, 600, Color(0xFFE8F1FB)))
                }
                Spacer(Modifier.weight(1f))
                if (list.size > 1) Row(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0xCC0B1626)).border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(99.dp)).height(28.dp).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ic("camera", 14.dp, Color(0xFF5FE3FF)); Spacer(Modifier.width(6.dp)); Text("${idx + 1} of ${list.size}", style = Ui.sans(12.sp, 600, Color(0xFFE8F1FB)))
                }
            }
            if (p.bio.isNotEmpty()) Text(p.bio, style = Ui.sans(14.sp, 400, Color(0xFFDCEAF8)).copy(lineHeight = 20.sp), modifier = Modifier.padding(bottom = 10.dp))
            val line = @Composable { label: String, value: @Composable RowScope.() -> Unit -> GalLine(label, value) }
            val vs = Ui.sans(14.sp, 600, Color(0xFFEEF4FB))
            line(T("CITY")) { Text(p.city, style = vs, maxLines = 1, overflow = TextOverflow.Ellipsis); if (Geo.flagUrl(p.country) != null) { Spacer(Modifier.width(8.dp)); Flag(p.country, 15.dp) } }
            if (zone.isNotEmpty()) runCatching { Tz.localTime(zone, now, m.clock24).substringAfter(' ') }.getOrNull()?.let { t -> line(T("LOCAL TIME")) { Text(t, style = vs) } }
            if (!mine) m.myPlace?.let { me ->
                val km = com.flyntro.app.gl.ll2v(me.lat, me.lng, 1.0).let { a -> val b = com.flyntro.app.gl.ll2v(p.lat, p.lng, 1.0); kotlin.math.acos((a.x * b.x + a.y * b.y + a.z * b.z).coerceIn(-1.0, 1.0)) * 6371.0 }
                line(T("DISTANCE")) { Text(distText(m.km, km), style = vs) }
            }
            // more about them (owner, 2026-12-12; the web galLines the same)
            val ab = p.about
            val txt = @Composable { t: String -> Text(t, style = vs, textAlign = TextAlign.End, modifier = Modifier.weight(1f, false).padding(start = 16.dp)) }
            if (ab.from.isNotEmpty() && ab.from != p.country) line(T("FROM")) { txt(I18n.cName(ab.from)); if (Geo.flagUrl(ab.from) != null) { Spacer(Modifier.width(8.dp)); Flag(ab.from, 15.dp) } }
            if (ab.work.isNotEmpty()) line(T("WORK")) { txt(ab.work) }
            if (ab.langs.isNotEmpty()) line(T("SPEAKS")) { txt(com.flyntro.app.data.About.byKey(com.flyntro.app.data.About.LANGS, ab.langs).joinToString(" · ") { it.n }) }
            if (ab.here.isNotEmpty()) line(T("HERE TO")) { txt(com.flyntro.app.data.About.byKey(com.flyntro.app.data.About.HERE, ab.here).joinToString(" · ") { it.n }) }
            if (ab.ints.isNotEmpty()) line(T("INTERESTS")) { GalChips(com.flyntro.app.data.About.byKey(com.flyntro.app.data.About.INTS, ab.ints).map { it.e + " " + it.n }) }
            if (ab.talk.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x2EFFFFFF)))
                Text(T("LIKES TO TALK ABOUT"), style = Ui.sans(11.sp, 600, Color(0xFF8AA3BF)).copy(letterSpacing = 2.sp), modifier = Modifier.padding(top = 10.dp))
                Text(ab.talk, style = Ui.sans(14.sp, 500, Color(0xFFDCEAF8)), modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
            }
            if (inChat) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val fr = m.isFriend; val sh = RoundedCornerShape(99.dp)
                Row(Modifier.weight(1f).height(50.dp).clip(sh).then(if (fr) Modifier.background(Color(0x14FFFFFF)).border(1.dp, Color(0x2EFFFFFF), sh) else Modifier.background(Brush.horizontalGradient(listOf(Color(0xFF3FD8FF), Color(0xFF3A6DFF)))))
                    .tap { if (fr) m.chatMenu = AppModel.ChatMenu(p, "unf") else m.addFriend() }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    val c = if (fr) Color(0xFFEEF4FB) else Color(0xFF04121F)
                    Ic(if (fr) "ucheck" else "uplus", 18.dp, c); Spacer(Modifier.width(8.dp)); Text(if (fr) T("Friends") else when (m.frSt) { "sent" -> T("Request sent"); "got" -> T("Accept request"); else -> T("Add friend") }, style = Ui.sans(15.sp, 700, c))
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(50.dp).clip(CircleShape).background(Color(0x1FFF4D5A)).border(1.dp, Color(0x55FF4D5A), CircleShape).tap { m.gallery = null; m.reportOpen = true }, contentAlignment = Alignment.Center) { Ic("flag", 18.dp, Color(0xFFFF6B75)) }
            }
        }
        // full screen: the photo grows out of the page; swipe = next, tap left/right = previous/next, tap in the middle = back
        AnimatedVisibility(big && list.isNotEmpty(), Modifier.fillMaxSize(), enter = fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.86f), exit = fadeOut(tween(180)) + scaleOut(tween(200), targetScale = 0.9f)) {
            Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(list) {
                var dx = 0f
                detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (kotlin.math.abs(dx) > 60f) step(if (dx < 0) 1 else -1) }) { _, d -> dx += d }
            }.pointerInput(list) {
                detectTapGestures { o -> val w = size.width; when { list.size > 1 && o.x < w * 0.25f -> step(-1); list.size > 1 && o.x > w * 0.75f -> step(1); else -> big = false } }
            }) {
                if (list.isNotEmpty()) { val (slot, ver) = list[idx.coerceIn(0, list.size - 1)]; PicImage(p.uid, slot, ver, Modifier.fillMaxSize(), ContentScale.Fit) }
                Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(top = 10.dp, end = 12.dp)) {
                    if (list.size > 1) Text("${idx + 1} of ${list.size}", modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(99.dp)).background(Color(0xCC0B1626)).border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(99.dp)).padding(horizontal = 14.dp, vertical = 7.dp), style = Ui.sans(13.sp, 600, Color.White))
                    Box(Modifier.align(Alignment.CenterEnd)) { RoundX("x") { big = false } }
                }
                if (list.size > 1) Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    list.indices.forEach { i -> Box(Modifier.size(7.dp).clip(CircleShape).background(if (i == idx) Color.White else Color(0x55FFFFFF))) }
                }
            }
        }
    }
}

/** press and hold a chat: Delete chat / Unfriend, then a short confirmation */
/** press and hold a chat: a sheet from below (owner chose idea 1, 2026-12-08) with the person on top and the options; drag down to close */
@Composable
fun BoxScope.ChatMenuModal(m: AppModel) {
    val open = m.chatMenu != null
    var last by remember { mutableStateOf<AppModel.ChatMenu?>(null) }
    if (m.chatMenu != null) last = m.chatMenu
    val sw = rememberSwipeDown(open) { m.chatMenu = null }
    if (open) androidx.activity.compose.BackHandler { m.chatMenu = null }
    AnimatedVisibility(open, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { m.chatMenu = null } })
    }
    AnimatedVisibility(open, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val cm = last ?: return@AnimatedVisibility; val p = cm.p
        val after = if (m.chatGone(p)) "" else " " + T("{name} will see that you left the chat and can no longer write to you. FLY won't connect you two again for 24 hours.", "name" to p.name)
        val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).swipeDownGrip(sw).clip(shape).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), shape).eatTouches().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 14.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(p, 46.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(when (cm.step) { "" -> p.name; "del" -> if (p.real) T("Leave this chat?") else T("Delete this chat?"); else -> T("Unfriend {name}?", "name" to p.name) },
                        style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 16.sp, color = Ui.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = when {
                        cm.step.isEmpty() -> if (p.city.isNotEmpty()) p.city + (if (p.country.isNotEmpty()) ", " + I18n.cName(p.country) else "") else ""
                        !p.real -> T("The chat with {name} will be deleted.", "name" to p.name)
                        cm.step == "del" -> T("The chat with {name} will be deleted for you.", "name" to p.name) + after
                        else -> T("{name} will be removed from your friends and you leave the chat.", "name" to p.name) + after
                    }
                    if (sub.isNotEmpty()) Text(sub, style = Ui.sans(12.5.sp, 400, Color(0xFF8AA0B8)).copy(lineHeight = 17.sp), modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.height(12.dp)); Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x0CFFFFFF)))
            if (cm.step.isEmpty()) {
                val r = cm.r; val fr = m.isFriendOf(p); val gone = m.chatGone(p); val s = m.store
                val opts = ArrayList<Triple<String, String, String>>()   // icon, label, action
                opts.add(Triple("user", T("View profile"), "view"))
                opts.add(Triple("tack", if (r?.pin == true) T("Unpin") else T("Pin to top"), "pin"))
                opts.add(if (r?.new == true) Triple("check", T("Mark as read"), "read") else Triple("chat", T("Mark as unread"), "unread"))
                if (p.real) opts.add(if (s?.muted?.contains(p.id) == true) Triple("bell", T("Turn on alerts"), "mute") else Triple("bellx", T("Mute alerts"), "mute"))
                if (!fr && !gone) opts.add(Triple("plus", T("Add friend"), "friend"))
                opts.add(Triple("flag", T("Report and block"), "report"))
                opts.add(Triple("trash", T("Delete chat"), "del"))
                if (fr) opts.add(Triple("userx", T("Unfriend"), "unf"))   // only people added with "Add friend"
                opts.forEachIndexed { i, (ic, label, a) ->
                    val danger = a == "report" || a == "del" || a == "unf"; val col = if (danger) Color(0xFFFF8A8A) else Ui.text
                    Row(Modifier.fillMaxWidth().tap { if (a == "del" || a == "unf") m.chatMenu = AppModel.ChatMenu(p, a, r) else m.chatMenuOpt(a) }.padding(horizontal = 4.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Ic(ic, 19.dp, if (danger) col else Color(0xFF28D3FF)); Spacer(Modifier.width(13.dp))
                        Text(label, style = Ui.sans(15.sp, 500, col))
                    }
                    if (i < opts.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x0AFFFFFF)))
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
                Btn(T("No"), Modifier.weight(1f)) { m.chatMenu = null }
                Btn(T("Yes"), Modifier.weight(1f), danger = true) { m.chatMenuDo() }
            }
        }
    }
}

@Composable
fun SnapSend(m: AppModel) {
    val d = m.snapDraft ?: return
    androidx.activity.compose.BackHandler { m.snapDraft = null }
    Box(Modifier.fillMaxSize().background(Color(0xD9020710)).eatTouches().padding(20.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF0A1A2C)).border(1.dp, Ui.line, RoundedCornerShape(18.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(T("Send a photo"), style = Ui.grotesk(17.sp))
            androidx.compose.foundation.Image(d.preview.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 300.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black), contentScale = ContentScale.Fit)
            Text(T("They can open it once. Choose how long it stays on their screen; after that it is deleted from our server."), style = Ui.sans(12.5.sp, 400, Ui.soft).copy(lineHeight = 18.sp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (s in com.flyntro.app.data.Photos.SNAP_SECS) {
                    val on = m.snapSecs == s
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Color(0xFF4C9CFF) else Color(0x0AFFFFFF)).border(1.dp, if (on) Color(0xFF4C9CFF) else Ui.line, RoundedCornerShape(10.dp)).tap { m.snapSecs = s }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text("$s s", style = Ui.sans(14.sp, 700, if (on) Color(0xFF06111E) else Color(0xFFDCEFFF)))
                    }
                }
            }
            if (m.snapErr.isNotEmpty()) Text(m.snapErr, style = Ui.sans(12.sp, 400, Ui.err))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(T("Cancel"), Modifier.weight(1f)) { m.snapDraft = null }
                Btn(if (m.snapBusy) T("Sending…") else T("Send"), Modifier.weight(1f), "send", primary = true, enabled = !m.snapBusy) { m.sendSnap() }
            }
        }
    }
}

/** chat photos are still locked: a small sheet from below with the count of both people as dots (owner chose idea 5, 2026-12-08) */
@Composable
fun BoxScope.LockSheet(m: AppModel) {
    val sw = rememberSwipeDown(m.lockOpen) { m.lockOpen = false }
    if (m.lockOpen) androidx.activity.compose.BackHandler { m.lockOpen = false }
    AnimatedVisibility(m.lockOpen, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { m.lockOpen = false } })
    }
    AnimatedVisibility(m.lockOpen, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val acc = Color(0xFF28D3FF); val need = com.flyntro.app.data.Photos.SNAP_NEED
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).swipeDownGrip(sw).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).eatTouches().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D)))
            Spacer(Modifier.height(14.dp))
            Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))), contentAlignment = Alignment.Center) { Ic("camera", 26.dp, acc) }
            Spacer(Modifier.height(10.dp))
            Text(T("Photos are locked for now"), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text))
            Spacer(Modifier.height(4.dp))
            Text(T("Get to know each other first: photos unlock after {n} messages from each of you.", "n" to need), style = Ui.sans(13.sp, 400, Color(0xFF8AA0B8)).copy(lineHeight = 18.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            @Composable fun row(name: String, n: Int) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x0AFFFFFF)))
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = Ui.sans(13.5.sp, 400, Ui.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { for (i in 0 until need) Box(Modifier.size(9.dp).clip(CircleShape).background(if (i < n) acc else Color(0xFF24364D))) }
                }
            }
            row(T("You"), minOf(m.snapMine, need)); row(m.active?.name ?: T("Them"), minOf(m.snapTheirs, need))
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(acc, Color(0xFF3A6DF0)))).tap { m.lockOpen = false }, contentAlignment = Alignment.Center) {
                Text(T("GOT IT"), style = Ui.sans(14.sp, 700, Color(0xFF04121F)).copy(letterSpacing = 1.sp))
            }
        }
    }
}

/** FLY without the blue tick (owner, 2026-12-11): from the 5th flight a reminder (at 10 the FLY pill itself becomes VERIFY TO FLY) */
@Composable
fun BoxScope.FlightSheet(m: AppModel) {
    val sw = rememberSwipeDown(m.flySheet) { m.flySheet = false }
    if (m.flySheet) androidx.activity.compose.BackHandler { m.flySheet = false }
    AnimatedVisibility(m.flySheet, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { m.flySheet = false } })
    }
    AnimatedVisibility(m.flySheet, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val acc = Color(0xFF28D3FF); val free = m.FLIGHTS_FREE; val n = minOf(m.flightsN ?: 0, free); val left = free - n
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).swipeDownGrip(sw).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).eatTouches().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D)))
            Spacer(Modifier.height(14.dp))
            VTick(46.dp)
            Spacer(Modifier.height(10.dp))
            Text(if (left == 1) T("1 flight left") else T("{n} flights left", "n" to left), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text), textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(T("You have to verify your profile after {n} flights to keep finding people. It takes one quick selfie.", "n" to free),
                style = Ui.sans(13.sp, 400, Color(0xFF8AA0B8)).copy(lineHeight = 18.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x0AFFFFFF)))
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(T("Flights"), style = Ui.sans(13.5.sp, 400, Ui.text), modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { for (i in 0 until free) Box(Modifier.size(9.dp).clip(CircleShape).background(if (i < n) Color(0xFFFFB648) else Color(0xFF24364D))) }
            }
            Text(T("For safety, verification is required."), style = Ui.sans(13.sp, 600, Color(0xFFE8F1FB)), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(acc, Color(0xFF3A6DF0)))).tap { m.flySheetVerify() }, contentAlignment = Alignment.Center) {
                Text(T("VERIFY MY PROFILE"), style = Ui.sans(14.sp, 700, Color(0xFF04121F)).copy(letterSpacing = 1.sp))
            }
            Text(T("Not now, fly"), style = Ui.sans(13.sp, 600, Color(0xFF8AA0B8)), modifier = Modifier.padding(top = 8.dp).tap { m.flySheetLater() }.padding(8.dp))
        }
    }
}

/** "Show message text" was turned on: a small sheet explains that it only works when the other person turned it on too (owner, 2026-12-11) */
@Composable
fun BoxScope.NotifSheet(m: AppModel) {
    val sw = rememberSwipeDown(m.nfSheet) { m.nfLater() }
    if (m.nfSheet) androidx.activity.compose.BackHandler { m.nfLater() }
    AnimatedVisibility(m.nfSheet, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { m.nfLater() } })
    }
    AnimatedVisibility(m.nfSheet, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val acc = Color(0xFF28D3FF); val grey = Color(0xFF8AA0B8)
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).swipeDownGrip(sw).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).eatTouches().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D)))
            Spacer(Modifier.height(14.dp))
            Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))), contentAlignment = Alignment.Center) { Ic("bell", 26.dp, acc) }
            Spacer(Modifier.height(10.dp))
            Text(T("Turn on notifications"), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text))
            Spacer(Modifier.height(6.dp))
            Text(T("So you know when someone writes to you, even when Flyntro is closed."), style = Ui.sans(13.sp, 400, grey).copy(lineHeight = 18.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(acc, Color(0xFF3A6DF0)))).tap { m.nfAllow() }, contentAlignment = Alignment.Center) {
                Text(T("ALLOW NOTIFICATIONS"), style = Ui.sans(14.sp, 700, Color(0xFF04121F)).copy(letterSpacing = 1.sp))
            }
            Text(T("Not now, fly"), style = Ui.sans(13.sp, 600, grey), modifier = Modifier.padding(top = 8.dp).tap { m.nfLater() }.padding(8.dp))
        }
    }
}

@Composable
fun BoxScope.PvSheet(m: AppModel) {
    val sw = rememberSwipeDown(m.pvSheet) { m.pvSheet = false }
    if (m.pvSheet) androidx.activity.compose.BackHandler { m.pvSheet = false }
    AnimatedVisibility(m.pvSheet, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { m.pvSheet = false } })
    }
    AnimatedVisibility(m.pvSheet, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val acc = Color(0xFF28D3FF); val grey = Color(0xFF8AA0B8)
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).swipeDownGrip(sw).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).eatTouches().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D)))
            Spacer(Modifier.height(14.dp))
            Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))), contentAlignment = Alignment.Center) { Ic("bell", 26.dp, acc) }
            Spacer(Modifier.height(10.dp))
            Text(T("Message text in notifications"), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text))
            Spacer(Modifier.height(6.dp))
            Text(T("Your notifications can now show what people write to you, without opening Flyntro."), style = Ui.sans(13.sp, 400, grey).copy(lineHeight = 18.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(T("It works only when the other person turned it on too."), style = Ui.sans(13.sp, 700, Ui.text).copy(lineHeight = 18.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(T("If they keep it off, you both just see “Name sent you a message”. Anyone can see notifications on a locked screen, so turn it off if others use your phone."), style = Ui.sans(13.sp, 400, grey).copy(lineHeight = 18.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(acc, Color(0xFF3A6DF0)))).tap { m.pvSheet = false }, contentAlignment = Alignment.Center) {
                Text(T("GOT IT"), style = Ui.sans(14.sp, 700, Color(0xFF04121F)).copy(letterSpacing = 1.sp))
            }
        }
    }
}

/** Settings > Display > Language (owner, 2026-12-16; the web the same): "Same as phone" (the phone's language when Flyntro has it,
 *  else English), then the 24 languages by their own names, with the name in the app language under it */
@Composable
fun BoxScope.LangSheet(m: AppModel) = LangSheet(m.langOpen, { m.langOpen = false }) { m.langPicked(it) }
@Composable
fun BoxScope.LangSheet(open: Boolean, close: () -> Unit, pick: (String) -> Unit) {
    val sw = rememberSwipeDown(open) { close() }
    if (open) androidx.activity.compose.BackHandler { close() }
    AnimatedVisibility(open, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { close() } })
    }
    // the sheet stops under the status bar; the list inside scrolls (24 languages do not fit on a phone; owner, 2026-12-22)
    AnimatedVisibility(open, Modifier.align(Alignment.BottomCenter).statusBarsPadding().padding(top = 40.dp), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val acc = Color(0xFF28D3FF); val cyan = Color(0xFF5FE3FF)
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).eatTouches().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            // the top part (handle, icon, title) stays in place and is the grip: drag it down to close
            Column(Modifier.fillMaxWidth().swipeDownGrip(sw).padding(top = 10.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D)))
            Spacer(Modifier.height(14.dp))
            Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))), contentAlignment = Alignment.Center) { Ic("globe", 26.dp, acc) }
            Spacer(Modifier.height(10.dp))
            Text(T("Language"), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text))
            }
            val cur = I18n.picked
            val phone = I18n.phoneLang()
            @Composable fun LRow(code: String, name: String, sub: String?) {
                val on = code == cur
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x0DFFFFFF)))
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).tap { pick(code) }.padding(horizontal = 4.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {   // takes all the room, so the tick sits at the right edge
                    Text(name, style = Ui.sans(15.sp, 600, if (on) cyan else Ui.text))
                    if (sub != null) Text(sub, style = Ui.sans(12.5.sp, 500, Color(0xFF7F93A8)), modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (on) Ic("check", 18.dp, cyan)
                }
            }
            // opens with the chosen language in view
            val at = I18n.NAMES.indexOfFirst { it.first == cur } + 1
            val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), rememberLazyListState((at - 3).coerceAtLeast(0)), contentPadding = PaddingValues(bottom = nav + 12.dp)) {
                item { LRow("", T("Same as phone"), I18n.NAMES.firstOrNull { it.first == phone }?.second ?: "English") }
                items(I18n.NAMES, key = { it.first }) { (code, name) ->
                    val loc = java.util.Locale.forLanguageTag(code).getDisplayName(I18n.locale).replaceFirstChar { it.titlecase(I18n.locale) }   // ("Chinese (Traditional)", "Portuguese (Brazil)")
                    LRow(code, name, if (code != I18n.lang && !loc.equals(name, true)) loc else null)
                }
            }
        }
    }
}

/** "Report a problem or send feedback" (Settings): choose Problem / Feedback / Other, write, send to the Flyntro team (owner, 2026-12-11) */
@Composable
fun BoxScope.FeedbackSheet(m: AppModel) {
    val sw = rememberSwipeDown(m.fbOpen) { m.fbOpen = false }
    if (m.fbOpen) androidx.activity.compose.BackHandler { m.fbOpen = false }
    AnimatedVisibility(m.fbOpen, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { m.fbOpen = false } })
    }
    AnimatedVisibility(m.fbOpen, Modifier.align(Alignment.BottomCenter).imePadding(), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val acc = Color(0xFF28D3FF); val grey = Color(0xFF8AA0B8); val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).clip(shape).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), shape).eatTouches().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().swipeDownGrip(sw).padding(top = 10.dp, bottom = 14.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D)))
            }
            Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))), contentAlignment = Alignment.Center) { Ic("bug", 26.dp, acc) }
            Spacer(Modifier.height(10.dp))
            Text(T("Report a problem or send feedback"), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text), textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(T("Only the Flyntro team reads it. Thank you for helping!"), style = Ui.sans(13.sp, 400, grey), textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple("bug", "bug", T("Problem")), Triple("idea", "star", T("Feedback")), Triple("other", "chat", T("Other"))).forEach { (k, ic, label) ->
                    val on = m.fbKind == k; val sh = RoundedCornerShape(14.dp)
                    Column(Modifier.weight(1f).clip(sh).background(if (on) Color(0x1F28D3FF) else Color(0x08FFFFFF)).border(1.dp, if (on) Color(0xFF5FE3FF) else Color(0x1AFFFFFF), sh)
                        .tap { m.fbKind = k }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Ic(ic, 20.dp, if (on) Ui.text else Color(0xFFC5D3E2))
                        Spacer(Modifier.height(4.dp))
                        Text(label, style = Ui.sans(12.5.sp, 600, if (on) Ui.text else Color(0xFFC5D3E2)))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            val hint = when (m.fbKind) { "bug" -> T("What went wrong? What did you tap, and what happened?"); "idea" -> T("What would make Flyntro better for you?"); "other" -> T("Write to the Flyntro team…"); else -> T("First choose what it is about") }
            val fs = RoundedCornerShape(14.dp)
            BasicTextField(m.fbText, { m.fbText = it.take(1000) }, Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 180.dp).clip(fs).background(Color(0x08FFFFFF)).border(1.dp, Color(0x1AFFFFFF), fs).padding(horizontal = 12.dp, vertical = 10.dp),
                textStyle = Ui.sans(14.sp, 400, Ui.text), cursorBrush = androidx.compose.ui.graphics.SolidColor(acc),
                decorationBox = { inner -> Box { if (m.fbText.isEmpty()) Text(hint, style = Ui.sans(14.sp, 400, Color(0xFF6D8299))); inner() } })
            Text("${m.fbText.length} / 1000", style = Ui.sans(11.sp, 400, Color(0xFF6D8299)), modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.End)
            Spacer(Modifier.height(12.dp))
            val ok = m.fbKind.isNotEmpty() && m.fbText.trim().length >= 3 && !m.fbBusy
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(acc, Color(0xFF3A6DF0)))).graphicsLayer { alpha = if (ok) 1f else 0.45f }
                .tap { if (ok) m.sendFeedback() }, contentAlignment = Alignment.Center) {
                Text(if (m.fbBusy) T("SENDING…") else T("SEND"), style = Ui.sans(14.sp, 700, Color(0xFF04121F)).copy(letterSpacing = 1.sp))
            }
        }
    }
}

/** a chat photo sent to me, shown for its seconds (screenshots are blocked while it is open: FLAG_SECURE, see MainActivity.secure) */
@Composable
fun SnapViewer(m: AppModel) {
    val s = m.snapShow ?: return
    androidx.activity.compose.BackHandler { m.closeSnap() }
    var left by remember(s) { mutableStateOf(s.secs * 1000L) }
    LaunchedEffect(s) {
        val t0 = System.currentTimeMillis()
        while (true) { left = s.secs * 1000L - (System.currentTimeMillis() - t0); if (left <= 0) break; kotlinx.coroutines.delay(50) }
        m.closeSnap()
    }
    Box(Modifier.fillMaxSize().background(Color.Black).eatTouches()) {
        androidx.compose.foundation.Image(s.bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0x30FFFFFF))) { Box(Modifier.fillMaxWidth((left.coerceAtLeast(0) / (s.secs * 1000f)).coerceIn(0f, 1f)).fillMaxHeight().background(Color.White)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${((left + 999) / 1000).coerceAtLeast(0)} s", style = Ui.sans(13.sp, 600, Color(0xFFDCEFFF)), modifier = Modifier.weight(1f))
                RoundX("x") { m.closeSnap() }
            }
        }
    }
}

/** a circle around the Chats button of the bottom capsule, radius p × the farthest screen corner */
private class RevealShape(val p: Float, val navBottom: Int) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val dockW = minOf(with(density) { 420.dp.toPx() }, size.width * .94f)
        val cx = (size.width - dockW) / 2 + with(density) { 41.dp.toPx() }
        val cy = size.height - navBottom - with(density) { 44.dp.toPx() }
        val far = kotlin.math.hypot(maxOf(cx, size.width - cx), maxOf(cy, size.height - cy))
        val r = p * far
        return androidx.compose.ui.graphics.Outline.Generic(androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r)) })
    }
}

/** a new email/password account: 1 hour to confirm the email (owner, 2026-12-11). GOT IT opens after 10 seconds, so it is read first. */
@Composable
fun BoxScope.GraceSheet(m: AppModel) {
    if (m.graceSheet) androidx.activity.compose.BackHandler { }   // (not closed by back: it is read first)
    AnimatedVisibility(m.graceSheet, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).eatTouches())
    }
    AnimatedVisibility(m.graceSheet, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val acc = Color(0xFF28D3FF); val soft = Color(0xFFC5D3E2)
        var n by remember { mutableIntStateOf(10) }
        var now by remember { mutableLongStateOf(com.flyntro.app.gl.Clock.now()) }
        LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); if (n > 0) n--; now = com.flyntro.app.gl.Clock.now() } }
        val mins = maxOf(1L, (m.graceEnd - now + 59_999L) / 60_000L)
        val left = if (mins >= 60) T("1 hour") else if (mins == 1L) T("1 minute") else T("{n} minutes", "n" to mins)
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).eatTouches().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 22.dp)) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) { Ic("mail", 26.dp, acc) }
            Spacer(Modifier.height(10.dp))
            Text(T("Confirm your email within 1 hour"), Modifier.fillMaxWidth(), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text), textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(T("We sent a link to {email}. You can use Flyntro right now: just open the link in that email within the next hour.", "email" to m.sessionEmail), Modifier.fillMaxWidth(), style = Ui.sans(13.sp, 400, Color(0xFF8AA0B8)).copy(lineHeight = 18.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            @Composable fun line(ic: String, t: androidx.compose.ui.text.AnnotatedString) {
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.padding(top = 1.dp)) { Ic(ic, 18.dp, acc) }
                    Text(t, style = Ui.sans(13.sp, 400, soft).copy(lineHeight = 18.sp))
                }
            }
            fun b(bold: String, rest: String) = androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight(700), color = Ui.text)); append(bold); pop(); append(rest)
            }
            line("shield", b(T("Why?") + " ", T("It keeps Flyntro free of fake accounts and spam: every person you meet here has a real email.")))
            line("key", b("", T("With a confirmed email you can reset your password if you ever forget it.")))
            line("clock", Tb("Time left: {t}. After that Flyntro locks until you confirm. Nothing is lost: your profile and chats stay.", "t", left, androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight(700), color = Ui.text)))
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(top = 1.dp)) { Ic("help", 18.dp, acc) }
                Column {
                    Text(T("No email? Check your spam folder, or send it again."), style = Ui.sans(13.sp, 400, soft).copy(lineHeight = 18.sp))
                    Text(T("Send it again"), Modifier.padding(top = 4.dp).tap { m.graceResend() }, style = Ui.sans(13.sp, 700, acc))
                }
            }
            if (m.graceMsg.isNotEmpty()) Text(m.graceMsg, Modifier.fillMaxWidth().padding(top = 6.dp), style = Ui.sans(13.sp, 400, if (m.graceMsgOk) Color(0xFF9FE6B0) else Color(0xFFFFB3B3)), textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            val on = n <= 0
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(acc, Color(0xFF3A6DF0)))).alpha(if (on) 1f else 0.45f)
                .then(if (on) Modifier.tap { m.graceSheet = false } else Modifier), contentAlignment = Alignment.Center) {
                Text(if (on) T("GOT IT") else T("GOT IT") + " ($n)", style = Ui.sans(14.sp, 700, Color(0xFF04121F)).copy(letterSpacing = 1.sp))
            }
        }
    }
}

/** one line of the profile as others see it: LABEL on the left, the value at the right edge (like the web); a long value wraps onto more lines */
@Composable internal fun GalLine(label: String, value: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x2EFFFFFF)))
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Ui.sans(11.sp, 600, Color(0xFF8AA3BF)).copy(letterSpacing = 2.sp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { value() }
    }
}

/** chips at the right edge: on one line while they fit, else more lines (each line pushed to the right) */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun RowScope.GalChips(items: List<String>) {
    FlowRow(Modifier.weight(1f, false).padding(start = 16.dp), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        items.forEach { t -> Text(t, style = Ui.sans(12.5.sp, 400, Color(0xFFEEF4FB)), maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0x14FFFFFF)).border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(99.dp)).padding(horizontal = 9.dp, vertical = 4.dp)) }
    }
}
