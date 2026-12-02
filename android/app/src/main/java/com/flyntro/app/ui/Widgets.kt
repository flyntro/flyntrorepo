package com.flyntro.app.ui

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

@Composable fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    this.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, onClick = onClick)

fun Modifier.glass(r: Dp = 14.dp) = this.clip(RoundedCornerShape(r)).background(Ui.glass).border(1.dp, Ui.line, RoundedCornerShape(r))

/** blocks touches from reaching the globe underneath */
@Composable fun Modifier.eatTouches(): Modifier = this.tap { }

@Composable
fun FlyButton(text: String, icon: String? = "plane", modifier: Modifier = Modifier, enabled: Boolean = true, dim: Boolean = false, small: String? = null, pulse: Boolean = false, onClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "p")
    val b by inf.animateFloat(1f, 1.25f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    Box(modifier
        .shadow(if (enabled) 18.dp else 0.dp, RoundedCornerShape(15.dp), ambientColor = Color(0x66259BFF), spotColor = Color(0x66259BFF))
        .clip(RoundedCornerShape(15.dp)).background(Ui.accGrad)
        .drawWithBrightness(if (pulse) b else 1f)
        .alpha(if (!enabled || dim) 0.55f else 1f)
        .tap(enabled, onClick).padding(horizontal = 16.dp, vertical = if (small != null) 9.dp else 16.dp), contentAlignment = Alignment.Center) {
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
fun RoundX(icon: String = "x", tint: Color = Ui.text, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x10FFFFFF)).tap(onClick = onClick), contentAlignment = Alignment.Center) { Ic(icon, 18.dp, tint) }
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

/** the person's avatar (drawn like the web app, or their photo) */
@Composable
fun Avatar(p: Person, size: Dp, online: Boolean = false) {
    Box(Modifier.size(size)) {
        Canvas(Modifier.matchParentSize()) {
            drawIntoCanvas { c -> Avatars.draw(c.nativeCanvas, p, 0f, 0f, this.size.width) }
        }
        if (p.photo.isNotEmpty()) AsyncImage(p.photo, null, Modifier.matchParentSize().clip(CircleShape), contentScale = ContentScale.Crop)
        if (online) Box(Modifier.align(Alignment.BottomEnd).padding(1.dp).size(12.dp).clip(CircleShape).background(Color(0xFF091727)).padding(2.dp).clip(CircleShape).background(Color(0xFF3EE089)))
    }
}

@Composable
fun Flag(country: String, h: Dp = 11.dp) {
    val url = Geo.flagUrl(country) ?: return
    AsyncImage(url, country, Modifier.height(h).width(h * 1.5f).clip(RoundedCornerShape(3.dp)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(3.dp)), contentScale = ContentScale.Crop)
}

/** logo #39 "Boarding pass": a ticket with FLYNTRO, a dashed stub and the top-view jet */
@Composable
fun Ticket(fontSize: TextUnit = 34.sp, small: Boolean = false) {
    val jet = remember { Icons.path("M50 3C54 9 55 17 55 26L55 40L95 64L95 71L55 60L55 78L68 89L68 95L50 90L32 95L32 89L45 78L45 60L5 71L5 64L45 40L45 26C45 17 46 9 50 3Z").asComposePath() }
    val em = with(androidx.compose.ui.platform.LocalDensity.current) { fontSize.toDp() }
    val shape = RoundedCornerShape(em * 0.2f)
    var m = Modifier.then(if (small) Modifier.height(42.dp).shadow(10.dp, shape).background(Color(0x9904101C), shape) else Modifier)
        .border(em * 0.07f, Color.White, shape)
        .padding(start = em * (if (small) 0.7f else 0.56f), end = em * (if (small) 0.6f else 0.5f), top = if (small) 0.dp else em * 0.3f, bottom = if (small) 0.dp else em * 0.3f)
    Box {
        Row(m.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Text("FLYNTRO", style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight.ExtraBold, fontSize = fontSize, letterSpacing = fontSize * 0.12f, color = Color.White, lineHeight = fontSize))
            Spacer(Modifier.width(em * 0.4f))
            Canvas(Modifier.fillMaxHeight().width(em * 0.05f)) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(this.size.width * 3, this.size.width * 3))
                drawLine(Ui.acc, Offset(this.size.width / 2, 0f), Offset(this.size.width / 2, this.size.height), this.size.width, pathEffect = dash)
            }
            Spacer(Modifier.width(em * 0.4f))
            Canvas(Modifier.size(em * 0.9f)) {
                val k = this.size.width / 100f
                scale(k, k, Offset.Zero) { rotate(90f, Offset(50f, 50f)) { drawPath(jet, Color.White, style = Fill) } }
            }
        }
        if (!small) {
            val r = em * 0.1f
            Box(Modifier.align(Alignment.CenterStart).offset(x = -em * 0.13f).size(r * 2).clip(CircleShape).background(Color(0xFF050B14)))
            Box(Modifier.align(Alignment.CenterEnd).offset(x = em * 0.13f).size(r * 2).clip(CircleShape).background(Color(0xFF050B14)))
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
