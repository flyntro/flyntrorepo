package com.flyntro.app.ui

import com.flyntro.app.T
import com.flyntro.app.Th

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flyntro.app.AppModel
import kotlinx.coroutines.launch

/** the soft glow behind the loading screen and the pages that lock the app */
val pageGlow = Brush.radialGradient(listOf(Color(0xFF0B2036), Color(0xFF030810)), radius = 1600f, center = Offset(540f, 600f))

@Composable
fun AppScreen(m: AppModel) {
    // (the Text size setting was removed on 2026-12-17, owner: Android always uses the normal size)
    Box(Modifier.fillMaxSize()) {
        if (m.phase == "app") {
            Hud(m)
            AnimatedVisibility(!m.inFlight, enter = fadeIn(tween(350)), exit = fadeOut(tween(350))) { StatusChips(m) }
        }
        if (m.filtPanel && m.dockShown) {   // a tap outside or Back closes the Filters panel
            BackHandler { m.filtPanel = false }
            Box(Modifier.fillMaxSize().tapOutside { m.filtPanel = false })
        }
        AnimatedVisibility(m.dockShown && m.phase == "app", Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(350)) { it * 14 / 10 } + fadeIn(tween(350)), exit = slideOutVertically(tween(350)) { it * 14 / 10 } + fadeOut(tween(350))) { Dock(m) }
        PinchHint(m)
        ChatsPanel(m)   // (under the chat: a chat opened from the list slides in over it, and back slides it out again)
        ChatSheet(m)
        SnapSend(m)
        SnapViewer(m)
        LockSheet(m)
        FlightSheet(m)
        // no screenshots or screen recording while a photo is on screen (chat photo or profile photos)
        val act = androidx.activity.compose.LocalActivity.current   // (not LocalContext as Activity: a wrapped context would give null and the photo could be screenshotted)
        val secure = m.snapShow != null || m.gallery != null
        DisposableEffect(secure) {
            if (secure) act?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else act?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            onDispose { }
        }
        SettingsPanel(m)
        ProfilePanel(m)    // Edit profile (the pencil in Settings) and the first profile of a new account: keep it drawn (it went missing on 2026-12-10)
        AdminPanel(m)      // (administrator only: Settings -> Administrator)
        AdmUserPanel(m)
        GraceSheet(m)   // a new account: 1 hour to confirm the email
        VerifySheet(m)   // Settings -> Verified profile (the blue tick)
        FeedbackSheet(m)
        TickSheet(m)
        NotifSheet(m)
        PvSheet(m)   // (above Settings: it opens when "Show message text" is turned on there)
        LangSheet(m)   // Settings > Display > Language
        Gallery(m)   // (above the profile page: "View my profile")
        if (m.filtersOpen) FiltersModal(m)
        if (m.reportOpen) ReportModal(m)
        ChatMenuModal(m)
        AdmAskSheet(m)
        WarnSheet(m)       // a warning from the administrator
        if (m.confirmDelete) ConfirmDelete(m)
        ToastView(m)   // (above the chat and the full pages, so a message shown while the chat is open is seen)
        StartOverlay(m)
        if (m.gateOn) LocationGate(m)
        if (m.mailGate) MailGate(m)
        if (m.devGate) DevGate(m)
        if (m.admin.ban != null) BanGate(m)   // closed or paused by the administrator
    }
}

@Composable
fun Hud(m: AppModel) {
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(start = 10.dp, end = 10.dp, top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Ticket(19.sp, small = true)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToolBtn("gear") { m.settingsOpen = true }
            // (the person button is gone, owner 2026-12-09: my profile as others see it = tap the profile card in Settings)
        }
    }
}

@Composable
fun ToolBtn(icon: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).shadow(8.dp, RoundedCornerShape(14.dp)).glass().tap(onClick = onClick).named(iconName(icon)), contentAlignment = Alignment.Center) { Ic(icon, 20.dp, Color(0xFFDCEFFF)) }
}

@Composable
fun StatusChips(m: AppModel) {
    val dens = androidx.compose.ui.platform.LocalDensity.current
    DisposableEffect(Unit) { onDispose { m.chipsBottomDp = 0f } }
    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(top = 98.dp)
        .onGloballyPositioned { m.chipsBottomDp = with(dens) { it.boundsInRoot().bottom.toDp().value } }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PlaceSign(m.countryText)
        // (the status line under the city sign is gone, owner 2026-12-09)
    }
}

