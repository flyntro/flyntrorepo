package com.flyntro.app.ui

import com.flyntro.app.T
import com.flyntro.app.Th
import com.flyntro.app.I18n

import androidx.compose.ui.focus.focusRequester
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.flyntro.app.AppModel
import com.flyntro.app.data.About
import com.flyntro.app.data.Geo
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val CARD = Color(0xFF0B1626); private val EDGE = Color(0x12FFFFFF); private val SEP = Color(0x0BFFFFFF)
private val GREY = Color(0xFF8AA0B8); private val CYAN = Color(0xFF5FE3FF); private val DIM = Color(0xFF4D6683)

/** Edit profile = idea 5 "Settings-style list" (owner, 2026-12-12; the web #profile is the same): a card with my photo, Preview and
 *  how complete the profile is, the photos (press and hold one to move it), Basics, About you, Trust. Also the first profile of a new account. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoxScope.ProfilePanel(m: AppModel) {
    val open = m.profileOpen
    val d = m.meState.value ?: emptyMap()
    // a new profile: only the first name from the sign-in name (Google gives the full name; other people see this field)
    var name by remember(open) { mutableStateOf((d["name"] as? String) ?: (m.auth.currentUser?.displayName ?: "").trim().split(Regex("\\s+")).first().take(40)) }
    var age by remember(open) { mutableStateOf((d["age"] as? Number)?.toInt()?.toString() ?: "") }
    var gender by remember(open) { mutableStateOf((d["gender"] as? String) ?: "") }
    var bio by remember(open) { mutableStateOf((d["bio"] as? String) ?: "") }
    var about by remember(open) { mutableStateOf(About.of(d)) }
    var a18 by remember(open) { mutableStateOf(false) }; var terms by remember(open) { mutableStateOf(false) }
    var err by remember(open) { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    var pick by remember(open) { mutableStateOf<String?>(null) }; var leave by remember(open) { mutableStateOf(false) }
    val state = { listOf(name.trim(), age, gender, bio.trim(), about.copy(work = about.work.trim(), talk = about.talk.trim())).toString() }
    val start = remember(open) { state() }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val close = { if (!m.profileFirst && state() != start) leave = true else m.profileOpen = false }
    val save = {
        busy = true; err = T("Saving…")
        scope.launch { val e = m.saveProfile(name.trim(), age.toIntOrNull(), gender, bio, about, a18, terms); err = e ?: ""; busy = false; if (e == null) m.act.hideKeyboard() else scroll.animateScrollTo(scroll.maxValue) }
        Unit
    }
    // the draft as a person: Preview shows my profile the way others will see it, before saving
    val draft = {
        val x = HashMap<String, Any?>(d); x["name"] = name.trim().ifEmpty { T("You") }; x["age"] = age.toIntOrNull() ?: 0; x["gender"] = gender.ifEmpty { d["gender"] as? String ?: "m" }
        x["bio"] = bio.trim(); x["pics"] = m.myPics.toList(); x.putAll(About.data(about, ""))
        m.myPlace?.let { x["city"] = it.city; x["country"] = it.country; x["lat"] = it.lat; x["lng"] = it.lng }
        m.uid?.let { m.toPerson(it, x) }
    }
    if (open) androidx.activity.compose.BackHandler(m.gallery == null && !m.verifyOpen && m.tickInfo == null) { when { pick != null -> pick = null; leave -> leave = false; m.profileFirst -> {}; else -> close() } }
    AnimatedVisibility(open, Modifier.fillMaxSize(), enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(Color(0xFF06101D)).background(Brush.radialGradient(listOf(Color(0xFF12305A), Color.Transparent), center = Offset(1300f, 0f), radius = 1500f)).eatTouches(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding().navigationBarsPadding()) {
                CollapsePage(if (m.profileFirst) T("Create your profile") else T("Edit profile"), if (m.profileFirst) null else ({ close() }), Modifier.weight(1f), scroll = scroll, bottomPad = 20.dp, right = {
                    Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF5FF0FF), Color(0xFF3A8BFF)))).graphicsLayer { alpha = if (busy) 0.5f else 1f }
                        .tap(!busy) { save() }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text(T("Save"), style = Ui.sans(14.sp, 800, Color(0xFF04121F))) }
                }) {
                    // ---- me + Preview + how complete ----
                    val nPics = m.myPics.count { it > 0 }
                    val steps = listOf(nPics > 0, nPics >= 3, bio.isNotBlank(), about.langs.isNotEmpty(), about.ints.isNotEmpty(), about.here.isNotEmpty(), d["vf"] == true)
                    val done = steps.count { it }; val pct = Math.round(done * 100f / steps.size); val left = steps.size - done
                    PfCard(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF142134))) { draft()?.let { Avatar(it, 52.dp) } }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(name.trim().ifEmpty { T("Your name") } + if (age.isNotEmpty()) ", $age" else "", style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 18.sp, color = Ui.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                                    NameTick({ m.tickInfo = it }, m.uid, d["vf"] == true, name, 18.dp)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val pl = m.myPlace
                                    Text(if (pl != null) pl.city + if (pl.country.isNotEmpty()) ", " + I18n.cName(pl.country) else "" else T("Finding your city…"), style = Ui.sans(13.sp, 400, GREY), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                                    if (pl != null && Geo.flagUrl(pl.country) != null) { Spacer(Modifier.width(6.dp)); Flag(pl.country, 12.dp) }
                                }
                            }
                            Row(Modifier.clip(RoundedCornerShape(10.dp)).tap { draft()?.let { m.gallery = it } }.padding(start = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Ic("eye", 17.dp, CYAN); Spacer(Modifier.width(5.dp)); Text(T("Preview"), style = Ui.sans(13.sp, 600, CYAN))
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp)) {
                            Text(Th("Profile <b>{n} %</b> complete", "n" to pct), style = Ui.sans(13.sp, 400, Ui.text), modifier = Modifier.weight(1f))
                            Text(if (left == 0) T("All done") else (if (left == 1) T("1 thing left") else T("{n} things left", "n" to left)), style = Ui.sans(13.sp, 400, GREY))
                        }
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF1A2A40))) {
                            Box(Modifier.fillMaxWidth(pct.coerceAtLeast(4) / 100f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF5FF0FF), Color(0xFF3A8BFF)))))
                        }
                    }
                    // ---- photos ----
                    PfLabel(T("Photos · {n} of 4", "n" to nPics))
                    PfCard(Modifier.padding(12.dp)) { PhotoRow(m) }
                    // (placed under the card so the hint and the rule stay inside it)
                    // ---- basics ----
                    PfLabel(T("Basics"))
                    PfCard {
                        InputRow("user", T("First name"), name, { name = it.take(40) })
                        InputRow("cake", T("Age"), age, { age = it.filter { c -> c.isDigit() }.take(2) }, keyboard = KeyboardType.Number)
                        PRow("gender", T("I am")) {
                            Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF06101D)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for ((k, t) in listOf("f" to T("Woman"), "m" to T("Man"))) {
                                    val on = gender == k; val sh = RoundedCornerShape(8.dp)
                                    Box(Modifier.clip(sh).background(if (on) Color(0x2628D3FF) else Color.Transparent).border(1.dp, if (on) Color(0x885FE3FF) else Color.Transparent, sh).tap { gender = k }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                                        Text(t, style = Ui.sans(13.sp, 600, if (on) Color.White else GREY))
                                    }
                                }
                            }
                        }
                        PRow("pin", T("City"), T("From your location, updates by itself")) {
                            m.myPlace?.let { pl -> Text(pl.city, style = Ui.sans(14.sp, 400, GREY), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp)); if (Geo.flagUrl(pl.country) != null) { Spacer(Modifier.width(5.dp)); Flag(pl.country, 13.dp) } }
                            Spacer(Modifier.width(6.dp)); Ic("lock", 16.dp, DIM)
                        }
                        PRow("home", T("From"), T("Where you grew up (if different)"), onClick = { pick = "from" }) { CountryValue(about.from) }
                        PRow("work", T("Work or study"), onClick = { pick = "work" }, sep = false) { if (about.work.isEmpty()) AddText() else Text(about.work, style = Ui.sans(14.sp, 400, GREY), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp)) }
                    }
                    // ---- about you ----
                    PfLabel(T("About you"))
                    PfCard {
                        TextRow("chat", T("About you"), bio) { pick = "bio" }
                        PRow("lang", T("Languages I speak"), onClick = { pick = "langs" }, sep = about.langs.isEmpty()) { if (about.langs.isEmpty()) AddText() }
                        Chips(About.byKey(About.LANGS, about.langs))
                        PRow("spark", T("Interests"), onClick = { pick = "ints" }, sep = about.ints.isEmpty()) { if (about.ints.isEmpty()) AddText() }
                        Chips(About.byKey(About.INTS, about.ints))
                        PRow("hand", T("Here to"), onClick = { pick = "here" }, sep = about.here.isEmpty()) { if (about.here.isEmpty()) AddText() }
                        Chips(About.byKey(About.HERE, about.here))
                        TextRow("bulb", T("I’d like to talk about"), about.talk, last = true) { pick = "talk" }
                    }
                    // ---- trust (the blue tick needs a saved profile) ----
                    if (!m.profileFirst) {
                        PfLabel(T("Trust"))
                        PfCard {
                            val vf = d["vf"] == true; val vr = d["vr"] != null
                            PRow("vcheck", T("Verified profile"), if (vf) T("People see the blue tick next to your name") else if (vr) T("In review: you changed your photos") else T("One quick selfie gets you the blue tick"),
                                onClick = { if (vf) m.tickInfo = "v" to name else m.openVerify() }, chev = false, sep = false) {
                                if (vf) VTick(20.dp) else Text(if (vr) T("In review") else T("Verify"), style = Ui.sans(14.sp, 600, if (vr) GREY else CYAN))
                            }
                        }
                    }
                    if (m.profileFirst) {
                        Spacer(Modifier.height(16.dp))
                        CheckRow(a18, { a18 = it }) { Text(Th("I confirm that I am <b>18 years old or older</b>."), style = Ui.sans(12.5.sp, 400, Ui.soft)) }
                        Spacer(Modifier.height(10.dp))
                        CheckRow(terms, { terms = it }) { LegalText({ m.act.openUrl(AppModel.SITE + "terms") }, { m.act.openUrl(AppModel.SITE + "privacy") }) }
                    }
                    val e2 = listOf(err, m.picErr).filter { it.isNotEmpty() }.joinToString("\n")
                    Text(e2, style = Ui.sans(12.5.sp, 400, Ui.err), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp).defaultMinSize(minHeight = 16.dp))
                    if (m.profileFirst) FlyButton(T("CREATE MY PROFILE"), "check", Modifier.fillMaxWidth(), enabled = !busy) { save() }
                    Text(T("Other people who use Flyntro see your first name, age, city, photos and what you write here. Only signed-in Flyntro users can see your photos. Your city is found from your device location and updates by itself when you move. Only your city is shown, never your exact position."),
                        style = Ui.sans(11.5.sp, 400, Color(0xFF6D8299)).copy(lineHeight = 16.sp), modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp))
                }
            }
        }
    }
    pick?.let { f ->
        when (f) {
            "work" -> TextSheet("work", T("Work or study"), T("Your job or what you study, for example: Nurse, Architect, Law student."), about.work, 60, false, { about = about.copy(work = it) }) { pick = null }
            "bio" -> TextSheet("chat", T("About you"), T("A few words about you: what you enjoy, places you have been, what you would like to find here."), bio, 160, true, { bio = it }) { pick = null }
            "talk" -> TextSheet("bulb", T("I’d like to talk about"), T("Things you enjoy talking about, for example: old movies, football, food from home."), about.talk, 80, false, { about = about.copy(talk = it) }) { pick = null }
            else -> PickSheet(f, about, { about = it }) { pick = null }
        }
    }
    if (leave) LeaveSheet({ leave = false }) { leave = false; m.profileOpen = false }
}

/** "MAIN" on the first photo: one line in every language; a long word (da HOVEDBILLEDE) gets tighter letters and, if still too wide, a little smaller */
@Composable internal fun BoxScope.MainLabel() {
    val t = T("MAIN")
    Text(t, style = Ui.sans(9.sp, 700, Color.White, if (t.length > 9) 0.4.sp else 1.3.sp), maxLines = 1, softWrap = false,
        modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).fitWidth().clip(RoundedCornerShape(99.dp)).background(Color(0xCC06101D)).padding(horizontal = 6.dp, vertical = 2.dp))
}

