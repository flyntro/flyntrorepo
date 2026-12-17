package com.flyntro.app.ui

import com.flyntro.app.T

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.asImageBitmap
import com.flyntro.app.Admin
import com.flyntro.app.AppModel
import com.flyntro.app.data.Photos

// Moderation screens, the same as the web app: BanGate (#banGate), WarnSheet (#warnSheet), the Admin page (#adminPanel), one person (#admUser), the question sheet (#admAsk)

private val soft = Color(0xFF8AA0B8)
private val dimText = Color(0xFF6F86A0)
private fun tagColors(k: String): Pair<Color, Color> = when (k) {
    "red" -> Color(0x22FF4D6D) to Color(0xFFFF8AA0)
    "ylw" -> Color(0x22FFC94D) to Color(0xFFFFD47A)
    "grn" -> Color(0x222ECC71) to Color(0xFF7BE0A5)
    "blu" -> Color(0x2228D3FF) to Color(0xFF7FE6FF)
    else -> Color(0x10FFFFFF) to Color(0xFFB5C6D8)
}
@Composable
private fun Tag(t: String, k: String) {
    val (bg, fg) = tagColors(k)
    Text(t, style = Ui.sans(10.5.sp, 600, fg), maxLines = 1, modifier = Modifier.padding(end = 4.dp, top = 4.dp).clip(RoundedCornerShape(99.dp)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp))
}

/** a full page (Admin, Person) with a back button */
@Composable
private fun AdmPage(open: Boolean, title: String, badge: Boolean, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(open, Modifier.fillMaxSize(), enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
        androidx.activity.compose.BackHandler(open) { onBack() }
        Box(Modifier.fillMaxSize().background(Color(0xFF06101D)).background(Brush.radialGradient(listOf(Color(0xFF3A1630), Color.Transparent), center = Offset(0f, 0f), radius = 1400f)).eatTouches()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).navigationBarsPadding().imePadding()) {
                CollapsePage(title, onBack, Modifier.weight(1f), barColor = Color(0xFF1A0F22), titleExtra = if (!badge) null else ({
                    Spacer(Modifier.width(8.dp))
                    Text(T("ONLY YOU"), style = Ui.sans(10.sp, 700, Color(0xFFFF8AA0), 1.5.sp), modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0x22FF4D6D)).border(1.dp, Color(0x55FF4D6D), RoundedCornerShape(99.dp)).padding(horizontal = 9.dp, vertical = 4.dp))
                }), content = content)
            }
        }
    }
}