/** the place at the top = idea 2 "Small pin pill" (owner, 2026-12-09): pin + "Gjilan, Kosovo" in a small glass pill */
@Composable
fun PlaceSign(text: String) {
    if (text.isEmpty()) return
    val shape = RoundedCornerShape(99.dp)
    Row(Modifier.widthIn(max = 400.dp).padding(horizontal = 16.dp).clip(shape).background(Color(0xCC0B1626)).border(1.dp, Color(0x1FFFFFFF), shape).padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic("pin", 14.dp, Color(0xFF5FE3FF)); Spacer(Modifier.width(6.dp))
        Text(text, style = Ui.sans(13.sp, 600, Color(0xFFE8F1FB)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Dock(m: AppModel) {
    // bottom bar (owner, 2026-12-09, idea 2 "One capsule"): Chats | FLY pill | Filters; the Filters panel grows up out of the capsule
    LaunchedEffect(m.flyBusy) { if (m.flyBusy) m.filtPanel = false }
    val sw = rememberSwipeDown(m.filtPanel) { m.filtPanel = false }
    Column(Modifier.navigationBarsPadding().padding(bottom = 14.dp).widthIn(max = 420.dp).fillMaxWidth(0.94f), horizontalAlignment = Alignment.End) {
        // the Filters panel grows up out of the capsule (attached behind it)
        Box(Modifier.fillMaxWidth()) {
        androidx.compose.animation.AnimatedVisibility(visible = m.filtPanel, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp),
            enter = expandVertically(tween(420, easing = androidx.compose.animation.core.CubicBezierEasing(.2f, .9f, .25f, 1f)), expandFrom = Alignment.Bottom) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(300), shrinkTowards = Alignment.Bottom) + fadeOut(tween(250))) {
                Column(Modifier.swipeDownSink(sw, 30.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Color(0xF70B1626)).border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).eatTouches()
                    .padding(start = 16.dp, end = 16.dp, bottom = 46.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.fillMaxWidth().height(22.dp).swipeDownGrip(sw), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x30FFFFFF))) }
                    Text(T("INTERESTED IN"), style = Ui.sans(10.sp, 400, Ui.muted, 1.6.sp))
                    Toggle3(listOf(Triple("f", T("Women"), "female"), Triple("m", T("Men"), "male"), Triple("all", T("Everyone"), "globe")), m.pref,
                        { k -> when (k) { "f" -> Color(0x33FF6FA8) to Ui.pink; "m" -> Color(0x334389FF) to Ui.acc2; else -> Color(0x2254E1FF) to Ui.acc } }) { m.choosePref(it) }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x0CFFFFFF)).border(1.dp, Ui.line, RoundedCornerShape(12.dp)).tap { m.filtersOpen = true }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Ic("sliders", 16.dp, Color(0xFFD8EDFF)); Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(T("Age and countries"), style = Ui.sans(13.sp, 700, Color(0xFFD8EDFF)))
                            Text(m.filterSummary, style = Ui.sans(11.5.sp, 500, Ui.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Ic("chev", 16.dp, Color(0xFF4D6683))
                    }
                }
        }
        DockBar(m.unreadCount, m.filtPanel, m.flyBusy, { m.openChatsList() }, { m.fly() }, Modifier.align(Alignment.BottomCenter), verify = m.flyLocked) { m.filtPanel = !m.filtPanel }
        }
    }
}

/** idea 2 "One capsule" (owner, 2026-12-09): one glass capsule split in three: Chats | FLY pill | Filters */
@Composable
fun DockBar(unread: Int, filtOn: Boolean, busy: Boolean, onChats: () -> Unit, onFly: () -> Unit, modifier: Modifier = Modifier, verify: Boolean = false, onFilt: () -> Unit) {
    Row(modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(30.dp)).background(if (filtOn) Color(0xFF0B1626) else Color(0xEE0B1626)).border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(30.dp)).eatTouches().padding(5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        DockBtn("chat", T("Chats"), false, unread, onChats)
        FlyPill(busy, Modifier.weight(1f), verify, onFly)
        DockBtn("sliders", T("Filters"), filtOn, 0, onFilt)
    }
}