/** draws what follows a little smaller (from its bottom left corner) when it is wider than the room it gets, instead of wrapping it */
internal fun Modifier.fitWidth() = layout { m, c ->
    val p = m.measure(c.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    if (!c.hasBoundedWidth || p.width <= c.maxWidth) layout(p.width, p.height) { p.place(0, 0) }
    else {
        val k = c.maxWidth.toFloat() / p.width
        layout(c.maxWidth, p.height) { p.placeWithLayer(0, 0) { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 1f) } }
    }
}

@Composable internal fun PfLabel(t: String) = Text(I18n.up(t), style = Ui.sans(11.5.sp, 600, GREY, 2.sp), modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 8.dp))

@Composable internal fun PfCard(inner: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val sh = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(sh).background(CARD).border(1.dp, EDGE, sh).then(inner), content = content)
}

@Composable internal fun IconBox(ic: String) = Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x1A28D3FF)), contentAlignment = Alignment.Center) { if (ic == "vcheck") VTick(18.dp) else Ic(ic, 18.dp, CYAN) }
@Composable internal fun Sep() = Box(Modifier.fillMaxWidth().height(1.dp).background(SEP))
@Composable internal fun AddText() = Text(T("Add"), style = Ui.sans(14.sp, 600, CYAN))

@Composable internal fun CountryValue(c: String) {
    if (c.isEmpty()) AddText() else { Text(c, style = Ui.sans(14.sp, 400, GREY), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp)); if (Geo.flagUrl(c) != null) { Spacer(Modifier.width(6.dp)); Flag(c, 13.dp) } }
}

