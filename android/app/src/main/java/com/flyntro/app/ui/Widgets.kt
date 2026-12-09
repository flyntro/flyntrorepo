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
@Composable fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    this.clickable(interactionSource = remember { MutableInteractionSource() }, indication = androidx.compose.material3.ripple(color = Color.White), enabled = enabled, onClick = onClick)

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

/** logo: the word "flyntro" (Manrope ExtraBold outlines), cyan to blue gradient, no box; `small` = the chip at the top left */
private const val WORD = "M230 0V-1076Q230 -1117 232.0 -1169.0Q234 -1221 248.5 -1274.0Q263 -1327 302 -1370Q352 -1426 410.5 -1446.5Q469 -1467 524.0 -1468.5Q579 -1470 618 -1470H752V-1250H628Q564 -1250 533.0 -1217.5Q502 -1185 502 -1140V0ZM60 -870V-1080H752V-870ZM932 0V-1470H1204V0ZM1642 480 1850 -92 1854 76 1384 -1080H1666L1982 -262H1918L2232 -1080H2504L1894 480ZM3380 0V-510Q3380 -547 3376.0 -604.5Q3372 -662 3351.0 -720.0Q3330 -778 3282.5 -817.0Q3235 -856 3148 -856Q3113 -856 3073.0 -845.0Q3033 -834 2998.0 -802.5Q2963 -771 2940.5 -710.0Q2918 -649 2918 -548L2762 -622Q2762 -750 2814.0 -862.0Q2866 -974 2970.5 -1043.0Q3075 -1112 3234 -1112Q3361 -1112 3441.0 -1069.0Q3521 -1026 3565.5 -960.0Q3610 -894 3629.0 -822.5Q3648 -751 3652.0 -692.0Q3656 -633 3656 -606V0ZM2642 0V-1080H2884V-722H2918V0ZM4564 0Q4452 21 4344.5 18.5Q4237 16 4152.5 -19.5Q4068 -55 4024 -134Q3984 -208 3982.0 -284.5Q3980 -361 3980 -458V-1380H4252V-474Q4252 -411 4253.5 -360.5Q4255 -310 4274 -280Q4310 -223 4389.0 -218.0Q4468 -213 4564 -226ZM3796 -870V-1080H4564V-870ZM4804 0V-1080H5044V-816L5018 -850Q5039 -906 5074.0 -952.0Q5109 -998 5160 -1028Q5199 -1052 5245.0 -1065.5Q5291 -1079 5340.0 -1082.5Q5389 -1086 5438 -1080V-826Q5393 -840 5333.5 -835.5Q5274 -831 5226 -808Q5178 -786 5145.0 -749.5Q5112 -713 5095.0 -663.5Q5078 -614 5078 -552V0ZM6114 30Q5951 30 5828.0 -43.0Q5705 -116 5636.5 -244.5Q5568 -373 5568 -540Q5568 -709 5638.0 -837.5Q5708 -966 5831.0 -1038.0Q5954 -1110 6114 -1110Q6277 -1110 6400.5 -1037.0Q6524 -964 6593.0 -835.5Q6662 -707 6662 -540Q6662 -372 6592.5 -243.5Q6523 -115 6399.5 -42.5Q6276 30 6114 30ZM6114 -224Q6245 -224 6309.5 -312.5Q6374 -401 6374 -540Q6374 -684 6308.5 -770.0Q6243 -856 6114 -856Q6025 -856 5968.0 -816.0Q5911 -776 5883.5 -705.0Q5856 -634 5856 -540Q5856 -395 5921.5 -309.5Q5987 -224 6114 -224Z"
@Composable
fun Ticket(fontSize: TextUnit = 34.sp, small: Boolean = false) {
    val path = remember { Icons.path(WORD).asComposePath() }
    val wDp = if (small) 100.dp else 240.dp
    val hDp = wDp * (1950f / 6602f)
    val m = if (small) Modifier.height(42.dp).padding(horizontal = 4.dp) else Modifier
    Box(m, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(wDp, hDp)) {
            val k = this.size.width / 6602f
            scale(k, k, Offset.Zero) {
                translate(-60f, 1470f) {
                    // soft dark shadow around the word (no box, no hard outline) so it stays readable on bright land or sea
                    if (small) {
                        for ((wd, al) in listOf(620f to 0.10f, 460f to 0.14f, 320f to 0.2f, 200f to 0.28f))
                            drawPath(path, Color(0xFF020812).copy(alpha = al), style = Stroke(width = wd, join = StrokeJoin.Round))
                    }
                    drawPath(path, Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFF2563EB)), Offset(60f, -1470f), Offset(6662f, 480f)), style = Fill)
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
