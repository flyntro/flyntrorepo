package com.flyntro.app.ui

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.TextLayoutResult
import coil.compose.AsyncImage
import com.flyntro.app.data.Geo
import com.flyntro.app.data.Person

object Ui {
    val bg = Color(0xFF030810)
    val text = Color(0xFFEDF7FF)
    val line = Color(0xAA2C4A66)
    val muted = Color(0xFF94ABC0)
    val acc = Color(0xFF54E1FF)
    val acc2 = Color(0xFF4389FF)
    val glass = Color(0xEB081726)   // the web uses #081726b3 + blur; without blur a little more opaque reads the same
    val pink = Color(0xFFFF6FA8)
    val gold = Color(0xFFFFD34D)
    val soft = Color(0xFFBCD2E4)
    val link = Color(0xFF9FD8FF)
    val err = Color(0xFFFF9D9D)
    val okc = Color(0xFF9FE8B0)
    val accGrad = Brush.linearGradient(listOf(acc, acc2), start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, 0f))
    fun sans(size: TextUnit, w: Int = 400, color: Color = text, ls: TextUnit = TextUnit.Unspecified) = TextStyle(fontFamily = Fonts.dmSans, fontWeight = FontWeight(w), fontSize = size, color = color, letterSpacing = ls)
    fun grotesk(size: TextUnit, w: Int = 700, color: Color = text, ls: TextUnit = TextUnit.Unspecified) = TextStyle(fontFamily = Fonts.grotesk, fontWeight = FontWeight(w), fontSize = size, color = color, letterSpacing = ls)
}

/** tappable with a visible press: a soft white ripple inside the element's shape (the clip set before .tap) */
@Composable fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return this.clickable(interactionSource = remember { MutableInteractionSource() }, indication = androidx.compose.material3.ripple(color = Color.White), enabled = enabled, onClick = { Haptic.tick(ctx); onClick() })
}

/** a light tick on every button tap while Settings → Vibrate is on (owner, 2026-12-12); the phone's own "touch vibration" setting is often off, so the vibrator is used directly */
object Haptic {
    @Volatile var on = true
    private var last = 0L
    fun tick(ctx: android.content.Context) {
        if (!on) return; val t = android.os.SystemClock.uptimeMillis(); if (t - last < 40) return; last = t
        try {
            val v = if (android.os.Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(android.os.VibratorManager::class.java))?.defaultVibrator
                    else @Suppress("DEPRECATION") ctx.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            if (v == null || !v.hasVibrator()) return
            v.vibrate(if (android.os.Build.VERSION.SDK_INT >= 29) android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_TICK)
                      else android.os.VibrationEffect.createOneShot(12, 80))
        } catch (e: Exception) { }
    }
}

fun Modifier.glass(r: Dp = 14.dp) = this.clip(RoundedCornerShape(r)).background(Ui.glass).border(1.dp, Ui.line, RoundedCornerShape(r))

/** tap + press and hold (with the same white ripple as tap) */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun Modifier.tapHold(onLong: () -> Unit, onClick: () -> Unit): Modifier {
    val hf = androidx.compose.ui.platform.LocalHapticFeedback.current
    return this.combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = androidx.compose.material3.ripple(color = Color.White),
        onLongClick = { hf.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onLong() }, onClick = onClick)
}

/** blocks touches from reaching the globe underneath */
@Composable fun Modifier.eatTouches(): Modifier = this.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }

@Composable
fun FlyButton(text: String, icon: String? = "plane", modifier: Modifier = Modifier, enabled: Boolean = true, dim: Boolean = false, small: String? = null, pulse: Boolean = false, onClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "p")
    val b by inf.animateFloat(1f, 1.25f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    // Everything (glow + gradient face) is painted in ONE drawBehind on the button itself: no clip layer, no alpha layer,
    // no system shadow. Those layers made the face vanish (dark button) on some phones while the keyboard was open.
    val faded = !enabled || dim
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(modifier
        .drawBehind {
            val r = 15.dp.toPx()
            if (!faded) for ((grow, a) in listOf(10.dp to 0.045f, 6.dp to 0.07f, 3.dp to 0.1f)) {
                val g = grow.toPx()
                drawRoundRect(Color(0xFF259BFF).copy(alpha = a), Offset(-g, -g), androidx.compose.ui.geometry.Size(size.width + 2 * g, size.height + 2 * g), androidx.compose.ui.geometry.CornerRadius(r + g))
            }
            val k = if (faded) 0.7f else 1f
            drawRoundRect(Brush.linearGradient(listOf(Ui.acc.copy(alpha = k), Ui.acc2.copy(alpha = k)), start = Offset.Zero, end = Offset(size.width, 0f)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            if (pulse && b > 1.001f) drawRoundRect(Color.White.copy(alpha = (b - 1f) * 0.5f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            if (pressed) drawRoundRect(Color(0xFF03111B).copy(alpha = 0.22f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
        }
        .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = if (small != null) 9.dp else 16.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) { Ic(icon, 20.dp, Color(0xFF03111B)); Spacer(Modifier.width(10.dp)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, style = Ui.sans(16.sp, 800, Color(0xFF03111B), 1.6.sp))
                if (small != null) Text(small, style = Ui.sans(10.sp, 600, Color(0xBF03111B), 0.6.sp))
            }
        }
    }
}

fun Modifier.drawWithBrightness(k: Float) = if (k <= 1.001f) this else this.drawWithContentCompat(k)
private fun Modifier.drawWithContentCompat(k: Float) = this.then(Modifier.drawBehind { drawRect(Color.White.copy(alpha = (k - 1f) * 0.5f)) })

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, icon: String? = null, primary: Boolean = false, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    var m = modifier.clip(shape)
    m = when {
        primary -> m.background(Ui.accGrad)
        danger -> m.background(Color(0x33FF4D4D)).border(1.dp, Color(0x88FF7A7A), shape)
        else -> m.background(Color(0x25438DFF)).border(1.dp, Color(0x664C9CFF), shape)
    }
    val fg = if (primary) Color(0xFF03111B) else if (danger) Color(0xFFFFD6D6) else Color(0xFFD8EDFF)
    Box(m.alpha(if (enabled) 1f else 0.45f).tap(enabled, onClick).padding(11.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Ic(icon, 15.dp, fg); Spacer(Modifier.width(6.dp)) }
            Text(text, style = Ui.sans(13.sp, 800, fg))
        }
    }
}

@Composable
fun RoundX(icon: String = "x", tint: Color = Ui.text, size: Dp = 36.dp, bg: Color = Color(0x10FFFFFF), enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(bg).tap(enabled, onClick = onClick), contentAlignment = Alignment.Center) { Ic(icon, 18.dp, tint) }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, password: Boolean = false, keyboard: KeyboardType = KeyboardType.Text,
          maxLen: Int = 200, singleLine: Boolean = true, minLines: Int = 1, onDone: (() -> Unit)? = null, radius: Dp = 12.dp, pad: Dp = 12.dp) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(value, { onChange(it.take(maxLen)) }, modifier
        .fillMaxWidth().clip(RoundedCornerShape(radius)).background(Color(0x0DFFFFFF))
        .border(1.dp, if (focused) Ui.acc else Ui.line, RoundedCornerShape(radius))
        .onFocusChanged { focused = it.isFocused }.padding(pad),
        textStyle = Ui.sans(16.sp, 400, Color.White), singleLine = singleLine, minLines = minLines,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard, imeAction = if (onDone != null) androidx.compose.ui.text.input.ImeAction.Send else androidx.compose.ui.text.input.ImeAction.Default),
        keyboardActions = KeyboardActions(onSend = { onDone?.invoke() }, onDone = { onDone?.invoke() }),
        cursorBrush = SolidColor(Ui.acc),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, style = Ui.sans(16.sp, 400, Ui.muted)); inner() } })
}