@Composable
internal fun DockBtn(icon: String, label: String, on: Boolean, badge: Int, onClick: () -> Unit) {
    val c = if (on) Ui.acc else Color(0xFFE8F1FB)
    Box(Modifier.size(72.dp, 50.dp).clip(RoundedCornerShape(25.dp)).tap(onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Ic(icon, 23.dp, c)
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset((-13).dp, 5.dp).defaultMinSize(18.dp, 18.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF0B1626)).padding(2.dp)
            .clip(RoundedCornerShape(9.dp)).background(Ui.accGrad).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
            Text("$badge", style = Ui.sans(10.5.sp, 800, Color(0xFF04121F)))
        }
    }
}

/** the FLY pill in the middle of the capsule; while searching it says SEARCHING + "tap to stop" and breathes (gets brighter and darker, with a soft glow; owner 2026-12-09) */
@Composable
/** verify: after 10 flights without the blue tick the pill says VERIFY TO FLY and opens the verification (owner, 2026-12-11) */
fun FlyPill(busy: Boolean, modifier: Modifier = Modifier, verify: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(25.dp)
    val ink = Color(0xFF04121F)
    Box(modifier.height(50.dp).then(if (busy) Modifier.breathe() else Modifier.shadow(8.dp, shape, ambientColor = Color(0xFF259BFF), spotColor = Color(0xFF259BFF)))) {
        Box(Modifier.fillMaxSize().clip(shape).background(Brush.horizontalGradient(if (verify && !busy) listOf(Color(0xFF3AB4FF), Color(0xFF1D6BF0)) else listOf(Color(0xFF5FF0FF), Color(0xFF3A6DFF)))).then(if (busy) Modifier.breatheLight() else Modifier).tap(onClick = onClick), contentAlignment = Alignment.Center) {
            if (busy) Column(Modifier.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                OneLine(T("SEARCHING"), style = Ui.title(14.sp, color = ink, letterSpacing = 2.5.sp), modifier = Modifier.padding(start = 3.dp))
                OneLine(T("tap to stop"), style = Ui.sans(10.5.sp, 600, ink.copy(alpha = .75f), .4.sp), modifier = Modifier.padding(top = 1.dp))
            } else if (verify) Column(Modifier.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                OneLine(T("VERIFY TO FLY"), style = Ui.title(14.sp, color = Color.White, letterSpacing = 1.5.sp))
                OneLine(T("one quick selfie"), style = Ui.sans(10.5.sp, 600, Color.White.copy(alpha = .85f), .4.sp), modifier = Modifier.padding(top = 1.dp))
            } else Text(T("FLY"), style = Ui.title(16.sp, color = ink, letterSpacing = 3.sp), modifier = Modifier.padding(start = 3.dp))
        }
    }
}

/** 0 → 1 → 0 every 2 s while searching (only composed while searching). The value is read while drawing, so nothing is composed again for it */
@Composable
private fun breath(): State<Float> {
    val inf = rememberInfiniteTransition(label = "br")
    return inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "b")
}

/** the soft glow around the pill that comes and goes */
@Composable
private fun Modifier.breathe(): Modifier {
    val br = breath()
    return this.drawBehind {
        val acc = Color(0xFF28D3FF); val b = br.value
        for (k in 1..6) {
            val g = k * 3.dp.toPx()
            drawRoundRect(acc.copy(alpha = .10f * b * (1f - k / 7f)), androidx.compose.ui.geometry.Offset(-g, -g), androidx.compose.ui.geometry.Size(size.width + 2 * g, size.height + 2 * g),
                androidx.compose.ui.geometry.CornerRadius(size.height / 2 + g))
        }
    }
}

/** the pill gets darker and brighter (like brightness .9 → 1.15 on the web) */
@Composable
private fun Modifier.breatheLight(): Modifier {
    val br = breath()
    return this.drawWithContent {
        drawContent()
        val k = br.value * 1.25f - .5f   // -0.5 … 0.75
        if (k < 0) drawRect(Color.Black.copy(alpha = -k * .2f)) else drawRect(Color.White.copy(alpha = k * .2f))
    }
}

@Composable
fun BoxScope.ToastView(m: AppModel) {
    val bottom = if (m.chatOpen) 84.dp else if (m.dockShown) 140.dp else 26.dp
    AnimatedVisibility(m.toastOn, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = bottom, start = 16.dp, end = 16.dp),
        enter = fadeIn(tween(250)) + slideInVertically(tween(250)) { 20 }, exit = fadeOut(tween(250)) + slideOutVertically(tween(250)) { 20 }) {
        Row(Modifier.widthIn(max = 400.dp).clip(RoundedCornerShape(14.dp)).background(Ui.glass).border(1.dp, Color(0x6654D9FF), RoundedCornerShape(14.dp)).padding(horizontal = 15.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(m.toastIcon, 15.dp, Ui.gold); Spacer(Modifier.width(7.dp))
            Text(m.toastText, style = Ui.sans(12.5.sp, 400))
        }
    }
}