@Composable
private fun PersonRow(a: Admin, r: Admin.ARow, last: Boolean) {
    val pr = if (r.icon == null) a.profOf(r.uid) else null
    val age = (pr?.d?.get("age") as? Number)?.toInt()
    AdmRowView(pr?.p, if (r.icon != null) r.title else if (pr == null) "\u2026" else pr.p.name + if (age != null) ", $age" else "",
        if (r.icon != null) r.sub else if (pr?.d == null) r.uid else listOf(pr.p.city, pr.p.country).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { "\u2014" },
        r.tags, r.note, r.time, r.count, r.countRed, r.icon, last, if (r.fid.isNotEmpty()) ({ a.delFeedback(r) }) else null) { if (r.uid.isNotEmpty()) a.openUser(r.uid) }
}
/** one row of the Admin lists: a person (avatar, name, flag, city, tags, note) or a history entry (icon) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdmRowView(p: com.flyntro.app.data.Person?, title: String, sub: String, tags: List<Pair<String, String>>, note: String, time: String, count: Int, countRed: Boolean, icon: String?, last: Boolean, onDel: (() -> Unit)? = null, onClick: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Ic(icon, 20.dp, Color(0xFF28D3FF)); Spacer(Modifier.width(12.dp)) }
            else { if (p != null) Avatar(p, 44.dp) else Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF162740))); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = Ui.sans(15.sp, 700), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                    if (icon == null && p != null && p.country.isNotEmpty()) { Spacer(Modifier.width(5.dp)); Flag(p.country, 12.dp) }
                }
                if (sub.isNotEmpty()) Text(sub, style = Ui.sans(12.sp, 400, soft), maxLines = if (icon != null) 4 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                if (tags.isNotEmpty()) FlowRow { tags.forEach { (t, k) -> Tag(t, k) } }
                if (note.isNotEmpty()) Text(note, style = Ui.sans(12.sp, 400, soft), modifier = Modifier.padding(top = 3.dp))
            }
            if (time.isNotEmpty()) { Spacer(Modifier.width(8.dp)); Text(time, style = Ui.sans(11.5.sp, 400, dimText), modifier = Modifier.align(Alignment.Top).padding(top = 3.dp)) }
            if (onDel != null) Box(Modifier.align(Alignment.Top).padding(start = 6.dp).size(32.dp).clip(CircleShape).tap(onClick = onDel), contentAlignment = Alignment.Center) { Ic("trash", 16.dp, soft) }
            if (count > 0) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.heightIn(min = 26.dp).widthIn(min = 26.dp).clip(RoundedCornerShape(13.dp)).background(if (countRed) Color(0xFFFF4D6D) else Color(0xFF24364D)).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                    Text(count.toString(), style = Ui.sans(12.sp, 700, if (countRed) Color.White else Color(0xFFB5C6D8)))
                }
            }
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x0AFFFFFF)))
    }
}
/** the four numbers and the tabs on top of the Admin page */
@Composable
internal fun AdmTop(stats: List<String>, tab: String, appCheck: Pair<Boolean, String>?, onTab: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(T("People"), T("Searching##now"), T("Open reports"), T("Closed##accounts")).forEachIndexed { i, l ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0x08FFFFFF)).border(1.dp, Color(0x10FFFFFF), RoundedCornerShape(14.dp)).padding(vertical = 10.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stats[i], style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 19.sp, color = Ui.text))
                Text(l, style = Ui.sans(10.5.sp, 400, soft), maxLines = 1)
            }
        }
    }
    // App Check diagnostic: green = this phone gets a real token, red = the error (Play Integrity code)
    val ok = appCheck?.first ?: true; val acc = if (ok) Color(0xFF7FF0B0) else Color(0xFFFF9A9A)
    Text("App Check (Android): " + (appCheck?.second ?: T("checking…")), style = Ui.sans(12.sp, 600, acc),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(acc.copy(alpha = .08f)).border(1.dp, acc.copy(alpha = .25f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("reports" to T("Reports"), "verify" to T("Verify##tab"), "people" to T("People"), "warned" to T("Warned"), "closed" to T("Closed##accounts"), "feedback" to T("Feedback"), "log" to T("History##log")).forEach { (k, l) ->
            val on = tab == k
            Text(l, style = Ui.sans(13.sp, 600, if (on) Color(0xFF06101D) else Color(0xFFB5C6D8)), modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Color(0xFFE8F1FB) else Color(0x08FFFFFF))
                .border(1.dp, if (on) Color(0xFFE8F1FB) else Color(0x14FFFFFF), RoundedCornerShape(99.dp)).tap { onTab(k) }.padding(horizontal = 13.dp, vertical = 8.dp))
        }
    }
}

