package com.flyntro.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flyntro.app.AppModel
import com.flyntro.app.data.Poses
import kotlinx.coroutines.delay

/** the round blue tick of a verified profile (users/{uid}.vf) */
@Composable
fun VTick(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        drawCircle(Color(0xFF1D9BF0), radius = 11f * k, center = Offset(12f * k, 12f * k))
        val p = Path().apply { moveTo(7.2f * k, 12.4f * k); lineTo(10.3f * k, 15.5f * k); lineTo(16.9f * k, 8.8f * k) }
        drawPath(p, Color.White, style = Stroke(2.6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** a small drawing of a pose: a face, a yellow ring where the hand goes, and the hand (the same drawing as the web's poseSvg) */
@Composable
fun PoseArt(i: Int, size: Dp, modifier: Modifier = Modifier) {
    val pose = Poses.list.getOrElse(i) { Poses.list[0] }
    val fs = with(LocalDensity.current) { (size * (if (pose.emoji.length > 3) 0.15f else 0.19f)).toSp() }
    Box(modifier.size(size)) {
        Canvas(Modifier.matchParentSize()) {
            val k = this.size.width / 100f
            fun o(x: Float, y: Float) = Offset(x * k, y * k)
            drawRoundRect(Color(0xFF0D1D31), cornerRadius = CornerRadius(14f * k))
            drawPath(Path().apply { moveTo(18f * k, 100f * k); cubicTo(21f * k, 85f * k, 33f * k, 78f * k, 50f * k, 78f * k); cubicTo(67f * k, 78f * k, 79f * k, 85f * k, 82f * k, 100f * k); close() }, Color(0xFF173253))
            drawCircle(Color(0xFF21406A), 4.5f * k, o(26f, 53f)); drawCircle(Color(0xFF21406A), 4.5f * k, o(74f, 53f))
            drawOval(Color(0xFF21406A), o(27f, 24f), Size(46f * k, 54f * k))
            drawOval(Color(0x445FE3FF), o(27f, 24f), Size(46f * k, 54f * k), style = Stroke(1f * k))
            drawPath(Path().apply { moveTo(27f * k, 45f * k); cubicTo(27f * k, 28f * k, 36f * k, 20f * k, 50f * k, 20f * k); cubicTo(64f * k, 20f * k, 73f * k, 28f * k, 73f * k, 45f * k)
                cubicTo(67f * k, 37f * k, 60f * k, 34f * k, 50f * k, 34f * k); cubicTo(40f * k, 34f * k, 33f * k, 37f * k, 27f * k, 45f * k); close() }, Color(0xFF0F243D))
            drawCircle(Color(0xFFE8F1FB), 2.4f * k, o(41f, 50f)); drawCircle(Color(0xFFE8F1FB), 2.4f * k, o(59f, 50f))
            drawPath(Path().apply { moveTo(50f * k, 53f * k); lineTo(47.4f * k, 59.5f * k); lineTo(52.6f * k, 59.5f * k) }, Color(0xFF8FB2D6), style = Stroke(1.4f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(Path().apply { moveTo(43f * k, 66f * k); quadraticTo(50f * k, 71f * k, 57f * k, 66f * k) }, Color(0xFFE8F1FB), style = Stroke(1.8f * k, cap = StrokeCap.Round))
            drawCircle(Color(0xFFFFD166), 8f * k, o(pose.x, pose.y), style = Stroke(1.4f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * k, 2.4f * k))))
        }
        BoxWithConstraints(Modifier.matchParentSize()) {
            val w = maxWidth
            Text(pose.emoji, style = TextStyle(fontSize = fs, textAlign = TextAlign.Center), maxLines = 1, softWrap = false,
                modifier = Modifier.width(w * 0.5f).offset(x = w * (pose.x / 100f) - w * 0.25f, y = w * ((pose.y + 1f) / 100f) - with(LocalDensity.current) { fs.toDp() } * 0.68f))
        }
    }
}

private val acc = Color(0xFF28D3FF)
@Composable
private fun VBtn(text: String, icon: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(acc, Color(0xFF3A6DF0)))).alpha(if (enabled) 1f else 0.5f)
        .then(if (enabled) Modifier.tap(onClick = onClick) else Modifier), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Ic(icon, 18.dp, Color(0xFF04121F)); Spacer(Modifier.width(8.dp)) }
            Text(text, style = Ui.sans(14.sp, 700, Color(0xFF04121F)).copy(letterSpacing = 1.sp))
        }
    }
}
@Composable
private fun VLine(icon: String, t: AnnotatedString) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.padding(top = 1.dp)) { Ic(icon, 18.dp, acc) }
        Text(t, style = Ui.sans(13.sp, 400, Color(0xFFC5D3E2)).copy(lineHeight = 18.sp))
    }
}
private fun bold(vararg parts: String) = buildAnnotatedString { parts.forEachIndexed { i, s -> if (i % 2 == 1) { pushStyle(SpanStyle(fontWeight = FontWeight(700), color = Color(0xFFE8F1FB))); append(s); pop() } else append(s) } }