/** opaque start screen: log in / create account when signed out (idea 5: the Earth at night turning slowly behind thin-line fields), the loader while the globe gets ready */
@Composable
fun StartOverlay(m: AppModel) {
    val show = m.phase != "app"
    val fade = animateFloatAsState(if (show) 1f else 0f, tween(400), label = "ov")
    val gone by remember { derivedStateOf { fade.value <= 0.001f } }
    if (gone) return
    if (m.phase == "auth") {
        var formTop by remember { mutableFloatStateOf(0f) }; var headEnd by remember { mutableFloatStateOf(0f) }
        // typing: the page scrolls so the LOG IN / CREATE ACCOUNT button sits just above the keyboard; Google and the links go under
        // the keyboard (the page is not cut off above the keyboard, so no empty strip shows there)
        val dens = LocalDensity.current; val ime = WindowInsets.ime
        val scroll = rememberScrollState()
        var typing by remember { mutableIntStateOf(0) }; var btnBottom by remember { mutableFloatStateOf(0f) }; var rootH by remember { mutableIntStateOf(0) }
        // follows the keyboard frame by frame while it slides up (no waiting, owner 2026-12-12): the form rises together with it
        // (the keyboard's height is read here and in the spacer below, not in the composition: the page is not built again for every frame)
        LaunchedEffect(typing) {
            if (typing > 0) snapshotFlow { ime.getBottom(dens) to scroll.maxValue }.collect { (k, max) ->
                val d = btnBottom - (rootH - k - 12 * dens.density)
                if (k > 0 && d > 1f) scroll.scrollTo((scroll.value + d).toInt().coerceAtMost(max))
            }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Ui.bg).eatTouches().onSizeChanged { rootH = it.height }) {
            LoginEarth({ formTop }, Modifier.fillMaxSize())
            // the logo and the slogan stay where they are while typing (owner, 2026-12-12): only the form below moves up over the keyboard.
            // On a small phone the form reaches them: they fade away then (the name field lay across the logo, 2026-12-31)
            Column(Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = if (formTop == 0f || headEnd == 0f) 1f else ((formTop - headEnd) / (24 * density)).coerceIn(0f, 1f) }
                .statusBarsPadding().padding(top = 54.dp).onGloballyPositioned { headEnd = it.positionInRoot().y + it.size.height }, horizontalAlignment = Alignment.CenterHorizontally) {
                Ticket(30.sp)
                Text(T("Meet people worldwide."), style = Ui.sans(14.sp, 400, Ui.soft), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val minH = maxHeight
                Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().heightIn(min = minH).statusBarsPadding().navigationBarsPadding().padding(start = 22.dp, end = 22.dp, top = 54.dp, bottom = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(Modifier.alpha(0f).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {   // same room as the fixed logo above (keeps the layout)
                            Ticket(30.sp)
                            Text(T("Meet people worldwide."), style = Ui.sans(14.sp, 400, Ui.soft), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                        }
                        Spacer(Modifier.weight(1f).heightIn(min = 200.dp))
                        Box(Modifier.fillMaxWidth().onGloballyPositioned { formTop = it.positionInRoot().y }) { AuthBox(m, { typing++ }, { btnBottom = it }) }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            LinkText(T("Terms of Service")) { m.act.openUrl(AppModel.SITE + "terms") }; Text("·", style = Ui.sans(11.sp, 400, Ui.muted))
                            LinkText(T("Privacy Policy")) { m.act.openUrl(AppModel.SITE + "privacy") }
                        }
                    }
                    Spacer(Modifier.windowInsetsBottomHeight(ime))   // room to scroll the form up over the keyboard
                }
            }
        }
        return
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Ui.bg).background(pageGlow).eatTouches()
        .padding(20.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 400.dp).fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Ticket(34.sp)
            Loader()
            Text(m.loadMsg, style = Ui.sans(11.sp, 400, Ui.muted))
        }
    }
}

