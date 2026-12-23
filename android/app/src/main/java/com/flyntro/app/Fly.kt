package com.flyntro.app

import android.os.SystemClock
import com.flyntro.app.ui.cut
import com.flyntro.app.data.Geo
import com.flyntro.app.gl.Clock
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.SecureRandom
import java.util.Date
import java.util.concurrent.ConcurrentHashMap

/** Small helpers for the chat document (chats/{uidA_uidB}), the same as in the web app. */
object ChatDoc {
    /** the newest messages of each person kept in the chat document (r.<uid>); the list is cut back to R_KEEP when it reaches R_TRIM */
    const val R_KEEP = 100; const val R_TRIM = 120
    fun tms(v: Any?): Long = (v as? Timestamp)?.toDate()?.time ?: 0L
    /** "Delete chat": h.<uid> = when that person removed it (older messages are hidden for them). "Unfriend": un = {by, at}, removed for both,
     *  ended until FLY pairs the two again (a newer fly answer). Same as the web app (hidAt, flyAt, chatEnded, chatShown). */
    fun hidAt(d: Map<String, Any?>?, me: String?): Long = tms((d?.get("h") as? Map<*, *>)?.get(me))
    fun flyAt(d: Map<String, Any?>?): Long { val f = d?.get("fly") as? Map<*, *> ?: return 0L; return if (f["st"] == "ok") tms(f["u"] ?: f["at"]) else 0L }
    fun ended(d: Map<String, Any?>?): Boolean { val un = d?.get("un") as? Map<*, *> ?: return false; return flyAt(d) <= tms(un["at"]) }
    fun unBy(d: Map<String, Any?>?): String? = (d?.get("un") as? Map<*, *>)?.get("by") as? String
    fun unAt(d: Map<String, Any?>?): Long = tms((d?.get("un") as? Map<*, *>)?.get("at"))
    private fun hasText(d: Map<String, Any?>) = !(d["lastText"] as? String).isNullOrEmpty()
    /** The time of the newest message is lastAt (written by this version) or updatedAt (older versions only write updatedAt). FLY writes move
     *  updatedAt too (so the other person's chat listener sees them) and mark that in fly.u, so a newer updatedAt means an older version wrote a message. */
    fun oldMsg(d: Map<String, Any?>): Boolean = hasText(d) && tms(d["updatedAt"]) > maxOf(tms(d["lastAt"]), tms((d["fly"] as? Map<*, *>)?.get("u")))
    fun msgTime(d: Map<String, Any?>): Long = if (!hasText(d)) 0L else if (oldMsg(d)) tms(d["updatedAt"]) else tms(d["lastAt"])
    /** before a FLY write moves updatedAt: keep the time of the newest message in lastAt (and the chat document no longer holds every message) */
    fun keepMsgTime(d: Map<String, Any?>?): Map<String, Any> {
        if (d == null || !oldMsg(d)) return emptyMap()
        val o = HashMap<String, Any>(); d["updatedAt"]?.let { o["lastAt"] = it }; if (d["rs"] == true) o["rs"] = false; return o
    }
    /** the chat document holds every message of this chat (or will: a chat that FLY started and that has no messages yet) */
    fun docOnly(d: Map<String, Any?>?): Boolean = d != null && ((d["rs"] == true && !oldMsg(d)) || (!hasText(d) && d["fly"] != null && d["rs"] != false))
    /** a copy of a public profile (the queue document, or fly.p / fly.q in a chat document) that is complete enough to fly to */
    fun validCard(d: Map<*, *>?): Boolean {
        if (d == null) return false; val n = d["name"] as? String ?: return false
        fun inside(v: Any?, lo: Double, hi: Double) = (v as? Number)?.toDouble()?.let { it in lo..hi } == true   // (not a number or endless is outside too: a made-up place must never reach the globe)
        return n.isNotBlank() && n.length <= 80 && (d["gender"] == "f" || d["gender"] == "m") && inside(d["age"], 18.0, 99.0) && inside(d["lat"], -90.0, 90.0) && inside(d["lng"], -180.0, 180.0)
    }
    /** ids and texts in r.<uid> are written by the other person's app: only the shape our apps write is used (a made-up id could crash the list) */
    private val MSG_ID = Regex("[A-Za-z0-9-]{1,64}"); private val SNAP_ID = Regex("[0-9a-f]{32}")
    fun msgId(v: Any?): String? = (v as? String)?.takeIf { MSG_ID.matches(it) }
    fun snapId(v: Any?): String? = (v as? String)?.takeIf { SNAP_ID.matches(it) }
    const val TEXT_MAX = 500
    fun text(v: Any?): String = (v ?: "").toString().take(TEXT_MAX)
    /** The update for one new message of mine (d = the chat document as last seen, st = the server time placeholder), and whether the chat
     *  document alone holds the chat (then no message document is written: one write per message). */
    fun sendUpdate(d: Map<String, Any?>?, mine: String, msgId: String, text: String, now: Long, st: Any, extra: Map<String, Any> = emptyMap(), receipts: Boolean = true): Pair<HashMap<String, Any>, Boolean> {
        val mineArr = ((d?.get("r") as? Map<*, *>)?.get(mine) as? List<*>)?.filterNotNull() ?: emptyList()
        val item = mapOf("i" to msgId, "t" to text, "a" to now) + extra   // extra: a chat photo (s = its id, d = seconds)
        val upd = HashMap<String, Any>(); upd["lastText"] = text.cut(100)   // (never half an emoji)
        upd["lastFrom"] = mine; upd["lastId"] = msgId; upd["lastAt"] = st; upd["updatedAt"] = st; if (receipts) upd["seen.$mine"] = st   // (read receipts off in Settings: no "seen" time)
        // add my message to my list in the chat document; now and then the list is cut back to the newest 100
        upd["r.$mine"] = if (mineArr.size >= R_TRIM) mineArr.takeLast(R_KEEP - 1) + item else FieldValue.arrayUnion(item)
        var only = docOnly(d)
        if (d != null && !hasText(d) && d["fly"] != null && d["rs"] != false) { upd["rs"] = true; only = true }   // first message of a chat that FLY started: the chat document holds the whole chat
        if (d != null && d["rs"] == true && oldMsg(d)) { upd["rs"] = false; only = false }   // an older app version wrote here: every message also goes to the messages collection again
        return upd to only
    }
    /** the other person's public card in a chat document that FLY wrote */
    fun cardIn(d: Map<String, Any?>?, uid: String): Map<*, *>? {
        val f = d?.get("fly") as? Map<*, *> ?: return null
        val p = f["p"] as? Map<*, *>; val q = f["q"] as? Map<*, *>
        return if (f["from"] == uid && validCard(p)) p else if (f["to"] == uid && validCard(q)) q else null
    }
}