/** one line: icon, label (+ small text), the value on the right, an arrow when it opens something */
@Composable internal fun PRow(ic: String, t: String, sub: String? = null, onClick: (() -> Unit)? = null, chev: Boolean = onClick != null, sep: Boolean = true, value: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp).then(if (onClick != null) Modifier.tap { onClick() } else Modifier).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBox(ic); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(t, style = Ui.sans(15.sp, 400, Ui.text)); if (sub != null) Text(sub, style = Ui.sans(12.sp, 400, GREY)) }
        Spacer(Modifier.width(8.dp)); value()
        if (chev) { Spacer(Modifier.width(6.dp)); Ic("chev", 16.dp, DIM) }
    }
    if (sep) Sep()
}

/** a line whose value is typed right in it (right-aligned; "Add" in cyan while empty) */
@Composable internal fun InputRow(ic: String, t: String, v: String, set: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text, last: Boolean = false) {
    PRow(ic, t, sep = !last) {
        BasicTextField(v, set, Modifier.widthIn(min = 60.dp, max = 180.dp), singleLine = true, textStyle = Ui.sans(15.sp, 400, Ui.text).copy(textAlign = TextAlign.End),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = if (keyboard == KeyboardType.Text) androidx.compose.ui.text.input.KeyboardCapitalization.Sentences else androidx.compose.ui.text.input.KeyboardCapitalization.None),
            cursorBrush = SolidColor(CYAN), decorationBox = { inner -> Box(contentAlignment = Alignment.CenterEnd) { if (v.isEmpty()) Text(T("Add"), style = Ui.sans(15.sp, 600, CYAN)); inner() } })
    }
}

