package com.flyntro.app

import androidx.compose.runtime.*
import com.flyntro.app.data.Looks
import com.flyntro.app.data.Geo
import com.flyntro.app.data.Person
import com.flyntro.app.data.Photos
import com.flyntro.app.data.Poses
import com.flyntro.app.gl.Clock
import com.google.firebase.Timestamp
import com.google.firebase.firestore.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await

/**
 * Moderation, the same as the web app (index.html: watchMod, showBan, showWarn, openAdmin, openAdmUser, admAct):
 * - everyone: mod/{uid} is watched; a warning shows a sheet ("I understand" saves ack), a closed or paused account shows only BanGate.
 * - the administrator (ADMIN_UID, the owner): Settings -> Administrator -> Admin page (reports, people, warned, closed, history) and a page per person.
 * The database rules allow these reads and writes only for ADMIN_UID (firestore.rules isAdmin()); the photos server checks it too.
 */
class Admin(val m: AppModel) {
    companion object {
        const val ADMIN_UID = "YfAjaQigwqR7ME1eQBSKUQdfmGQ2"   // the owner (mendurb@gmail.com); the same uid is in firestore.rules, index.html and photos-worker/worker.js
        val REASONS = mapOf("spam" to "Spam", "inappropriate" to "Inappropriate", "harassment" to "Harassment", "underage" to "Under 18", "other" to "Other")
        val WARN_PRESETS = listOf(
            "Be respectful" to TK("Please be respectful to other people on Flyntro. Insults, threats and harassment are not allowed."),
            "No spam" to TK("Please do not send spam, ads or links to other apps or websites on Flyntro."),
            "Inappropriate" to TK("Please do not send sexual or offensive messages or photos on Flyntro."),
            "Fake profile" to TK("Your profile must show the real you: your own first name, age and photos."),
            "Photos" to TK("One of your profile photos breaks our community rules. Please use photos that show you and nothing offensive."),
            "Under 18" to TK("Flyntro is only for people who are 18 or older."))
        val PAUSES = listOf(Triple("1", "24 hours", 86_400_000L), Triple("7", "7 days", 7 * 86_400_000L), Triple("30", "30 days", 30 * 86_400_000L))
        val ACTS = mapOf("warn" to ("flag" to "Warning sent"), "pause" to ("clock" to "Account paused"), "close" to ("ban" to "Account closed"), "reopen" to ("check" to "Account reopened"),
            "hide" to ("eye" to "Photos hidden"), "show" to ("eye" to "Photos shown again"), "delpics" to ("trash" to "Photos deleted"), "bio" to ("pen" to "Bio cleared"),
            "unqueue" to ("x" to "Removed from search"), "done" to ("check" to "Reports handled"), "delprof" to ("trash" to "Profile deleted"),
            "verify" to ("vcheck" to "Blue tick given"), "vno" to ("x" to "Verification refused"), "unverify" to ("x" to "Blue tick removed"))
        val VREASONS = listOf(TK("The pose is not the one we asked for"), TK("Not the same person as the profile photos"), TK("The new photos show someone else"), TK("The face is not clear"), TK("A photo of a photo or a screen"))
        fun banActive(d: Map<String, Any?>?): Boolean = d != null && d["ban"] == true && (d["until"] == null || tms(d["until"]) > Clock.now())
        fun tms(v: Any?): Long = (v as? Timestamp)?.toDate()?.time ?: 0L
    }
    private val db get() = m.db
    val isMe get() = m.uid == ADMIN_UID