@Composable
fun BoxScope.AdminPanel(m: AppModel) {
    val a = m.admin
    AdmPage(a.open, T("Admin"), true, { a.open = false }) {
        AdmTop(a.stats, a.tab, a.appCheck) { a.pickTab(it) }
        if (a.tab == "reports") Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(T("Show handled and reported once"), style = Ui.sans(12.5.sp, 400, soft)); Spacer(Modifier.width(8.dp))
            Box(Modifier.tap { a.toggleDone() }) { SSwitch(a.showDone) }
        }
        if (a.tab == "people") Field(a.query, { a.search(it) }, T("Search a first name or paste a user ID"), Modifier.padding(bottom = 12.dp))
        if (a.tab == "people" && a.query.isBlank() && a.rows.isNotEmpty()) Text(T("Recently active"), style = Ui.sans(13.sp, 600, soft), modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        if (a.rows.isNotEmpty()) SGroup(null) { a.rows.forEachIndexed { i, r -> key(r.uid + i) { PersonRow(a, r, i == a.rows.size - 1) } } }
        if (a.listMsg.isNotEmpty()) Text(a.listMsg, style = Ui.sans(13.sp, 400, dimText), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(22.dp))
        if (a.moreReports && a.tab == "reports") Text(T("Load older reports"), style = Ui.sans(13.sp, 600, Color(0xFF28D3FF)), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().tap { a.loadOlder() }.padding(12.dp))
        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoxScope.AdmUserPanel(m: AppModel) {
    val a = m.admin
    AdmPage(a.userOpen, T("Person"), false, { a.closeUser() }) {
        val u = a.user
        if (u == null) { Text(a.userMsg, style = Ui.sans(13.sp, 400, dimText), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(22.dp)); return@AdmPage }
        val d = u.d; val md = u.mod; val banned = Admin.banActive(md); val open = u.reps.count { !it.done }; val hidden = u.pics.any { it.hidden }
        val warn = md["warn"] as? Map<*, *>; val wn = (warn?.get("n") as? Number)?.toInt() ?: 0
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(u.p, 72.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val age = (d?.get("age") as? Number)?.toInt()
                    Text(u.p.name + if (age != null) ", $age" else "", style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 20.sp, color = Ui.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                    if (u.p.country.isNotEmpty()) { Spacer(Modifier.width(6.dp)); Flag(u.p.country, 14.dp) }
                }
                Text(if (d != null) listOf(u.p.city, u.p.country).filter { it.isNotEmpty() }.joinToString(", ") else T("No profile (deleted or never made)"), style = Ui.sans(13.sp, 400, soft), modifier = Modifier.padding(top = 2.dp))
                FlowRow {
                    val until = Admin.tms(md["until"])
                    if (banned) Tag(if (until > 0) T("Paused until {d}", "d" to a.fmtWhen(until)) else T("Closed##account"), if (until > 0) "ylw" else "red") else Tag(T("Active##account"), "grn")
                    if (d != null && m.isOnline(u.p)) Tag(T("Online"), "grn")
                    if (u.searching) Tag(T("Searching now"), "blu")
                    if (d?.get("vf") == true) Tag(T("Verified") + " ✓", "blu") else if (d?.get("vr") != null) Tag(T("Tick in review"), "ylw")
                    if (wn > 0) Tag(if (wn > 1) T("{n} warnings", "n" to wn) else T("1 warning"), "ylw")
                }
            }
        }
        val bio = d?.get("bio") as? String ?: ""
        if (bio.isNotEmpty()) Text("“$bio”", style = Ui.sans(13.5.sp, 400, Color(0xFFB5C6D8)).copy(fontStyle = FontStyle.Italic, lineHeight = 19.sp), modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 14.dp))
        if (u.vreq != null) AdmVerify(a, u)   // the selfie, the pose asked for and ALL the profile photos, to compare
        if (u.pics.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val token by produceState<String?>(null) { value = Photos.token() }
            u.pics.forEach { ph ->
                Box(Modifier.size(78.dp, 104.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x08FFFFFF)).border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(12.dp))) {
                    token?.let { t ->
                        val req = remember(u.uid, ph.slot, ph.ver, t) { coil.request.ImageRequest.Builder(ctx).data(Photos.adminUrl(u.uid, ph.slot, ph.ver)).addHeader("Authorization", "Bearer $t").memoryCacheKey("apic/${u.uid}/${ph.slot}/${ph.ver}").diskCachePolicy(coil.request.CachePolicy.DISABLED).build() }
                        AsyncImage(req, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    }
                    if (ph.hidden) Text(T("HIDDEN"), style = Ui.sans(9.sp, 700, Color.White, 1.sp), textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCCFF4D6D)).padding(vertical = 3.dp))
                }
            }
        }
        SGroup(T("Actions")) {
            SRow("flag", T("Send a warning"), sub = T("They see it the next time they open Flyntro"), chevron = false) { a.act("warn") }
            if (banned) SRow("check", T("Reopen account"), sub = T("They can use Flyntro again"), chevron = false) { a.act("reopen") }
            else {
                SRow("clock", T("Pause account"), sub = T("24 hours, 7 days or 30 days"), chevron = false) { a.act("pause") }
                SRow("ban", T("Close account"), sub = T("For good: no chats, no FLY, photos hidden, device banned"), chevron = false, danger = true) { a.act("close") }
            }
            if (u.pics.isNotEmpty()) {
                SRow("eye", if (hidden) T("Show photos again") else T("Hide photos"), sub = if (hidden) T("Others see their photos again") else T("Nobody sees their photos (they stay saved)"), chevron = false) { a.act(if (hidden) "show" else "hide") }
                SRow("trash", T("Delete photos"), sub = T("Removes all their photos for good"), chevron = false, danger = true) { a.act("delpics") }
            }
            if (bio.isNotEmpty()) SRow("pen", T("Clear bio"), chevron = false) { a.act("bio") }
            if (d?.get("vf") == true) SRow("x", T("Remove blue tick"), sub = T("Their profile is no longer shown as verified"), chevron = false) { a.act("vrm") }
            if (u.searching) SRow("x", T("Remove from search"), sub = T("Stops their FLY search now"), chevron = false) { a.act("unqueue") }
            if (open > 0) SRow("check", T("Mark reports as handled"), sub = T("{n} open##reports", "n" to open), chevron = false) { a.act("done") }
            if (d != null) SRow("trash", T("Delete profile"), sub = T("They must make a new profile to use Flyntro"), chevron = false, danger = true) { a.act("delprof") }
            SRow("out", T("Disable sign-in in Firebase"), sub = T("Opens the Firebase console (copies the user ID)"), chevron = false) { a.act("fbcon") }
        }
        SGroup(T("Details"), note = warn?.let { colon(T("Last warning:")) + T(it["t"]?.toString() ?: "") }) {
            SRow("key", T("User ID"), value = u.uid.take(10) + "…", chevron = false) { a.act("copy") }
            if (d != null) SRow("user", T("Gender"), value = if (d["gender"] == "f") T("Woman") else T("Man"), chevron = false)
            val since = ((d?.get("accepted") as? Map<*, *>)?.get("at") as? String)?.let { runCatching { java.time.Instant.parse(it).atZone(java.time.ZoneId.systemDefault()).let { z -> com.flyntro.app.I18n.day(z, true) } }.getOrNull() }
            if (since != null) SRow("doc", T("Profile since"), value = since, chevron = false)
            if (d?.get("lastSeen") != null) SRow("eye", T("Last seen"), value = m.chatWhen(Admin.tms(d["lastSeen"])), chevron = false)
            SRow("flag", T("Reports about them"), value = u.reps.size.toString(), chevron = false)
            SRow("share", T("Reports they sent"), value = u.sent, chevron = false)
            if (warn != null) SRow("bell", T("Last warning"), value = m.chatWhen(Admin.tms(warn["at"])) + " · " + if (Admin.tms(md["ack"]) >= Admin.tms(warn["at"])) T("read##warning") else T("not read"), chevron = false)
        }
        if (u.reps.isNotEmpty()) SGroup(T("Reports about them")) {
            u.reps.forEachIndexed { i, r ->
                PersonRow(a, Admin.ARow(r.from, listOf((Admin.REASONS[r.reason]?.let { T(it) } ?: r.reason) to (if (r.done) "grn" else "red")) + (if (r.done) listOf(T("Handled") to "grn") else emptyList()), note = T("Reported by this person"), time = m.chatWhen(r.at)), i == u.reps.size - 1)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** the question sheet of the Admin page: a title, quick choices, a text, Cancel / OK */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoxScope.AdmAskSheet(m: AppModel) {
    val q = m.admin.ask
    val close = { q?.done?.complete(null); Unit }
    if (q != null) androidx.activity.compose.BackHandler { close() }
    AnimatedVisibility(q != null, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).pointerInput(Unit) { detectTapGestures { close() } })
    }
    AnimatedVisibility(q != null, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        val k = q ?: return@AnimatedVisibility
        var pick by remember(k) { mutableStateOf<String?>(null) }
        var text by remember(k) { mutableStateOf("") }
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF0B1626))
            .border(1.dp, Color(0x5528D3FF), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).eatTouches().navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF24364D)))
            Spacer(Modifier.height(14.dp))
            Text(k.title, style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text), textAlign = TextAlign.Center)
            if (k.text.isNotEmpty()) Text(k.text, style = Ui.sans(13.sp, 400, soft).copy(lineHeight = 18.sp), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            if (k.choices != null) FlowRow(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                k.choices.forEach { (v, l, t) ->
                    val on = pick == v
                    Text(l, style = Ui.sans(12.5.sp, 600, if (on) Color(0xFF06101D) else Color(0xFFCFE0EE)), modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Color(0xFFE8F1FB) else Color(0x0AFFFFFF))
                        .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(99.dp)).tap { pick = v; if (t != null) text = t }.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
            if (k.input != null) Field(text, { text = it }, k.input, singleLine = false, minLines = 3, maxLen = 300)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(Color(0x0AFFFFFF)).border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(23.dp)).tap { close() }, contentAlignment = Alignment.Center) {
                    Text(T("Cancel"), style = Ui.sans(14.sp, 700))
                }
                Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(if (k.red) Brush.horizontalGradient(listOf(Color(0xFFFF4D6D), Color(0xFFFF4D6D))) else Brush.horizontalGradient(listOf(Color(0xFF28D3FF), Color(0xFF3A6DF0))))
                    .tap {
                        when {
                            k.choices != null && pick == null -> m.toast("x", T("Choose one first"), 1800)
                            k.need && text.isBlank() -> m.toast("x", T("Write a text first"), 1800)
                            else -> k.done.complete(pick to text.trim())
                        }
                    }, contentAlignment = Alignment.Center) {
                    Text(k.ok, style = Ui.sans(14.sp, 700, if (k.red) Color.White else Color(0xFF04121F)))
                }
            }
        }
    }
}