/** login field: icon + text on a thin line (no box) */
@Composable
fun LineField(icon: String, value: String, onChange: (String) -> Unit, placeholder: String, password: Boolean = false, keyboard: KeyboardType = KeyboardType.Text, maxLen: Int = 200, onDone: (() -> Unit)? = null, fill: ContentType? = null, onFocus: (Boolean) -> Unit = {}) {
    var focused by remember { mutableStateOf(false) }
    val c = if (focused) Ui.acc else Color(0xFF2C4566)
    val fr = remember { FocusRequester() }
    Row(Modifier.fillMaxWidth().drawBehind { drawRect(c, Offset(0f, size.height - density), androidx.compose.ui.geometry.Size(size.width, density)) }.typeTap(fr), verticalAlignment = Alignment.CenterVertically) {
        Ic(icon, 18.dp, if (focused) Ui.acc else Color(0xFF5D7590)); Spacer(Modifier.width(11.dp))
        // fill: the phone's password manager may fill the field in and offer to save it (Android Autofill)
        BasicTextField(value, { onChange(it.cut(maxLen)) }, Modifier.weight(1f).then(if (fill != null) Modifier.semantics { contentType = fill } else Modifier).focusRequester(fr).onFocusChanged { focused = it.isFocused; onFocus(it.isFocused) }.padding(vertical = 13.dp),
            textStyle = Ui.sans(16.sp, 400, Color.White), singleLine = true,
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard, imeAction = if (onDone != null) ImeAction.Send else ImeAction.Next),
            keyboardActions = KeyboardActions(onSend = { onDone?.invoke() }),
            cursorBrush = SolidColor(Ui.acc),
            decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, style = Ui.sans(16.sp, 400, Ui.muted)); inner() } })
    }
}

@Composable fun LinkText(t: String, size: Float = 11f, onClick: () -> Unit) =
    Text(t, style = Ui.sans(size.sp, 400, Ui.link).copy(textDecoration = TextDecoration.Underline), modifier = Modifier.tap(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp))

@Composable
fun Loader() {
    val inf = rememberInfiniteTransition(label = "ld")
    val x = inf.animateFloat(-1.1f, 2.8f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing)), label = "x")
    // (only drawn again for every frame: this screen is up exactly while the phone is busy preparing the globe)
    Box(Modifier.padding(top = 6.dp).widthIn(max = 240.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x14FFFFFF)).drawBehind {
        val w = size.width * 0.4f
        translate(left = w * x.value) { drawRoundRect(Brush.horizontalGradient(listOf(Ui.acc, Ui.acc2), 0f, w), size = androidx.compose.ui.geometry.Size(w, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())) }
    })
}

/** what was typed on the login page (never the password): kept when Android closes the app behind the Google window or the email app, gone after signing in */
private class AuthForm {
    var mode by mutableStateOf("login"); var name by mutableStateOf(""); var email by mutableStateOf("")
    var age by mutableStateOf(false); var terms by mutableStateOf(false); var done = false
    companion object {
        val saver = androidx.compose.runtime.saveable.listSaver<AuthForm, Any>(save = { f -> if (f.done) emptyList() else listOf(f.mode, f.name, f.email, f.age, f.terms) },
            restore = { l -> AuthForm().apply { if (l.size == 5) { mode = l[0] as String; name = l[1] as String; email = l[2] as String; age = l[3] as Boolean; terms = l[4] as Boolean } } })
    }
}