    // ---------- my own moderation document (every user) ----------
    /** the closed / paused state shown by BanGate (null = not banned) */
    var ban by mutableStateOf<Map<String, Any?>?>(null)
    var warnText by mutableStateOf(""); var warnN by mutableIntStateOf(0); var warnOpen by mutableStateOf(false)
    private var warnShown = 0L
    private var unsub: ListenerRegistration? = null
    private var banJob: Job? = null
    private var modDoc: Map<String, Any?>? = null
    /** starts watching mod/{me}; returns after the first answer: true = my account is closed or paused */
    suspend fun watch(): Boolean {
        if (unsub != null) return banActive(modDoc)
        val u = m.uid ?: return false
        val first = CompletableDeferred<Boolean>()
        unsub = db.collection("mod").document(u).addSnapshotListener { s, e ->
            if (e != null) { first.complete(false); return@addSnapshotListener }
            val was = ban != null
            modDoc = if (s != null && s.exists()) s.data else null
            val banned = banActive(modDoc)
            banJob?.cancel(); banJob = null
            if (banned) {
                ban = modDoc; warnOpen = false
                m.stopSearch(); m.stopFlyWait()
                val until = tms(modDoc?.get("until"))
                if (until > 0) banJob = m.scope.launch { delay(maxOf(1000L, until - Clock.now() + 1500)); m.act.restart() }   // the pause has ended: start again
            } else {
                ban = null
                if (was && first.isCompleted) { m.act.restart(); return@addSnapshotListener }   // reopened: start again
                showWarn(modDoc)
            }
            first.complete(banned)
        }
        return first.await()
    }
    private fun showWarn(d: Map<String, Any?>?) {
        val w = d?.get("warn") as? Map<*, *> ?: return
        val t = w["t"] as? String ?: return
        val at = tms(w["at"]); if (at <= 0 || tms(d["ack"]) >= at || warnShown == at) return
        warnShown = at; warnFlag = false; warnText = t; warnN = (w["n"] as? Number)?.toInt() ?: 1; warnOpen = true
    }
    fun ackWarn() {
        warnOpen = false
        val u = m.uid ?: return
        db.collection(if (warnFlag) "flag" else "mod").document(u).update("ack", FieldValue.serverTimestamp())
    }
    // someone reported me: an automatic warning once (flag/{me}.at), until I tap I UNDERSTAND (flag/{me}.ack) (owner, 2026-12-11)
    var warnFlag by mutableStateOf(false)
    private var unsubFlag: ListenerRegistration? = null; private var flagShown = 0L
    fun watchFlag() {
        if (unsubFlag != null) return
        val u = m.uid ?: return
        unsubFlag = db.collection("flag").document(u).addSnapshotListener { s, e ->
            if (e != null || s == null || !s.exists()) return@addSnapshotListener
            val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            val at = tms(s.get("at", est)); if (at <= 0 || at == flagShown || tms(s.get("ack", est)) >= at || warnOpen || ban != null) return@addSnapshotListener
            flagShown = at; warnFlag = true; warnText = T("Someone reported your account. Please be kind and follow the Flyntro community rules."); warnN = 1; warnOpen = true
        }
    }
    fun banTitle() = if (tms(ban?.get("until")) > 0) T("ACCOUNT PAUSED") else T("ACCOUNT CLOSED")
    fun banText(): String {
        val until = tms(ban?.get("until"))
        return if (until > 0) T("Your account is paused until {time} because it broke the Flyntro community rules. After that you can use Flyntro again.", "time" to fmtWhen(until))
        else T("Your account was closed because it broke the Flyntro community rules. If you think this is a mistake, write to us.")
    }
    /** "Dec 3, 2026, 4:35 PM" / "3. Dez. 2026, 16:35" (the web's fmtWhen) */
    fun fmtWhen(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).let {
        I18n.day(it, true) + ", " + it.format(java.time.format.DateTimeFormatter.ofPattern(if (m.clock24) "HH:mm" else "h:mm a", I18n.locale)) }
    fun dispose() { unsub?.remove(); unsub = null; unsubFlag?.remove(); unsubFlag = null; banJob?.cancel() }

    // ---------- the Admin page (administrator only) ----------
    class Prof(val d: Map<String, Any?>?, val p: Person)
    /** one row of a list: a person (uid) with tags, or a history entry (icon != null) */
    class ARow(val uid: String, val tags: List<Pair<String, String>> = emptyList(), val note: String = "", val time: String = "", val count: Int = 0, val countRed: Boolean = true,
               val icon: String? = null, val title: String = "", val sub: String = "", val fid: String = "")
    class Rep(val id: String, val from: String, val about: String, val reason: String, val at: Long, var done: Boolean)
    class AUser(val uid: String, val d: Map<String, Any?>?, val p: Person, val mod: Map<String, Any?>, val reps: List<Rep>, val sent: String, val searching: Boolean, val pics: List<Photos.AdminPic>, val vreq: Photos.VReq? = null)
    class Ask(val title: String, val text: String, val choices: List<Triple<String, String, String?>>?, val input: String?, val ok: String, val red: Boolean, val need: Boolean,
              val done: CompletableDeferred<Pair<String?, String>?>)

