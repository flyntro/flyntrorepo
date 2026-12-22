package com.flyntro.app.ui

import com.flyntro.app.T
import com.flyntro.app.I18n
import com.flyntro.app.Th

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
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flyntro.app.AppModel
import com.flyntro.app.data.Poses
import kotlinx.coroutines.delay

/** the round blue tick of a verified profile (users/{uid}.vf) */
@Composable
fun GTick(size: Dp, modifier: Modifier = Modifier) {   // the founder's gold tick (owner, 2026-12-11)
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE08A), Color(0xFFE0A21B)), Offset.Zero, Offset(24f * k, 24f * k)), radius = 11f * k, center = Offset(12f * k, 12f * k))
        val p = Path().apply { moveTo(7.2f * k, 12.4f * k); lineTo(10.3f * k, 15.5f * k); lineTo(16.9f * k, 8.8f * k) }
        drawPath(p, Color.White, style = Stroke(2.6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
fun isFounder(uid: String?) = uid == com.flyntro.app.Admin.ADMIN_UID
/** the tick next to a name: gold for the founder, blue for a verified profile, nothing otherwise; a tap explains it (TickSheet) */
@Composable
fun NameTick(onTick: (Pair<String, String>) -> Unit, uid: String?, vf: Boolean, name: String, size: Dp, before: Dp = 5.dp) {
    val f = isFounder(uid); if (!f && !vf) return
    Spacer(Modifier.width(before))
    Box(Modifier.clip(CircleShape).tap { onTick((if (f) "f" else "v") to name) }.padding(2.dp)) { if (f) GTick(size) else VTick(size) }
}
/** what a tick means: "Founder of Flyntro" (gold) or "Verified profile" (blue) */
@Composable
fun BoxScope.TickSheet(m: AppModel) {
    val info = m.tickInfo
    val last = remember { mutableStateOf("v" to "") }; if (info != null) last.value = info
    val (kind, name) = last.value; val f = kind == "f"; val open = info != null
    val sw = rememberSwipeDown(open) { m.tickInfo = null }
    if (open) androidx.activity.compose.BackHandler { m.tickInfo = null }
    AnimatedVisibility(open, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { m.tickInfo = null } })
    }
    AnimatedVisibility(open, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).swipeDownGrip(sw).clip(shape).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), shape).eatTouches().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D)))
            Spacer(Modifier.height(14.dp))
            if (f) GTick(46.dp) else VTick(46.dp)
            Spacer(Modifier.height(10.dp))
            Text(if (f) T("Founder of Flyntro") else T("Verified profile"), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text))
            Spacer(Modifier.height(6.dp))
            val who = name.ifEmpty { T("This person") }
            Text(if (f) T("{name} is the founder of Flyntro, the person who created it. Only the founder's account has the gold tick.", "name" to who)
                else T("{name} verified their profile with a photo: a selfie in a pose Flyntro chose at random, checked against their profile photos. It shows the photos are really them.", "name" to who),
                style = Ui.sans(13.sp, 400, Color(0xFF8AA0B8)).copy(lineHeight = 18.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF28D3FF), Color(0xFF3A6DF0)))).tap { m.tickInfo = null }, contentAlignment = Alignment.Center) {
                Text(T("GOT IT"), style = Ui.sans(14.sp, 700, Color(0xFF04121F)).copy(letterSpacing = 1.sp))
            }
        }
    }
}

