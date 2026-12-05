package com.flyntro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser

/** The web app's line icons (24x24, stroke 2, round caps). Circles are written as two arcs. */
object Icons {
    class El(val d: String, val fill: Color? = null, val filled: Boolean = false)
    private fun c(cx: Double, cy: Double, r: Double) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"
    val map: Map<String, List<El>> = mapOf(
        "clock" to listOf(El(c(12.0, 12.0, 10.0)), El("M12 6v6l4 2")),
        "gear" to listOf(El(c(12.0, 12.0, 3.0)), El("M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 0 1-4 0v-.1a1.7 1.7 0 0 0-1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 0 1 0-4h.1a1.7 1.7 0 0 0 1.5-1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3h0a1.7 1.7 0 0 0 1-1.5V3a2 2 0 0 1 4 0v.1a1.7 1.7 0 0 0 1 1.5h0a1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8v0a1.7 1.7 0 0 0 1.5 1H21a2 2 0 0 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z")),
        "plane" to listOf(El("M21 16v-2l-8-5V3.5a1.5 1.5 0 0 0-3 0V9l-8 5v2l8-2.5V19l-2 1.5V22l3.5-1 3.5 1v-1.5L13 19v-5.5z", filled = true)),
        "lock" to listOf(El("M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2zM8 11V7a4 4 0 0 1 8 0v4")),
        "camera" to listOf(El("M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"), El(c(12.0, 13.0, 4.0))),
        "sliders" to listOf(El("M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6")),
        "flag" to listOf(El("M4 22V4"), El("M4 4h13l-2.5 4.5L17 13H4")),
        "trash" to listOf(El("M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6M10 11v6M14 11v6")),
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
        "back" to listOf(El("M19 12H5M12 19l-7-7 7-7")),
        "send" to listOf(El("M22 2 11 13M22 2l-7 20-4-9-9-4z")),
        "plus" to listOf(El("M12 5v14M5 12h14")),
        "check" to listOf(El("M20 6 9 17l-5-5")),
        "search" to listOf(El(c(11.0, 11.0, 7.0)), El("m21 21-4.3-4.3")),
        "waves" to listOf(El("M2 10c2-2 4-2 6 0s4 2 6 0 4-2 6 0M2 16c2-2 4-2 6 0s4 2 6 0 4-2 6 0")),
        "land" to listOf(El("M2 22h20"), El("M3.8 9.6 5.6 9l3 3.3 4.4-1.2-3-6.5 2.4-.7 5.6 5.9 4-1.1a1.6 1.6 0 1 1 .8 3.1L5.4 16.4 2 11z", filled = true)),
        "takeoff" to listOf(El("M2 22h20"), El("M2.5 17.5 21 12.6a1.6 1.6 0 1 0-.8-3.1l-4.4 1.2-6-5.4-2.3.6 3.4 6.3-4.3 1.1-2.9-2.2-1.7.4 1.6 3.9z", filled = true)),
    )
    private val parsed = HashMap<String, android.graphics.Path>()
    fun path(d: String): android.graphics.Path = parsed.getOrPut(d) { PathParser.createPathFromPathData(d) }
}

@Composable
fun Ic(name: String, size: Dp = 18.dp, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    val els = remember(name) { (Icons.map[name] ?: emptyList()).map { Triple(Icons.path(it.d).asComposePath(), it.fill, it.filled) } }
    val col = if (color == Color.Unspecified) Ui.text else color
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            for ((p, fill, filled) in els) {
                if (filled) drawPath(p, fill ?: col, style = Fill)
                else drawPath(p, col, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
