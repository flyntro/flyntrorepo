package com.flyntro.app.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

/**
 * Pull to refresh on the Chats page (owner chose idea 15 with half of the Earth, 2026-12-15; same drawing as the web `ptrPaint`):
 * the jet stays still over the top of the Earth, its contrail comes out from behind the Earth, the Earth (land as dots) turns under it.
 * Pulling turns the Earth with the finger; let go past 64 dp = refresh, and it keeps turning until the refresh is done (no restart, no jump).
 * The box is never taller than the drawing, so the Earth always sits on the list (owner, 2026-12-15).
 */
class PullState { var pull by mutableFloatStateOf(0f); var busy by mutableStateOf(false); var rot by mutableFloatStateOf(0f) }

private const val MAX_DP = 64f

@Composable
fun rememberPullRefresh(onRefresh: suspend () -> Unit): Pair<PullState, NestedScrollConnection> {
    val st = remember { PullState() }; val scope = rememberCoroutineScope()
    val d = LocalDensity.current.density; val max = MAX_DP * d; val ctx = LocalContext.current
    val conn = remember(st) {
        object : NestedScrollConnection {
            fun move(dy: Float): Float { val n = (st.pull + dy * .5f).coerceIn(0f, max); val used = (n - st.pull) / .5f; st.rot += (n - st.pull) / d * .02f; st.pull = n; return used }
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (!st.busy && st.pull > 0f && available.y < 0f) Offset(0f, move(available.y)) else Offset.Zero
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (!st.busy && source == NestedScrollSource.UserInput && available.y > 0f) { move(available.y); Offset(0f, available.y) } else Offset.Zero
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (st.busy || st.pull <= 0f) return Velocity.Zero
                if (st.pull >= max - 0.5f) scope.launch { run(st, max, scope, onRefresh); }.also { Haptic.tick(ctx) } else scope.launch { to(st, 0f) }
                return available
            }
        }
    }
    return st to conn
}

private suspend fun to(st: PullState, v: Float) { animate(st.pull, v, animationSpec = tween(260)) { x, _ -> st.pull = x } }
private suspend fun run(st: PullState, max: Float, scope: CoroutineScope, onRefresh: suspend () -> Unit) {
    st.busy = true; to(st, max); val t0 = System.currentTimeMillis()
    try { onRefresh() } catch (_: Exception) {}
    val wait = 1300 - (System.currentTimeMillis() - t0); if (wait > 0) delay(wait)
    st.busy = false; to(st, 0f)
}

private val LAND: List<Pair<Float, Float>> = run {
    var sd = 7L; fun rnd(): Float { sd = (sd * 16807L) % 2147483647L; return sd / 2147483647f }
    val out = ArrayList<Pair<Float, Float>>()
    repeat(9) { val lo = rnd() * 6.283f; val la = (rnd() - .35f) * 1.6f; val n = 10 + rnd() * 16; var i = 0; while (i < n) { out.add(lo + (rnd() - .5f) * .9f to la + (rnd() - .5f) * .6f); i++ } }
    out
}
private val JET = listOf(7f to 0f, 3f to -1.1f, -1f to -6.5f, -2.6f to -6.5f, -.6f to -1.2f, -4.5f to -1.1f, -6.2f to -3.3f, -7.2f to -3.3f, -6.2f to 0f,
    -7.2f to 3.3f, -6.2f to 3.3f, -4.5f to 1.1f, -.6f to 1.2f, -2.6f to 6.5f, -1f to 6.5f, 3f to 1.1f)

@Composable
fun PullIndicator(st: PullState) {
    val d = LocalDensity.current
    if (st.busy) LaunchedEffect(Unit) { var last = 0L; while (true) { withFrameNanos { n -> if (last != 0L) st.rot += (n - last) / 1e9f * 1.1f; last = n } } }
    val h = with(d) { st.pull.toDp() }
    if (st.pull <= 0.5f) return
    Box(Modifier.fillMaxWidth().height(h).clipToBounds()) {   // (nothing may show outside the pulled gap: the Earth drew under the search box, owner 2026-12-15)
        val p = (st.pull / (MAX_DP * d.density)).coerceIn(0f, 1f); val rot = st.rot
        Canvas(Modifier.align(Alignment.BottomCenter).wrapContentHeight(Alignment.Bottom, unbounded = true).size(120.dp, 64.dp).clipToBounds().graphicsLayer { alpha = min(1f, p * 1.5f); val s = .55f + .45f * p; scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f) }) {
            var jetAt = Offset.Zero; var jetTurn = 0f
            scale(d.density, d.density, pivot = Offset.Zero) {
                val W = 120f; val H = 64f; val cx = W / 2; val R = 44f; val cy = H + 10; val tilt = .62f
                val RR = R + 12; val ja = (-PI / 2 + .22).toFloat(); val N = 46
                for (i in 0 until N) { val u = i / (N - 1f); val a = ja - 1.5f * (1 - u); val rr = R - 6 + (RR - R + 6) * u.pow(.7f)
                    drawCircle(Color.White.copy(alpha = .05f + .55f * u * u), .55f + .45f * u, Offset(cx + cos(a) * rr, cy + sin(a) * rr)) }
                drawCircle(Brush.radialGradient(listOf(Color(0xFF14335F), Color(0xFF071530)), Offset(cx, cy - R * .6f), R * 1.2f), R, Offset(cx, cy))
                for ((lo, la) in LAND) {
                    val l = lo + rot; val x = cos(la) * sin(l); val y0 = sin(la); val z0 = cos(la) * cos(l)
                    val y = y0 * cos(tilt) - z0 * sin(tilt); val z = y0 * sin(tilt) + z0 * cos(tilt); if (z <= 0f) continue
                    drawCircle(Color(0xFF5FE3FF).copy(alpha = .3f + .65f * z), 1.1f, Offset(cx + x * R, cy - y * R))
                }
                drawCircle(Color(0x995FE3FF), R, Offset(cx, cy), style = Stroke(1f))
                drawCircle(Brush.radialGradient(0f to Color(0x593A8BFF), R / (R + 9) to Color(0x593A8BFF), 1f to Color(0x003A8BFF), center = Offset(cx, cy), radius = R + 9), R + 9, Offset(cx, cy))
                val jx = cx + cos(ja) * RR; val jy = cy + sin(ja) * RR
                jetAt = Offset(jx * d.density, jy * d.density); jetTurn = Math.toDegrees((ja + PI / 2)).toFloat()
            }
            val k = .85f * d.density; val path = Path().apply { JET.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * k, y * k) else lineTo(x * k, y * k) }; close() }   // (an outline is never drawn inside scale { }, see Icons.sized)
            withTransform({ translate(jetAt.x, jetAt.y); rotate(jetTurn, Offset.Zero) }) { drawPath(path, Color.White) }
        }
    }
}