/** a warning from the administrator: stays until "I understand" (saved as read) */
@Composable
fun BoxScope.WarnSheet(m: AppModel) {
    val a = m.admin
    if (a.warnOpen) androidx.activity.compose.BackHandler { }
    AnimatedVisibility(a.warnOpen, Modifier.matchParentSize(), enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxSize().background(Color(0xAA000000)).eatTouches())
    }
    AnimatedVisibility(a.warnOpen, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(250)) { it }) {
        WarnBody(a.warnText, a.warnN, a.warnFlag) { a.ackWarn() }
    }
}
@Composable
internal fun WarnBody(text: String, n: Int, flag: Boolean = false, onOk: () -> Unit) {
    Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF0B1626))
        .border(1.dp, Color(0x5528D3FF), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).eatTouches().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0x22FFC94D)), contentAlignment = Alignment.Center) { Ic("flag", 26.dp, Color(0xFFFFD47A)) }
        Spacer(Modifier.height(10.dp))
        Text(T("A warning from Flyntro"), style = TextStyle(fontFamily = Fonts.manrope, fontWeight = FontWeight(800), fontSize = 17.sp, color = Ui.text))
        Spacer(Modifier.height(6.dp))
        Text(T(text), style = Ui.sans(14.5.sp, 400, Color(0xFFE8F1FB)).copy(lineHeight = 20.sp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(if (flag) T("If people report you again, your account can be closed.") else (if (n > 1) T("This is warning {n}.", "n" to n) + " " else "") + T("If it happens again, your account can be paused or closed."), style = Ui.sans(13.sp, 400, soft).copy(lineHeight = 18.sp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF28D3FF), Color(0xFF3A6DF0)))).tap { onOk() }, contentAlignment = Alignment.Center) {
            Text(T("I UNDERSTAND"), style = Ui.sans(14.sp, 700, Color(0xFF04121F)).copy(letterSpacing = 1.sp))
        }
    }
}