/** a line that opens the text sheet: the text (2 lines) under the label, "Add" while empty */
@Composable internal fun TextRow(ic: String, t: String, v: String, last: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp).tap { onClick() }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBox(ic); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t, style = Ui.sans(15.sp, 400, Ui.text))
            if (v.isNotBlank()) Text(v, style = Ui.sans(13.sp, 400, Color(0xFFC5D3E2)), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.width(8.dp)); if (v.isBlank()) AddText()
        Spacer(Modifier.width(6.dp)); Ic("chev", 16.dp, DIM)
    }
    if (!last) Sep()
}

/** a label, then a text box under it (no longer used on the page: the text sheet replaced it) */
@Composable internal fun TextBlock(ic: String, t: String, v: String, set: (String) -> Unit, max: Int, hint: String, minH: Int = 0, last: Boolean = false) {
    PRow(ic, t, sep = false) { if (v.isNotEmpty() || max == 160) Text("${v.length}/$max", style = Ui.sans(11.sp, 400, Color(0xFF6D8299))) }
    val sh = RoundedCornerShape(12.dp)
    BasicTextField(v, set, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp).fillMaxWidth().heightIn(min = minH.dp).clip(sh).background(Color(0x08FFFFFF)).border(1.dp, Color(0x12FFFFFF), sh).padding(horizontal = 12.dp, vertical = 10.dp),
        textStyle = Ui.sans(14.sp, 400, Color(0xFFC5D3E2)).copy(lineHeight = 20.sp), cursorBrush = SolidColor(CYAN), singleLine = max < 100,
        keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
        decorationBox = { inner -> Box { if (v.isEmpty()) Text(hint, style = Ui.sans(14.sp, 400, Color(0xFF5C6F84))); inner() } })
    if (!last) Sep()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Chips(items: List<About.Item>) {
    if (items.isEmpty()) return
    FlowRow(Modifier.fillMaxWidth().padding(start = 58.dp, end = 14.dp, bottom = 13.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { ChipView(it, true) }
    }
    Sep()
}
@Composable internal fun ChipView(x: About.Item, on: Boolean, big: Boolean = false, dim: Boolean = false, onClick: (() -> Unit)? = null) {
    val sh = RoundedCornerShape(99.dp)
    Row(Modifier.graphicsLayer { alpha = if (dim) 0.4f else 1f }.clip(sh).background(if (on) Color(0x1F28D3FF) else Color(0xFF121D2E)).border(1.dp, if (on) Color(0x885FE3FF) else Color(0x1AFFFFFF), sh)
        .then(if (onClick != null) Modifier.tap { onClick() } else Modifier).padding(horizontal = if (big) 13.dp else 10.dp, vertical = if (big) 8.dp else 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (x.flag.isNotEmpty()) { AsyncImage("https://flagcdn.com/w40/${x.flag}.png", null, Modifier.size(16.dp, 11.dp).clip(RoundedCornerShape(2.dp)), contentScale = ContentScale.Crop); Spacer(Modifier.width(5.dp)) }
        else if (x.e.isNotEmpty()) Text(x.e + " ", style = Ui.sans(if (big) 14.sp else 12.5.sp))
        Text(x.n, style = Ui.sans(if (big) 14.sp else 12.5.sp, 400, Ui.text))
    }
}

/** the 4 photos: tap = add or change, X = remove, press and hold = move it (the first one is the main photo) */
@Composable internal fun PhotoRow(m: AppModel) {
    var drag by remember { mutableStateOf<Int?>(null) }; var dx by remember { mutableFloatStateOf(0f) }; var dy by remember { mutableFloatStateOf(0f) }
    var tileW by remember { mutableFloatStateOf(1f) }; var lastDrag by remember { mutableLongStateOf(0L) }
    val gap = with(LocalDensity.current) { 7.dp.toPx() }
    val haptic = LocalHapticFeedback.current
    val n = m.myPics.count { it > 0 }
    val target = drag?.let { (it + (dx / (tileW + gap)).roundToInt()).coerceIn(0, (n - 1).coerceAtLeast(0)) }
    val mainSlot = m.myPics.indexOfFirst { it > 0 }
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        for (i in 0 until 4) {
            val v = m.myPics[i]; val sh = RoundedCornerShape(14.dp); val dragging = drag == i
            Box(Modifier.weight(1f).aspectRatio(0.75f).onSizeChanged { tileW = it.width.toFloat() }.zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { if (dragging) { translationX = dx; translationY = dy; scaleX = 1.06f; scaleY = 1.06f; shadowElevation = 16f } }
                .clip(sh).background(Color(0xFF121D2E))
                .border(if (target == i && !dragging) 2.dp else 1.dp, when { target == i && !dragging -> CYAN; v > 0 -> Color(0x26FFFFFF); else -> Color(0x40FFFFFF) }, sh)
                .then(if (v > 0 && n > 1) Modifier.pointerInput(i, n) {
                    detectDragGesturesAfterLongPress(onDragStart = { if (!m.picBusy.any { b -> b }) { drag = i; dx = 0f; dy = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) } },
                        onDragEnd = { val from = drag; val t = (from?.let { f -> (f + (dx / (tileW + gap)).roundToInt()).coerceIn(0, (n - 1).coerceAtLeast(0)) }); drag = null; lastDrag = System.currentTimeMillis(); if (from != null && t != null && t != from) m.movePic(from, t) },
                        onDragCancel = { drag = null; lastDrag = System.currentTimeMillis() }) { ch, o -> if (drag != null) { ch.consume(); dx += o.x; dy += o.y } }
                } else Modifier)
                .tap { if (drag == null && System.currentTimeMillis() - lastDrag > 400) m.pickPic(i) }, contentAlignment = Alignment.Center) {
                if (v > 0) {
                    PicImage(m.uid ?: "", i, v, Modifier.matchParentSize())
                    Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(24.dp).clip(CircleShape).background(Color(0xCC06101D)).tap { m.removePic(i) }, contentAlignment = Alignment.Center) { Ic("x", 13.dp, Color.White) }
                    if (i == mainSlot) MainLabel()
                } else Ic("plus", 22.dp, Color(0xFF9FB3C8))
                if (m.picBusy[i]) Box(Modifier.matchParentSize().background(Color(0xA0020710)), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(Modifier.size(24.dp), color = Ui.acc, strokeWidth = 2.5.dp) }
            }
        }
    }
    Text(if (n > 1) T("The first photo is your main photo. Press and hold a photo to move it.") else T("The first photo is your main photo. Tap a box to add a photo."),
        style = Ui.sans(12.sp, 400, GREY).copy(lineHeight = 17.sp), modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
    Row(verticalAlignment = Alignment.Top) {
        Ic("shield", 16.dp, Color(0xFFFFD47A)); Spacer(Modifier.width(7.dp))
        Text(Th("<b>Only photos of you.</b> Nobody else may be in them: no friends, no children, no famous people.", bold = androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = Color(0xFFFFE7A3))),
            style = Ui.sans(12.sp, 400, Color(0xFFFFD47A)).copy(lineHeight = 17.sp))
    }
}