/* ---------- FLY: pair with people who are searching at the same moment (the same protocol and fields as the web app) ----------
   Every searcher has one small document queue/{uid}: the public profile, the meeting choices (s2) and a session id (sid).
   Nobody keeps a listener on the queue. When a search starts, the app reads the queue once (a page of 12, more pages only when needed)
   and asks the people who fit, one at a time. The ask and the answer are written in the chat document of the two people (field fly),
   which both apps already listen to, so waiting costs no reads. Ask, yes and cancel are transactions on that one document, so two
   people are always paired with each other, never one-sided. Someone who asks me while I wait for my own answer is answered first
   (I close my own ask, or find that it was already accepted), so every ask gets an answer within seconds. People who start searching
   later read the queue and find me, so a waiting searcher only refreshes its document once a minute. The queue is read again only when there is
   a reason (every look costs reads): 25 s after an ask that nobody answered, after a page that could not be read, and when my own sign of life
   reached the server too late, because nobody could see me meanwhile. Before, two people who fit but missed each other both waited for ever (2026-12-23).
   Everything here runs on the main thread, except the bodies of the transactions (they only touch the thread-safe sets yes and asked). */
class Fly(
    private val db: FirebaseFirestore,
    private val uid: String,
    private val scope: CoroutineScope,
    /** my public card: name, age, gender, city, country, lat, lng, bio, photo (null while my profile is not loaded) */
    private val card: () -> Map<String, Any>?,
    /** my meeting choices: pref, ageMin, ageMax, mode, countries, avoid */
    private val search: () -> Map<String, Any>,
    private val blocked: (String) -> Boolean,
    /** we are paired: fly to this person (card = their public card, when we have it) */
    private val onPaired: (String, Map<*, *>?) -> Unit,
    /** the search is over (paired, stopped or failed): the FLY button goes back to normal */
    private val onStopped: () -> Unit,
    /** the search could not start: a short message for the person */
    private val onFailed: (String) -> Unit,
    /** the search is still waiting for a connection (it starts by itself when there is one) */
    private val onSlow: () -> Unit = {},
    /** the wait before someone who did not answer is asked again (shorter in the tests) */
    private val retryMs: Long = RETRY_MS,
) {
    companion object {
        const val QUEUE_FRESH_MS = 130000L; const val QUEUE_BEAT_MS = 60000L; const val ASK_WAIT_MS = 9000L; const val ASK_FRESH_MS = 45000L
        const val SCAN_PAGE = 12L; const val SCAN_PAGES = 6
        const val RETRY_MS = 25000L; const val ASK_TRIES = 3
        private val rnd = SecureRandom()
        fun rid(): String { val a = ByteArray(9); rnd.nextBytes(a); return a.joinToString("") { "%02x".format(it) } }
        private fun num(x: Any?): Double = (x as? Number)?.toDouble() ?: Double.NaN
        /** does the person (uid, gender, age, country) fit the meeting choices s? */
        fun okFor(s: Map<*, *>?, uid: String, g: Any?, age: Any?, country: String): Boolean {
            if (s == null) return false
            if ((s["avoid"] as? List<*>)?.contains(uid) == true) return false   // met in the last hour
            val pref = s["pref"]; if (!(pref == "all" || (g != null && g == pref))) return false
            val a = num(age); if (!(a >= num(s["ageMin"]) && a <= num(s["ageMax"]))) return false
            val cs = s["countries"] as? List<*> ?: emptyList<Any>()
            if (s["mode"] == "only" && !cs.contains(country)) return false
            if (s["mode"] == "except" && cs.contains(country)) return false
            return true
        }
        /** the same, for a person given by a profile or a card */
        fun okFor(s: Map<*, *>?, uid: String, d: Map<*, *>): Boolean = okFor(s, uid, d["gender"], d["age"], Geo.canon(d["country"] as? String ?: ""))
    }

    private class Ask(val uid: String, val aid: String, val p: Map<*, *>?, val f: Map<*, *>)
    private class Out(val aid: String, val res: CompletableDeferred<String>)
    private class Cand(val uid: String, val d: Map<String, Any?>, val at: Long)
    private class Session {
        val sid = rid(); var alive = true; var ended = false; var pair: String? = null; var out: Out? = null
        val inbox = LinkedHashMap<String, Ask>(); val done = HashSet<String>()
        val yes: MutableSet<String> = ConcurrentHashMap.newKeySet(); val asked: MutableSet<String> = ConcurrentHashMap.newKeySet()
        /** people who said no in this search (uid|sid), and how often someone gave no answer */
        val no = HashSet<String>(); val miss = HashMap<String, Int>()
        /** true: read the queue (again) now; see lookAgain */
        var look = true; var lookAt = 0L; var lookJob: Job? = null
        var wake: CompletableDeferred<Unit>? = null; var hb: Job? = null
    }

    /** true from the tap on FLY until the search ends (while the app is in the background the search pauses: no session) */
    var on = false; private set
    private var cur: Session? = null
    private val declined = HashSet<String>()

    private fun queueRef() = db.collection("queue").document(uid)
    fun chatId(other: String) = listOf(uid, other).sorted().joinToString("_")
    private fun chatRef(other: String) = db.collection("chats").document(chatId(other))
    private fun askFresh(f: Map<*, *>?) = f != null && Clock.now() - ChatDoc.tms(f["at"]) < ASK_FRESH_MS

    fun start(visible: Boolean) { if (on) return; on = true; if (visible) startSession() }
    fun stop() { if (!on) return; on = false; cur?.let { endSession(it) }; cur = null; onStopped() }
    /** new choices: a new session (only when a search is running right now) */
    fun restart(visible: Boolean) { val s = cur ?: return; endSession(s); cur = null; if (visible) startSession() }
    /** the app went to the background: the search pauses (its queue document is removed) ... */
    fun pause() { val s = cur ?: return; endSession(s); cur = null }
    /** ... and starts again by itself when the app comes back */
    fun resume() { if (on && cur == null && card() != null) startSession() }
    fun dispose() { cur?.let { endSession(it) }; cur = null; on = false }

    /** a fresh session id every time, so asks meant for an earlier session are never taken by mistake */
    private fun startSession() { val s = Session(); cur = s; scope.launch { runSearch(s) } }

    private suspend fun joinQueue(s: Session) {   // my public profile, my choices and the session id
        val data = HashMap<String, Any>(card() ?: throw IllegalStateException("no profile"))
        data["s2"] = search() - "avoid"   // (who I met lately stays on this phone: everyone who searches can read this document; I say no to them myself, 2026-12-22)
        data["sid"] = s.sid; data["t0"] = FieldValue.serverTimestamp(); data["at"] = FieldValue.serverTimestamp()
        try { queueRef().set(data).await() }
        catch (e: FirebaseFirestoreException) {   // an old document of mine that was refreshed less than 20 seconds ago cannot be overwritten yet: remove it, then write the new one
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
            if (!s.alive) return   // (stopped meanwhile: the document that is there now can belong to the next search, 2026-12-22)
            queueRef().delete().await(); if (!s.alive) return
            queueRef().set(data).await()
        }
    }
    private fun leaveQueue() { queueRef().delete() }

    /** the people who fit, longest waiting first; the next page of the queue is read only when the earlier ones did not work out */
    private inner class Scanner(val s: Session) {
        private var after: DocumentSnapshot? = null; private var pages = 0; private var ref = 0L
        private val list = ArrayDeque<Cand>(); private val seen = HashSet<String>()
        suspend fun next(): Cand? {
            while (list.isEmpty() && pages < SCAN_PAGES && s.alive && s.pair == null) {
                var q = db.collection("queue").whereGreaterThan("at", Timestamp(Date(Clock.now() - 10 * 60 * 1000))).orderBy("at", Query.Direction.DESCENDING)
                after?.let { q = q.startAfter(it) }
                val snap = q.limit(SCAN_PAGE).get(Source.SERVER).await(); pages++
                val rows = ArrayList<Cand>()
                for (doc in snap.documents) {
                    val x: Map<String, Any?> = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
                    val t = ChatDoc.tms(x["at"])
                    if (doc.id == uid) ref = maxOf(ref, t) else rows.add(Cand(doc.id, x, t))
                }
                if (ref == 0L) rows.forEach { ref = maxOf(ref, it.at) }   // the server's "now" (my own document is normally the newest one)
                val mine = search(); val me = card() ?: return null
                rows.filter { c ->
                    val s2: Map<*, *>? = c.d["s2"] as? Map<*, *>
                    val sid: String = c.d["sid"] as? String ?: ""
                    sid.isNotEmpty() && s2 != null && ChatDoc.validCard(c.d) && c.uid !in seen && ref - c.at < QUEUE_FRESH_MS && !blocked(c.uid) &&
                        "${c.uid}|$sid" !in s.no && (s.miss[c.uid] ?: 0) < ASK_TRIES &&   // (they said no in this search, or never answer)
                        okFor(mine, c.uid, c.d) && okFor(s2, uid, me)
                }.sortedBy { ChatDoc.tms(it.d["t0"]) }.forEach { seen.add(it.uid); list.add(it) }
                if (snap.size() < SCAN_PAGE) pages = SCAN_PAGES else after = snap.documents.last()
            }
            return list.removeFirstOrNull()
        }
    }

    /** "ok" = paired at once (they had just asked me), "asked" = waiting for the answer, "fail" */
    private suspend fun sendAsk(s: Session, c: Cand): Pair<String, String> {
        val ref = chatRef(c.uid); val aid = rid(); s.asked.add(aid)
        val my = card() ?: return "fail" to aid; val theirSid = c.d["sid"] as String
        return try {
            val r = db.runTransaction { tx ->
                val snap = tx.get(ref); val d: Map<String, Any?>? = if (snap.exists()) snap.data else null; val f = d?.get("fly") as? Map<*, *>
                val st = FieldValue.serverTimestamp()
                if (f != null && f["st"] == "ask" && f["from"] == c.uid && f["to"] == uid && f["sid"] == s.sid && askFresh(f)) {   // we asked each other at the same moment: say yes to theirs
                    (f["aid"] as? String)?.let { s.yes.add(it) }
                    val upd = HashMap<String, Any>(); upd["fly.st"] = "ok"; upd["fly.q"] = my; upd["fly.u"] = st; upd["updatedAt"] = st; upd.putAll(ChatDoc.keepMsgTime(d)); if (d["un"] != null) upd["un"] = FieldValue.delete()
                    tx.update(ref, upd); "ok"
                } else {
                    val fly = hashMapOf<String, Any>("aid" to aid, "from" to uid, "to" to c.uid, "sid" to theirSid, "xs" to s.sid, "st" to "ask", "at" to st, "u" to st, "p" to my)
                    if (d != null) {
                        val upd = HashMap<String, Any>(); upd["fly"] = fly; upd["updatedAt"] = st; upd.putAll(ChatDoc.keepMsgTime(d))
                        if (d["un"] != null && !ChatDoc.ended(d)) upd["un"] = FieldValue.delete()   // (an old "left the chat" that a newer yes has already ended: without that yes it would count again)
                        tx.update(ref, upd)
                    }
                    else tx.set(ref, hashMapOf("members" to listOf(uid, c.uid).sorted(), "fly" to fly, "updatedAt" to st))
                    "asked"
                }
            }.await()
            r to aid
        } catch (e: CancellationException) { throw e } catch (e: Exception) { "fail" to aid }
    }
    /** true when we are paired */
    private suspend fun acceptAsk(s: Session, a: Ask): Boolean {
        val ref = chatRef(a.uid); s.yes.add(a.aid); val my = card() ?: return false
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(ref); val d: Map<String, Any?>? = if (snap.exists()) snap.data else null; val f = d?.get("fly") as? Map<*, *>
                if (f == null || f["aid"] != a.aid || f["st"] != "ask" || f["to"] != uid || f["sid"] != s.sid) return@runTransaction false   // (they gave up in the meantime)
                val st = FieldValue.serverTimestamp()
                val upd = HashMap<String, Any>(); upd["fly.st"] = "ok"; upd["fly.q"] = my; upd["fly.u"] = st; upd["updatedAt"] = st; upd.putAll(ChatDoc.keepMsgTime(d))
                if (d["un"] != null) upd["un"] = FieldValue.delete()   // (paired again after one of us had left: the chat is open again, also when a later ask replaces this answer)
                tx.update(ref, upd); true
            }.await()
        } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
    }
    /** "ok" when they had already said yes; otherwise my ask is closed */
    private suspend fun cancelAsk(other: String, aid: String): String {
        val ref = chatRef(other)
        for (k in 0 until 4) {
            try {
                return db.runTransaction { tx ->
                    val snap = tx.get(ref); val f = if (snap.exists()) snap.get("fly") as? Map<*, *> else null
                    if (f == null || f["aid"] != aid) return@runTransaction "x"
                    if (f["st"] == "ok") return@runTransaction "ok"
                    if (f["st"] == "ask") tx.update(ref, "fly.st", "x")
                    "x"
                }.await()
            } catch (e: Exception) { delay(1000L * (k + 1)) }
        }
        return "x"
    }
    /** "no" to an ask, only if it is still that ask and still open (a plain write could land on a newer ask) */
    private fun declineAsk(other: String, aid: String) {
        if (!declined.add(aid)) return
        val ref = chatRef(other)
        db.runTransaction { tx ->
            val snap = tx.get(ref); val f = if (snap.exists()) snap.get("fly") as? Map<*, *> else null
            if (f != null && f["aid"] == aid && f["st"] == "ask") tx.update(ref, "fly.st", "no")
            null
        }
    }
    /** the first ask I can say yes to; the others get a "no" right away */
    private fun takeAsk(s: Session): Ask? {
        val it = s.inbox.values.iterator()
        while (it.hasNext()) {
            val a = it.next(); it.remove(); val p = a.p
            if (p == null || !ChatDoc.validCard(p) || !askFresh(a.f) || blocked(a.uid) || !okFor(search(), a.uid, p)) { declineAsk(a.uid, a.aid); continue }
            return a
        }
        return null
    }
    private suspend fun askOne(s: Session, c: Cand) {
        val (r, aid) = sendAsk(s, c)
        fun missed() { s.miss[c.uid] = (s.miss[c.uid] ?: 0) + 1; lookAgain(s, retryMs) }   // (no answer: asked again a little later)
        if (r == "ok") { paired(s, c.uid, c.d); return }
        if (r != "asked") { missed(); return }
        val res = CompletableDeferred<String>(); s.out = Out(aid, res)   // the answer comes through the chats listener (onFly)
        val w = if (!s.alive) "end" else if (s.inbox.isNotEmpty()) "preempt" else withTimeoutOrNull(ASK_WAIT_MS) { res.await() } ?: "timeout"
        s.out = null
        if (w == "ok") { paired(s, c.uid, c.d); return }
        if (w == "no") { s.no.add("${c.uid}|${c.d["sid"]}"); return }
        if (withContext(NonCancellable) { cancelAsk(c.uid, aid) } == "ok") { paired(s, c.uid, c.d); return }   // they said yes just before I closed my ask
        if (w == "timeout") missed() else lookAgain(s, retryMs)
    }
    /** read the queue again in ms (the sooner of two wins) */
    private fun lookAgain(s: Session, ms: Long) {
        val t = SystemClock.elapsedRealtime() + ms; if (s.lookJob?.isActive == true && s.lookAt <= t) return
        s.lookJob?.cancel(); s.lookAt = t; s.lookJob = scope.launch { delay(ms); if (s.alive) { s.look = true; s.wake?.complete(Unit) } }
    }
    private suspend fun runSearch(s: Session) {
        val slow = scope.launch { delay(10_000); if (s.alive) onSlow() }   // (without a connection the button said SEARCHING for ever and nothing else, 2026-12-22)
        try { joinQueue(s) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (cur === s) {
                stop()
                onFailed(if ((e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) T("Search is not ready yet: the database rules need an update.")
                    else T("Search could not start. Check your connection and try again."))
            }
            return
        } finally { slow.cancel() }
        if (!s.alive) return   // stopped while joining (endSession removes the document; removing it here again could hit the document of the next search)
        var beat = SystemClock.elapsedRealtime(); var next: Scanner? = null; var errs = 0   // beat = when my last sign of life reached the server
        s.hb = scope.launch {   // one small write a minute while waiting
            while (true) {
                delay(QUEUE_BEAT_MS)
                if (s.alive && s.pair == null) queueRef().update("at", FieldValue.serverTimestamp())
                    .addOnSuccessListener { val t = SystemClock.elapsedRealtime(); if (t - beat > QUEUE_FRESH_MS) lookAgain(s, 0); beat = t }
                    .addOnFailureListener { e ->   // refused: when my document is gone (FLY stopped on my other device), join again, or nobody finds me
                        val c = (e as? FirebaseFirestoreException)?.code
                        if (c == FirebaseFirestoreException.Code.PERMISSION_DENIED || c == FirebaseFirestoreException.Code.NOT_FOUND)
                            queueRef().get(Source.SERVER).addOnSuccessListener { if (!it.exists() && s.alive && cur === s) restart(true) }
                    }
            }
        }
        while (s.alive && s.pair == null) {
            val a = takeAsk(s)   // someone asked me: answer first, they are waiting
            if (a != null) { if (acceptAsk(s, a)) paired(s, a.uid, a.p); continue }
            var c: Cand? = null
            if (s.look) { s.look = false; next = Scanner(s) }
            val n = next
            if (n != null) {
                try { c = n.next(); errs = 0; if (c == null) next = null }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { next = null; lookAgain(s, minOf(5000L * ++errs, 60000L)) }
            }
            if (!s.alive || s.pair != null) break
            if (c != null) { askOne(s, c); continue }
            if (s.inbox.isNotEmpty() || s.look) continue
            val wk = CompletableDeferred<Unit>(); s.wake = wk; wk.await(); s.wake = null   // nobody left to ask: wait until someone asks me, or until there is a reason to look again
        }
    }
    /** leave the queue, close everything that is still open */
    private fun endSession(s: Session) {
        if (s.ended) return; s.ended = true; s.alive = false; s.hb?.cancel(); s.lookJob?.cancel()
        s.wake?.complete(Unit); s.out?.res?.complete("end")
        leaveQueue()
        s.inbox.values.forEach { if (it.uid != s.pair) declineAsk(it.uid, it.aid) }; s.inbox.clear()
    }
    private fun paired(s: Session, other: String, card: Map<*, *>?) {
        if (s.pair != null) return; s.pair = other
        endSession(s); stop()
        onPaired(other, card)
    }

    /** the chats listener calls this for every chat document that changed (not from the cache, no pending writes): asks for me, and answers to my own ask */
    fun onFly(d: Map<String, Any?>) {
        val f = d["fly"] as? Map<*, *> ?: return; val aid = f["aid"] as? String ?: return
        val s = cur; val st = f["st"]
        if (f["from"] == uid) {
            if (s == null || s.pair != null || aid !in s.asked) return
            val o = s.out
            if (o != null && o.aid == aid) { if (st == "ok" || st == "no") o.res.complete(st as String) }
            else if (st == "ok") (f["to"] as? String)?.let { paired(s, it, f["q"] as? Map<*, *>) }   // (accepted after my wait had already ended)
            return
        }
        if (f["to"] != uid) return
        val from = f["from"] as? String ?: return
        if (st == "ok") { if (s != null && s.pair == null && f["sid"] == s.sid && aid in s.yes) paired(s, from, f["p"] as? Map<*, *>); return }   // (my yes went through)
        if (st != "ask" || !askFresh(f)) return
        if (s != null && s.alive && s.pair == null && f["sid"] == s.sid) {
            if (!s.done.add(aid)) return
            s.inbox[aid] = Ask(from, aid, f["p"] as? Map<*, *>, f)
            s.out?.res?.complete("preempt")   // stop waiting for my own ask: saying yes to this one pairs us right away
            s.wake?.complete(Unit)
        } else if (!(s != null && s.pair == from)) declineAsk(from, aid)   // not searching (any more), or an ask for an earlier search: say no at once, so they can go on
    }
}