@Composable
fun AuthBox(m: AppModel, onType: () -> Unit = {}, onBtn: (Float) -> Unit = {}) {
    val f = androidx.compose.runtime.saveable.rememberSaveable(saver = AuthForm.saver) { AuthForm() }; var pw by remember { mutableStateOf("") }
    val autofill = androidx.compose.ui.platform.LocalAutofillManager.current
    var err by remember { mutableStateOf("") }; var errOk by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var resetting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val up = f.mode == "signup"; val emailOk = MAIL_RE.matches(f.email.trim())
    val valid = emailOk && pw.length >= (if (up) 8 else 1) && (!up || (f.name.isNotBlank() && f.age && f.terms))
    fun why(): String {
        if (up && f.name.isBlank()) return T("Type your first name.")
        if (!emailOk) return T("Type a valid email address.")
        if (up && com.flyntro.app.data.Accounts.tempMail(f.email)) return T("Please use your real email address, not a temporary one.")
        if (up && pw.length < 8) return T("The password needs at least 8 characters.")
        if (pw.isEmpty()) return T("Type your password.")
        if (up && !f.age) return T("Please confirm that you are 18 or older.")
        if (up && !f.terms) return T("Please accept the Terms of Service and Privacy Policy.")
        return ""
    }
    fun signedIn() { f.done = true; try { autofill?.commit() } catch (e: Exception) { }; m.act.restart() }
    fun go() {
        if (busy) return   // (the keyboard's Send key works while the button is already working)
        errOk = false; val w = why(); if (w.isNotEmpty()) { err = w; return }; err = ""; busy = true
        scope.launch {
            try { if (up) m.signup(f.name.trim(), f.email.trim(), pw) else m.login(f.email.trim(), pw); signedIn() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { err = m.authErr(e); busy = false }
        }
    }
    val onF: (Boolean) -> Unit = { if (it) onType() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (up) LineField("user", f.name, { f.name = it }, T("First name"), maxLen = 30, fill = ContentType.PersonFirstName, onFocus = onF)
        LineField("mail", f.email, { f.email = it }, T("Email"), keyboard = KeyboardType.Email, fill = ContentType.EmailAddress, onFocus = onF)
        LineField("lock", pw, { pw = it }, if (up) T("Password (8+ characters)") else T("Password"), password = true, onDone = { go() }, fill = if (up) ContentType.NewPassword else ContentType.Password, onFocus = onF)
        if (!up) Text(T("Forgot password?"), style = Ui.sans(12.5.sp, 400, Ui.link), textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().offset(y = (-4).dp).tap(!busy && !resetting) {
                if (!emailOk) { errOk = false; err = T("Type your email first."); return@tap }
                resetting = true; err = ""
                scope.launch { try { m.resetPw(f.email.trim()); errOk = true; err = T("Check your email for the reset link.") } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { errOk = false; err = m.authErr(e) }; resetting = false }
            })
        if (up) {
            CheckRow(f.age, { f.age = it }) { Text(Th("I confirm that I am <b>18 years old or older</b>."), style = Ui.sans(12.5.sp, 400, Ui.soft)) }
            CheckRow(f.terms, { f.terms = it }) { LegalText({ m.act.openUrl(AppModel.SITE + "terms") }, { m.act.openUrl(AppModel.SITE + "privacy") }) }
        }
        Text(err, style = Ui.sans(12.5.sp, 400, if (errOk) Ui.okc else Ui.err), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 16.dp))
        FlyButton(if (up) T("CREATE ACCOUNT") else T("LOG IN"), null, Modifier.fillMaxWidth().onGloballyPositioned { onBtn(it.positionInRoot().y + it.size.height) }, enabled = !busy, dim = !valid) { go() }
        // white face painted in drawBehind (no clip / alpha layer: like the LOG IN button, those layers turned it dark on some phones
        // after coming back from the Google account picker)
        val gSrc = remember { MutableInteractionSource() }; val gPressed by gSrc.collectIsPressedAsState()
        Row(Modifier.fillMaxWidth().drawBehind {
            val r = androidx.compose.ui.geometry.CornerRadius(13.dp.toPx())
            drawRoundRect(if (busy) Color(0xFFB9C0C8) else Color.White, cornerRadius = r)
            if (gPressed) drawRoundRect(Color(0x22000000), cornerRadius = r)
        }.clickable(interactionSource = gSrc, indication = null, enabled = !busy, role = androidx.compose.ui.semantics.Role.Button) {
            Haptic.tick(m.act); err = ""; busy = true
            scope.launch {
                try { val tok = m.act.googleIdToken(); if (tok != null) { m.google(tok); signedIn() } else busy = false }
                catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { errOk = false; err = m.authErr(e); busy = false }
            }
        }.padding(13.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Ic("google", 18.dp); Spacer(Modifier.width(9.dp)); Text(T("Continue with Google"), style = Ui.sans(14.sp, 700, Color(0xFF1F1F1F)))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text((if (!up) T("No account?") else T("Have an account?")) + " ", style = Ui.sans(13.5.sp, 400, Ui.muted))
            Text(if (!up) T("Create one") else T("Log in"), style = Ui.sans(13.5.sp, 700, Ui.link),
                modifier = Modifier.tap(!busy) { f.mode = if (up) "login" else "signup"; err = "" }.padding(vertical = 4.dp, horizontal = 2.dp))
        }
    }
}

private val MAIL_RE = Regex("^\\S+@\\S+\\.\\S+$")

/** the full pages that lock the app (location, email, one account per device, closed account): in the middle of the screen, they scroll on a small phone
 *  or with large letters (before, the button could be below the screen, 2026-12-22), and Back leaves the app */
@Composable
internal fun GatePage(m: AppModel, icon: String, grad: List<Color> = listOf(Ui.acc, Ui.acc2), ink: Color = Color(0xFF03111C), content: @Composable ColumnScope.() -> Unit) {
    BackHandler { m.act.moveTaskToBack(true) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Ui.bg).background(pageGlow).eatTouches().safeDrawingPadding()) {
        val h = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = h).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Column(Modifier.widthIn(max = 400.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(grad)), contentAlignment = Alignment.Center) { Ic(icon, 32.dp, ink) }
                content()
            }
        }
    }
}