@Composable
fun VTick(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        drawCircle(Color(0xFF1D9BF0), radius = 11f * k, center = Offset(12f * k, 12f * k))
        val p = Path().apply { moveTo(7.2f * k, 12.4f * k); lineTo(10.3f * k, 15.5f * k); lineTo(16.9f * k, 8.8f * k) }
        drawPath(p, Color.White, style = Stroke(2.6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** the example photo of a pose: a man or a woman like the person (g = their profile gender), from the app's assets */
@Composable
fun PoseArt(i: Int, g: String?, size: Dp, modifier: Modifier = Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val path = Poses.asset(i, g)
    val img by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, path) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { ctx.assets.open(path).use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()
        }
    }
    Box(modifier.size(size).background(Color(0xFF0D1D31))) {
        img?.let { androidx.compose.foundation.Image(it, Poses.list.getOrNull(i)?.text?.let { t -> T(t) }, Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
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
private val VB = SpanStyle(fontWeight = FontWeight(700), color = Color(0xFFE8F1FB))
private fun bold(vararg parts: String) = buildAnnotatedString { parts.forEachIndexed { i, s -> if (i % 2 == 1) { pushStyle(SpanStyle(fontWeight = FontWeight(700), color = Color(0xFFE8F1FB))); append(s); pop() } else append(s) } }

/** the 4 example poses under "We give you one pose at random, like these:" (picture test LangShot): under each one the first words of
 *  its pose + "…", at most 2 lines; Japanese and Chinese have no spaces between words: the whole pose, at most 3 lines (web .vex small) */
@Composable internal fun PoseExamples(ex: List<Int>, gender: String?) {
    val cjk = I18n.lang.startsWith("ja") || I18n.lang.startsWith("zh")
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ex.forEach { i ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.fillMaxWidth()) { PoseArt(i, gender, maxWidth, Modifier.clip(RoundedCornerShape(12.dp))) }
                val pt = T(Poses.list[i].text)
                Text(if (cjk) pt else pt.split(" ").take(3).joinToString(" ") + "…", style = Ui.sans(10.5.sp, 400, Color(0xFF6F86A0)).copy(lineHeight = 13.sp),
                    textAlign = TextAlign.Center, maxLines = if (cjk) 3 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** Settings -> Verified profile: get the blue tick with one selfie (owner, 2026-12-11) */
@Composable
fun BoxScope.VerifySheet(m: AppModel) {
    val sw = rememberSwipeDown(m.verifyOpen) { m.verifyOpen = false }
    if (m.verifyOpen) androidx.activity.compose.BackHandler { m.verifyOpen = false }
    AnimatedVisibility(m.verifyOpen, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { m.verifyOpen = false } })
    }
    AnimatedVisibility(m.verifyOpen, Modifier.align(Alignment.BottomCenter).statusBarsPadding(), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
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
                        Text(T("Your profile is verified"), style = h4); Spacer(Modifier.height(6.dp))
                        Text(T("People see the blue tick next to your name. Your verification selfie was deleted after the review."), style = p); Spacer(Modifier.height(16.dp))
                        VBtn(T("DONE")) { m.verifyOpen = false }
                    }
                    v == null -> Text(T("Loading…"), style = p, modifier = Modifier.padding(30.dp))
                    v.status == "re" || (m.meState.value?.get("vr") != null && v.status != "no") -> {   // a verified person changed their photos: the administrator looks again, no new selfie
                        Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))), contentAlignment = Alignment.Center) { Ic("clock", 26.dp, acc) }
                        Spacer(Modifier.height(10.dp)); Text(T("Your new photos are in review"), style = h4); Spacer(Modifier.height(6.dp))
                        Text(T("You changed your profile photos, so your blue tick is hidden until we check that the new photos are still you, usually within a day. You don’t need to take a new selfie."), style = p); Spacer(Modifier.height(16.dp))
                        VBtn(T("GOT IT")) { m.verifyOpen = false }
                    }
                    v.status == "pending" -> {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))), contentAlignment = Alignment.Center) { Ic("clock", 26.dp, acc) }
                        Spacer(Modifier.height(10.dp)); Text(T("Waiting for review"), style = h4); Spacer(Modifier.height(6.dp))
                        Text(T("We got your selfie and will compare it with your profile photos soon, usually within a day. It is deleted after the review."), style = p); Spacer(Modifier.height(16.dp))
                        VBtn(T("GOT IT")) { m.verifyOpen = false }
                        Text(T("Cancel my request"), style = Ui.sans(13.sp, 600, grey), modifier = Modifier.padding(top = 12.dp).tap { m.verifCancel() }.padding(6.dp))
                    }
                    v.status == "pose" && v.left > 0 -> {
                        val end = remember(v) { System.currentTimeMillis() + v.left }
                        var now by remember(v) { mutableLongStateOf(System.currentTimeMillis()) }
                        LaunchedEffect(v) { while (true) { delay(1000); now = System.currentTimeMillis() } }
                        val left = end - now
                        LaunchedEffect(left <= 0) { if (left <= 0) { m.verif = com.flyntro.app.data.Photos.Verif("none", 0, 0, "", T("The 15 minutes for that pose are over. Ask for a new one.")) ; m.verifErr = T("The 15 minutes for that pose are over. Ask for a new one.") } }
                        Text(T("Your pose"), style = h4); Spacer(Modifier.height(6.dp))
                        PoseArt(v.pose, m.meState.value?.get("gender") as? String, 220.dp, Modifier.clip(RoundedCornerShape(22.dp)).border(1.dp, Color(0x4428D3FF), RoundedCornerShape(22.dp)))
                        Spacer(Modifier.height(10.dp))
                        Text(Poses.list.getOrNull(v.pose)?.text?.let { T(it) } ?: "", style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 18.sp, color = Color.White, textAlign = TextAlign.Center))
                        val s = maxOf(0L, left / 1000)
                        Text(T("Time left: {t}", "t" to "${s / 60}:" + "%02d".format(s % 60)), style = Ui.sans(13.sp, 600, Color(0xFF5FE3FF)), modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                        Text(Th("Take a selfie doing exactly this. Your <b>whole face</b> in good light, no sunglasses, mask or filter, and only you in the photo.", bold = VB), style = Ui.sans(13.sp, 400, grey).copy(lineHeight = 18.sp))
                        Spacer(Modifier.height(14.dp))
                        VBtn(if (m.verifBusy) T("Sending…") else T("TAKE THE SELFIE"), "camera", !m.verifBusy) { m.verifShot() }
                        if (m.verifErr.isNotEmpty()) Text(m.verifErr, style = Ui.sans(13.sp, 400, Color(0xFFFFB3B3)), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    }
                    else -> {
                        VTick(64.dp, Modifier.padding(top = 6.dp, bottom = 8.dp))
                        Text(T("Get the blue tick"), style = h4); Spacer(Modifier.height(6.dp))
                        Text(T("Show people that you are really the person in your photos."), style = p); Spacer(Modifier.height(14.dp))
                        if (v.status == "no") Text(bold("", T("Your last request was not approved."), (if (v.why.isNotEmpty()) " " + T(v.why) + "." else "") + " " + T("You can try again.")),
                            style = Ui.sans(13.sp, 400, Color(0xFFFFB3C0)), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x18FF4D6D)).border(1.dp, Color(0x44FF4D6D), RoundedCornerShape(12.dp)).padding(10.dp))
                        VLine("star", Th("We give you <b>one pose at random</b>, like these:", bold = VB))
                        val ex = remember { Poses.examples() }
                        PoseExamples(ex, m.meState.value?.get("gender") as? String)
                        VLine("camera", Th("You take a <b>selfie doing that pose</b> within 15 minutes.", bold = VB))
                        VLine("users", Th("Our team compares it with your profile photos. You need at least one photo of yourself in your profile.", bold = VB))
                        VLine("trash", Th("The selfie is <b>never shown to anyone</b> and is deleted after the review. Only the tick is shown.", bold = VB))
                        Spacer(Modifier.height(4.dp))
                        VBtn(T("SHOW MY POSE"), enabled = !m.verifBusy) { m.verifStart() }
                        if (m.verifErr.isNotEmpty()) Text(m.verifErr, style = Ui.sans(13.sp, 400, Color(0xFFFFB3B3)), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}