    var open by mutableStateOf(false)
    var tab by mutableStateOf("reports")
    var stats by mutableStateOf(listOf("…", "…", "…", "…"))
    var appCheck by mutableStateOf<Pair<Boolean, String>?>(null)   // diagnostic line: (ok, text)
    val rows = mutableStateListOf<ARow>()
    var listMsg by mutableStateOf("")
    var showDone by mutableStateOf(false)
    var query by mutableStateOf("")
    var moreReports by mutableStateOf(false)
    val profs = mutableStateMapOf<String, Prof>()
    private val loading = HashSet<String>()
    private val reps = ArrayList<Rep>(); private var repEnd: DocumentSnapshot? = null; private var repMore = true
    var user by mutableStateOf<AUser?>(null); var userOpen by mutableStateOf(false); var userMsg by mutableStateOf("")
    var ask by mutableStateOf<Ask?>(null)
    private var tabJob: Job? = null; private var searchJob: Job? = null

    fun openPage() {
        if (!isMe) return
        open = true; profs.clear(); loading.clear(); reps.clear(); repEnd = null; repMore = true
        loadStats(); loadTab(); checkAppCheck()
    }
    /** does this phone get a real App Check token from Play Integrity, or which error? (admin only, to find "invalid" requests) */
    private fun checkAppCheck() {
        appCheck = null
        m.scope.launch {
            appCheck = if (BuildConfig.DEBUG) false to "debug build: App Check is not installed"
            else try {
                val t = com.google.firebase.appcheck.FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
                if (t.token.isEmpty()) false to "no token"
                else true to "OK, real token · valid until " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(t.expireTimeMillis))
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                false to "error: " + (e.javaClass.simpleName + ": " + (e.message ?: "")).take(300)
            }
        }
    }
    fun pickTab(t: String) { tab = t; loadTab() }
    fun profOf(uid: String): Prof? {
        profs[uid]?.let { return it }
        if (loading.add(uid)) m.scope.launch { profs[uid] = loadProf(uid) }
        return null
    }
    private suspend fun loadProf(uid: String): Prof {
        val d = try { db.collection("users").document(uid).get(Source.SERVER).await().data } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        val p = if (d != null && d["gender"] != null) m.toPerson(uid, d)
            else Person("u_$uid", "m", (d?.get("name") as? String) ?: "No profile", 0, (d?.get("city") as? String) ?: "", "", 0.0, 0.0, Looks.SKIN[1], Looks.HAIR[0], "", real = true, uid = uid)
        return Prof(d, p)
    }
    private fun loadStats() = m.scope.launch {
        suspend fun cnt(q: Query): String = try { q.count().get(AggregateSource.SERVER).await().count.toString() } catch (e: CancellationException) { throw e } catch (e: Exception) { "–" }
        val u = async { cnt(db.collection("users")) }
        val q = async { cnt(db.collection("queue").whereGreaterThanOrEqualTo("at", Timestamp(java.util.Date(Clock.now() - 130_000)))) }
        val b = async { cnt(db.collection("mod").whereEqualTo("ban", true)) }
        stats = listOf(u.await(), q.await(), stats[2], b.await())
    }
    private suspend fun loadReports() {
        var q = db.collection("reports").orderBy("at", Query.Direction.DESCENDING)
        repEnd?.let { q = q.startAfter(it) }
        val s = q.limit(100).get(Source.SERVER).await()
        for (d in s.documents) reps.add(Rep(d.id, d.getString("from") ?: "", d.getString("about") ?: "", d.getString("reason") ?: "other", tms(d.get("at")), d.getBoolean("done") == true))
        if (s.documents.isNotEmpty()) repEnd = s.documents.last()
        repMore = s.size() == 100
    }
    fun loadOlder() { m.scope.launch { try { loadReports() } catch (e: Exception) { }; loadTab() } }
    fun toggleDone() { showDone = !showDone; loadTab() }
    fun loadTab() {
        tabJob?.cancel(); val t = tab
        rows.clear(); listMsg = "Loading…"; moreReports = false
        tabJob = m.scope.launch {
            try {
                val out = ArrayList<ARow>(); var empty = ""
                when (t) {
                    "reports" -> {
                        if (reps.isEmpty() && repMore) loadReports()
                        class G(val uid: String) { var open = 0; var all = 0; var last = 0L; val why = LinkedHashMap<String, Int>(); val from = HashSet<String>(); var one = false }
                        val by = LinkedHashMap<String, G>()
                        for (r in reps) { if (r.about.isEmpty()) continue; val g = by.getOrPut(r.about) { G(r.about) }; g.all++; if (!r.done) { g.open++; g.why[r.reason] = (g.why[r.reason] ?: 0) + 1; g.from.add(r.from) }; g.last = maxOf(g.last, r.at) }
                        // only people reported by 2 different people (the first report only warned them by itself); "underage" always (owner, 2026-12-11)
                        for (g in by.values) if (g.open > 0 && g.from.size < 2 && !g.why.containsKey("underage")) { g.open = 0; g.why.clear(); g.one = true }
                        stats = stats.toMutableList().also { it[2] = by.values.sumOf { g -> g.open }.toString() + if (repMore) "+" else "" }
                        by.values.filter { showDone || it.open > 0 }.sortedWith(compareByDescending<G> { it.open }.thenByDescending { it.last }).forEach { g ->
                            val tags = if (g.why.isEmpty()) listOf(if (g.one) "1 person, warned by itself" to "ylw" else "Handled" to "grn") else g.why.map { (k, n) -> ((REASONS[k] ?: k) + if (n > 1) " ×$n" else "") to "red" }
                            out.add(ARow(g.uid, tags, time = m.chatWhen(g.last), count = if (g.open > 0) g.open else g.all, countRed = g.open > 0))
                        }
                        moreReports = repMore
                        empty = if (showDone) "No reports yet." else "No open reports. All good!"
                    }
                    "verify" -> {   // selfies waiting for the blue tick (on the photos server)
                        val l = Photos.vadmList() ?: throw Exception("photos server")
                        for (x in l) out.add(ARow(x.uid, listOf(if (x.status == "re") "New photos after the tick" to "ylw" else (Poses.list.getOrNull(x.pose)?.text ?: "Pose ${x.pose}") to "blu"), time = m.chatWhen(x.at)))
                        empty = "No selfies waiting for review."
                    }
                    "people" -> {
                        val q = query.trim(); val found = LinkedHashMap<String, Map<String, Any?>?>()
                        if (q.isEmpty()) db.collection("users").orderBy("lastSeen", Query.Direction.DESCENDING).limit(30).get(Source.SERVER).await().documents.forEach { found[it.id] = it.data }
                        else {
                            if (Regex("^[A-Za-z0-9]{20,40}$").matches(q)) { val s = db.collection("users").document(q).get(Source.SERVER).await(); found[q] = s.data }
                            for (v in linkedSetOf(q, q.replaceFirstChar { it.uppercase() }))
                                db.collection("users").whereGreaterThanOrEqualTo("name", v).whereLessThanOrEqualTo("name", v + "").limit(20).get(Source.SERVER).await().documents.forEach { found[it.id] = it.data }
                        }
                        for ((u, d) in found) {
                            if (d != null && d["gender"] != null) profs[u] = Prof(d, m.toPerson(u, d))
                            out.add(ARow(u, note = if (d?.get("lastSeen") != null) "Last seen " + m.chatWhen(tms(d["lastSeen"])) else ""))
                        }
                        empty = if (q.isEmpty()) "Nobody yet." else "Nobody found. Names start with a capital letter."
                    }
                    "closed", "warned" -> {
                        val s = (if (t == "closed") db.collection("mod").whereEqualTo("ban", true).limit(100) else db.collection("mod").orderBy("warn.at", Query.Direction.DESCENDING).limit(60)).get(Source.SERVER).await()
                        for (d in s.documents) {
                            val x = d.data ?: continue
                            if (t == "closed") {
                                if (!banActive(x)) continue
                                val until = tms(x["until"])
                                out.add(ARow(d.id, listOf((if (until > 0) "Paused until " + fmtWhen(until) else "Closed") to (if (until > 0) "ylw" else "red")), note = x["why"] as? String ?: "", time = m.chatWhen(tms(x["bat"]))))
                            } else {
                                val w = x["warn"] as? Map<*, *> ?: continue; val n = (w["n"] as? Number)?.toInt() ?: 1
                                val read = tms(x["ack"]) >= tms(w["at"])
                                out.add(ARow(d.id, listOf((if (n > 1) "$n warnings" else "1 warning") to "ylw", (if (read) "Read" else "Not read yet") to (if (read) "grn" else "")), note = w["t"] as? String ?: "", time = m.chatWhen(tms(w["at"]))))
                            }
                        }
                        empty = if (t == "closed") "No closed or paused accounts." else "Nobody was warned yet."
                    }
                    "feedback" -> {   // "Report a problem or send feedback" from Settings
                        db.collection("feedback").orderBy("at", Query.Direction.DESCENDING).limit(60).get(Source.SERVER).await().documents.forEach { d ->
                            val k = when (d.getString("kind")) { "bug" -> Triple("bug", "Problem", "red"); "idea" -> Triple("star", "Feedback", "blu"); else -> Triple("chat", "Other", "ylw") }
                            val plat = (if (d.getString("plat") == "android") "Android " else "Web ") + (d.getString("v") ?: "")
                            out.add(ARow(d.getString("from") ?: "", listOf(k.second to k.third, plat to ""), note = d.getString("text") ?: "", time = m.chatWhen(tms(d.get("at"))),
                                icon = k.first, title = (d.getString("name") ?: "").ifEmpty { d.getString("from") ?: "" }, fid = d.id))
                        }
                        empty = "No problems or feedback sent yet."
                    }
                    "log" -> {
                        db.collection("modlog").orderBy("at", Query.Direction.DESCENDING).limit(60).get(Source.SERVER).await().documents.forEach { d ->
                            val a = ACTS[d.getString("act")] ?: ("shield" to (d.getString("act") ?: ""))
                            out.add(ARow(d.getString("uid") ?: "", icon = a.first, title = a.second + " · " + ((d.getString("name") ?: "").ifEmpty { d.getString("uid") ?: "" }), sub = d.getString("note") ?: "", time = m.chatWhen(tms(d.get("at")))))
                        }
                        empty = "Nothing done yet."
                    }
                }
                if (tab != t) return@launch
                rows.clear(); rows.addAll(out); listMsg = if (out.isEmpty()) empty else ""
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (tab == t) listMsg = "Could not load: " + ((e as? FirebaseFirestoreException)?.code ?: e.message) + ". Are the database rules published?" }
        }
    }
    fun delFeedback(r: ARow) = m.scope.launch {
        ask("Delete this message?", "It is removed for good.", ok = "DELETE", red = true) ?: return@launch
        try { db.collection("feedback").document(r.fid).delete().await(); rows.remove(r) } catch (e: CancellationException) { throw e } catch (e: Exception) { m.toast("x", "Could not delete: " + e.message, 3000) }
    }
    fun search(q: String) { query = q; searchJob?.cancel(); searchJob = m.scope.launch { delay(450); loadTab() } }

    // ---------- one person ----------
    fun openUser(uid: String) {
        userOpen = true; user = null; userMsg = "Loading…"
        m.scope.launch {
            try {
                val pr = async { loadProf(uid) }
                val md = async { db.collection("mod").document(uid).get(Source.SERVER).await().data ?: emptyMap() }
                val rp = async { db.collection("reports").whereEqualTo("about", uid).limit(100).get(Source.SERVER).await().documents.map { d -> Rep(d.id, d.getString("from") ?: "", uid, d.getString("reason") ?: "other", tms(d.get("at")), d.getBoolean("done") == true) }.sortedByDescending { it.at } }
                val sent = async { try { db.collection("reports").whereEqualTo("from", uid).count().get(AggregateSource.SERVER).await().count.toString() } catch (e: Exception) { "–" } }
                val qs = async { try { val s = db.collection("queue").document(uid).get(Source.SERVER).await(); s.exists() && tms(s.get("at")) > Clock.now() - 130_000 } catch (e: Exception) { false } }
                val ph = async { Photos.adminList(uid) }
                val vr = async { Photos.vadmList()?.firstOrNull { it.uid == uid } }
                val p = pr.await(); profs[uid] = p
                user = AUser(uid, p.d, p.p, md.await(), rp.await(), sent.await(), qs.await(), ph.await(), vr.await()); userMsg = ""
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { userMsg = "Could not load: " + ((e as? FirebaseFirestoreException)?.code ?: e.message) }
        }
    }
    fun closeUser() { userOpen = false; user = null }
    private suspend fun ask(title: String, text: String = "", choices: List<Triple<String, String, String?>>? = null, input: String? = null, ok: String = "OK", red: Boolean = false, need: Boolean = false): Pair<String?, String>? {
        val d = CompletableDeferred<Pair<String?, String>?>()
        ask = Ask(title, text, choices, input, ok, red, need, d)
        return d.await().also { ask = null }
    }
    private suspend fun log(uid: String, act: String, note: String) {
        try { db.collection("modlog").add(hashMapOf("by" to m.uid, "uid" to uid, "act" to act, "note" to note, "name" to ((profs[uid]?.d?.get("name") as? String) ?: ""), "at" to FieldValue.serverTimestamp())).await() } catch (e: Exception) { }
    }
    private suspend fun device(uid: String, banIt: Boolean, pauseEnd: Long = 0L) {   // a pause end is kept on the phone too, for its gate
        try {
            val dev = db.collection("priv").document(uid).get(Source.SERVER).await().getString("dev") ?: return
            db.collection("devices").document(dev).update(mapOf("banned" to (if (banIt) true else FieldValue.delete()), "pause" to (if (pauseEnd > 0) Timestamp(java.util.Date(pauseEnd)) else FieldValue.delete()))).await()
        } catch (e: CancellationException) { throw e } catch (e: Exception) { }
    }
    fun act(a: String) {
        val u = user ?: return
        m.scope.launch {
            try { if (doAct(a, u)) { openUser(u.uid); if (open) { loadStats(); loadTab() } } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { m.toast("x", "Could not do it: " + ((e as? FirebaseFirestoreException)?.code ?: e.message), 3500) }
        }
    }
    private suspend fun doAct(a: String, u: AUser): Boolean {
        val uid = u.uid; val nm = u.p.name; val mod = db.collection("mod").document(uid); val msg: String
        when (a) {
            "copy" -> { copy(uid); m.toast("check", "User ID copied", 1800); return false }
            "fbcon" -> { copy(uid); m.act.openUrl("https://console.firebase.google.com/project/flyntro/authentication/users"); m.toast("key", "User ID copied. Search it there, then ⋮ > Disable account.", 4200); return false }
            "warn" -> {
                val r = ask("Warn $nm", "Pick a reason or write your own. They see it the next time they open Flyntro and must tap \"I understand\".",
                    WARN_PRESETS.mapIndexed { i, (l, t) -> Triple(i.toString(), l, t) }, "The warning they will read", "SEND", need = true) ?: return false
                val n = (((u.mod["warn"] as? Map<*, *>)?.get("n") as? Number)?.toInt() ?: 0) + 1
                mod.set(mapOf("warn" to mapOf("t" to r.second, "at" to FieldValue.serverTimestamp(), "n" to n)), SetOptions.merge()).await()
                log(uid, "warn", r.second); msg = "Warning sent to $nm"
            }
            "pause", "close" -> {
                val pause = a == "pause"
                val r = ask(if (pause) "Pause $nm?" else "Close the account of $nm?",
                    if (pause) "They cannot chat, search or upload photos until the time ends. They see the reason." else "For good: they cannot chat, search or upload, their photos are hidden and their phone cannot make a new account. You can reopen it later.",
                    if (pause) PAUSES.map { Triple(it.first, it.second, null) } else null, "Reason they will see (optional)", if (pause) "PAUSE" else "CLOSE", red = !pause) ?: return false
                val pz = PAUSES.firstOrNull { it.first == r.first }
                val end = Clock.now() + (pz?.third ?: 0L)
                mod.set(mapOf("ban" to true, "why" to r.second, "bat" to FieldValue.serverTimestamp(), "until" to (if (pause && pz != null) Timestamp(java.util.Date(end)) else FieldValue.delete())), SetOptions.merge()).await()
                if (pause && pz != null) device(uid, false, end)
                try { db.collection("queue").document(uid).delete().await() } catch (e: Exception) { }
                if (!pause) { device(uid, true); try { Photos.admin(uid, "hide"); mod.set(mapOf("ph" to "close"), SetOptions.merge()).await() } catch (e: Exception) { } }
                log(uid, a, (if (pause) pz?.second ?: "" else "For good") + if (r.second.isNotEmpty()) " · " + r.second else "")
                msg = if (pause) "$nm is paused" else "$nm's account is closed"
            }
            "reopen" -> {
                ask("Reopen the account of $nm?", "They can use Flyntro again right away.", ok = "REOPEN") ?: return false
                mod.set(mapOf("ban" to false, "until" to FieldValue.delete(), "ph" to FieldValue.delete()), SetOptions.merge()).await()
                device(uid, false)
                if (u.mod["ph"] == "close") try { Photos.admin(uid, "show") } catch (e: Exception) { }
                log(uid, "reopen", ""); msg = "$nm's account is open again"
            }
            "hide", "show" -> {
                Photos.admin(uid, a); mod.set(mapOf("ph" to if (a == "hide") "admin" else FieldValue.delete()), SetOptions.merge()).await()
                log(uid, a, ""); msg = if (a == "hide") "Photos hidden" else "Photos shown again"
            }
            "delpics" -> {
                ask("Delete all photos of $nm?", "This cannot be undone.", ok = "DELETE", red = true) ?: return false
                Photos.admin(uid, "delete"); if (u.d != null) try { db.collection("users").document(uid).update("pics", listOf(0L, 0L, 0L, 0L)).await() } catch (e: Exception) { }
                log(uid, "delpics", ""); msg = "Photos deleted"
            }
            "bio" -> {
                val bio = u.d?.get("bio") as? String ?: ""
                ask("Clear the bio of $nm?", "“$bio”", ok = "CLEAR", red = true) ?: return false
                db.collection("users").document(uid).update("bio", "").await(); log(uid, "bio", bio); msg = "Bio cleared"
            }
            "vok" -> {
                ask("Give $nm the blue tick?", "Only if the selfie shows the pose and the same person as all the profile photos. The selfie is deleted now.", ok = "APPROVE") ?: return false
                db.collection("users").document(uid).update(mapOf("vf" to true, "vr" to FieldValue.delete())).await(); Photos.vadmDecide(uid, true, "")
                log(uid, "verify", ""); msg = "$nm is verified"
            }
            "vno" -> {
                val r = ask("Refuse the selfie of $nm?", "They see the reason and can try again. The selfie is deleted now.", VREASONS.map { Triple(it, it, it) }, "Reason they will see", "REFUSE", red = true, need = true) ?: return false
                Photos.vadmDecide(uid, false, r.second)
                if (u.d?.get("vf") == true || u.d?.get("vr") != null) db.collection("users").document(uid).update(mapOf("vf" to FieldValue.delete(), "vr" to FieldValue.delete())).await()   // (new photos refused: no tick until a new selfie)
                log(uid, "vno", r.second); msg = "Refused"
            }
            "vrm" -> {
                ask("Remove the blue tick of $nm?", "They can ask to be verified again.", ok = "REMOVE", red = true) ?: return false
                db.collection("users").document(uid).update(mapOf("vf" to FieldValue.delete(), "vr" to FieldValue.delete())).await(); log(uid, "unverify", ""); msg = "Blue tick removed"
            }
            "unqueue" -> { db.collection("queue").document(uid).delete().await(); log(uid, "unqueue", ""); msg = "Removed from search" }
            "done" -> {
                val open = u.reps.filter { !it.done }; val b = db.batch()
                for (x in open) b.update(db.collection("reports").document(x.id), mapOf("done" to true, "doneAt" to FieldValue.serverTimestamp()))
                b.commit().await(); for (x in reps) if (x.about == uid) x.done = true
                log(uid, "done", "${open.size} " + if (open.size > 1) "reports" else "report"); msg = "Reports marked as handled"
            }
            "delprof" -> {
                ask("Delete the profile of $nm?", "Their name, age, city and bio are removed. Their sign-in still works: to stop them, close the account too.", ok = "DELETE", red = true) ?: return false
                db.collection("users").document(uid).delete().await(); try { db.collection("queue").document(uid).delete().await() } catch (e: Exception) { }
                log(uid, "delprof", u.d?.get("name") as? String ?: ""); msg = "Profile deleted"
            }
            else -> return false
        }
        m.toast("check", msg, 2600); return true
    }
    private fun copy(t: String) {
        val cm = m.act.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("User ID", t))
    }
    fun country(p: Person) = if (p.country.isNotEmpty()) Geo.canon(p.country) else ""
}
