package com.flyntro.app

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.flyntro.app.data.*
import com.flyntro.app.gl.*
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.firestore.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import kotlin.math.floor

/** One line in the chat. who: me | them | sys */
class ChatItem(val id: String, val text: String, val who: String, at: Long = 0L, pending: Boolean = false, val still: Boolean = true) {
    var at by mutableLongStateOf(at)
    var pending by mutableStateOf(pending)
}
class RealChat(val id: String, val other: String, val last: String, val lastFrom: String, val t: Long, val seenOther: Long, val seenMe: Long) { var unread = false }
class ChatRow(val p: Person, val title: String, val sub: String, val unread: Boolean, val friend: Boolean)

/** Everything the web app's script does outside the 3D scene: accounts, profile, location, FLY pairing, chats. */
class AppModel(val act: MainActivity) : WorldUi {
    companion object {
        const val LEGAL_VERSION = "2026-12-03"
        const val SITE = "https://flyntro.github.io/flyntrorepo/"
        const val ONLINE_MS = 10 * 60 * 1000L; const val PRESENCE_EVERY = 6 * 60 * 1000L; const val ONLINE_WINDOW = 15 * 60 * 1000L; const val ONLINE_LIMIT = 40L
        const val QUEUE_FRESH_MS = 130000L; const val QUEUE_BEAT_MS = 60000L; const val CHAT_PAGE = 40L
        fun hash32(str: String): Long {
            var h = -2128831035 // 2166136261
            for (ch in str) { h = h xor ch.code; h *= 16777619 }
            h = h xor (h ushr 15); h *= -2048144789 // 2246822507
            h = h xor (h ushr 13); return h.toLong() and 0xffffffffL
        }
    }

    val main = Handler(Looper.getMainLooper())
    val scope = MainScope()
    val auth: FirebaseAuth = FirebaseAuth.getInstance()
    val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    val uid: String? = auth.currentUser?.uid
    val store: Store? = uid?.let { Store(act, it) }
    val world = World(this)

    // ---------- screen state ----------
    var phase by mutableStateOf(if (uid == null) "auth" else "loading")   // auth | loading | app
    var loadMsg by mutableStateOf("Loading the 3D Earth…")
    var statusIcon by mutableStateOf("globe"); var statusText by mutableStateOf("Choose who you want to meet and tap FLY")
    var countryIcon by mutableStateOf("pin"); var countryText by mutableStateOf("Pristina, Kosovo")
    var dockShown by mutableStateOf(false)
    var flyBusy by mutableStateOf(false)
    var toastIcon by mutableStateOf("check"); var toastText by mutableStateOf(""); var toastOn by mutableStateOf(false)
    var unreadDemo by mutableIntStateOf(0)
    var unreadCount by mutableIntStateOf(0)
    var pref by mutableStateOf(store?.pref ?: "all")
    var filterSummary by mutableStateOf("")
    var sessionName by mutableStateOf(auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: (auth.currentUser?.email?.substringBefore('@') ?: ""))
    val sessionEmail: String = auth.currentUser?.email ?: ""
    var updateUrl by mutableStateOf<String?>(null)
    var pinchHint by mutableStateOf(false)
    /** true from the moment FLY found someone until the jet has landed: no chips at the top meanwhile (owner) */
    var inFlight by mutableStateOf(false)
    var updateName by mutableStateOf("")
    var updateBusy by mutableStateOf(false); var updateProgress by mutableFloatStateOf(0f); var updateMsg by mutableStateOf("")
    private var updateWaitingPermission = false

    // chat sheet
    var chatOpen by mutableStateOf(false)
    var active by mutableStateOf<Person?>(null)
    val messages: SnapshotStateList<ChatItem> = mutableStateListOf()
    var typing by mutableStateOf("")
    var msgInput by mutableStateOf("")
    var isFriend by mutableStateOf(false)
    var moreBtn by mutableStateOf(false); var moreBusy by mutableStateOf(false)
    var seenOther by mutableLongStateOf(0L)
    var scrollToEnd by mutableIntStateOf(0)
    var keepScrollAnchor by mutableIntStateOf(0)

    // panels and modals
    var chatsOpen by mutableStateOf(false); val chatRows: SnapshotStateList<ChatRow> = mutableStateListOf()
    var acctOpen by mutableStateOf(false)
    var profileOpen by mutableStateOf(false); var profileFirst by mutableStateOf(false)
    var filtersOpen by mutableStateOf(false)
    var reportOpen by mutableStateOf(false)
    var confirmDelete by mutableStateOf(false)
    var gateOn by mutableStateOf(false); var gateMsg by mutableStateOf(""); var gateBtn by mutableStateOf("ALLOW LOCATION")
    var myPlace by mutableStateOf<Place?>(null)
    var me: Map<String, Any?>? = null
    val meState = mutableStateOf<Map<String, Any?>?>(null)
    var hinted = false

