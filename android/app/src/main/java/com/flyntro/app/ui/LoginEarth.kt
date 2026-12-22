package com.flyntro.app.ui

import android.graphics.Paint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import com.flyntro.app.data.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** country code -> centre (lat, lng), the same table as GEO_CENTERS in index.html */
private const val GEO_CENTERS = "AF33.8,66;AL41.1,20.1;DZ28.2,2.6;AS-14.3,-170.7;AD42.5,1.6;AO-12.3,17.6;AI18.2,-63.1;AR-35.2,-65.2;AM40.3,44.9;AW12.5,-70;AU-25.6,134.4;AT47.6,14.1;AZ40.3,47.7;BS26.4,-77.3;BH26,50.5;BD23.9,90.2;BB13.2,-59.6;BY53.5,28;BE50.6,4.6;BZ17.2,-88.7;BJ9.6,2.3;BM32.3,-64.8;BT27.4,90.4;BO-16.7,-64.7;BA44.2,17.8;BW-22.2,23.8;BR-10.8,-53.1;BN4.5,114.6;BG42.8,25.2;BF12.3,-1.8;BI-3.4,29.9;KH12.7,104.9;CM5.7,12.7;CA57.9,-102.4;CF6.6,20.5;TD15.3,18.6;CL-35.7,-71.3;CN36.6,103.8;CO3.9,-73.1;KM-12.2,44.4;CG-0.8,15.2;CD-2.9,23.6;CR10,-84.2;CI7.6,-5.6;HR45.2,16.4;CU21.6,-78.9;CW12.2,-69;CY34.9,33;CZ49.7,15.3;DK56.2,9.4;DJ11.7,42.6;DM15.4,-61.4;DO18.9,-70.5;EC-1.4,-78.4;EG26.5,29.9;SV13.7,-88.9;GQ1.6,10.5;ER15.4,38.8;EE58.7,25.8;SZ-26.6,31.5;ET8.6,39.6;FK-51.7,-60.1;FJ-16.6,179.3;FI64.5,26.3;FR46.6,2.5;GA-0.6,11.8;GM13.5,-15.4;GE42.2,43.5;DE51.1,10.4;GH8,-1.2;GR39.5,22.6;GL74.7,-41.4;GD12.1,-61.7;GU13.4,144.8;GT15.7,-90.4;GG49.5,-2.6;GN10.4,-10.9;GW12.1,-14.9;GY4.8,-59;HT18.9,-72.7;HN14.8,-86.6;HK22.4,114.1;HU47.2,19.4;IS65,-18.6;IN22.9,79.6;ID-0.2,114;IR32.6,54.3;IQ33,43.7;IE53.2,-8.1;IM54.2,-4.5;IL31.5,35;IT43.5,12.1;JM18.2,-77.3;JP36.7,138;JE49.2,-2.1;JO31.2,36.8;KZ48.2,67.3;KE0.6,37.8;KI-2.8,-171.7;XK42.6,20.9;KW29.3,47.6;KG41.5,74.5;LA18.5,103.7;LV56.9,24.9;LB33.9,35.9;LS-29.6,28.2;LR6.5,-9.3;LY27,18;LI47.1,9.5;LT55.3,23.9;LU49.8,6.1;MG-19.4,46.7;MW-13.2,34.3;MY3.6,114.7;MV4.2,73.5;ML17.3,-3.5;MT35.9,14.4;MR20.3,-10.3;MU-20.3,57.6;MX23.9,-102.5;FM7.4,151.6;MD47.2,28.5;MC43.8,7.4;MN46.8,103.1;ME42.8,19.2;MS16.7,-62.2;MA29.8,-8.5;MZ-17.3,35.5;MM21.2,96.5;NA-22.1,17.2;NR-0.5,166.9;NP28.2,83.9;NL52.3,5.6;NC-21.3,165.5;NZ-44,170.5;NI12.8,-85;NE17.4,9.4;NG9.6,8.1;NU-19,-169.9;KP40.2,127.2;MK41.6,21.7;NO64.2,13.9;OM20.6,56.1;PK30,69.3;PW7.5,134.6;PS31.9,35.2;PA8.5,-80.1;PG-6.6,144.2;PY-23.2,-58.4;PE-9.2,-74.4;PH16,121.4;PL52.1,19.4;PT39.7,-8;PR18.2,-66.5;QA25.3,51.2;RO45.9,25;RU61,77.7;RW-2,29.9;SH-7.9,-14.4;LC13.9,-61;WS-13.9,-171.8;SM43.9,12.5;SA24.1,44.5;SN14.4,-14.5;RS44.2,20.8;SC-4.7,55.5;SL8.6,-11.8;SG1.4,103.8;SX18.1,-63.1;SK48.7,19.5;SI46.1,14.8;SB-8,159.2;SO4.8,45.7;ZA-29,25.2;KR36.5,127.9;SS7.3,30.2;ES40.4,-3.6;LK7.6,80.7;SD16,29.9;SR4.1,-55.9;SE62.8,16.7;CH46.8,8.2;SY35,38.5;TW23.8,121;TJ38.5,71;TZ-6.3,34.8;TH15.1,101;TL-8.8,125.9;TG8.5,1;TO-21.2,-175.2;TT10.4,-61.3;TN34.1,9.5;TR39,35.4;TM39.1,59.4;UG1.3,32.4;UA49.2,31.3;AE23.9,54.3;GB53.9,-2.5;US39.5,-99.1;UY-32.8,-56;UZ41.8,63.1;VU-15.2,166.8;VE7.1,-66.2;VN16.7,106.3;EH24.2,-12.2;YE15.9,47.5;ZM-13.5,27.8;ZW-19,29.9;AX60.2,20;AG17.1,-61.8;VG18.4,-64.6;CV16,-24;KY19.3,-81.3;CK-21.2,-159.8;FO62,-6.9;GF4,-53;PF-17.6,-149.4;GI36.1,-5.4;GP16.2,-61.6;MO22.2,113.5;MH7.1,171.2;MQ14.6,-61;YT-12.8,45.2;MP15.2,145.7;RE-21.1,55.5;BL17.9,-62.8;KN17.3,-62.7;MF18.1,-63.1;PM46.9,-56.3;VC13.2,-61.2;ST0.3,6.7;TK-9.2,-171.8;TC21.7,-71.8;TV-8.5,179.2;VA41.9,12.5;VI18.3,-64.9;WF-13.3,-176.2"