/** the big title of a page that locks the app: a little smaller when its longest word is wider than the page (ru МЕСТОПОЛОЖЕНИЕ, big letters in the phone's settings), so a word is never cut in two */
@Composable
internal fun GateTitle(text: String, size: Int = 30) {
    val t = com.flyntro.app.I18n.keepHy(text); val st = Ui.grotesk(size.sp, 700, ls = 2.sp); val tm = rememberTextMeasurer(); val d = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val w = constraints.maxWidth
        val k = remember(t, w, d.density, d.fontScale) { (w / t.split(' ').maxOf { tm.measure(it, st, softWrap = false, maxLines = 1).size.width + 2 }.toFloat()).coerceIn(0.4f, 1f) }
        Text(t, style = if (k < 1f) st.copy(fontSize = size.sp * k, letterSpacing = 2.sp * k) else st, textAlign = TextAlign.Center)
    }
}

@Composable
fun LocationGate(m: AppModel) {
    GatePage(m, "pin") {
        GateTitle(T("LOCATION REQUIRED"))
        Text(T("Flyntro shows where people really are, so it needs your location to work. Your exact position is never shown or stored: others only see your city."), style = Ui.sans(14.sp, 400, Ui.soft).copy(lineHeight = 21.sp), textAlign = TextAlign.Center)
        if (m.gateMsg.isNotEmpty()) Text(m.gateMsg, style = Ui.sans(14.sp, 400, Color(0xFFFFB3B3)).copy(lineHeight = 21.sp), textAlign = TextAlign.Center)
        FlyButton(m.gateBtn, "pin", Modifier.fillMaxWidth()) { m.gateButton() }
        LinkText(T("Privacy Policy")) { m.act.openUrl(AppModel.SITE + "privacy") }
    }
}

@Composable
fun MailGate(m: AppModel) {
    GatePage(m, "check") {
        GateTitle(T("VERIFY YOUR EMAIL"))
        Text(T("We sent a link to {email}. Open it to confirm that the email is yours, then come back here. This keeps Flyntro free of fake accounts.", "email" to m.sessionEmail), style = Ui.sans(14.sp, 400, Ui.soft).copy(lineHeight = 21.sp), textAlign = TextAlign.Center)
        if (m.mailMsg.isNotEmpty()) Text(m.mailMsg, style = Ui.sans(14.sp, 400, if (m.mailMsgOk) Color(0xFF9FE6B0) else Color(0xFFFFB3B3)).copy(lineHeight = 21.sp), textAlign = TextAlign.Center)
        FlyButton(com.flyntro.app.I18n.keepHy(T("I VERIFIED MY EMAIL")), "check", Modifier.fillMaxWidth()) { m.mailCheck(true) }
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            LinkText(T("Send the email again")) { m.mailResend() }; Text("  ·  ", style = Ui.sans(11.sp, 400, Ui.muted))
            LinkText(T("Log out")) { m.logout() }
        }
    }
}

@Composable
fun DevGate(m: AppModel) {
    GatePage(m, "user") {
        GateTitle(T("ONE ACCOUNT PER DEVICE"), 28)
        Text(T("This phone already has a Flyntro account. To keep Flyntro free of fake profiles, each person can have only one account. Log in with your account, or log in to the other one and delete it first."), style = Ui.sans(14.sp, 400, Ui.soft).copy(lineHeight = 21.sp), textAlign = TextAlign.Center)
        if (m.devNew) Text(T("The new account was not kept, so nothing about it was saved."), style = Ui.sans(14.sp, 500, Ui.acc).copy(lineHeight = 21.sp), textAlign = TextAlign.Center)
        if (m.devRed.isNotEmpty()) Text(m.devRed,
            style = Ui.sans(14.sp, 500, Color(0xFFFF8A8A)).copy(lineHeight = 21.sp), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x1AFF4D5A)).border(1.dp, Color(0x55FF4D5A), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp))
        if (m.devName.isEmpty() && !m.devBanned) FlyButton(T("LOG IN WITH ANOTHER ACCOUNT"), "user", Modifier.fillMaxWidth()) { m.logout() }
        else DevOwnerButton(m) { m.logout() }
        if (m.devBanned && m.devName.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DevAv(m, Color(0x22FF4D5A), Color(0x88FF8A8A), Color(0xFFFFD0D0))
            Text(m.devName, style = Ui.sans(15.sp, 600, Color(0xFFDCE8F4)))
        }
    }
}