    // ---------- toast / status (callable from any thread) ----------
    private var toastJob: Runnable? = null
    private fun ui(f: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) f() else main.post(f) }
    override fun toast(icon: String, text: String, ms: Long) = ui {
        toastIcon = icon; toastText = text; toastOn = true
        toastJob?.let { main.removeCallbacks(it) }; toastJob = Runnable { toastOn = false }.also { main.postDelayed(it, ms) }
    }
    private var lastStatus = ""
    override fun status(icon: String, text: String) { val k = "$icon|$text"; if (k == lastStatus) return; lastStatus = k; ui { statusIcon = icon; statusText = text } }
    override fun country(icon: String, text: String) = ui { countryIcon = icon; countryText = text }
    fun setStatus(icon: String, text: String) = status(icon, text)

    // who it is stays a surprise until the chat opens
    override fun flightStarted(p: Person) = ui {
        toast("users", "Found someone! Taking off…")
        main.postDelayed({ if (world.mode == "flying") { pinchHint = true; main.postDelayed({ pinchHint = false }, 10000) } }, 2400)
    }
    override fun landed(p: Person) = ui {
        pinchHint = false; inFlight = false
        store?.let { s -> if (p.country.isNotEmpty()) s.countries.add(p.country); s.flights++; s.persist() }
        main.postDelayed({ openChat(p, true) }, 600)
    }
    override fun visitedCountry(name: String) = ui { store?.let { if (it.countries.add(name)) it.persist() } }

    fun <T> w(f: World.() -> T): T = synchronized(world) { world.f() }

    // ---------- start ----------
    val demo = Demo.people()
    init {
        w {
            people.addAll(demo)
            pref = this@AppModel.pref
            blocked = store?.blocked?.toSet() ?: emptySet()
            store?.view?.let { v -> val z = v.zoom.coerceIn(0.35, 2.5); uZoom = z; tZoom = z }   // only the zoom is remembered; the view is never rotated
            highlight()
        }
        refreshFilterText()
        if (uid != null) loadMsg = "Loading the 3D Earth…"
    }

    private var glReady = false; private var entered = false
    private val clockDone = CompletableDeferred<Unit>()
    private var locEarly: Deferred<Place>? = null

    fun start() {
        scope.launch(Dispatchers.IO) { try { Clock.sync() } catch (e: Exception) { }; clockDone.complete(Unit) }
        scope.launch(Dispatchers.IO) { while (isActive) { delay(600_000); try { Clock.sync() } catch (e: Exception) { } } }
        checkUpdate()
        if (uid == null) return
        locEarly = scope.async { requireLocation() }
        scope.launch {
            withTimeoutOrNull(2000) { clockDone.await() }
            withTimeoutOrNull(6000) { try { locEarly?.await() } catch (e: Exception) { } }
            while (!glReady) delay(30)
            enterApp()
        }
        main.postDelayed({ enterApp() }, 9000)
        realtimeInit()
    }

    fun onGlReady() = ui { glReady = true }

    private fun enterApp() {
        if (entered || uid == null) return; entered = true
        phase = "app"; w { enter() }; showDock()
        setStatus("globe", "Drag to spin the globe, then tap FLY")
    }

    fun screenFree() = phase == "app" && !gateOn
    fun canExplore() = screenFree() && (world.mode == "idle" || world.mode == "landed") && !chatOpen && !chatsOpen && !acctOpen && !profileOpen && !filtersOpen && !reportOpen

    fun showDock() { dockShown = true }

    // ---------- preference and filters ----------
    fun choosePref(g: String) { pref = g; store?.let { it.pref = g; it.persist() }; w { pref = g; highlight() } }
    fun refreshFilterText() {
        val f = store?.filters ?: Filters()
        filterSummary = "Ages ${f.ageMin}–${f.ageMax} · " + if (f.mode == "all" || f.countries.isEmpty()) "All countries" else if (f.mode == "only") "${f.countries.size}" + (if (f.countries.size == 1) " country only" else " countries only") else "Except ${f.countries.size}" + if (f.countries.size == 1) " country" else " countries"
    }
    fun saveFilters(f: Filters) { store?.let { it.filters = f; it.persist() }; refreshFilterText() }

    private fun passes(p: Person): Boolean {
        val s = store ?: return true; val f = s.filters
        if (s.blocked.contains(p.id) || !(s.pref == "all" || p.g == s.pref)) return false
        if (p.age < f.ageMin || p.age > f.ageMax) return false
        if (f.mode == "only" && !f.countries.contains(p.country)) return false
        if (f.mode == "except" && f.countries.contains(p.country)) return false
        return true
    }

    private fun pickDemo(): Person? {
        val last = world.last; val here = world.p.clone()
        fun fits(p: Person) = p.demo && passes(p) && p !== last
        var pool = demo.filter { fits(it) && angDist(it.v, here) > 0.13 }
        if (pool.isEmpty()) pool = demo.filter { fits(it) }
        if (pool.isEmpty()) pool = demo.filter { it.demo && passes(it) }
        if (pool.isEmpty()) return null
        val fresh = pool.filter { store?.chats?.containsKey(it.id) != true }
        val list = fresh.ifEmpty { pool }
        return list[(Math.random() * list.size).toInt()]
    }

    // ---------- FLY: pair with people who are searching at the same moment ----------
    private var finding = false; private var findT0 = 0L
    private var findJob: Job? = null; private var beatJob: Job? = null
    private var unsubQueue: ListenerRegistration? = null
    private val queueMap = HashMap<String, Map<String, Any?>>()
    private fun queueRef() = db.collection("queue").document(uid!!)

    private fun mySearch(): Map<String, Any> {
        val f = store!!.filters
        return mapOf("pref" to store.pref, "ageMin" to f.ageMin, "ageMax" to f.ageMax, "mode" to f.mode,
            "countries" to if (f.mode == "all") emptyList() else f.countries.take(250), "avoid" to store.recentUids())
    }
    private fun joinQueue() {
        val m = me ?: return
        queueRef().set(hashMapOf("name" to m["name"], "age" to m["age"], "gender" to m["gender"], "city" to (m["city"] ?: ""), "country" to (m["country"] ?: ""),
            "lat" to m["lat"], "lng" to m["lng"], "bio" to (m["bio"] ?: ""), "photo" to (m["photo"] ?: ""), "search" to mySearch(), "at" to FieldValue.serverTimestamp()))
            .addOnFailureListener { e -> if ((e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) toast("x", "Search is not ready yet: the database rules need an update.", 5000) }
    }
    private fun leaveQueue() { if (me != null) queueRef().delete() }
    private fun listenQueue() {
        stopListenQueue()
        val since = Timestamp(java.util.Date(Clock.now() - QUEUE_FRESH_MS - 30000))
        unsubQueue = db.collection("queue").whereGreaterThan("at", since).orderBy("at", Query.Direction.DESCENDING).limit(60)
            .addSnapshotListener { snap, e ->
                if (snap == null) return@addSnapshotListener
                for (ch in snap.documentChanges) { if (ch.type == DocumentChange.Type.REMOVED) queueMap.remove(ch.document.id) else queueMap[ch.document.id] = ch.document.data }
                tryPair()
            }
    }
    private fun stopListenQueue() { unsubQueue?.remove(); unsubQueue = null; queueMap.clear() }

    private class Cand(val uid: String, val self: Boolean, val g: String, val age: Int, val country: String, val search: Map<*, *>, val doc: Map<String, Any?>?)
    private fun num(x: Any?): Double = (x as? Number)?.toDouble() ?: 0.0
    private fun okFor(s: Map<*, *>?, p: Cand): Boolean {
        if (s == null) return false
        if ((s["avoid"] as? List<*>)?.contains(p.uid) == true) return false
        val pr = s["pref"] as? String ?: "all"
        if (!(pr == "all" || p.g == pr)) return false
        if (p.age < num(s["ageMin"]) || p.age > num(s["ageMax"])) return false
        val mode = s["mode"] as? String ?: "all"; val cs = (s["countries"] as? List<*>) ?: emptyList<Any>()
        if (mode == "only" && !cs.contains(p.country)) return false
        if (mode == "except" && cs.contains(p.country)) return false
        return true
    }
    private fun findPartner(): Cand? {
        val m = me ?: return null; val t = Clock.now()
        val mine = Cand(uid!!, true, m["gender"] as? String ?: "", num(m["age"]).toInt(), Geo.canon(m["country"] as? String ?: ""), mySearch(), null)
        val others = ArrayList<Cand>()
        queueMap.forEach { (u, d) ->
            val at = (d["at"] as? Timestamp)?.toDate()?.time
            val s = d["search"] as? Map<*, *>
            if (u == uid || s == null || at == null || t - at > QUEUE_FRESH_MS || store!!.blocked.contains("u_$u")) return@forEach
            others.add(Cand(u, false, d["gender"] as? String ?: "", num(d["age"]).toInt(), Geo.canon(d["country"] as? String ?: ""), s, d))
        }
        val pool = ArrayList<Cand>(); pool.add(mine); pool.addAll(others)
        val slot = floor(t / 15000.0).toLong()
        pool.sortWith { a, b -> val d = hash32(a.uid + slot).compareTo(hash32(b.uid + slot)); if (d != 0) d else if (a.uid < b.uid) -1 else 1 }
        val used = HashSet<String>()
        for (i in pool.indices) {
            val x = pool[i]; if (x.uid in used) continue
            for (j in i + 1 until pool.size) {
                val y = pool[j]; if (y.uid in used) continue
                if (okFor(x.search, y) && okFor(y.search, x)) { used.add(x.uid); used.add(y.uid); if (x.self) return y; if (y.self) return x; break }
            }
        }
        return null
    }
    private fun cancelFinding() { if (!finding) return; finding = false; findJob?.cancel(); beatJob?.cancel(); flyBusy = false; stopListenQueue(); leaveQueue() }
    private fun tryPair() {
        if (!finding || me == null) return; val y = findPartner() ?: return
        cancelFinding(); upsertReal(y.uid, y.doc!!); realById[y.uid]?.let { flyTo(it) }
    }

    fun fly(test: Boolean) {
        val mode = world.mode
        if (mode == "searching" || mode == "flying") return
        if (finding) { cancelFinding(); if (!test) { setStatus("globe", "Drag to spin the globe, then tap FLY"); toast("search", "Search stopped", 1800); return } }
        if (test) { val t = pickDemo(); if (t == null) { toast("search", "No demo profile fits your filters.", 3200); return }; flyTo(t); return }
        if (me == null) { toast("user", "Your profile is still loading. One moment…", 3000); return }
        finding = true; findT0 = System.currentTimeMillis(); flyBusy = true
        setStatus("search", "Looking for someone who is searching right now…")
        joinQueue(); listenQueue()
        beatJob = scope.launch { while (isActive) { delay(QUEUE_BEAT_MS); if (me != null) queueRef().update("at", FieldValue.serverTimestamp()).addOnFailureListener { joinQueue() } } }
        findJob = scope.launch { while (isActive) { delay(1000); if (System.currentTimeMillis() - findT0 > 45000) setStatus("search", "Still looking… try wider ages or countries, or try again later"); tryPair() } }
        tryPair()
    }

    fun flyAgain() { val a = active; if (a != null && a.demo) { closeChat(false); fly(true) } else { closeChat(); fly(false) } }

    private fun flyTo(t: Person) {
        if (t.real) store?.addRecent(t.uid)
        chatOpen = false; dockShown = false; inFlight = true; act.hideKeyboard()
        setStatus("search", if (pref == "f") "Searching for women online…" else if (pref == "m") "Searching for men online…" else "Searching for someone online…")
        w { val here = hereCountry(); flyTo(t, here) }
    }

    // ---------- chat ----------
    private var typingJob: Job? = null
    private fun chatOf(p: Person) = store!!.chats.getOrPut(p.id) { ArrayList() }
    fun isOnline(p: Person) = p.demo || System.currentTimeMillis() - p.seen < ONLINE_MS

    fun openChat(p: Person, isNew: Boolean) {
        active = p; isFriend = store?.friends?.contains(p.id) == true; typing = ""
        chatOpen = true; dockShown = false
        if (p.real) { openRealChat(p, isNew); return }
        stopRealChat(); messages.clear(); moreBtn = false; seenOther = 0
        messages.add(ChatItem("sys", "You met in ${p.city}", "sys"))
        chatOf(p).forEachIndexed { i, m -> messages.add(ChatItem("#d$i", m.t, if (m.w == "me") "me" else "them")) }
        scrollToEnd++
        if (isNew && chatOf(p).isEmpty()) theyWrite(p, Demo.fill(Demo.openers.random(), p), 1200)
    }
    private fun theyWrite(p: Person, text: String, delayMs: Long) {
        typingJob?.cancel(); typing = "${p.name} is typing…"
        typingJob = scope.launch {
            delay(delayMs); typing = ""; chatOf(p).add(Msg("them", text)); store!!.persist()
            if (active === p && chatOpen) { messages.add(ChatItem("#d${messages.size}", text, "them", still = false)); scrollToEnd++ } else { unreadDemo++; showUnread() }
        }
    }
    fun send() {
        val v = msgInput.trim(); val p = active ?: return; if (v.isEmpty()) return
        if (p.real) { msgInput = ""; scope.launch { val ok = sendReal(p, v); if (!ok && msgInput.isEmpty()) msgInput = v }; return }
        chatOf(p).add(Msg("me", v)); store!!.persist(); messages.add(ChatItem("#d${messages.size}", v, "me", still = false)); msgInput = ""; scrollToEnd++
        theyWrite(p, Demo.fill(Demo.replies.random(), p), (900 + Math.random() * 1500).toLong())
    }
    fun addFriend() {
        val p = active ?: return; val s = store ?: return; if (s.friends.contains(p.id)) return
        s.friends.add(p.id); s.persist(); isFriend = true; toast("users", "${p.name} was added to your friends")
    }
    fun closeChat(dock: Boolean = true) {
        w { hideDest = false }   // the city you flew to now shows on the map
        stopRealChat(); chatOpen = false; act.hideKeyboard()
        if (dock && world.mode != "flying" && world.mode != "searching") showDock()
    }
    fun reportAndBlock(reason: String) {
        val p = active ?: return; val s = store ?: return
        s.blocked.add(p.id); s.reports.put(JSONObject().put("id", p.id).put("reason", reason).put("at", java.time.Instant.now().toString()))
        if (p.real) { reportReal(p, reason); stopRealChat() }
        s.chats.remove(p.id); s.friends.remove(p.id); s.persist()
        w { blocked = s.blocked.toSet(); highlight() }
        w { hideDest = false }
        reportOpen = false; chatOpen = false; act.hideKeyboard(); active = null
        if (world.mode != "flying" && world.mode != "searching") showDock()
        toast("flag", "${p.name} was reported and blocked")
        showUnread()
    }

    fun showUnread() { var n = unreadDemo; realChats.values.forEach { if (it.unread) n++ }; unreadCount = n }

    fun openChatsList() {
        scope.launch {
            realChats.values.forEach { c -> try { loadProfile(c.other) } catch (e: Exception) { } }
            val s = store ?: return@launch
            chatRows.clear()
            realChats.values.filter { !s.blocked.contains("u_" + it.other) }.sortedByDescending { it.t }.forEach { c ->
                val p = realById[c.other] ?: profiles[c.other] ?: Person("u_" + c.other, "m", "Traveler", 0, "", "", 0.0, 0.0, Demo.SKIN[1], Demo.HAIR[0], "", real = true, uid = c.other)
                chatRows.add(ChatRow(p, p.name + if (p.city.isNotEmpty()) " · " + p.city else "", if (c.last.isNotEmpty()) (if (c.lastFrom == uid) "You: " else "") + c.last else "Say hi!", c.unread, false))
            }
            s.chats.keys.toList().reversed().forEach { id ->
                val l = s.chats[id] ?: return@forEach; if (l.isEmpty()) return@forEach
                val p = demo.find { it.id == id } ?: return@forEach; if (s.blocked.contains(id)) return@forEach
                val last = l.last()
                chatRows.add(ChatRow(p, p.name + " · " + p.city, (if (last.w == "me") "You: " else "") + last.t, false, s.friends.contains(p.id)))
            }
            unreadDemo = 0; showUnread(); chatsOpen = true
        }
    }

    // ---------- real people and real chats (Firestore) ----------
    val realById = HashMap<String, Person>()
    val profiles = HashMap<String, Person>()
    val realChats = LinkedHashMap<String, RealChat>()
    private var unsubChats: ListenerRegistration? = null
    private var unsubMsgs: ListenerRegistration? = null
    private var openChatId: String? = null
    private var started = false

    private fun realtimeInit() {
        scope.launch {
            try { locEarly?.await() } catch (e: Exception) { }
            val snap = try { db.collection("users").document(uid!!).get().await() } catch (e: Exception) { null }
            if (snap != null && snap.exists()) { applyMe(snap.data!!); startRealtime(); syncLocation() }
            else if (snap == null) {
                // offline: try the cache, otherwise ask again a bit later
                val c = try { db.collection("users").document(uid!!).get(Source.CACHE).await() } catch (e: Exception) { null }
                if (c != null && c.exists()) { applyMe(c.data!!); startRealtime(); syncLocation() } else { toast("x", "Online features could not load. Check your connection.", 3500); delay(5000); realtimeInit() }
            } else openProfile(true)
        }
    }

    private fun applyMe(d: Map<String, Any?>) {
        me = HashMap(d).also { it["uid"] = uid }; meState.value = me
        w { signedInWithProfile = true; placeAt(num(d["lat"]), num(d["lng"])); highlight() }
        val city = d["city"] as? String ?: ""; val co = d["country"] as? String ?: ""
        if (world.last == null && (world.mode == "intro" || world.mode == "idle")) country("pin", city + if (co.isNotEmpty()) ", $co" else "")
    }

    private fun toPerson(u: String, d: Map<String, Any?>): Person {
        val p = Person("u_$u", d["gender"] as? String ?: "m", d["name"] as? String ?: "Traveler", num(d["age"]).toInt(), d["city"] as? String ?: "", Geo.canon(d["country"] as? String ?: ""),
            num(d["lat"]), num(d["lng"]), Demo.SKIN[u[0].code % Demo.SKIN.size], Demo.HAIR[u.getOrElse(1) { 'a' }.code % Demo.HAIR.size], d["bio"] as? String ?: "", real = true, uid = u,
            photo = d["photo"] as? String ?: "", seen = (d["lastSeen"] as? Timestamp)?.toDate()?.time ?: System.currentTimeMillis())
        return p
    }
    private fun upsertReal(u: String, d: Map<String, Any?>) {
        if (u == uid) return
        val n = toPerson(u, d)
        w {
            val p = realById[u]
            if (p == null) { realById[u] = n; people.add(n) }
            else { p.g = n.g; p.name = n.name; p.age = n.age; p.city = n.city; p.country = n.country; p.lat = n.lat; p.lng = n.lng; p.bio = n.bio; p.photo = n.photo; p.seen = n.seen; p.place() }
            highlight()
        }
    }
    private fun dropReal(u: String) {
        w {
            val p = realById[u] ?: return@w
            if ((mode == "flying" || mode == "searching") && p === target) return@w
            realById.remove(u); people.remove(p)
        }
    }

    private var lastOnlineLoad = 0L
    private fun loadOnline(force: Boolean) {
        if (me == null) return; val t = System.currentTimeMillis(); if (!force && t - lastOnlineLoad < 10 * 60 * 1000) return; lastOnlineLoad = t
        val since = Timestamp(java.util.Date(Clock.now() - ONLINE_WINDOW))
        db.collection("users").whereGreaterThan("lastSeen", since).orderBy("lastSeen", Query.Direction.DESCENDING).limit(ONLINE_LIMIT).get()
            .addOnSuccessListener { snap ->
                val keep = HashSet<String>()
                snap.documents.forEach { d -> if (d.id != uid) { keep.add(d.id); upsertReal(d.id, d.data ?: emptyMap()) } }
                realById.keys.toList().forEach { if (it !in keep) dropReal(it) }
                w { highlight() }
            }
    }
    private suspend fun loadProfile(u: String): Person? {
        realById[u]?.let { return it }; profiles[u]?.let { return it }
        val ref = db.collection("users").document(u)
        val snap = try { ref.get(Source.CACHE).await() } catch (e: Exception) { try { ref.get().await() } catch (e2: Exception) { return null } }
        if (!snap.exists()) { val s2 = try { ref.get().await() } catch (e: Exception) { null }; if (s2 == null || !s2.exists()) return null; return toPerson(u, s2.data!!).also { profiles[u] = it } }
        return toPerson(u, snap.data!!).also { profiles[u] = it }
    }

    private fun startRealtime() {
        if (started) return; started = true
        unsubChats = db.collection("chats").whereArrayContains("members", uid!!).addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            val s = store!!
            for (ch in snap.documentChanges) {
                if (ch.type == DocumentChange.Type.REMOVED) { realChats.remove(ch.document.id); continue }
                val d = ch.document; val members = (d.get("members") as? List<*>)?.map { it.toString() } ?: continue
                val other = members.firstOrNull { it != uid } ?: uid
                val t = d.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(); val prev = realChats[d.id]
                val sm = d.get("seen") as? Map<*, *> ?: emptyMap<Any, Any>()
                fun ms(v: Any?) = (v as? Timestamp)?.toDate()?.time ?: 0L
                val c = RealChat(d.id, other, d.getString("lastText") ?: "", d.getString("lastFrom") ?: "", t, ms(sm[other]), ms(sm[uid]))
                val a = active; val isOpen = a != null && a.real && a.uid == other && chatOpen
                c.unread = !isOpen && c.lastFrom.isNotEmpty() && c.lastFrom != uid && t > (s.read[c.id] ?: 0L) && !s.blocked.contains("u_$other")
                if (isOpen) s.read[c.id] = t
                if (c.unread && prev != null && prev.t < t) { val p = realById[other] ?: profiles[other]; toast("chat", "New message from " + (p?.name ?: "someone"), 3000) }
                realChats[d.id] = c
                if (isOpen && openChatId == d.id) seenOther = c.seenOther
            }
            s.persist(); showUnread()
        }
        presence(true)
        scope.launch { while (isActive) { delay(60000); presence(false) } }
    }

    private var lastPresence = 0L
    var visible = true
    private fun presence(force: Boolean) {
        if (me == null || (!visible && !force)) return
        val t = System.currentTimeMillis(); if (!force && t - lastPresence < PRESENCE_EVERY) return; lastPresence = t
        db.collection("users").document(uid!!).update("lastSeen", FieldValue.serverTimestamp())
    }

    fun onResume() {
        visible = true; resumeUpdate()
        if (uid == null) return
        presence(false); if (finding) joinQueue()
        if (gateOn) { pokeGate(); return }
        if (me != null && System.currentTimeMillis() - lastLocCheck > 60000) { lastLocCheck = System.currentTimeMillis(); scope.launch { syncLocation() } }
        checkUpdate()
    }
    fun onPause() { visible = false }

    private fun stopRealChat() { unsubMsgs?.remove(); unsubMsgs = null; openChatId = null }
    private suspend fun ensureChat(p: Person): String {
        val members = listOf(uid!!, p.uid).sorted(); val id = members.joinToString("_")
        if (realChats.containsKey(id)) return id
        try { val ref = db.collection("chats").document(id); if (!ref.get().await().exists()) ref.set(hashMapOf("members" to members, "updatedAt" to FieldValue.serverTimestamp())).await() } catch (e: Exception) { }
        return id
    }
    private var seenJob: Job? = null; private var mySeenAt = 0L
    private fun markSeen(id: String) {
        if (seenJob?.isActive == true) return
        seenJob = scope.launch { delay(1500); if (openChatId != id || !visible) return@launch; db.collection("chats").document(id).update("seen.$uid", FieldValue.serverTimestamp()) }
    }
    private var oldestDoc: DocumentSnapshot? = null

    private fun openRealChat(p: Person, isNew: Boolean) {
        stopRealChat()
        val hello = "You landed in ${p.city.ifEmpty { "their city" }}. Say hi to ${p.name}!"
        messages.clear(); moreBtn = false; seenOther = 0
        messages.add(ChatItem("sys", if (isNew) hello else "Chat with ${p.name}", "sys"))
        if (me == null) return
        scope.launch {
            val id = ensureChat(p); if (active !== p) return@launch
            openChatId = id; mySeenAt = realChats[id]?.seenMe ?: 0L; seenOther = realChats[id]?.seenOther ?: 0L
            val col = db.collection("chats").document(id).collection("messages")
            var first = true; var lastTheirAt = 0L
            unsubMsgs = col.orderBy("at").limitToLast(CHAT_PAGE).addSnapshotListener(MetadataChanges.INCLUDE) { snap, e ->
                if (openChatId != id) return@addSnapshotListener
                if (snap == null) { if (e != null) messages.add(ChatItem("#err" + System.nanoTime(), "Messages could not be loaded.", "sys")); return@addSnapshotListener }
                var added = false
                for (ch in snap.getDocumentChanges(MetadataChanges.INCLUDE)) {
                    val d = ch.document; val mid = d.id; val idx = messages.indexOfFirst { it.id == mid }
                    if (ch.type == DocumentChange.Type.REMOVED) { if (idx >= 0) messages.removeAt(idx); continue }
                    val at = d.getTimestamp("at")?.toDate()?.time ?: 0L; val from = d.getString("from") ?: ""
                    if (idx < 0) { messages.add(ChatItem(mid, d.getString("text") ?: "", if (from == uid) "me" else "them", at, d.metadata.hasPendingWrites(), first)); added = true }
                    else { messages[idx].at = if (at > 0) at else messages[idx].at; messages[idx].pending = d.metadata.hasPendingWrites() }
                    if (from != uid && at > 0) lastTheirAt = maxOf(lastTheirAt, at)
                }
                if (first) {
                    first = false; oldestDoc = snap.documents.firstOrNull()
                    if (messages.isNotEmpty() && messages[0].id == "sys") messages[0] = ChatItem("sys", if (isNew && snap.isEmpty) hello else "Chat with ${p.name}", "sys")
                    moreBtn = snap.size() >= CHAT_PAGE && oldestDoc != null
                    scrollToEnd++
                } else if (added) scrollToEnd++
                if (lastTheirAt > mySeenAt && visible) { mySeenAt = lastTheirAt; markSeen(id) }
                realChats[id]?.unread = false; store!!.read[id] = System.currentTimeMillis(); store.persist(); showUnread()
            }
        }
    }
    fun loadEarlier() {
        val id = openChatId ?: return; val od = oldestDoc ?: return; moreBusy = true
        db.collection("chats").document(id).collection("messages").orderBy("at").endBefore(od).limitToLast(CHAT_PAGE).get()
            .addOnSuccessListener { older ->
                if (openChatId != id) return@addOnSuccessListener
                val items = older.documents.map { d -> val from = d.getString("from") ?: ""; ChatItem(d.id, d.getString("text") ?: "", if (from == uid) "me" else "them", d.getTimestamp("at")?.toDate()?.time ?: 0L) }
                messages.addAll(1, items.filter { n -> messages.none { it.id == n.id } })
                older.documents.firstOrNull()?.let { oldestDoc = it }
                keepScrollAnchor = items.size
                moreBtn = older.size() >= CHAT_PAGE; moreBusy = false
            }.addOnFailureListener { moreBusy = false }
    }
    private suspend fun sendReal(p: Person, text: String): Boolean {
        if (me == null) { toast("user", "Finish your profile first", 2600); return false }
        val id = openChatId ?: ensureChat(p)
        return try {
            val add = db.collection("chats").document(id).collection("messages").add(hashMapOf("from" to uid, "text" to text.take(500), "at" to FieldValue.serverTimestamp()))
            scrollToEnd++
            add.await()
            db.collection("chats").document(id).update(mapOf("lastText" to text.take(100), "lastFrom" to uid, "updatedAt" to FieldValue.serverTimestamp())).await()
            true
        } catch (e: Exception) { toast("x", "Message not sent. Check your connection.", 3000); false }
    }
    private fun reportReal(p: Person, reason: String) {
        if (me == null || !p.real) return
        db.collection("reports").add(hashMapOf("from" to uid, "about" to p.uid, "reason" to reason, "at" to FieldValue.serverTimestamp()))
    }

    // ---------- profile ----------
    fun openProfile(first: Boolean) { profileFirst = first; acctOpen = false; profileOpen = true }
    suspend fun saveProfile(name: String, age: Int?, gender: String, bio: String, age18: Boolean, terms: Boolean): String? {
        val c = myPlace
        if (name.isEmpty()) return "Please type your first name."
        if (age == null || age < 18 || age > 99) return "You must be between 18 and 99 years old."
        if (gender.isEmpty()) return "Please choose Woman or Man."
        if (c == null) { scope.launch { syncLocation() }; return "Your location is needed. Allow location and try again." }
        if (profileFirst && !age18) return "Please confirm that you are 18 or older."
        if (profileFirst && !terms) return "Please accept the Terms of Service and Privacy Policy."
        val data = hashMapOf<String, Any>("name" to name.take(40), "age" to age, "gender" to gender, "bio" to bio.trim().take(160), "city" to c.city.take(60),
            "country" to c.country, "lat" to Math.round(c.lat * 100) / 100.0, "lng" to Math.round(c.lng * 100) / 100.0,
            "photo" to (auth.currentUser?.photoUrl?.toString() ?: ""), "lastSeen" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp())
        if (profileFirst) data["accepted"] = mapOf("terms" to LEGAL_VERSION, "age18" to true, "at" to java.time.Instant.now().toString(), "app" to "android")
        return try {
            db.collection("users").document(uid!!).set(data, SetOptions.merge()).await()
            val m = HashMap(me ?: emptyMap()); m.putAll(data); m["lastSeen"] = Timestamp.now(); applyMe(m)
            profileOpen = false; startRealtime(); sessionName = name
            toast("check", "Profile saved", 2400); null
        } catch (e: Exception) { "Could not save. Check your connection and try again." }
    }

    // ---------- location: required, from the device, shown as a city only ----------
    private var gateWait: CompletableDeferred<Unit>? = null
    private var locBusy: Deferred<Place>? = null
    var lastLocCheck = 0L
    var gateDenied = false

    fun pokeGate() { gateWait?.complete(Unit); gateWait = null }

    suspend fun requireLocation(): Place {
        locBusy?.let { if (it.isActive) return it.await() }
        val d = scope.async {
            while (true) {
                try {
                    if (!act.hasLocationPermission()) { if (!act.askLocationPermission()) throw Places.LocError(1) }
                    if (!Places.gpsOn(act)) throw Places.LocError(2)
                    val pos = Places.position(act)
                    val place = Places.placeFromCoords(pos.latitude, pos.longitude) ?: throw Places.LocError(-1)
                    myPlace = place; gateOn = false; lastLocCheck = System.currentTimeMillis()
                    w { placeAt(place.lat, place.lng) }
                    if (world.last == null && (world.mode == "intro" || world.mode == "idle")) country("pin", place.city + if (place.country.isNotEmpty()) ", " + place.country else "")
                    return@async place
                } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    val code = (e as? Places.LocError)?.code ?: 2
                    gateDenied = code == 1
                    gateMsg = if (code == 1) "Location is blocked for Flyntro. Tap the button below, open Permissions, set Location to \"Allow\", then come back here."
                        else "We could not find your location. Turn on your phone's location (GPS) and check your internet connection, then try again."
                    gateBtn = if (code == 1) "OPEN SETTINGS" else "ALLOW LOCATION"
                    gateOn = true
                    val wt = CompletableDeferred<Unit>(); gateWait = wt; wt.await()
                }
            }
            @Suppress("UNREACHABLE_CODE") throw IllegalStateException()
        }
        locBusy = d
        return d.await()
    }
    fun gateButton() { if (gateDenied && !act.canAskAgain()) act.openAppSettings() else if (!Places.gpsOn(act) && act.hasLocationPermission()) act.openLocationSettings() else pokeGate() }

    suspend fun syncLocation(): Place {
        val place = requireLocation(); val m = me ?: return place
        val la = Math.round(place.lat * 100) / 100.0; val lo = Math.round(place.lng * 100) / 100.0
        if (m["city"] != place.city || m["country"] != place.country || num(m["lat"]) != la || num(m["lng"]) != lo) {
            val upd = mapOf("city" to place.city.take(60), "country" to place.country, "lat" to la, "lng" to lo)
            try { db.collection("users").document(uid!!).update(upd).await(); val n = HashMap(m); n.putAll(upd); applyMe(n) } catch (e: Exception) { }
        }
        return place
    }

    // ---------- accounts ----------
    fun authErr(e: Exception?): String = when (e) {
        is FirebaseAuthUserCollisionException -> if (e.errorCode == "ERROR_EMAIL_ALREADY_IN_USE") "An account with this email already exists. Try logging in." else "This email already has an account. Log in with your email and password."
        is FirebaseAuthWeakPasswordException -> "Use a password with at least 8 characters."
        is FirebaseAuthInvalidCredentialsException -> if (e.errorCode == "ERROR_INVALID_EMAIL") "That email address is not valid." else "Wrong email or password."
        is FirebaseAuthInvalidUserException -> "Wrong email or password."
        is FirebaseAuthRecentLoginRequiredException -> "For safety, log out, log in again, then delete your account."
        is FirebaseTooManyRequestsException -> "Too many tries. Please wait a few minutes."
        is FirebaseNetworkException -> "No internet connection."
        is FirebaseAuthException -> e.message ?: "Something went wrong. Try again."
        else -> e?.message ?: "Something went wrong. Try again."
    }
    suspend fun signup(name: String, email: String, pw: String) {
        val c = auth.createUserWithEmailAndPassword(email, pw).await()
        c.user?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build())?.await()
    }
    suspend fun login(email: String, pw: String) { auth.signInWithEmailAndPassword(email, pw).await() }
    suspend fun google(idToken: String) { auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await() }
    suspend fun resetPw(email: String) { auth.sendPasswordResetEmail(email).await() }
    fun logout() { cancelFinding(); auth.signOut(); act.restart() }
    suspend fun deleteAccount(): String? {
        val u = auth.currentUser ?: return null
        return try {
            cancelFinding()
            try { db.collection("users").document(u.uid).delete().await() } catch (e: Exception) { }
            u.delete().await(); store?.wipe(); act.restart(); null
        } catch (e: Exception) { authErr(e) }
    }

    // ---------- camera view saved per account ----------
    private var viewSave: Runnable? = null
    fun saveView() {
        pinchHint = false
        viewSave?.let { main.removeCallbacks(it) }
        viewSave = Runnable { val z = w { tZoom }; store?.let { it.view = SavedView(0.0, 0.0, z); it.persist() } }.also { main.postDelayed(it, 400) }
    }
    fun resetView() { store?.let { it.view = null; it.persist() }; toast("camera", "Camera reset", 1600) }

    // ---------- updates of the Android app (downloaded and installed from inside the app) ----------
    private var lastUpd = 0L
    fun checkUpdate(force: Boolean = false) {
        val t = System.currentTimeMillis(); if (!force && t - lastUpd < 30 * 60 * 1000) return; lastUpd = t
        scope.launch {
            try {
                val j = JSONObject(Net.get(SITE + "download/android-version.json?t=$t"))
                if (j.optInt("versionCode", 0) > BuildConfig.VERSION_CODE) { updateName = j.optString("versionName", ""); updateMsg = ""; updateUrl = j.optString("url", SITE + "download/flyntro.apk") }
                else if (force) toast("check", "You have the newest version (${BuildConfig.VERSION_NAME})", 2600)
            } catch (e: Exception) { if (force) toast("x", "Could not check for updates. Check your connection.", 3000) }
        }
    }
    fun startUpdate() {
        val url = updateUrl ?: return; if (updateBusy) return
        if (!Updater.canInstall(act)) { updateWaitingPermission = true; updateMsg = "Allow \"Install unknown apps\" for Flyntro, then come back."; Updater.openInstallPermission(act); return }
        updateBusy = true; updateProgress = 0f; updateMsg = "Downloading…"
        scope.launch {
            try {
                val f = Updater.download(act, url) { p -> main.post { updateProgress = p } }
                updateMsg = "Installing…"; Updater.install(act, f)
                updateMsg = "Confirm the update on the next screen."
            } catch (e: Exception) { updateMsg = (e.message ?: "Download failed") + ". Try again." }
            updateBusy = false
        }
    }
    /** back from the "Install unknown apps" setting: continue by itself */
    private fun resumeUpdate() { if (updateWaitingPermission && Updater.canInstall(act)) { updateWaitingPermission = false; startUpdate() } }

    fun dispose() { cancelFinding(); unsubChats?.remove(); stopRealChat(); scope.cancel() }
}