/** the lock screen of a closed or paused account */
@Composable
fun BanGate(m: AppModel) {
    val a = m.admin
    androidx.activity.compose.BackHandler { m.act.finish() }
    Box(Modifier.fillMaxSize().background(Ui.bg).background(Brush.radialGradient(listOf(Color(0xFF0B2036), Color(0xFF030810)), radius = 1600f, center = Offset(540f, 600f))).eatTouches().padding(20.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 400.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Ui.acc, Ui.acc2))), contentAlignment = Alignment.Center) { Ic("ban", 32.dp, Color(0xFF03111C)) }
            Text(a.banTitle(), style = Ui.grotesk(30.sp, 700, ls = 2.sp), textAlign = TextAlign.Center)
            Text(a.banText(), style = Ui.sans(14.sp, 400, Ui.soft).copy(lineHeight = 21.sp), textAlign = TextAlign.Center)
            val why = a.ban?.get("why") as? String ?: ""
            if (why.isNotEmpty()) Text(T("Reason: {r}", "r" to T(why)), style = Ui.sans(14.sp, 400, Color(0xFFFFB3B3)).copy(lineHeight = 21.sp), textAlign = TextAlign.Center)
            FlyButton(T("CONTACT US"), "mail", Modifier.fillMaxWidth()) { m.act.openUrl("mailto:mendurb@gmail.com?subject=My%20Flyntro%20account") }
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                LinkText(T("Community rules")) { m.act.openUrl(AppModel.SITE + "terms#rules") }; Text("  ·  ", style = Ui.sans(11.sp, 400, Ui.muted))
                LinkText(T("Log out")) { m.logout() }
            }
        }
    }
}