/** "LOG IN AS <NAME>" (or ACCOUNT CLOSED / SUSPENDED · N DAYS LEFT, red) with the owner's small round photo (or first letter) at the right edge */
@Composable
fun DevOwnerButton(m: AppModel, onClick: () -> Unit) {
    val br = if (m.devBanned) Brush.linearGradient(listOf(Color(0xFFFF6B6B), Color(0xFFE0344A))) else Brush.linearGradient(listOf(Ui.acc, Ui.acc2))
    val fg = if (m.devBanned) Color.White else Color(0xFF03111C)
    Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(15.dp)).background(br).tap(onClick = onClick)) {
        OneLine(m.devLabel, style = Ui.sans(16.sp, 800, fg).copy(letterSpacing = 1.4.sp, textAlign = TextAlign.Center),
            modifier = Modifier.align(Alignment.Center).padding(horizontal = if (m.devName.isNotEmpty() && !m.devBanned) 54.dp else 16.dp))
        // red (closed / suspended): only the problem on the button; the name + round photo are drawn under it (DevGate)
        if (m.devName.isNotEmpty() && !m.devBanned) Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)) { DevAv(m, Color(0x2203111C), Color(0x3303111C), fg) }
    }
}

/** the owner's small round photo (or first letter) */
@Composable
fun DevAv(m: AppModel, bg: Color, edge: Color, fg: Color) {
    Box(Modifier.size(34.dp).clip(CircleShape).background(bg).border(2.dp, edge, CircleShape), contentAlignment = Alignment.Center) {
        val b = m.devPic
        if (b != null) androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Text(com.flyntro.app.I18n.upName(m.devName).take(1), style = Ui.sans(15.sp, 800, fg))
    }
}

/** a window in the middle of the screen: a tap outside or Back closes it, it stays above the keyboard and between the system bars, and scrolls when it is higher than that
 *  (before 2026-12-22 Back closed the whole app here, and the keyboard covered the lower half) */
@Composable
fun Modal(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize().background(Color(0xD9020710)).tapOutside(onDismiss).safeDrawingPadding().padding(20.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF0A1A2C)).border(1.dp, Ui.line, RoundedCornerShape(18.dp)).eatTouches()
            .verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun ConfirmDelete(m: AppModel) {
    val close = { if (!m.delBusy) { m.confirmDelete = false; m.delErr = "" } }   // (stays while the account is being deleted)
    Modal(close) {
        Text(T("Delete account"), style = Ui.grotesk(17.sp))
        Text(T("Delete your account and all its data? This cannot be undone."), style = Ui.sans(12.5.sp, 400, Ui.soft).copy(lineHeight = 19.sp))
        if (m.delErr.isNotEmpty()) Text(m.delErr, style = Ui.sans(12.5.sp, 400, Ui.err))
        if (m.delBusy) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Loader() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(T("Cancel"), Modifier.weight(1f), enabled = !m.delBusy, onClick = close)
            Btn(T("Delete"), Modifier.weight(1f), danger = true, enabled = !m.delBusy) { m.deleteAccount() }
        }
    }
}

/** shown for a few seconds while the jet flies: the only thing the finger can do is zoom */
@Composable
fun BoxScope.PinchHint(m: AppModel) {
    AnimatedVisibility(m.pinchHint, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 26.dp, start = 16.dp, end = 16.dp),
        enter = fadeIn(tween(250)) + slideInVertically(tween(250)) { 20 }, exit = fadeOut(tween(250)) + slideOutVertically(tween(250)) { 20 }) {
        Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Ui.glass).border(1.dp, Color(0x6654D9FF), RoundedCornerShape(14.dp)).padding(horizontal = 15.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic("globe", 15.dp, Ui.gold); Spacer(Modifier.width(7.dp))
            Text(T("Pinch to zoom in or out"), style = Ui.sans(12.5.sp, 400))
        }
    }
}