/** the sheet that picks: a country (From, Next place), languages (up to 5, with search), interests (up to 6), here to (up to 3) */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun BoxScope.PickSheet(f: String, about: About.Me, set: (About.Me) -> Unit, close: () -> Unit) {
    val one = f == "from" || f == "next"
    val max = when (f) { "langs" -> About.MAX_LANGS; "ints" -> About.MAX_INTS; "here" -> About.MAX_HERE; else -> 1 }
    val chips = f == "ints" || f == "here"
    val sel = remember(f) { mutableStateListOf<String>().also { it.addAll(when (f) { "from" -> listOf(about.from).filter { s -> s.isNotEmpty() }; "next" -> listOf(about.next).filter { s -> s.isNotEmpty() }; "langs" -> about.langs; "ints" -> about.ints; else -> about.here }) } }
    var q by remember(f) { mutableStateOf("") }
    val done = { if (!one) set(when (f) { "langs" -> about.copy(langs = sel.toList()); "ints" -> about.copy(ints = sel.toList()); else -> about.copy(here = sel.toList()) }); close() }
    val sw = rememberSwipeDown(true) { done() }
    var shown by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { shown = true }
    androidx.activity.compose.BackHandler { done() }
    Box(Modifier.matchParentSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { done() } })
    AnimatedVisibility(shown, Modifier.align(Alignment.BottomCenter).statusBarsPadding().imePadding(), enter = slideInVertically(tween(300)) { it }) {
        val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).clip(shape).background(CARD).border(1.dp, Color(0x5528D3FF), shape).eatTouches().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().swipeDownGrip(sw).padding(top = 10.dp, bottom = 14.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D))) }
            val (h, p) = when (f) {
                "from" -> T("Where are you from?") to T("The country where you grew up, if it is not the one you live in now.")
                "next" -> T("Next place I want to see") to T("A country you dream of visiting. People from there may tell you about it.")
                "langs" -> T("Languages I speak") to T("Up to 5. People can find someone to practice with.")
                "ints" -> T("Interests") to T("Pick up to 6. Good ways to start a chat.")
                else -> T("Here to") to T("Up to 3. What you would like from Flyntro.")
            }
            Text(h, style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 18.sp, color = Ui.text), textAlign = TextAlign.Center)
            Text(p, style = Ui.sans(13.sp, 400, GREY), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            val toggle = { k: String -> if (sel.contains(k)) sel.remove(k) else if (sel.size < max) sel.add(k) }
            if (chips) {
                val list = if (f == "ints") About.INTS else About.HERE
                FlowRow(Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { x -> val on = sel.contains(x.k); ChipView(x, on, big = true, dim = !on && sel.size >= max) { toggle(x.k) } }
                }
            } else {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF121D2E)).border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ic("search", 17.dp, Color(0xFF6D8299)); Spacer(Modifier.width(8.dp))
                    BasicTextField(q, { q = it.take(40) }, Modifier.weight(1f).padding(vertical = 12.dp), singleLine = true, textStyle = Ui.sans(15.sp, 400, Ui.text), cursorBrush = SolidColor(CYAN),
                        decorationBox = { inner -> Box { if (q.isEmpty()) Text(if (f == "langs") T("Search a language") else T("Search a country"), style = Ui.sans(15.sp, 400, Color(0xFF6D8299))); inner() } })
                }
                Spacer(Modifier.height(6.dp))
                val ql = q.trim().lowercase()
                val items: List<About.Item> = if (one) I18n.sortedCountries().map { About.Item(it, it, kind = 2) }.filter { ql.isEmpty() || (it.n + " " + it.en).lowercase().contains(ql) }
                    else About.LANGS.filter { ql.isEmpty() || (it.n + " " + it.en + " " + it.nat).lowercase().contains(ql) }
                LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 430.dp)) {
                    if (one && sel.isNotEmpty() && ql.isEmpty()) item { Row(Modifier.fillMaxWidth().tap { set(if (f == "from") about.copy(from = "") else about.copy(next = "")); close() }.padding(vertical = 13.dp, horizontal = 4.dp)) { Text(T("Remove"), style = Ui.sans(15.sp, 400, Ui.err)) }; Sep() }
                    if (items.isEmpty()) item { Text(T("Nothing found"), style = Ui.sans(13.sp, 400, GREY), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(18.dp)) }
                    items(items, key = { it.k }) { x ->
                        val on = sel.contains(x.k); val dim = !one && !on && sel.size >= max
                        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = if (dim) 0.4f else 1f }.tap {
                            if (one) { set(if (f == "from") about.copy(from = x.k) else about.copy(next = x.k)); close() } else toggle(x.k)
                        }.padding(vertical = 12.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (one) { if (Geo.flagUrl(x.k) != null) Flag(x.k, 15.dp) else Spacer(Modifier.width(22.dp)) }
                            else AsyncImage("https://flagcdn.com/w40/${x.flag}.png", null, Modifier.size(22.dp, 15.dp).clip(RoundedCornerShape(2.dp)), contentScale = ContentScale.Crop)
                            Spacer(Modifier.width(12.dp))
                            // name (+ native name) take the free space, so every box sits at the same place on the right
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Text(x.n, style = Ui.sans(15.sp, 400, Ui.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                                if (x.nat.isNotEmpty() && x.nat != x.n) { Spacer(Modifier.width(6.dp)); Text(x.nat, style = Ui.sans(12.sp, 400, GREY), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false)) }
                            }
                            Spacer(Modifier.width(12.dp))
                            val sh = RoundedCornerShape(7.dp)
                            Box(Modifier.size(22.dp).clip(sh).background(if (on) Color(0xFF28D3FF) else Color.Transparent).border(1.5.dp, if (on) Color(0xFF28D3FF) else Color(0x33FFFFFF), sh), contentAlignment = Alignment.Center) { if (on) Ic("check", 14.dp, Color(0xFF04121F)) }
                        }
                        Sep()
                    }
                }
            }
            if (!one) {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF28D3FF), Color(0xFF3A6DF0)))).tap { done() }, contentAlignment = Alignment.Center) {
                    Text(T("DONE") + if (sel.isNotEmpty()) " · " + T("{n} SELECTED", "n" to sel.size) else "", style = Ui.sans(14.sp, 700, Color(0xFF04121F), 1.sp))
                }
            }
        }
    }
}

