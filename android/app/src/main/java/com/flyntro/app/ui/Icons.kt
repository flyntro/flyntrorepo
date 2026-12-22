package com.flyntro.app.ui

import android.graphics.Matrix
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser

/** The web app's line icons (24x24, stroke 2, round caps). Circles are written as two arcs. */
object Icons {
    class El(val d: String, val fill: Color? = null, val filled: Boolean = false)
    private fun c(cx: Double, cy: Double, r: Double) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"
    val map: Map<String, List<El>> = mapOf(
        "heart" to listOf(El("M12 21s-7.5-4.6-9.6-9.4C.9 8 3.1 4 6.9 4c2.2 0 3.9 1.2 5.1 3 1.2-1.8 2.9-3 5.1-3 3.8 0 6 4 4.5 7.6C19.5 16.4 12 21 12 21z", filled = true)),
        "pen" to listOf(El("M4 20h4L19 9l-4-4L4 16zM14 6l4 4")),
        // profile page idea 5 (2026-12-12)
        "cake" to listOf(El("M4 21h16v-8a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2z"), El("M4 16c2 1.5 4 1.5 5.3 0 1.4 1.5 4 1.5 5.4 0 1.3 1.5 3.3 1.5 5.3 0M12 11V7"), El("M12 7c-1-1-1-2.5 0-4 1 1.5 1 3 0 4z")),
        "lang" to listOf(El("M4 5h9M8.5 3v2M6 5c1 4 3.5 7 7 8.5M11 5c-1 4-4 7.5-7 8.5"), El("M13 21l4-9 4 9M14.5 18h5")),
        "spark" to listOf(El("M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z"), El("M19 17l.7 2 2 .7-2 .7-.7 2-.7-2-2-.7 2-.7z")),
        "compass" to listOf(El(c(12.0, 12.0, 9.0)), El("M15.5 8.5l-2 5-5 2 2-5z")),
        "work" to listOf(El("M3 9a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"), El("M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M3 12h18")),
        "gender" to listOf(El(c(10.0, 12.0, 4.5)), El("M13.2 8.8L19 3M15 3h4v4M10 16.5V22M7.5 19.5h5")),
        "hand" to listOf(El("M7 11V6a1.5 1.5 0 0 1 3 0v4M10 10V4.5a1.5 1.5 0 0 1 3 0V10M13 10V5.5a1.5 1.5 0 0 1 3 0V12M16 9.5a1.5 1.5 0 0 1 3 0V15a6 6 0 0 1-6 6h-1a6 6 0 0 1-5-2.7L4.3 14a1.5 1.5 0 0 1 2.5-1.7L7 13")),
        "home" to listOf(El("M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z")),
        "bulb" to listOf(El("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z")),
        "bellx" to listOf(El("M8.7 3A6 6 0 0 1 18 8c0 2.8.5 4.8 1.1 6.2M17 17H3s3-2 3-9c0-.5 0-1 .1-1.4M10 21h4M2 2l20 20")),
        "tack" to listOf(El("M12 17v5M9 3h6l-1 6 3 3v2H7v-2l3-3z")),
        "bell" to listOf(El("M6 8a6 6 0 1 1 12 0c0 7 3 9 3 9H3s3-2 3-9M10 21h4")),
        "eye" to listOf(El("M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z"), El(c(12.0, 12.0, 3.0))),
        "ban" to listOf(El(c(12.0, 12.0, 9.0)), El("M5.6 5.6l12.8 12.8")),
        "share" to listOf(El(c(18.0, 5.0, 3.0)), El(c(6.0, 12.0, 3.0)), El(c(18.0, 19.0, 3.0)), El("M8.6 13.5l6.8 4M15.4 6.5l-6.8 4")),
        "star" to listOf(El("M12 3l2.8 5.7 6.2.9-4.5 4.4 1 6.2L12 17.3 6.5 20.2l1-6.2L3 9.6l6.2-.9z")),
        "bug" to listOf(El("M8.5 9a3.5 3.5 0 0 1 7 0v6a3.5 3.5 0 0 1-7 0zM12 10v8.5M3.5 13h5M15.5 13h5M5 7.5l3.5 2.2M19 7.5l-3.5 2.2M5 19l3.5-2M19 19l-3.5-2M9.5 4.5l1.3 1.8M14.5 4.5l-1.3 1.8")),
        "help" to listOf(El(c(12.0, 12.0, 9.0)), El("M9.5 9a2.5 2.5 0 1 1 3.5 2.3c-.7.3-1 .9-1 1.7M12 17h.01")),
        "mail" to listOf(El("M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z"), El("M3 7l9 6 9-6")),
        "vcheck" to listOf(El("M12 2.5l2.3 1.7 2.9-.2.9 2.7 2.4 1.6-.9 2.7.9 2.7-2.4 1.6-.9 2.7-2.9-.2L12 21.5l-2.3-1.7-2.9.2-.9-2.7-2.4-1.6.9-2.7-.9-2.7 2.4-1.6.9-2.7 2.9.2z"), El("M8.6 12.2l2.4 2.4 4.4-4.6")),
        "key" to listOf(El(c(8.0, 15.0, 4.0)), El("M10.8 12.2L19 4M17 6l2 2M15 8l2 2")),
        "out" to listOf(El("M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9")),
        "map" to listOf(El("M9 4L3 6v14l6-2 6 2 6-2V4l-6 2-6-2zM9 4v14M15 6v14")),
        "text" to listOf(El("M3 7V5h11v2M8.5 5v14M6 19h5M13 12h8M17 12v7M15 19h4")),
        "ruler" to listOf(El("M3 17L17 3l4 4L7 21z"), El("M7 13l2 2M10 10l2 2M13 7l2 2")),
        "full" to listOf(El("M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5")),
        "vib" to listOf(El("M9 3h6a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"), El("M3 8v8M21 8v8")),
        "doc" to listOf(El("M14 3H6v18h12V7zM14 3v4h4M9 13h6M9 17h6")),
        "shield" to listOf(El("M12 3L4 6v6c0 5 3.5 8 8 9 4.5-1 8-4 8-9V6z")),
        "ticks" to listOf(El("M2 13l4 4 8-9M10 15l2 2 8-9")),
        "chev" to listOf(El("M9 6l6 6-6 6")),
        "clock" to listOf(El(c(12.0, 12.0, 10.0)), El("M12 6v6l4 2")),
        "gear" to listOf(El(c(12.0, 12.0, 3.0)), El("M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 0 1-4 0v-.1a1.7 1.7 0 0 0-1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 0 1 0-4h.1a1.7 1.7 0 0 0 1.5-1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3h0a1.7 1.7 0 0 0 1-1.5V3a2 2 0 0 1 4 0v.1a1.7 1.7 0 0 0 1 1.5h0a1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8v0a1.7 1.7 0 0 0 1.5 1H21a2 2 0 0 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z")),
        "plane" to listOf(El("M21 16v-2l-8-5V3.5a1.5 1.5 0 0 0-3 0V9l-8 5v2l8-2.5V19l-2 1.5V22l3.5-1 3.5 1v-1.5L13 19v-5.5z", filled = true)),
        "lock" to listOf(El("M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2zM8 11V7a4 4 0 0 1 8 0v4")),
        "camera" to listOf(El("M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"), El(c(12.0, 13.0, 4.0))),
        "sliders" to listOf(El("M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6")),
        "flag" to listOf(El("M4 22V4"), El("M4 4h13l-2.5 4.5L17 13H4")),
        "trash" to listOf(El("M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6M10 11v6M14 11v6")),
        "uplus" to listOf(El(c(9.0, 8.0, 4.0)), El("M2 21v-1a6 6 0 0 1 6-6h2a6 6 0 0 1 6 6v1"), El("M19 8v6M16 11h6")),
        "ucheck" to listOf(El(c(9.0, 8.0, 4.0)), El("M2 21v-1a6 6 0 0 1 6-6h2a6 6 0 0 1 6 6v1"), El("m16 11 2 2 4-4")),
        "userx" to listOf(El("M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"), El(c(9.0, 7.0, 4.0)), El("m17 8 5 5M22 8l-5 5")),
        "chat" to listOf(El("M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z")),
        "globe" to listOf(El(c(12.0, 12.0, 10.0)), El("M2 12h20M12 2a15 15 0 0 1 0 20M12 2a15 15 0 0 0 0 20")),
        "user" to listOf(El("M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"), El(c(12.0, 7.0, 4.0))),
        "google" to listOf(
            El("M21.6 12.2c0-.7-.1-1.4-.2-2H12v3.8h5.4a4.6 4.6 0 0 1-2 3v2.5h3.2c1.9-1.7 3-4.3 3-7.3z", Color(0xFF4285F4), true),
            El("M12 22c2.7 0 5-.9 6.6-2.4l-3.2-2.5c-.9.6-2 1-3.4 1-2.6 0-4.8-1.8-5.6-4.1H3.1v2.6A10 10 0 0 0 12 22z", Color(0xFF34A853), true),
            El("M6.4 14c-.2-.6-.3-1.3-.3-2s.1-1.4.3-2V7.4H3.1a10 10 0 0 0 0 9.2L6.4 14z", Color(0xFFFBBC05), true),
            El("M12 6c1.5 0 2.8.5 3.8 1.5l2.9-2.9A10 10 0 0 0 3.1 7.4L6.4 10C7.2 7.7 9.4 6 12 6z", Color(0xFFEA4335), true)),
        "users" to listOf(El("M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"), El(c(9.0, 7.0, 4.0)), El("M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75")),
        "pin" to listOf(El("M21 10c0 7-9 13-9 13S3 17 3 10a9 9 0 0 1 18 0z"), El(c(12.0, 10.0, 3.0))),
        "female" to listOf(El(c(12.0, 9.0, 5.0)), El("M12 14v8M9 19h6")),
        "male" to listOf(El(c(10.0, 14.0, 5.0)), El("M14 10l6-6M15 4h5v5")),
        "x" to listOf(El("M18 6 6 18M6 6l12 12")),
        "back" to listOf(El("M14.5 5.5L8 12l6.5 6.5")),   // chevron (owner, 2026-12-15)
        "reply" to listOf(El("M9 14 4 9l5-5"), El("M4 9h10.5a5.5 5.5 0 0 1 0 11H11")),
        "send" to listOf(El("M22 2 11 13M22 2l-7 20-4-9-9-4z")),
        "plus" to listOf(El("M12 5v14M5 12h14")),
        "check" to listOf(El("M20 6 9 17l-5-5")),
        "search" to listOf(El(c(11.0, 11.0, 7.0)), El("m21 21-4.3-4.3")),
        "waves" to listOf(El("M2 10c2-2 4-2 6 0s4 2 6 0 4-2 6 0M2 16c2-2 4-2 6 0s4 2 6 0 4-2 6 0")),
        "land" to listOf(El("M2 22h20"), El("M3.8 9.6 5.6 9l3 3.3 4.4-1.2-3-6.5 2.4-.7 5.6 5.9 4-1.1a1.6 1.6 0 1 1 .8 3.1L5.4 16.4 2 11z", filled = true)),
        "takeoff" to listOf(El("M2 22h20"), El("M2.5 17.5 21 12.6a1.6 1.6 0 1 0-.8-3.1l-4.4 1.2-6-5.4-2.3.6 3.4 6.3-4.3 1.1-2.9-2.2-1.7.4 1.6 3.9z", filled = true)),
    )
    private val parsed = HashMap<String, android.graphics.Path>(); private val sized = HashMap<String, HashMap<Float, Path>>()
    private fun path(d: String): android.graphics.Path = parsed.getOrPut(d) { PathParser.createPathFromPathData(d) }
    /** An outline in the size it is drawn (k times bigger), moved by dx, dy (in its own units), kept for the next one of the same size. Never draw an outline
     *  inside scale { }: Android 8.0 and 8.1 paint it as a picture in its own units and stretch that, so the icons were blurry there and the word FLYNTRO
     *  (14280 units wide, more than a picture may have) did not show at all (found on an Android 8 device, 2026-12-22). */
    fun sized(d: String, k: Float, dx: Float = 0f, dy: Float = 0f): Path = sized.getOrPut(d) { HashMap() }.let { m ->
        if (m.size > 12) m.clear()
        m.getOrPut(k) { android.graphics.Path(path(d)).apply { transform(Matrix().apply { setTranslate(dx, dy); postScale(k, k) }) }.asComposePath() }
    }
}

@Composable
fun Ic(name: String, size: Dp = 18.dp, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    if (name == "vcheck") { VTick(size, modifier); return }   // the blue tick everywhere (owner, 2026-12-11)
    val els = remember(name) { Icons.map[name] ?: emptyList() }
    val col = if (color == Color.Unspecified) Ui.text else color
    Spacer(modifier.size(size).drawWithCache {
        val k = this.size.width / 24f; val ps = els.map { Icons.sized(it.d, k) }; val line = Stroke(width = 2f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        onDrawBehind { for (i in els.indices) if (els[i].filled) drawPath(ps[i], els[i].fill ?: col) else drawPath(ps[i], col, style = line) }
    })
}