/** a selfie waiting for the blue tick: the selfie, the pose asked for and ALL the profile photos (also hidden ones), to see if it is the same person */
@Composable
private fun AdmVerify(a: Admin, u: Admin.AUser) {
    val r = u.vreq ?: return
    val soft = Color(0xFF8AA0B8)
    if (r.status == "re") {   // a verified person changed their photos: are the new ones still the same person? (no new selfie)
        Text(T("New photos after the blue tick") + " · " + a.m.chatWhen(r.at), style = Ui.sans(13.sp, 600, soft), modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        Text(T("They had the blue tick and changed their profile photos. The tick is hidden until you decide. Are all the photos still the same person?"), style = Ui.sans(13.sp, 400, Color(0xFFCFE0EE)).copy(lineHeight = 18.sp), modifier = Modifier.padding(bottom = 10.dp))
        AdmPics(u)
        SGroup(null) {
            SRow("vcheck", T("Approve: give the blue tick back"), sub = T("The photos are still them"), chevron = false) { a.act("vok") }
            SRow("x", T("Refuse"), sub = T("For example photos of someone else: they must verify again with a selfie"), chevron = false, danger = true) { a.act("vno") }
        }
        return
    }
    val self by produceState<android.graphics.Bitmap?>(null, u.uid, r.at) { value = Photos.vadmSelfie(u.uid) }
    Text(T("Verification selfie") + " · " + a.m.chatWhen(r.at), style = Ui.sans(13.sp, 600, soft), modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).aspectRatio(0.75f).clip(RoundedCornerShape(14.dp)).background(Color(0x08FFFFFF)).border(2.dp, Color(0xFF1D9BF0), RoundedCornerShape(14.dp))) {
            self?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
        }
        BoxWithConstraints(Modifier.weight(1f)) { PoseArt(r.pose, u.d?.get("gender") as? String, maxWidth, Modifier.clip(RoundedCornerShape(14.dp))) }
    }
    Text(com.flyntro.app.data.Poses.list.getOrNull(r.pose)?.let { colon(T("Asked:")) + T(it.text) + "\n" }.orEmpty() + T("Is it the same person in the selfie and in every profile photo?"),
        style = Ui.sans(13.sp, 400, Color(0xFFCFE0EE)).copy(lineHeight = 18.sp), modifier = Modifier.padding(vertical = 10.dp))
    AdmPics(u)
    SGroup(null) {
        SRow("vcheck", T("Approve: give the blue tick"), sub = T("The selfie is deleted"), chevron = false) { a.act("vok") }
        SRow("x", T("Refuse"), sub = T("They see the reason and can try again; the selfie is deleted"), chevron = false, danger = true) { a.act("vno") }
    }
}

/** all the profile photos of a person (also hidden ones), to compare */
@Composable
private fun AdmPics(u: Admin.AUser) {
    val soft = Color(0xFF8AA0B8)
    if (u.pics.isEmpty()) Text(T("No profile photos."), style = Ui.sans(12.sp, 400, soft), modifier = Modifier.padding(bottom = 10.dp))
    else Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val token by produceState<String?>(null) { value = Photos.token() }
        u.pics.forEach { ph ->
            Box(Modifier.weight(1f).aspectRatio(0.75f).clip(RoundedCornerShape(10.dp)).background(Color(0x08FFFFFF)).border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))) {
                token?.let { t ->
                    val req = remember(u.uid, ph.slot, ph.ver, t) { coil.request.ImageRequest.Builder(ctx).data(Photos.adminUrl(u.uid, ph.slot, ph.ver)).addHeader("Authorization", "Bearer $t").memoryCacheKey("apic/${u.uid}/${ph.slot}/${ph.ver}").diskCachePolicy(coil.request.CachePolicy.DISABLED).build() }
                    AsyncImage(req, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                }
            }
        }
        repeat(4 - u.pics.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** a label like "Asked:" before a value: one space, none after a full-width colon (Japanese, Chinese) */
private fun colon(s: String) = if (s.endsWith('：')) s else "$s "