/** Work or study: typed in its own box in a small sheet above the keyboard (not inside the row) */
@Composable internal fun BoxScope.TextSheet(ic: String, title: String, sub: String, v0: String, max: Int, multi: Boolean, set: (String) -> Unit, close: () -> Unit) {
    var v by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(v0, androidx.compose.ui.text.TextRange(v0.length))) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val done = { set((if (multi) v.text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n") else v.text.replace(Regex("\\s+"), " ")).trim().take(max)); kb?.hide(); close() }
    val sw = rememberSwipeDown(true) { done() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(80); try { focus.requestFocus() } catch (e: Exception) {} }
    androidx.activity.compose.BackHandler { done() }
    Box(Modifier.matchParentSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { done() } })
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    Column(Modifier.align(Alignment.BottomCenter).imePadding().widthIn(max = 480.dp).fillMaxWidth().swipeDownMove(sw).clip(shape).background(CARD).border(1.dp, Color(0x5528D3FF), shape).eatTouches().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().swipeDownGrip(sw).padding(top = 10.dp, bottom = 14.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D))) }
        Text(title, style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 18.sp, color = Ui.text), textAlign = TextAlign.Center)
        Text(sub, style = Ui.sans(13.sp, 400, GREY), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF121D2E)).border(1.dp, Color(0x5528D3FF), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp), verticalAlignment = if (multi) Alignment.Top else Alignment.CenterVertically) {
            Ic(ic, 17.dp, Color(0xFF6D8299), Modifier.padding(top = if (multi) 16.dp else 0.dp)); Spacer(Modifier.width(8.dp))
            BasicTextField(v, { if (it.text.length <= max) v = it }, Modifier.weight(1f).focusRequester(focus).padding(vertical = 14.dp).then(if (multi) Modifier.heightIn(min = 96.dp) else Modifier), singleLine = !multi,
                textStyle = Ui.sans(16.sp, 400, Ui.text), cursorBrush = SolidColor(CYAN),
                keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, imeAction = if (multi) androidx.compose.ui.text.input.ImeAction.Default else androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { done() }),
                decorationBox = { inner -> Box { if (v.text.isEmpty()) Text(T("Type here"), style = Ui.sans(16.sp, 400, Color(0xFF5C6F84))); inner() } })
            Spacer(Modifier.width(8.dp)); Text("${v.text.length}/$max", modifier = Modifier.padding(top = if (multi) 17.dp else 0.dp), style = Ui.sans(11.sp, 400, Color(0xFF6D8299)))
        }
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF28D3FF), Color(0xFF3A6DF0)))).tap { done() }, contentAlignment = Alignment.Center) {
            Text(T("DONE"), style = Ui.sans(14.sp, 700, Color(0xFF04121F), 1.sp))
        }
    }
}

/** back with changes that are not saved: ask first */
@Composable internal fun BoxScope.LeaveSheet(stay: () -> Unit, leave: () -> Unit) {
    androidx.activity.compose.BackHandler { stay() }
    Box(Modifier.matchParentSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { stay() } })
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 480.dp).fillMaxWidth().clip(shape).background(CARD).border(1.dp, Color(0x5528D3FF), shape).eatTouches().navigationBarsPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0x3328D3FF), Color(0x333A6DF0)))), contentAlignment = Alignment.Center) { Ic("pen", 24.dp, Color(0xFF28D3FF)) }
        Spacer(Modifier.height(10.dp))
        Text(T("Leave without saving?"), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text))
        Text(T("Your changes to your profile are not saved yet."), style = Ui.sans(13.sp, 400, GREY), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
        Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF28D3FF), Color(0xFF3A6DF0)))).tap { stay() }, contentAlignment = Alignment.Center) {
            Text(T("KEEP EDITING"), style = Ui.sans(14.sp, 700, Color(0xFF04121F), 1.sp))
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).tap { leave() }.padding(12.dp), contentAlignment = Alignment.Center) { Text(T("Leave without saving"), style = Ui.sans(14.sp, 600, Ui.err)) }
    }
}