private fun center(cc: String): Pair<Double, Double>? =
    Regex("(?:^|;)" + Regex.escape(cc) + "(-?[\\d.]+),(-?[\\d.]+)").find(GEO_CENTERS)?.let { it.groupValues[1].toDouble() to it.groupValues[2].toDouble() }

private class EarthLines(val seg: FloatArray, val lit: FloatArray)

/**
 * Login background (same as the web): the Earth at night with country borders, turning very slowly (a full turn in 5 minutes).
 * It starts over the person's own country, found from the Cloudflare trace of this connection (remembered on the phone);
 * Europe when there is no internet. Lines: asset earth_lines.bin (= icons/earth-lines.bin on the web).
 * [formTop] = where the form starts (px), the Earth gets darker behind it.
 */
@Composable
fun LoginEarth(formTop: Float, modifier: Modifier = Modifier, animate: Boolean = true) = LoginEarth({ formTop }, modifier, animate)
@Composable
fun LoginEarth(formTop: () -> Float, modifier: Modifier = Modifier, animate: Boolean = true) {
    val ctx = LocalContext.current
    val move = remember(animate) { animate && try { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f } catch (e: Exception) { true } }   // ("Remove animations" in the phone's settings: the Earth stands still)
    var data by remember { mutableStateOf<EarthLines?>(null) }
    var start by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(Unit) {
        val prefs = ctx.getSharedPreferences("flyntro", android.content.Context.MODE_PRIVATE)
        val saved = prefs.getString("geo_cc", "") ?: ""
        val lines = async(Dispatchers.IO) {
            try {
                val b = ctx.assets.open("earth_lines.bin").use { it.readBytes() }
                val s = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(); val a = ShortArray(s.remaining()); s.get(a)
                val ns = a[0].toInt(); val nl = a[1].toInt(); val D = PI / 180
                fun put(o: FloatArray, i: Int, lo: Double, la: Double) { o[i] = (cos(la * D) * sin(lo * D)).toFloat(); o[i + 1] = sin(la * D).toFloat(); o[i + 2] = (cos(la * D) * cos(lo * D)).toFloat() }
                val seg = FloatArray(ns * 6); for (i in 0 until ns) { val k = 2 + i * 4; put(seg, i * 6, a[k] / 100.0, a[k + 1] / 100.0); put(seg, i * 6 + 3, a[k + 2] / 100.0, a[k + 3] / 100.0) }
                val lit = FloatArray(nl * 3); for (i in 0 until nl) { val k = 2 + ns * 4 + i * 2; put(lit, i * 3, a[k] / 100.0, a[k + 1] / 100.0) }
                EarthLines(seg, lit)
            } catch (e: Exception) { null }
        }
        // a country saved earlier shows at once (the trace only refreshes it for next time)
        center(saved)?.let { start = it }
        val trace = async {
            withTimeoutOrNull(2500) {
                try { Regex("loc=([A-Z]{2})").find(withContext(Dispatchers.IO) { Net.get("https://cloudflare.com/cdn-cgi/trace", 2500) })?.groupValues?.get(1) } catch (e: Exception) { null }
            }?.also { if (center(it) != null) prefs.edit().putString("geo_cc", it).apply() }
        }
        data = lines.await()
        if (start == null) start = trace.await()?.let { center(it) } ?: (50.0 to 15.0)
    }
    val fade = animateFloatAsState(if (start != null && data != null) 1f else 0f, tween(1200), label = "earth")
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(start, data) {
        if (start == null || data == null || !move) return@LaunchedEffect
        val t0 = withFrameNanos { it }
        while (true) { withFrameNanos { n -> t.floatValue = (n - t0) / 1e9f }; delay(20) }   // (about 30 pictures a second: it turns very slowly)
    }
    val top0 by rememberUpdatedState(formTop)
    // the turn, the fade and the place of the form are only read while drawing; everything that depends on the size is made once (2026-12-22)
    Spacer(modifier.graphicsLayer { alpha = fade.value }.drawWithCache {
        val W = size.width; val H = size.height
        val r = java.util.Random(7); val stars = Array(5) { ArrayList<Offset>() }
        repeat(90) { val x = r.nextFloat(); val y = r.nextFloat(); stars[(r.nextFloat() * 5).toInt().coerceAtMost(4)].add(Offset(x * W, y * H * .34f)) }
        val line = Paint().apply { color = 0xFF7FD8FF.toInt(); alpha = 102; strokeWidth = 1.6f; isAntiAlias = true }
        val dot = Paint().apply { color = 0xFFFFD27A.toInt(); strokeWidth = 2.6f; strokeCap = Paint.Cap.SQUARE }
        val R = max(W * 1.25f, 440f * density); val cx = W / 2; val top = min(H * .3f, 250f * density); val cy = top + R
        val glow = Brush.radialGradient(0.906f to Color(0x5028D3FF), 0.94f to Color(0x302A7FD0), 1f to Color(0x0028D3FF), center = Offset(cx, cy), radius = R * 1.07f)
        val sea = Brush.radialGradient(listOf(Color(0xFF123C6A), Color(0xFF081A30), Color(0xFF040B16)), center = Offset(cx, top + R * .6f), radius = R * 1.1f)
        val d = data; val at = start
        val buf = FloatArray((d?.seg?.size ?: 0) / 6 * 4)
        // the city lights in 10 brightness groups, each group drawn with one call (one call per light before: about 2,000 for every picture)
        val lit = Array(10) { FloatArray(((d?.lit?.size ?: 0) / 30 + 1) * 2) }; val cnt = IntArray(10)
        onDrawBehind {
            drawRect(Color(0xFF030810))
            stars.forEachIndexed { b, p -> drawPoints(p, PointMode.Points, Color.White.copy(alpha = .245f + b * .09f), 2.6f, StrokeCap.Round) }
            if (d == null || at == null) return@onDrawBehind
            val (lat0, lon0) = at
            val T = (max(-85.0, min(30.0, lat0 - 58)) * PI / 180); val cT = cos(T).toFloat(); val sT = sin(T).toFloat()
            val rot = ((-lon0 + t.floatValue * 1.2) * PI / 180); val cR = cos(rot).toFloat(); val sR = sin(rot).toFloat()
            drawCircle(glow, R * 1.07f, Offset(cx, cy)); drawCircle(sea, R, Offset(cx, cy))
            val nc = drawContext.canvas.nativeCanvas; val s = d.seg; var n = 0; var i = 0
            while (i < s.size) {
                val x = s[i]; val y = s[i + 1]; val z = s[i + 2]; val x1 = x * cR + z * sR; val z1 = -x * sR + z * cR
                val pz = y * sT + z1 * cT; val py = cy - (y * cT - z1 * sT) * R
                if (pz >= .02f && py <= H) {
                    val u = s[i + 3]; val v = s[i + 4]; val w = s[i + 5]; val u1 = u * cR + w * sR; val w1 = -u * sR + w * cR
                    if (v * sT + w1 * cT >= .02f) { buf[n] = cx + x1 * R; buf[n + 1] = py; buf[n + 2] = cx + u1 * R; buf[n + 3] = cy - (v * cT - w1 * sT) * R; n += 4 }
                }
                i += 6
            }
            nc.drawLines(buf, 0, n, line)
            val l = d.lit; i = 0; var k = 0; cnt.fill(0)
            while (i < l.size) {
                val x = l[i]; val y = l[i + 1]; val z = l[i + 2]; val x1 = x * cR + z * sR; val z1 = -x * sR + z * cR
                val py = cy - (y * cT - z1 * sT) * R
                if (y * sT + z1 * cT > .05f && py < H) { val b = (k * 7919) % 10; val c = cnt[b]; if (c + 2 <= lit[b].size) { lit[b][c] = cx + x1 * R + 1.3f; lit[b][c + 1] = py + 1.3f; cnt[b] = c + 2 } }
                i += 3; k++
            }
            for (b in 0 until 10) { dot.alpha = ((.2f + .05f * b) * 255).toInt(); nc.drawPoints(lit[b], 0, cnt[b], dot) }
            drawArc(Color(0xB36AD8FF), 194.4f, 151.2f, false, Offset(cx - R, cy - R), androidx.compose.ui.geometry.Size(R * 2, R * 2), style = Stroke(3f))
            // darker behind the form; follows the fields when the keyboard pushes them up
            val f = top0(); if (f > 0) { val y0 = max(0f, f - 70 * density); drawRect(Brush.verticalGradient(listOf(Color(0x00030810), Color(0xE0030810)), y0, f + 50 * density), Offset(0f, y0), androidx.compose.ui.geometry.Size(W, H - y0)) }
        }
    })
}