/** Settings -> Verified profile: get the blue tick with one selfie (owner, 2026-12-11) */
@Composable
fun BoxScope.VerifySheet(m: AppModel) {
    val sw = rememberSwipeDown(m.verifyOpen) { m.verifyOpen = false }
    if (m.verifyOpen) androidx.activity.compose.BackHandler { m.verifyOpen = false }
    AnimatedVisibility(m.verifyOpen, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { m.verifyOpen = false } })
    }
    AnimatedVisibility(m.verifyOpen, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val grey = Color(0xFF8AA0B8)
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(max = 760.dp).swipeDownMove(sw).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).eatTouches().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(24.dp).swipeDownGrip(sw), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D))) }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val v = m.verif; val vf = m.meState.value?.get("vf") == true
                val h4 = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text, textAlign = TextAlign.Center)
                val p = Ui.sans(13.sp, 400, grey).copy(lineHeight = 18.sp, textAlign = TextAlign.Center)
                when {
                    vf -> {
                        VTick(64.dp, Modifier.padding(top = 6.dp, bottom = 8.dp))
                        Text("Your profile is verified", style = h4); Spacer(Modifier.height(6.dp))
                        Text("People see the blue tick next to your name. Your verification selfie was deleted after the review.", style = p); Spacer(Modifier.height(16.dp))
                        VBtn("DONE") { m.verifyOpen = false }
                    }
                    v == null -> Text("Loading…", style = p, modifier = Modifier.padding(30.dp))
                    v.status == "pending" -> {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))), contentAlignment = Alignment.Center) { Ic("clock", 26.dp, acc) }
                        Spacer(Modifier.height(10.dp)); Text("Waiting for review", style = h4); Spacer(Modifier.height(6.dp))
                        Text("We got your selfie and will compare it with your profile photos soon, usually within a day. It is deleted after the review.", style = p); Spacer(Modifier.height(16.dp))
                        VBtn("GOT IT") { m.verifyOpen = false }
                        Text("Cancel my request", style = Ui.sans(13.sp, 600, grey), modifier = Modifier.padding(top = 12.dp).tap { m.verifCancel() }.padding(6.dp))
                    }
                    v.status == "pose" && v.left > 0 -> {
                        val end = remember(v) { System.currentTimeMillis() + v.left }
                        var now by remember(v) { mutableLongStateOf(System.currentTimeMillis()) }
                        LaunchedEffect(v) { while (true) { delay(1000); now = System.currentTimeMillis() } }
                        val left = end - now
                        LaunchedEffect(left <= 0) { if (left <= 0) { m.verif = com.flyntro.app.data.Photos.Verif("none", 0, 0, "", "The 15 minutes for that pose are over. Ask for a new one.") ; m.verifErr = "The 15 minutes for that pose are over. Ask for a new one." } }
                        Text("Your pose", style = h4); Spacer(Modifier.height(6.dp))
                        PoseArt(v.pose, 190.dp, Modifier.clip(RoundedCornerShape(22.dp)).border(1.dp, Color(0x4428D3FF), RoundedCornerShape(22.dp)))
                        Spacer(Modifier.height(10.dp))
                        Text(Poses.list.getOrNull(v.pose)?.text ?: "", style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 18.sp, color = Color.White, textAlign = TextAlign.Center))
                        val s = maxOf(0L, left / 1000)
                        Text("Time left: ${s / 60}:" + "%02d".format(s % 60), style = Ui.sans(13.sp, 600, Color(0xFF5FE3FF)), modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                        Text(bold("Take a selfie doing exactly this. Your ", "whole face", " in good light, no sunglasses, mask or filter, and only you in the photo."), style = Ui.sans(13.sp, 400, grey).copy(lineHeight = 18.sp))
                        Spacer(Modifier.height(14.dp))
                        VBtn(if (m.verifBusy) "Sending…" else "TAKE THE SELFIE", "camera", !m.verifBusy) { m.verifShot() }
                        if (m.verifErr.isNotEmpty()) Text(m.verifErr, style = Ui.sans(13.sp, 400, Color(0xFFFFB3B3)), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                        Text("Give me another pose", style = Ui.sans(13.sp, 600, grey), modifier = Modifier.padding(top = 12.dp).tap { m.verifStart() }.padding(6.dp))
                    }
                    else -> {
                        VTick(64.dp, Modifier.padding(top = 6.dp, bottom = 8.dp))
                        Text("Get the blue tick", style = h4); Spacer(Modifier.height(6.dp))
                        Text("Show people that you are really the person in your photos.", style = p); Spacer(Modifier.height(14.dp))
                        if (v.status == "no") Text(bold("", "Your last request was not approved.", if (v.why.isNotEmpty()) " ${v.why}. You can try again." else " You can try again."),
                            style = Ui.sans(13.sp, 400, Color(0xFFFFB3C0)), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x18FF4D6D)).border(1.dp, Color(0x44FF4D6D), RoundedCornerShape(12.dp)).padding(10.dp))
                        VLine("star", bold("We give you ", "one pose at random", ", like these:"))
                        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0, 6, 12, 3).forEach { i ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    BoxWithConstraints(Modifier.fillMaxWidth()) { PoseArt(i, maxWidth, Modifier.clip(RoundedCornerShape(12.dp))) }
                                    Text(Poses.list[i].text.split(" ").take(3).joinToString(" ") + "…", style = Ui.sans(10.5.sp, 400, Color(0xFF6F86A0)).copy(lineHeight = 13.sp), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                        }
                        VLine("camera", bold("You take a ", "selfie doing that pose", " within 15 minutes."))
                        VLine("users", bold("Our team compares it with your profile photos. You need at least one photo of yourself in your profile."))
                        VLine("trash", bold("The selfie is ", "never shown to anyone", " and is deleted after the review. Only the tick is shown."))
                        Spacer(Modifier.height(4.dp))
                        VBtn("SHOW MY POSE", enabled = !m.verifBusy) { m.verifStart() }
                        if (m.verifErr.isNotEmpty()) Text(m.verifErr, style = Ui.sans(13.sp, 400, Color(0xFFFFB3B3)), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}