/** check box row with optional links ("Terms of Service", "Privacy Policy") */
@Composable
fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().tap { onChange(!checked) }, verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 2.dp).size(18.dp).clip(RoundedCornerShape(4.dp))
            .background(if (checked) Ui.acc else Color.White).border(1.dp, if (checked) Ui.acc else Color(0xFF767676), RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
            if (checked) Ic("check", 14.dp, Color(0xFF03111B))
        }
        Spacer(Modifier.width(9.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
fun LegalText(prefix: String, onTerms: () -> Unit, onPrivacy: () -> Unit, bold18: Boolean = false) {
    val st = Ui.sans(12.5.sp, 400, Ui.soft)
    val txt = buildAnnotatedString {
        append(prefix)
        pushStringAnnotation("l", "t"); withStyle(SpanStyle(color = Ui.link, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)) { append("Terms of Service") }; pop()
        append(" and the ")
        pushStringAnnotation("l", "p"); withStyle(SpanStyle(color = Ui.link, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)) { append("Privacy Policy") }; pop()
        append(".")
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(txt, style = st.copy(lineHeight = 18.sp), onTextLayout = { layout = it }, modifier = Modifier.pointerTapLinks(txt, { layout }) { if (it == "t") onTerms() else onPrivacy() })
}

fun Modifier.pointerTapLinks(txt: androidx.compose.ui.text.AnnotatedString, layout: () -> TextLayoutResult?, onLink: (String) -> Unit): Modifier =
    this.pointerInput(txt) {
        detectTapGestures { pos ->
            val l = layout() ?: return@detectTapGestures
            val off = l.getOffsetForPosition(pos)
            txt.getStringAnnotations("l", off, off).firstOrNull()?.let { onLink(it.item) }
        }
    }

/** one profile photo from photos.flyntro.com (sent with my sign-in token; kept in Coil's memory and disk cache by its version) */
@Composable
fun PicImage(uid: String, slot: Int, ver: Long, modifier: Modifier, scale: ContentScale = ContentScale.Crop) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val token by androidx.compose.runtime.produceState<String?>(null) { value = com.flyntro.app.data.Photos.token() }
    val t = token ?: return
    val key = "pic/$uid/$slot/$ver"
    val req = androidx.compose.runtime.remember(key, t) {
        coil.request.ImageRequest.Builder(ctx).data(com.flyntro.app.data.Photos.url(uid, slot, ver)).addHeader("Authorization", "Bearer $t")
            .memoryCacheKey(key).diskCacheKey(key).crossfade(true).build()
    }
    AsyncImage(req, null, modifier, contentScale = scale)
}

/** the person's avatar (drawn like the web app, or their photo) */
@Composable
fun Avatar(p: Person, size: Dp, online: Boolean = false) {
    Box(Modifier.size(size)) {
        Canvas(Modifier.matchParentSize()) {
            drawIntoCanvas { c -> Avatars.draw(c.nativeCanvas, p, 0f, 0f, this.size.width) }
        }
        val mp = if (p.real) com.flyntro.app.data.Photos.main(p.pics) else null
        if (mp != null) PicImage(p.uid, mp.first, mp.second, Modifier.matchParentSize().clip(CircleShape))
        else if (p.photo.isNotEmpty()) AsyncImage(p.photo, null, Modifier.matchParentSize().clip(CircleShape), contentScale = ContentScale.Crop)
        if (online) Box(Modifier.align(Alignment.BottomEnd).padding(1.dp).size(12.dp).clip(CircleShape).background(Color(0xFF091727)).padding(2.dp).clip(CircleShape).background(Color(0xFF3EE089)))
    }
}

@Composable
fun Flag(country: String, h: Dp = 11.dp) {
    val url = Geo.flagUrl(country) ?: return
    AsyncImage(url, country, Modifier.height(h).width(h * 1.5f).clip(RoundedCornerShape(3.dp)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(3.dp)), contentScale = ContentScale.Crop)
}

/** logo "Crescent Earth": the night Earth with a cyan-to-violet lit edge, the jet and a short trail inside the globe, then FLYNTRO
 *  (Manrope ExtraBold outlines, wide tracking) in white; same drawing as the web `#wmP`. `small` = the chip at the top left */
private const val WORD = "M140 0V-1440H1020V-1168H412V-856H900V-584H412V0ZM1520 0V-1440H1792V-254H2412V0ZM3234 0V-586L2742 -1440H3060L3372 -898L3684 -1440H4002L3510 -586V0ZM4442 0V-1440H4718L5344 -480V-1440H5620V0H5344L4718 -960V0ZM6534 0V-1186H6080V-1440H7260V-1186H6806V0ZM7720 0V-1440H8328Q8349 -1440 8384.5 -1438.5Q8420 -1437 8448 -1432Q8577 -1412 8659.5 -1347Q8742 -1282 8781 -1183.5Q8820 -1085 8820 -964Q8820 -783 8730 -654.5Q8640 -526 8448 -496L8328 -488H7992V0ZM8532 0 8248 -586 8528 -640 8840 0ZM7992 -742H8316Q8337 -742 8362 -744Q8387 -746 8408 -752Q8463 -767 8493 -802.5Q8523 -838 8534.5 -881.5Q8546 -925 8546 -964Q8546 -1003 8534.5 -1046.5Q8523 -1090 8493 -1125.5Q8463 -1161 8408 -1176Q8387 -1182 8362 -1184Q8337 -1186 8316 -1186H7992ZM9978 30Q9762 30 9605.5 -64Q9449 -158 9364.5 -327Q9280 -496 9280 -720Q9280 -944 9364.5 -1113Q9449 -1282 9605.5 -1376Q9762 -1470 9978 -1470Q10194 -1470 10350.5 -1376Q10507 -1282 10591.5 -1113Q10676 -944 10676 -720Q10676 -496 10591.5 -327Q10507 -158 10350.5 -64Q10194 30 9978 30ZM9978 -226Q10115 -224 10206 -285Q10297 -346 10342.5 -458Q10388 -570 10388 -720Q10388 -870 10342.5 -980Q10297 -1090 10206 -1151Q10115 -1212 9978 -1214Q9841 -1216 9750 -1155Q9659 -1094 9613.5 -982Q9568 -870 9568 -720Q9568 -570 9613.5 -460Q9659 -350 9750 -289Q9841 -228 9978 -226Z"
private const val CRES = "M50 20A30 30 0 0 1 50 80A22 30 0 0 0 50 20Z"
private const val TRAIL = "M28 62Q44 54 61 41"
private const val JET = "M71.60 33.22C71.97 33.76 71.25 34.56 70.17 35.28L67.80 36.88L68.20 43.05L67.12 43.77L65.43 38.48L62.63 40.37L62.50 42.50L61.63 43.08L60.72 40.56L58.73 38.77L59.59 38.19L61.61 38.86L64.41 36.97L60.14 33.43L61.22 32.70L66.78 35.37L69.16 33.77C70.23 33.05 71.24 32.68 71.60 33.22Z"
@Composable
fun Ticket(fontSize: TextUnit = 34.sp, small: Boolean = false) {
    val word = remember { Icons.path(WORD).asComposePath() }
    val cres = remember { Icons.path(CRES).asComposePath() }
    val trail = remember { Icons.path(TRAIL).asComposePath() }
    val jet = remember { Icons.path(JET).asComposePath() }
    val wDp = if (small) 118.dp else 240.dp
    val hDp = wDp * (3024f / 14280f)
    val m = if (small) Modifier.height(42.dp).padding(horizontal = 4.dp) else Modifier
    Box(m, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(wDp, hDp)) {
            val k = this.size.width / 14280f
            scale(k, k, Offset.Zero) {
                translate(0f, 2232f) {
                    translate(-588f, -2820f) {
                        scale(42f, 42f, Offset.Zero) {
                            drawCircle(Brush.radialGradient(0.7f to Color(0x733A8BFF), 1f to Color(0x003A8BFF), center = Offset(56f, 50f), radius = 38f), 38f, Offset(56f, 50f))
                            drawCircle(Color(0xFF0A1A38), 30f, Offset(50f, 50f))
                            drawPath(cres, Brush.linearGradient(0f to Color(0xFF5FF0FF), 0.5f to Color(0xFF3A8BFF), 1f to Color(0xFF5B4BFF), start = Offset(20f, 20f), end = Offset(80f, 80f)))
                            drawCircle(Color(0x545FF0FF), 30f, Offset(50f, 50f), style = Stroke(1f))
                            drawPath(trail, Color(0x8CFFFFFF), style = Stroke(1.6f, cap = StrokeCap.Round))
                            drawPath(jet, Color.White)
                        }
                    }
                    translate(3544f, 0f) {
                        // soft dark shadow around the word (no box) so it stays readable on bright land or sea
                        if (small) {
                            for ((wd, al) in listOf(620f to 0.10f, 460f to 0.14f, 320f to 0.2f, 200f to 0.28f))
                                drawPath(word, Color(0xFF020812).copy(alpha = al), style = Stroke(width = wd, join = StrokeJoin.Round))
                        }
                        drawPath(word, Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun Toggle3(options: List<Triple<String, String, String?>>, selected: String, colors: (String) -> Pair<Color, Color>, fontSize: TextUnit = 13.sp, padV: Dp = 11.dp, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        for ((key, label, icon) in options) {
            val on = key == selected; val (bg, border) = colors(key)
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) bg else Color(0x0CFFFFFF)).border(1.dp, if (on) border else Ui.line, RoundedCornerShape(12.dp))
                .tap { onSelect(key) }.padding(vertical = padV, horizontal = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) { Ic(icon, 15.dp, if (on) Color.White else Color(0xFFCFE0EE)); Spacer(Modifier.width(6.dp)) }
                Text(label, style = Ui.sans(fontSize, 700, if (on) Color.White else Color(0xFFCFE0EE)), maxLines = 1)
            }
        }
    }
}
