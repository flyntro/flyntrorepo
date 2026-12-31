package com.flyntro.app

import com.flyntro.app.ui.cut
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import kotlin.math.floor

/** One line in the chat. who: me | them | sys */
/** the message a reply answers: i = its id, t = its first 80 letters, w = who wrote it (uid) */
data class Quote(val i: String, val t: String, val w: String)
class ChatItem(val id: String, val text: String, val who: String, at: Long = 0L, pending: Boolean = false, val still: Boolean = true, val snap: String? = null, val secs: Int = 0, val q: Quote? = null) {
    var at by mutableLongStateOf(at)
    var pending by mutableStateOf(pending)
}
/** one of my chats, as the chats listener last saw it (d = the chat document, mt = time of the newest message, ok = FLY paired us) */
class RealChat(val id: String, val other: String, val d: Map<String, Any?>, val pend: Boolean, val mt: Long, val last: String, val lastFrom: String,
               val t: Long, val seenOther: Long, val seenMe: Long, val ok: Boolean, val dlOther: Long = 0L) { var unread = false }
/** one row of the Chats page: [n] = new messages, [mine] = the last message is mine ([seen] = they saw it), [gone] = one of us left */
data class ChatRow(val p: Person, val text: String, val t: Long, val n: Int, val mine: Boolean, val seen: Boolean, val gone: Boolean, val friend: Boolean, val online: Boolean, val c: RealChat? = null, val dl: Boolean = false,
    val pin: Boolean = false, val mute: Boolean = false, val mu: Boolean = false,   // pinned, alerts muted, marked unread by hand
    val look: String = "") {   // (what the row shows of the person: a Person changes in place, so without this a new name or photo would not be drawn)
    val new get() = n > 0 || mu
}

/** Everything the web app's script does outside the 3D scene: accounts, profile, location, FLY pairing, chats. */
class AppModel(val act: MainActivity) : WorldUi {
    companion object {
        const val LEGAL_VERSION = "2026-12-31"
        const val SITE = "https://flyntro.com/"
        /** "Online" = active in the last 25 minutes (the profile's lastSeen is written at most every 20 minutes while the app is open) */
        const val ONLINE_MS = 25 * 60 * 1000L; const val RECENT_MS = 24 * 3600 * 1000L; const val PRESENCE_EVERY = 20 * 60 * 1000L
        const val GRACE_MS = 60 * 60 * 1000L   // a new account may use the app for 1 hour before its email is confirmed
        const val CHATS_LIMIT = 50L; const val CHAT_PAGE = 40L
    }

    val main = Handler(Looper.getMainLooper())
    val scope = MainScope()
    val auth: FirebaseAuth = FirebaseAuth.getInstance()
    val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    val uid: String? = auth.currentUser?.uid
    val store: Store? = uid?.let { Store(act, it) }
    val world = World(this)
    /** warnings and closed accounts for everyone, and the Admin page for the administrator */
    val admin = Admin(this)

    // ---------- screen state ----------
    var phase by mutableStateOf(if (uid == null) "auth" else "loading")   // auth | loading | app
    var loadMsg by mutableStateOf(T("Loading the 3D Earth…"))
    var countryText by mutableStateOf(T("Finding your location…"))
    var dockShown by mutableStateOf(false)
    var flyBusy by mutableStateOf(false)
    var toastIcon by mutableStateOf("check"); var toastText by mutableStateOf(""); var toastOn by mutableStateOf(false)
    var unreadCount by mutableIntStateOf(0)
    var pref by mutableStateOf(store?.pref ?: "all")
    var filterSummary by mutableStateOf("")
    var sessionName by mutableStateOf(auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: (auth.currentUser?.email?.substringBefore('@') ?: ""))
    val sessionEmail: String = auth.currentUser?.email ?: ""
    var pinchHint by mutableStateOf(false)
    /** true from the moment FLY found someone until the jet has landed: no chips at the top meanwhile (owner) */
    var inFlight by mutableStateOf(false)

    // chat sheet
    var chatOpen by mutableStateOf(false)
    /** a full page hides the whole globe (the chat, Chats, Settings, the profile form, a profile gallery, the admin page): nothing is drawn behind it */
    fun coversGlobe() = phase == "auth" || chatOpen || chatsOpen || settingsOpen || profileOpen || gallery != null || admin.open
    /** the person is in the middle of something: Google Play's update window waits for the next time the app opens or comes back (data/Updates.kt) */
    fun inUse() = coversGlobe() && phase != "auth" || flyBusy || inFlight || snapDraft != null || snapShow != null || verifyOpen || fbOpen || filtersOpen || filtPanel || langOpen || confirmDelete || delBusy
    var active by mutableStateOf<Person?>(null)
    val messages: SnapshotStateList<ChatItem> = mutableStateListOf()
    var msgInput by mutableStateOf("")
    var isFriend by mutableStateOf(false)
    var moreBtn by mutableStateOf(false); var moreBusy by mutableStateOf(false)
    var seenOther by mutableLongStateOf(0L)
    /** ✓ sent, ✓✓ delivered, ✓✓ blue seen (owner, 2026-12-15): the time of my newest message their phone got */
    var dlOther by mutableLongStateOf(0L)
    /** the ids of my chat photos the other person opened (they write op.<them> in the chat document, owner 2026-12-15) */
    val snapOpened: SnapshotStateList<String> = mutableStateListOf()
    var scrollToEnd by mutableIntStateOf(0)
    // the chat follows the newest message unless you scrolled up to read (ChatSheet); forceEnd = my own message: always to the end
    var forceEnd by mutableIntStateOf(0)
    // reply (owner, 2026-12-15): swipe a message to the right; the answer carries q = {i, t, w}; a tap on the quote jumps to the message
    var replyTo by mutableStateOf<Quote?>(null); var jumpTo by mutableStateOf<String?>(null); var flashId by mutableStateOf<String?>(null)
    fun replyOf(it: ChatItem) { val p = active ?: return; if (!p.real || chatLeft.isNotEmpty() || it.who == "sys") return
        replyTo = Quote(it.id, (if (it.snap != null) "📷 Photo" else it.text).cut(80), if (it.who == "me") uid ?: "" else p.uid) }
    fun qName(w: String) = if (w == uid) T("You") else active?.name ?: ""

    // panels and modals
    var chatsOpen by mutableStateOf(false); val chatRows: SnapshotStateList<ChatRow> = mutableStateListOf()
    var settingsOpen by mutableStateOf(false)
    private val prefs get() = act.getSharedPreferences("flyntro", android.content.Context.MODE_PRIVATE)
    var clock24 by mutableStateOf(act.getSharedPreferences("flyntro", android.content.Context.MODE_PRIVATE).getBoolean("clock24", false))
    var profileOpen by mutableStateOf(false); var profileFirst by mutableStateOf(false)
    var filtersOpen by mutableStateOf(false)
    /** the Filters panel above the bottom bar (Interested in + Age and countries) */
    var filtPanel by mutableStateOf(false)
    var reportOpen by mutableStateOf(false)
    var confirmDelete by mutableStateOf(false)
    var devGate by mutableStateOf(false)
    var mailGate by mutableStateOf(false); var mailMsg by mutableStateOf(""); var mailMsgOk by mutableStateOf(false)
    var gateOn by mutableStateOf(false); var gateMsg by mutableStateOf(""); var gateBtn by mutableStateOf(T("ALLOW LOCATION"))
    var myPlace by mutableStateOf<Place?>(null)
    var me: Map<String, Any?>? = null
    val meState = mutableStateOf<Map<String, Any?>?>(null)

    // ---------- toast / status (callable from any thread) ----------
    private var toastJob: Runnable? = null
    private fun ui(f: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) f() else main.post(f) }
    override fun toast(icon: String, text: String, ms: Long) = ui {
        toastIcon = icon; toastText = text; toastOn = true
        toastJob?.let { main.removeCallbacks(it) }; toastJob = Runnable { toastOn = false }.also { main.postDelayed(it, ms) }
    }
    /** the top shows only the place (owner, 2026-12-09): there is no status line, so the globe does not have to make its texts */
    override fun status(icon: String, text: String) { }
    override val wantsStatus get() = false
    /** bottom of the top city name / chips in dp from the screen top (country names stay below it) */
    var chipsBottomDp by mutableStateOf(0f)
    override fun country(icon: String, text: String) = ui { countryText = text }

    // who it is stays a surprise until the chat opens
    override fun flightStarted(p: Person) = ui {
        toast("users", T("Found someone! Taking off…"))
        main.postDelayed({ if (world.mode == "flying") { pinchHint = true; main.postDelayed({ pinchHint = false }, 10000) } }, 2400)
    }
    override fun landed(p: Person) = ui {
        pinchHint = false; inFlight = false
        store?.let { s -> if (p.country.isNotEmpty()) s.countries.add(p.country); s.flights++; s.persist() }
        main.postDelayed({ openChat(p, true) }, 600)
    }
    override fun visitedCountry(name: String) = ui { store?.let { if (it.countries.add(name)) it.persist() } }

    /** the globe view: draw every frame for a moment (set by MainActivity) */
    var onWorldChanged: (() -> Unit)? = null
    fun <T> w(f: World.() -> T): T = synchronized(world) { world.f() }.also { onWorldChanged?.invoke() }

    // ---------- start ----------
    init {
        w {
            pref = this@AppModel.pref
            km = act.getSharedPreferences("flyntro", android.content.Context.MODE_PRIVATE).getBoolean("km", false)
            cities = !act.getSharedPreferences("flyntro", android.content.Context.MODE_PRIVATE).getBoolean("nocities", false)
            blocked = store?.blocked?.toSet() ?: emptySet()
            store?.view?.let { v -> val z = v.zoom.coerceIn(0.35, World.ZOOM_MAX); uZoom = z; tZoom = z }   // only the zoom is remembered; the view is never rotated
            highlight()
        }
        refreshFilterText()
        if (uid != null) loadMsg = T("Loading the 3D Earth…")
    }

    private var glReady = false; private var entered = false
    private val clockDone = CompletableDeferred<Unit>()
    private var locEarly: Deferred<Place>? = null

    fun start() {
        scope.launch(Dispatchers.IO) { try { Clock.sync() } catch (e: Exception) { }; clockDone.complete(Unit) }
        scope.launch(Dispatchers.IO) { while (isActive) { delay(3_600_000); onScreen.first { it }; try { Clock.sync() } catch (e: Exception) { } } }   // the exact time again every hour (day and night on the globe)
        if (uid == null) return
        locEarly = scope.async { requireLocation() }
        scope.launch {
            withTimeoutOrNull(2000) { clockDone.await() }
            if (locEarly?.isActive == true) loadMsg = T("Finding your location…")
            withTimeoutOrNull(6000) { try { locEarly?.await() } catch (e: Exception) { } }
            while (!glReady) delay(30)
            enterApp()
        }
        main.postDelayed({ if (glReady) enterApp() else main.postDelayed({ enterApp() }, 16_000) }, 9000)   // (never locked behind the loading screen; a slow phone whose globe is still being made keeps the loading screen, not an empty sky, 2026-12-22)
        realtimeInit()
    }

    fun onGlReady() = ui { glReady = true }

    private fun enterApp() {
        if (entered || uid == null) return; entered = true
        phase = "app"; w { enter() }; showDock()
    }

    fun screenFree() = phase == "app" && !gateOn
    fun canExplore() = screenFree() && (world.mode == "idle" || world.mode == "landed") && !chatOpen && !chatsOpen && !settingsOpen && !profileOpen && !filtersOpen && !reportOpen

    fun showDock() { dockShown = true }

    // ---------- preference and filters ----------
    fun choosePref(g: String) {
        val changed = g != pref; pref = g; store?.let { it.pref = g; it.persist() }; w { pref = g; highlight() }
        if (changed) flyer?.restart(visible)   // (a search that is running uses the new choice)
    }
    fun refreshFilterText() {
        val f = store?.filters ?: Filters()
        val n = f.countries.size
        filterSummary = T("Ages {a}–{b}", "a" to f.ageMin, "b" to f.ageMax) + " · " + if (f.mode == "all" || n == 0) T("All countries") else if (f.mode == "only") (if (n == 1) T("1 country only") else T("{n} countries only", "n" to n)) else (if (n == 1) T("Except 1 country") else T("Except {n} countries", "n" to n))
    }
    fun saveFilters(f: Filters) { store?.let { it.filters = f; it.persist() }; refreshFilterText(); flyer?.restart(visible) }

    private fun passes(p: Person): Boolean {
        val s = store ?: return true; val f = s.filters
        if (s.blocked.contains(p.id) || !(s.pref == "all" || p.g == s.pref)) return false
        if (p.age < f.ageMin || p.age > f.ageMax) return false
        if (f.mode == "only" && !f.countries.contains(p.country)) return false
        if (f.mode == "except" && f.countries.contains(p.country)) return false
        return true
    }

    // ---------- FLY: pair with people who are searching at the same moment (Fly.kt: the same protocol and fields as the web app) ----------
    private val flyer: Fly? by lazy {
        val u = uid ?: return@lazy null
        Fly(db, u, scope, card = { myCard() }, search = { mySearch() }, blocked = { store?.blocked?.contains("u_$it") == true },
            onPaired = { o, c -> paired(o, c) },
            onStopped = { flyBusy = false },
            onFailed = { msg -> toast("x", msg, 5000) },
            onSlow = { toast("x", T("No internet connection."), 3500) })
    }
    private fun searching() = flyer?.on == true
    fun stopSearch() { flyer?.stop() }
    private fun num(x: Any?): Double = (x as? Number)?.toDouble() ?: 0.0
    private fun chatIdOf(other: String) = listOf(uid!!, other).sorted().joinToString("_")

    private fun mySearch(): Map<String, Any> {
        val s = store!!; val f = s.filters
        return mapOf("pref" to s.pref, "ageMin" to f.ageMin, "ageMax" to f.ageMax, "mode" to f.mode,
            "countries" to if (f.mode == "all") emptyList() else f.countries.take(250), "avoid" to s.recentUids())
    }
    /** my public card: the copy of my public profile that the person I am paired with gets (and that the queue shows) */
    private fun myCard(): Map<String, Any>? {
        val m = me ?: return null
        val name = (m["name"] as? String)?.takeIf { it.isNotEmpty() } ?: return null; val g = m["gender"] as? String ?: return null
        return mapOf("name" to name, "age" to num(m["age"]).toLong(), "gender" to g, "city" to (m["city"] as? String ?: ""), "country" to (m["country"] as? String ?: ""),
            "lat" to num(m["lat"]), "lng" to num(m["lng"]), "bio" to (m["bio"] as? String ?: ""), "photo" to okPhoto(m["photo"] as? String ?: ""), "pics" to Photos.picsOf(m["pics"]))
    }

    fun fly() {
        val mode = world.mode
        if (!searching() && flyWaitJob == null && mode != "searching" && mode != "flying" && notifGate()) return
        if (mode == "searching" || mode == "flying") return
        if (searching() || flyWaitJob != null) { stopSearch(); stopFlyWait(); toast("search", T("Search stopped"), 1800); return }
        val f = flyer
        if (me == null || f == null || myPlace == null || flightsN == null) { flyWhenReady(); return }
        if (flyLocked) { flyVerify(); return }   // 10 flights without the blue tick: verify first
        if (me?.get("vf") != true && me?.get("vr") == null && (flightsN ?: 0) >= FLIGHTS_WARN && !flightsOk) { flyGate(); return }   // 5–9 flights without the blue tick: a reminder
        flightsOk = false
        // FLY: wait until someone else who fits is searching at the same time. Tap again to stop.
        flyBusy = true; f.start(visible)
    }
    /** FLY tapped while the profile or the location is still loading: the button already says "Searching…" and the search starts by itself
     *  when both are there (tap again = stop). Without a connection a short message says so; a lock screen (location, email, device) explains itself. */
    private var flyWaitJob: Job? = null
    fun stopFlyWait() { flyWaitJob?.let { it.cancel(); flyWaitJob = null; flyBusy = false } }
    private fun flyWhenReady() {
        if (rtRetryJob != null) realtimeInit()   // the profile did not load (no connection): try again now
        flyBusy = true; var said = false
        flyWaitJob = scope.launch {
            while (gateOn || mailGate || devGate || myPlace == null || me == null || flightsN == null) {
                if (!said && !gateOn && !mailGate && !devGate && (me == null || flightsN == null) && rtRetryJob != null) { said = true; toast("x", T("No internet connection."), 3000) }
                delay(250); onScreen.first { it }
            }
            flyWaitJob = null; flyBusy = false
            fly()
        }
    }
    /** paired through FLY: fly to them (if a flight is already on its way, the chat waits in Chats) */
    private fun paired(o: String, card: Map<*, *>?) {
        store?.addRecent(o); countFlight()
        val go = { p: Person? -> if (p != null && world.mode != "searching" && world.mode != "flying") flyTo(p) }
        if (card != null && ChatDoc.validCard(card)) { upsertReal(o, card.entries.associate { it.key.toString() to it.value } + ("vf" to (realById[o]?.vf == true))); go(realById[o]) }   // (the tick never comes from a card: only from the profile)
        else scope.launch { go(loadProfile(o, null)) }
    }

    // ---------- FLY flights (owner, 2026-12-11): 10 without the blue tick; after the 5th a warning, after the 10th finding people needs a verified profile.
    // flights/{uid}.n counts the FLY flights (TEST flights don't count); the database rules refuse a search (queue) at 10 without users.vf.
    val FLIGHTS_FREE = 10; val FLIGHTS_WARN = 5
    var flightsN by mutableStateOf<Int?>(null)
    var flySheet by mutableStateOf(false)
    private var flightsOk = false
    private suspend fun loadFlights() {
        flightsN = try { (db.collection("flights").document(uid!!).get().await().getLong("n") ?: 0L).toInt() }
            catch (e: CancellationException) { throw e } catch (e: Exception) { flightsN ?: 0 }   // (the rules still check it)
    }
    private fun countFlight() {
        val u = uid ?: return
        flightsN = (flightsN ?: 0) + 1
        db.collection("flights").document(u).set(mapOf("n" to FieldValue.increment(1), "at" to FieldValue.serverTimestamp()), SetOptions.merge())
    }
    /** after 10 flights without the blue tick the FLY pill becomes VERIFY TO FLY (owner, 2026-12-11) */
    val flyLocked: Boolean get() = meState.value?.get("vf") != true && meState.value?.get("vr") == null && meState.value != null && (flightsN ?: 0) >= FLIGHTS_FREE && flightsN != null
    private fun flyGate() { flySheet = true }   // 5–9 flights without the blue tick: a reminder
    /** VERIFY TO FLY: the tick may have come since the profile was read, else straight to the verification */
    private fun flyVerify() {
        scope.launch {
            try {
                val s = db.collection("users").document(uid!!).get(Source.SERVER).await()
                if (s.getBoolean("vf") == true) { me?.let { me = HashMap(it).also { m -> m["vf"] = true }; meState.value = me }; fly(); return@launch }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { }
            openVerify()
        }
    }
    fun flySheetLater() { flySheet = false; flightsOk = true; fly() }
    fun flySheetVerify() { flySheet = false; openVerify() }

    private fun flyTo(t: Person) {
        if (t.real) store?.addRecent(t.uid)
        stopRealChat(); chatOpen = false; dockShown = false; inFlight = true; act.hideKeyboard()
        w { val here = hereCountry(); flyTo(t, here) }
    }

    // ---------- Settings (owner chose idea 5 "glass", 2026-12-08) ----------
    var showOnline by mutableStateOf(!prefs.getBoolean("hideonline", false))
    var receipts by mutableStateOf(!prefs.getBoolean("noreceipts", false))
    var alerts by mutableStateOf(!prefs.getBoolean("noalerts", false))
    var vibrate by mutableStateOf(!prefs.getBoolean("novibrate", false))
    var push by mutableStateOf(!prefs.getBoolean("nopush", false))   // notifications while Flyntro is closed (on by default)
    var pushText by mutableStateOf(prefs.getBoolean("pushtext", false))   // the message text in them: only when both people turned it on
    var pushAllowed by mutableStateOf(true)   // (false: notifications are turned off for Flyntro in Android's settings)
    var pvSheet by mutableStateOf(false)
    /** Settings > Display > Language: the sheet with the languages */
    var langOpen by mutableStateOf(false)
    /** a language was picked: the texts change by themselves (Compose state); the place sign and the filter line are made again */
    fun langPicked(code: String) { langOpen = false; if (code != I18n.picked) { I18n.pick(code); langTexts() } }
    /** the phone's own language changed while Flyntro is open ("Same as phone") */
    fun phoneLang() { if (I18n.refresh()) langTexts() }
    private fun langTexts() {
        refreshFilterText(); Push.channel(act)   // (its name in the phone's notification settings follows too)
        val t = world.last; val p = myPlace
        when {
            world.mode == "flying" -> world.country?.let { country("pin", I18n.cName(it)) } ?: country("waves", T("Over the ocean"))
            t != null -> country("pin", t.city + if (t.country.isNotEmpty()) ", " + I18n.cName(t.country) else "")
            p != null -> country("pin", p.city + if (p.country.isNotEmpty()) ", " + I18n.cName(p.country) else "")
            else -> if (countryText.isEmpty() || countryText.endsWith("…")) country("pin", T("Finding your location…"))
        }
    }
    /** FLY asks for notifications when they are off (owner, 2026-12-15): ALLOW NOTIFICATIONS; "Not now" = not again for a day */
    var nfSheet by mutableStateOf(false)
    private fun nfSnooze() = prefs.edit().putLong("nf_snooze", System.currentTimeMillis() + 86_400_000L).apply()
    private fun notifGate(): Boolean {
        if (me == null || uid == null || (push && Push.allowed(act)) || prefs.getLong("nf_snooze", 0L) - System.currentTimeMillis() in 1..86_400_000L) return false
        nfSheet = true; return true
    }
    fun nfAllow() {
        nfSheet = false; nfSnooze()
        scope.launch {
            prefs.edit().putBoolean("push_asked", true).putBoolean("nopush", false).apply(); push = true
            val ok = act.askNotifPermission()   // (Android 13+: the system question; after two "Don't allow" Android stops asking, so the settings open)
            pushAllowed = ok
            if (ok) Push.sync(act, true) else act.openNotifSettings()
            fly()
        }
    }
    fun nfLater() { nfSheet = false; nfSnooze(); fly() }
    var tickInfo by mutableStateOf<Pair<String, String>?>(null)   // a tapped tick: "f" (founder, gold) or "v" (verified, blue) + the name
    // "Report a problem or send feedback" (Settings): feedback/{id}, read by the administrator in Admin → Feedback (owner, 2026-12-11)
    var fbOpen by mutableStateOf(false); var fbKind by mutableStateOf(""); var fbText by mutableStateOf(""); var fbBusy by mutableStateOf(false)
    fun openFeedback() { fbKind = ""; fbText = ""; fbBusy = false; fbOpen = true }
    fun sendFeedback() {
        val t = fbText.trim().cut(1000)
        val u = uid ?: return
        if (fbKind.isEmpty() || t.length < 3 || fbBusy) return
        fbBusy = true
        val d = hashMapOf("from" to u, "kind" to fbKind, "text" to t, "at" to FieldValue.serverTimestamp(),
            "v" to BuildConfig.VERSION_NAME.take(20), "plat" to "android", "name" to ((me?.get("name") as? String) ?: "").take(40))
        scope.launch {   // (15 s without an answer = no connection: before, the button stayed on SENDING… for ever)
            val sent = try { withTimeoutOrNull(15_000) { db.collection("feedback").add(d).await(); true } == true } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
            fbBusy = false
            if (sent) { fbOpen = false; toast("check", T("Thank you! The Flyntro team got your message."), 3000) } else toast("x", T("Could not send it. Check your connection and try again."), 3500)
        }
    }
    var km by mutableStateOf(prefs.getBoolean("km", false))
    var cities by mutableStateOf(!prefs.getBoolean("nocities", false))
    var blockedOpen by mutableStateOf(false)
    val blockedList: SnapshotStateList<Person> = mutableStateListOf()
    fun setting(what: String, on: Boolean) {
        val e = prefs.edit()
        when (what) {
            "online" -> { showOnline = on; e.putBoolean("hideonline", !on); if (on) Store.global(act).edit().remove("flyntro_seen_$uid").apply(); scope.launch { delay(100); presence() } }
            "receipts" -> { receipts = on; e.putBoolean("noreceipts", !on) }
            "alerts" -> { alerts = on; e.putBoolean("noalerts", !on) }
            "vibrate" -> { vibrate = on; e.putBoolean("novibrate", !on); applyHaptics(); if (on) buzz() }
            "push" -> {
                if (on) scope.launch {
                    e.putBoolean("push_asked", true).apply()
                    if (!act.askNotifPermission()) { pushAllowed = false; toast("bell", T("Allow notifications for Flyntro in your phone's settings."), 3600); act.openNotifSettings(); return@launch }
                    pushAllowed = true; push = true; prefs.edit().putBoolean("nopush", false).apply(); Push.sync(act)
                } else { push = false; e.putBoolean("nopush", true); scope.launch { delay(50); Push.sync(act) } }
            }
            "pushtext" -> { pushText = on; e.putBoolean("pushtext", on); scope.launch { delay(50); Push.sync(act) }; if (on) pvSheet = true }
            "km" -> { km = on; e.putBoolean("km", on); w { this.km = on } }
            "cities" -> { cities = on; e.putBoolean("nocities", !on); w { this.cities = on } }
        }
        e.apply(); if (what == "online") chatView?.p?.let { chatHeader(it) }
    }
    /** the phone's own tap vibration on buttons follows Settings → Vibrate (owner, 2026-12-12) */
    fun applyHaptics() {
        com.flyntro.app.ui.Haptic.on = vibrate
        fun walk(v: android.view.View) { v.isHapticFeedbackEnabled = vibrate; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i)) }
        try { walk(act.window.decorView) } catch (e: Exception) { }
    }
    fun buzz() { try { act.window.decorView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING) } catch (e: Exception) { } }
    fun usesPassword() = auth.currentUser?.providerData?.any { it.providerId == "password" } == true
    fun changePassword() {
        val email = sessionEmail; if (email.isEmpty()) return
        scope.launch {
            try { resetPw(email); toast("mail", T("We sent a link to {email} to set a new password.", "email" to email), 4200) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { toast("x", T("Could not send the email. Try again later."), 3200) }
        }
    }
    fun mePerson(): Person? { val d = meState.value ?: return null; val u = uid ?: return null; return try { toPerson(u, d) } catch (e: Exception) { null } }
    private var blockedJob: Job? = null
    fun openBlocked() {
        blockedOpen = true; blockedJob?.cancel()
        val us = (store ?: return).blocked.filter { it.length > 2 && it.startsWith("u_") }.map { it.removePrefix("u_") }.distinct()
        fun show() { blockedList.clear(); blockedList.addAll(us.map { u -> realById[u] ?: profiles[u] ?: Person("u_$u", "m", T("Someone"), 0, "", "", 0.0, 0.0, Looks.SKIN[1], Looks.HAIR[0], "", real = true, uid = u) }.filter { store?.blocked?.contains(it.id) == true }) }
        show()   // everyone at once; the names that this phone does not have yet follow
        blockedJob = scope.launch { for (part in us.filter { realById[it] == null && profiles[it] == null }.chunked(25)) { loadProfiles(part.associateWith { null }); show() } }
    }
    fun unblock(p: Person) {
        val s = store ?: return
        s.blocked.remove(p.id); s.persist(); blockedList.remove(p); w { blocked = s.blocked.toSet(); highlight() }
        toast("check", T("{name} was unblocked", "name" to p.name), 2400)
    }
    fun share() {
        try {
            val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_TEXT, T("Fly around the globe and meet people from other countries on Flyntro: https://flyntro.com"))
            act.startActivity(android.content.Intent.createChooser(i, T("Invite friends")))
        } catch (e: Exception) { }
    }
    fun chooseClock24(on: Boolean) { clock24 = on; prefs.edit().putBoolean("clock24", on).apply() }

    // ---------- chat ----------
    /** "Online": the freshest of the person's profile (lastSeen), their "seen" time in this chat and their last message */
    fun isOnline(p: Person): Boolean {
        if (!showOnline || p.hid) return false   // ("Online status" off: you don't see it for others either; p.hid: they turned it off)
        var t = p.seen; val d = if (uid != null) realChats[chatIdOf(p.uid)]?.d else null
        if (d != null) { t = maxOf(t, ChatDoc.tms((d["seen"] as? Map<*, *>)?.get(p.uid))); if (d["lastFrom"] == p.uid) t = maxOf(t, ChatDoc.msgTime(d)) }
        return Clock.now() - t < ONLINE_MS
    }
    /** chat header (owner, 2026-12-15): 2 = Online (green), 1 = Active recently (orange, in the last 24 h), 0 = Offline */
    fun onlineLevel(p: Person): Int {
        if (isOnline(p)) return 2
        if (!showOnline || p.hid) return 0
        var t = p.seen; val d = if (uid != null) realChats[chatIdOf(p.uid)]?.d else null
        if (d != null) { t = maxOf(t, ChatDoc.tms((d["seen"] as? Map<*, *>)?.get(p.uid))); if (d["lastFrom"] == p.uid) t = maxOf(t, ChatDoc.msgTime(d)) }
        return if (t > 0 && Clock.now() - t < RECENT_MS) 1 else 0
    }
    /** the chat header (name, age, city, Online) is drawn again when these change */
    var headerOnline by mutableIntStateOf(0)
    var headerTick by mutableIntStateOf(0)
    private fun chatHeader(p: Person) { headerOnline = onlineLevel(p); headerTick++ }

    /** texts typed but not sent yet: every chat keeps its own (a text for one person must never be waiting in the box of another chat, 2026-12-22) */
    private val drafts = HashMap<String, String>()
    fun openChat(p: Person, isNew: Boolean) {
        store?.let { s -> if (s.munread.remove(p.id)) { s.persist(); showUnread() } }
        if (active?.id != p.id) {
            active?.let { if (msgInput.isNotBlank()) drafts[it.id] = msgInput else drafts.remove(it.id) }
            msgInput = drafts.remove(p.id) ?: ""; if (snapDraft?.p?.id != p.id) snapDraft = null
        }
        active = p; isFriend = store?.friends?.contains(p.id) == true; chatLeft = ""; replyTo = null; frSt = if (isFriend) "friend" else frState(p)
        chatOpen = true; dockShown = false; chatHeader(p)
        Push.clear(act, p.uid); openRealChat(p, isNew)
    }
    fun send() {
        val v = msgInput.trim(); val p = active ?: return; if (v.isEmpty()) return
        pushAskOnce(); msgInput = ""; val q = replyTo; replyTo = null; forceEnd++
        val extra: Map<String, Any> = if (q != null) mapOf("q" to mapOf("i" to q.i, "t" to q.t, "w" to q.w)) else emptyMap()
        scope.launch {
            if (sendReal(p, v, extra)) return@launch
            // not sent: the text goes back to the box of its own chat
            if (active?.id == p.id) { if (msgInput.isEmpty()) { msgInput = v; if (q != null && replyTo == null) replyTo = q } }
            else if (drafts[p.id].isNullOrEmpty()) drafts[p.id] = v
        }
    }
    fun addFriend() { active?.let { friendAsk(it) } }
    // ---------- friend requests (owner, 2026-12-15): Add friend asks the other person inside the chat, they Accept or Decline ----------
    // chat document fr = {f: the uid it is about (who asked; for 'un' who unfriended), st: 'ask' | 'ok' | 'no' | 'un', at}
    /** for the open chat: "friend", "sent" (my request waits), "got" (they asked me) or "" */
    var frSt by mutableStateOf("")
    private fun frOf(p: Person): Map<*, *>? = if (!p.real) null else realChats[chatIdOf(p.uid)]?.d?.get("fr") as? Map<*, *>
    fun frState(p: Person): String {
        if (store?.friends?.contains(p.id) == true) return "friend"
        val f = frOf(p) ?: return ""; if (f["st"] != "ask") return ""
        return if (f["f"] == uid) "sent" else if (f["f"] == p.uid) "got" else ""
    }
    private fun frPaint() { val p = active ?: return; isFriend = store?.friends?.contains(p.id) == true; val st = if (chatLeft.isNotEmpty()) (if (isFriend) "friend" else "") else frState(p); if (frSt != st) { frSt = st; scrollToEnd++ } }
    fun friendAsk(p: Person) {
        val s = store ?: return
        if (!p.real) { if (!s.friends.contains(p.id)) { s.friends.add(p.id); s.persist(); toast("users", T("{name} was added to your friends", "name" to p.name), 2200) }; frPaint(); return }
        when (frState(p)) {
            "friend" -> return
            "got" -> { friendAnswer(p, true); return }
            "sent" -> { toast("users", T("Friend request sent. Waiting for {name}.", "name" to p.name), 2600); return }
        }
        val id = chatIdOf(p.uid); val c = realChats[id]
        if (c == null || ChatDoc.ended(c.d)) { toast("userx", T("You can add friends only in an open chat."), 2600); return }
        prefs.edit().putBoolean("frask_${uid}_${p.uid}", true).apply()
        db.collection("chats").document(id).update("fr", mapOf("f" to uid, "st" to "ask", "at" to FieldValue.serverTimestamp()))
            .addOnSuccessListener { toast("users", T("Friend request sent to {name}", "name" to p.name), 2400) }
            .addOnFailureListener { toast("x", T("Could not send the friend request. Check your connection."), 3000) }
    }
    fun friendAnswer(p: Person, yes: Boolean) {
        db.collection("chats").document(chatIdOf(p.uid)).update("fr", mapOf("f" to p.uid, "st" to if (yes) "ok" else "no", "at" to FieldValue.serverTimestamp()))
            .addOnSuccessListener {
                val s = store ?: return@addOnSuccessListener
                if (yes && !s.friends.contains(p.id)) { s.friends.add(p.id); s.persist(); toast("users", T("{name} is now your friend", "name" to p.name), 2400) }
                frPaint(); chatsLiveUpdate()
            }
            .addOnFailureListener { toast("x", T("Could not answer. Check your connection."), 3000) }
    }
    /** what the other person did: my request was accepted (only if this phone sent it), or they unfriended me */
    private fun frEvent(id: String, d: Map<String, Any?>, other: String) {
        val f = d["fr"] as? Map<*, *> ?: return; val s = store ?: return
        val t = ChatDoc.tms(f["at"]); val k = "frseen_${uid}_$id"
        if (t > 0 && prefs.getLong(k, 0L) < t) {
            prefs.edit().putLong(k, t).apply(); val pid = "u_$other"
            if (f["st"] == "ok" && f["f"] == uid && prefs.getBoolean("frask_${uid}_$other", false) && !s.friends.contains(pid) && !s.blocked.contains(pid)) {
                s.friends.add(pid); s.persist(); val p = realById[other] ?: profiles[other]; toast("users", T("{name} accepted your friend request", "name" to (p?.name ?: T("Someone"))), 2800)
            }
            if (f["st"] == "un" && f["f"] == other && s.friends.remove(pid)) s.persist()
        }
        if (chatView?.id == id) frPaint()
    }
    // ✓✓ delivered: my app writes dl.<me> = the id of the newest message it got from them (only when it changed; once per burst)
    private val dlWant = HashMap<String, String>(); private val dlSent = HashMap<String, String>(); private var dlJob: Job? = null
    private fun delivered(id: String, d: Map<String, Any?>) {
        val mine = uid ?: return; val last = d["lastId"] as? String ?: return
        if ((d["dl"] as? Map<*, *>)?.get(mine) == last || dlSent[id] == last) return
        if (chatView?.id == id && chatOpen && visible && receipts) return   // (the chat is open: the "seen" write carries dl too, one write instead of two)
        dlWant[id] = last; dlJob?.cancel()
        dlJob = scope.launch { delay(400);   // (was 1.2 s: ticks felt slow, 2026-12-15)
            for ((k, v) in dlWant) { dlSent[k] = v; db.collection("chats").document(k).update("dl.$mine", v).addOnFailureListener { } }; dlWant.clear() }
    }
    /** the time (by the sender's clock) of the newest of the sender's messages that `who`'s phone received */
    private fun dlTime(d: Map<String, Any?>, who: String): Long {
        val id = (d["dl"] as? Map<*, *>)?.get(who) as? String ?: return 0L
        val sender = (d["members"] as? List<*>)?.map { it.toString() }?.firstOrNull { it != who } ?: return 0L
        val it = ((d["r"] as? Map<*, *>)?.get(sender) as? List<*>)?.firstOrNull { (it as? Map<*, *>)?.get("i") == id } as? Map<*, *>
        if (it != null) return (it["a"] as? Number)?.toLong() ?: 0L
        return if (id == d["lastId"]) ChatDoc.msgTime(d) else 0L
    }
    /** the back arrow in the chat: always back to the Chats page (it is opened at once under the chat if it was not open) */
    var chatsInstant by mutableStateOf(false)
    fun backToChats() { if (!chatsOpen) { chatsInstant = true; openChatsList() }; closeChat() }
    fun closeChat(dock: Boolean = true) {
        w { hideDest = false }   // the city you flew to now shows on the map
        stopRealChat(); chatOpen = false; replyTo = null; act.hideKeyboard()
        if (dock && world.mode != "flying" && world.mode != "searching") showDock()
    }
    fun reportAndBlock(reason: String) {
        val p = active ?: return; val s = store ?: return
        if (p.id !in s.blocked) s.blocked.add(p.id); s.reports.put(JSONObject().put("id", p.id).put("reason", reason).put("at", java.time.Instant.now().toString()))
        if (p.real) { reportReal(p, reason); val id = chatIdOf(p.uid); leaveBlocked(id, p.uid, realChats[id]?.d ?: chatView?.takeIf { it.id == id }?.d0); stopRealChat() }
        s.friends.remove(p.id); s.persist(); drafts.remove(p.id); msgInput = ""; snapDraft = null
        w { blocked = s.blocked.toSet(); highlight() }
        w { hideDest = false }
        reportOpen = false; chatOpen = false; act.hideKeyboard(); active = null
        if (world.mode != "flying" && world.mode != "searching") showDock()
        toast("flag", T("{name} was reported and blocked", "name" to p.name))
        showUnread(); if (chatsOpen) buildChatRows()   // (opened from the Chats page: the person is gone from the list too, 2026-12-23)
    }

    fun showUnread() { var n = 0; val mu = store?.munread ?: emptyList<String>(); realChats.values.forEach { if (it.unread || mu.contains("u_" + it.other)) n++ }; unreadCount = n }

    /** a chat shows in Chats: it has a message newer than my "Delete chat", or FLY paired us after it; never while unfriended */
    private fun shown(c: RealChat): Boolean { val h = ChatDoc.hidAt(c.d, uid); return (c.last.isNotEmpty() && c.mt > h) || (c.ok && ChatDoc.flyAt(c.d) > h) }
    fun isFriendOf(p: Person) = store?.friends?.contains(p.id) == true
    fun chatGone(p: Person) = p.real && ChatDoc.ended(realChats[chatIdOf(p.uid)]?.d)
    /** the name of the other person when they left (deleted) the open chat: no message box, "<name> left the chat" at the end */
    var chatLeft by mutableStateOf("")
    // press and hold a chat in Chats (or Unfriend in the profile view of a chat): Delete chat / Unfriend
    class ChatMenu(val p: Person, val step: String, val r: ChatRow? = null)   // step: "" (pick) | "del" | "unf"
    /** the other options of the chat menu (owner, 2026-12-08): profile, pin, read / unread, alerts, add friend, report */
    fun chatMenuOpt(a: String) {
        val cm = chatMenu ?: return; val p = cm.p; val s = store ?: return; chatMenu = null
        fun flip(l: ArrayList<String>, on: Boolean) { l.remove(p.id); if (on) l.add(p.id); s.persist() }
        when (a) {
            "view" -> { gallery = p; return }
            "pin" -> { val on = !s.pinned.contains(p.id); flip(s.pinned, on); toast("tack", if (on) T("Pinned to the top") else T("Unpinned"), 1800) }
            "read" -> { flip(s.munread, false); cm.r?.c?.let { c -> if (c.mt > (s.read[c.id] ?: 0L)) s.read[c.id] = c.mt; c.unread = false; s.persist() }; showUnread() }
            "unread" -> { flip(s.munread, true); showUnread() }
            "mute" -> { val on = !s.muted.contains(p.id); flip(s.muted, on); toast(if (on) "bellx" else "bell", if (on) T("No alerts from {name}", "name" to p.name) else T("Alerts from {name} are on", "name" to p.name), 2200) }
            "friend" -> friendAsk(p)
            "report" -> { openChat(p, false); reportOpen = true; return }
        }
        buildChatRows()
    }
    var chatMenu by mutableStateOf<ChatMenu?>(null)
    fun chatMenuDo() {
        val cm = chatMenu ?: return; chatMenu = null; val p = cm.p
        scope.launch {
            val ok = if (cm.step == "del") deleteChat(p) else unfriend(p)
            if (!ok) return@launch
            drafts.remove(p.id); if (active?.id == p.id) { msgInput = ""; if (chatOpen) closeChat() }
            if (gallery != null && cm.step == "unf") gallery = null
            toast(if (cm.step == "del") "trash" else "userx", if (cm.step == "del") T("You left the chat") else T("{name} was removed from your friends", "name" to p.name), 2600)
            if (chatsOpen) buildChatRows()
        }
    }
    /** leave: gone for me (h.<me>); the other person keeps it with "<name> left the chat" and can no longer write (un) */
    private suspend fun leaveChat(other: String, unf: Boolean = false) {
        val id = chatIdOf(other); val st = FieldValue.serverTimestamp(); val upd = hashMapOf<String, Any>("h.$uid" to st)
        if (!ChatDoc.ended(realChats[id]?.d)) upd["un"] = mapOf("by" to uid, "at" to st)   // (if they already left, only hide it for me)
        if (unf) upd["fr"] = mapOf("f" to uid, "st" to "un", "at" to st)   // (blocked: they stop counting me as a friend too)
        db.collection("chats").document(id).update(upd).await(); store?.addUnf(other)
    }
    private suspend fun deleteChat(p: Person): Boolean = try { leaveChat(p.uid); true }
        catch (e: CancellationException) { throw e } catch (e: Exception) { toast("x", T("Could not delete the chat. Check your connection."), 3000); false }
    /** Blocked = the chat is left as well, without a word (2026-12-31): before, the block was only known to this phone, so the other person could go on writing
     *  and my other devices still got the notifications. Also done for people who were blocked on another device or by an older version. */
    private val leftBlocked = HashSet<String>()
    private fun leaveBlocked(id: String, other: String, d: Map<String, Any?>?) {
        if (store?.blocked?.contains("u_$other") != true) { leftBlocked.remove(id); return }   // (unblocked, met again and blocked once more: left again)
        if (ChatDoc.ended(d) || !leftBlocked.add(id)) return
        val f = d?.get("fr") as? Map<*, *>
        scope.launch { try { leaveChat(other, f != null && f["st"] != "un") } catch (e: CancellationException) { throw e } catch (e: Exception) { } }
    }
    private suspend fun unfriend(p: Person): Boolean {
        val s = store ?: return false
        db.collection("chats").document(chatIdOf(p.uid)).update("fr", mapOf("f" to uid, "st" to "un", "at" to FieldValue.serverTimestamp())).addOnFailureListener { }   // (they stop counting me as a friend too)
        if (!deleteChat(p)) return false
        s.friends.remove(p.id); s.persist(); isFriend = false; return true
    }

    /** opens at once with what this phone knows (it waited for every profile before, one after another, 2026-12-22) */
    fun openChatsList() { buildChatRows(); showUnread(); chatsOpen = true; freshRows() }
    /** the people in the list are read again, so new photos and names show there too and not only after opening the chat (like the web, 2026-12-23): the 12 on the screen at most
     *  every 10 minutes, the ones further down every 6 hours (every profile is one read of the day's quota) */
    private fun freshRows() {
        if (me == null) return
        realChats.values.filter { shown(it) }.sortedByDescending { it.t }.forEachIndexed { i, c -> (realById[c.other] ?: profiles[c.other])?.let { freshProfile(it, if (i < 12) 600_000L else 21_600_000L) } }
    }
    var chatSearch by mutableStateOf(""); var chatFilter by mutableStateOf("all")
    private var chatRowsJob: Job? = null
    /** the open Chats page follows new messages */
    private fun chatsLiveUpdate() { if (!chatsOpen) return; chatRowsJob?.cancel(); chatRowsJob = scope.launch { delay(300); buildChatRows() } }
    /** the rows from what this phone knows now, and once more when the profiles that were missing have been read (all together) */
    private fun buildChatRows() {
        chatRowsJob?.cancel(); chatRowsJob = null; paintChatRows()
        val miss = realChats.values.filter { shown(it) && realById[it.other] == null && profiles[it.other] == null }.associate { it.other to it.d }
        if (miss.isNotEmpty()) chatRowsJob = scope.launch { loadProfiles(miss); paintChatRows() }
    }
    /** profiles read at the same time; one that cannot be read is left out */
    private suspend fun loadProfiles(l: Map<String, Map<String, Any?>?>, server: Boolean = true) = coroutineScope {
        l.map { (u, d) -> async { try { loadProfile(u, d, server) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } } }.awaitAll()
    }
    /** names and photos of my chats from this phone's own copy (no database reads), so the Chats page and the alerts know them right away */
    private val preAsked = HashSet<String>()
    private fun preloadProfiles() {
        val l = realChats.values.filter { realById[it.other] == null && profiles[it.other] == null && preAsked.add(it.other) }.associate { it.other to it.d }
        if (l.isNotEmpty()) scope.launch { loadProfiles(l, server = false); if (chatsOpen) paintChatRows() }
    }
    private fun paintChatRows() {
        val s = store ?: return; val mine = uid ?: return
        // real chats with messages, or where FLY paired the two people (an ask that did not work out is not a chat)
        val real = realChats.values.filter { shown(it) && !s.blocked.contains("u_" + it.other) }
        val rows = ArrayList<ChatRow>()
        real.forEach { c ->
            val p = realById[c.other] ?: profiles[c.other] ?: Person("u_" + c.other, "m", T("Traveler"), 0, "", "", 0.0, 0.0, Looks.SKIN[1], Looks.HAIR[0], "", real = true, uid = c.other)
            val gone = ChatDoc.ended(c.d); val has = c.last.isNotEmpty() && c.mt > ChatDoc.hidAt(c.d, mine); val my = has && c.lastFrom == mine
            var n = 0
            if (c.unread) {
                val after = maxOf(s.read[c.id] ?: 0L, ChatDoc.hidAt(c.d, mine))
                val arr = ((c.d["r"] as? Map<*, *>)?.get(c.other) as? List<*>) ?: emptyList<Any?>()
                n = maxOf(1, arr.count { ((it as? Map<*, *>)?.get("a") as? Number)?.toLong()?.let { a -> a > after } == true })
            }
            val frGot = !s.friends.contains(p.id) && (c.d["fr"] as? Map<*, *>)?.let { it["st"] == "ask" && it["f"] == p.uid } == true
            rows.add(ChatRow(p, if (gone) T("{name} left the chat", "name" to p.name) else if (frGot) T("Sent you a friend request") else if (has) msgText(c.last).replace('\n', ' ') else T("Say hi!"), c.t, n, my, my && c.seenOther >= c.mt && receipts, gone, s.friends.contains(p.id), !gone && isOnline(p), c, my && c.dlOther >= c.mt,
                pin = s.pinned.contains(p.id), mute = s.muted.contains(p.id), mu = n == 0 && s.munread.contains(p.id), look = p.name + "|" + p.g + "|" + p.city + "|" + p.country + "|" + p.pics + "|" + p.vf + "|" + p.photo))
        }
        rows.sortWith(compareByDescending<ChatRow> { it.pin }.thenByDescending { it.t })   // pinned chats first
        if (rows != chatRows.toList()) { chatRows.clear(); chatRows.addAll(rows) }
    }
    /** "4:35 PM" today, "Yesterday", "Mon" this week, else "Dec 3" */
    fun chatWhen(ms: Long): String {
        if (ms <= 0) return ""
        val z = java.time.ZoneId.systemDefault(); val t = java.time.Instant.ofEpochMilli(ms).atZone(z); val today = java.time.Instant.ofEpochMilli(Clock.now()).atZone(z).toLocalDate()
        val d = t.toLocalDate(); val f = { p: String -> t.format(java.time.format.DateTimeFormatter.ofPattern(p, I18n.locale)) }
        return when {
            d == today -> f(if (clock24) "HH:mm" else "h:mm a")
            d == today.minusDays(1) -> T("Yesterday")
            d.isAfter(today.minusDays(7)) -> f("EEE")
            else -> I18n.day(t)
        }
    }

    // ---------- real people and real chats (Firestore) ----------
    // users/{uid}: public profile (name, age, gender, city + city coordinates, bio, photo, lastSeen)
    // chats/{uidA_uidB}: members, the newest messages of each person (r.<uid>), the last message, "seen" times and the FLY handshake (fly)
    // chats/{id}/messages: every message of chats that older app versions also use; reports: report-and-block reports
    val realById = HashMap<String, Person>()
    val profiles = HashMap<String, Person>()
    val realChats = LinkedHashMap<String, RealChat>()
    private var unsubChats: ListenerRegistration? = null
    private var started = false
    /** is Flyntro on the screen? The loops below wait for it, so nothing wakes the phone while the app is in the background (2026-12-22) */
    private val onScreen = MutableStateFlow(true)
    var visible: Boolean get() = onScreen.value; set(v) { onScreen.value = v }

    // ---------- settings + filters saved in the account (owner, 2026-12-12, same as the web: prefsSnap/prefsApply/prefsPull in index.html) ----------
    // prefs/{uid} = {s, at}; s = data/PrefsCopy.kt. What this phone changed and what another device changed are put together (PrefsCopy.merge); changes are written a few seconds later.
    private var prefsLast = ""; private var prefsOn = false
    private fun prefsSnap(): PrefsCopy? {
        val s = store ?: return null; val set = LinkedHashSet<String>()
        for ((k, on) in listOf("hideonline" to !showOnline, "noreceipts" to !receipts, "noalerts" to !alerts, "novibrate" to !vibrate, "km" to km, "nocities" to !cities, "clock24" to clock24, "pushtext" to pushText)) if (on) set.add(k)
        return PrefsCopy(s.pref, s.filters.copy().also { it.countries = ArrayList(it.countries.takeLast(300)) },
            mapOf("friends" to s.friends.takeLast(500), "blocked" to s.blocked.takeLast(500), "pinned" to s.pinned.takeLast(200), "muted" to s.muted.takeLast(200)), set)
    }
    private fun prefsApply(c: PrefsCopy) {
        val s = store ?: return
        s.pref = c.pref; pref = c.pref; s.filters = c.filters.copy()
        for ((k, l) in listOf("friends" to s.friends, "blocked" to s.blocked, "pinned" to s.pinned, "muted" to s.muted)) { l.clear(); l.addAll(c.list(k)) }
        s.persist()
        fun on(k: String) = k in c.set
        showOnline = !on("hideonline"); receipts = !on("noreceipts"); alerts = !on("noalerts"); vibrate = !on("novibrate"); km = on("km"); cities = !on("nocities"); clock24 = on("clock24"); pushText = on("pushtext"); 
        prefs.edit().putBoolean("hideonline", !showOnline).putBoolean("noreceipts", !receipts).putBoolean("noalerts", !alerts).putBoolean("novibrate", !vibrate)
            .putBoolean("km", km).putBoolean("nocities", !cities).putBoolean("clock24", clock24).putBoolean("pushtext", pushText).apply()
        applyHaptics(); refreshFilterText()
        val p = pref; val k = km; val ci = cities
        w { pref = p; this.km = k; this.cities = ci; blocked = s.blocked.toSet(); highlight() }
        active?.let { isFriend = isFriendOf(it) }
        showUnread(); chatsLiveUpdate()
    }
    private var prefsJob: Job? = null
    /** my account's copy first (tried again while there is no connection: before, one offline start meant no saving until the next start), then my changes a few seconds after they are made */
    private fun prefsStart() {
        if (prefsJob?.isActive == true) return
        prefsJob = scope.launch {
            var wait = 5000L
            while (!prefsPull()) { delay(wait); wait = minOf(wait * 2, 120_000L); onScreen.first { it } }
            while (true) { onScreen.first { it }; prefsPush(); delay(4000) }
        }
    }
    private suspend fun prefsPull(): Boolean {
        val u = uid ?: return true
        val d = try { db.collection("prefs").document(u).get(Source.SERVER).await() } catch (e: CancellationException) { throw e } catch (e: Exception) { return false }
        val mine = prefsSnap() ?: return true; val cs = if (d.exists()) d.get("s") as? Map<*, *> else null
        val at = (d.get("at") as? Number)?.toLong() ?: 0L
        if (cs != null) {
            val theirs = PrefsCopy.of(cs, mine); val (was, base) = prefsBase(u, mine)
            if (at > was) { prefsApply(PrefsCopy.merge(base, mine, theirs)); prefsBase(u, at, theirs) }   // changed on another device
            else if (base == null && at == was) prefsBase(u, at, theirs)   // (the first start of 1.1.1: nothing changed since the last time, so this is the common copy)
            prefsLast = theirs.key
        } else prefsLast = ""
        prefsOn = true; return true   // (what this phone changed meanwhile is written next)
    }
    /** the copy that this phone and the account last had in common, and its time (versions before 1.1.1 kept only the time) */
    private fun prefsBase(u: String, mine: PrefsCopy): Pair<Long, PrefsCopy?> = prefs.getLong("flyntro_psync_$u", 0L) to PrefsCopy.ofJson(prefs.getString("flyntro_pbase_$u", null), mine)
    private fun prefsBase(u: String, at: Long, s: PrefsCopy) { prefs.edit().putLong("flyntro_psync_$u", at).putString("flyntro_pbase_$u", s.json()).apply() }
    private var prefsBusy = false; private var prefsNot = 0L
    /** my changes go into the account: read and written in one step, so a change made on another device since my last look is kept */
    fun prefsPush(): com.google.android.gms.tasks.Task<*>? {
        val u = uid ?: return null; if (!prefsOn || prefsBusy || auth.currentUser == null || android.os.SystemClock.elapsedRealtime() < prefsNot) return null
        val mine = prefsSnap() ?: return null; if (mine.key == prefsLast) return null
        prefsBusy = true
        val ref = db.collection("prefs").document(u); val (was, base) = prefsBase(u, mine); val now = Clock.now()   // (the exact time, not the phone's clock: a phone set to tomorrow would win over every other device)
        return db.runTransaction { tx ->
            val d = tx.get(ref); val cs = d.get("s") as? Map<*, *>; val at = (d.get("at") as? Number)?.toLong() ?: 0L
            val s = if (cs != null && at > was) PrefsCopy.merge(base, mine, PrefsCopy.of(cs, mine)) else mine
            val t = maxOf(now, at + 1); tx.set(ref, mapOf("s" to s.map(), "at" to t)); s to t
        }.addOnSuccessListener { (s, t) ->
            prefsBusy = false; if (disposed) return@addOnSuccessListener
            prefsBase(u, t, s); prefsLast = s.key
            if (s.key != mine.key) prefsSnap()?.let { prefsApply(PrefsCopy.merge(mine, it, s)) }   // the other device's changes come in here too; what was changed here in these moments stays
        }.addOnFailureListener { prefsBusy = false; prefsNot = android.os.SystemClock.elapsedRealtime() + 20_000 }   // (no connection: again in a while)
    }

    private var rtTry = 0; private var rtRetryJob: Job? = null
    private fun realtimeInit() {
        rtRetryJob?.cancel(); rtRetryJob = null
        scope.launch {
            // the profile and the chats load while the location is being found (its lock screen shows when it is needed; FLY waits for both)
            prefsStart()   // my settings and filters from my account (any device)
            if (unsubChats == null) listenChats(true)   // my chats at once from this phone's copy (works offline), the server then brings what changed (owner, 2026-12-15)
            requireVerified()   // the app stays locked until an email/password account has confirmed its email (the database rules require it too)
            if (admin.watch()) return@launch   // closed or paused by the administrator: only the lock screen (BanGate)
            admin.watchFlag()   // (someone reported me: a warning)
            if (claimDevice() == "taken") { devOwner(); dropNewAccount(); graceSheet = false; graceJob?.cancel(); graceJob = null; devGate = true; return@launch }   // one account per device
            launch { loadFlights() }
            val snap = try { db.collection("users").document(uid!!).get().await() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            // never show "create your profile" because of a network error (or an old copy on this phone that says there is none)
            if (snap == null || (!snap.exists() && snap.metadata.isFromCache)) { rtRetry(T("Your profile could not load. Check your connection.")); return@launch }
            rtTry = 0
            if (snap.exists()) { applyMe(snap.data!!); startRealtime(); syncLocation() }   // (syncLocation waits for the location, then keeps the profile city right)
            else { try { locEarly?.await() } catch (e: CancellationException) { throw e } catch (e: Exception) { }; openProfile(true) }   // a new profile needs the city
        }
    }
    /** try again in 5 s, 10 s, 20 s … (at most 2 minutes), or at once when the app comes back to the screen; the message shows only once */
    private fun rtRetry(msg: String) {
        if (rtTry == 0) toast("x", msg, 3500)
        val wait = minOf(120_000L, 5000L shl minOf(rtTry++, 5))
        rtRetryJob = scope.launch { delay(wait); rtRetryJob = null; realtimeInit() }
    }

    private fun applyMe(d: Map<String, Any?>) {
        me = HashMap(d).also { it["uid"] = uid }; meState.value = me
        if (snapSeenFor != uid) loadSnapSeen()
        if (!pushStarted) { pushStarted = true; pushAllowed = Push.allowed(act); scope.launch { Push.sync(act) } }   // (this phone's notifications, once per start)
        w { signedInWithProfile = true; placeAt(num(d["lat"]), num(d["lng"])); highlight() }
        val city = d["city"] as? String ?: ""; val co = d["country"] as? String ?: ""
        if (world.last == null && (world.mode == "intro" || world.mode == "idle")) country("pin", city + if (co.isNotEmpty()) ", " + I18n.cName(co) else "")
    }

    /** a profile or a FLY card (written by the other person's app, so the sizes and numbers are checked here too) */
    fun toPerson(u: String, d: Map<String, Any?>): Person {
        fun s(k: String, n: Int) = (d[k] as? String ?: "").take(n)
        fun deg(k: String, m: Double) = num(d[k]).let { if (it.isNaN()) 0.0 else it.coerceIn(-m, m) }
        return Person("u_$u", if (d["gender"] == "f") "f" else "m", s("name", 80).ifBlank { T("Traveler") }, num(d["age"]).toInt().coerceIn(0, 120), s("city", 80), Geo.canon(s("country", 80)),
            deg("lat", 90.0), deg("lng", 180.0), Looks.SKIN[u.getOrElse(0) { 'a' }.code % Looks.SKIN.size], Looks.HAIR[u.getOrElse(1) { 'a' }.code % Looks.HAIR.size], s("bio", 200), real = true, uid = u,
            photo = d["photo"] as? String ?: "", pics = Photos.picsOf(d["pics"]), vf = d["vf"] == true, about = About.of(d), seen = ChatDoc.tms(d["lastSeen"]).takeIf { it > 0 } ?: Clock.now())   // (no lastSeen: the copy came from a live search, so they are online now)
    }
    /** the same from the profile itself (users/{uid}): no "last active" time there = this person turned "Online status" off */
    fun fromProfile(u: String, d: Map<String, Any?>) = toPerson(u, d).also { if (d["lastSeen"] == null) { it.seen = 0L; it.hid = true } }
    /** a person met through FLY (their place is where the jet flies to) */
    private fun upsertReal(u: String, d: Map<String, Any?>) {
        if (u == uid) return
        val n = toPerson(u, d)
        w {
            val p = realById[u]
            if (p == null) { realById[u] = n; people.add(n) }
            else if (!(target === p && (mode == "flying" || mode == "searching"))) {   // never move the place the jet is flying to
                p.g = n.g; p.name = n.name; p.age = n.age; p.city = n.city; p.country = n.country; p.lat = n.lat; p.lng = n.lng; p.bio = n.bio; p.photo = n.photo; p.pics = n.pics; p.seen = n.seen; p.hid = n.hid; p.vf = n.vf; p.place()
            }
            highlight()
        }
    }
    /** profiles of people we chat with: from this phone first (no read), then from the copy in the chat document, then from the database */
    private suspend fun loadProfile(u: String, chatDoc: Map<String, Any?>?, server: Boolean = true): Person? {
        realById[u]?.let { return it }; profiles[u]?.let { return it }
        if (u.isEmpty() || '/' in u) return null   // (not a user id)
        val ref = db.collection("users").document(u); var data: Map<*, *>? = null; var card = false
        try { val s = ref.get(Source.CACHE).await(); if (s.exists()) data = s.data } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        if (data == null) data = ChatDoc.cardIn(chatDoc, u)?.let { c -> card = true; c.entries.associate { it.key.toString() to it.value } + ("vf" to false) }   // (the tick never comes from a card: freshProfile reads it)
        if (data == null && !server) return null
        if (data == null) { try { val s = ref.get().await(); if (s.exists()) { data = s.data; freshAt[u] = System.currentTimeMillis() } } catch (e: CancellationException) { throw e } catch (e: Exception) { return null } }
        val dd = data?.entries?.associate { it.key.toString() to it.value } ?: return null
        realById[u]?.let { return it }; profiles[u]?.let { return it }   // (read twice at the same moment: everyone gets the same Person)
        val p = if (card) toPerson(u, dd).also { it.seen = 0L } else fromProfile(u, dd)
        profiles[u] = p; return p
    }
    private val freshAt = HashMap<String, Long>()
    /** the chat header (name, city, Online): the person's profile is read again at most every 10 minutes */
    private fun freshProfile(p: Person, every: Long = 600_000L) {
        if (!p.real || System.currentTimeMillis() - (freshAt[p.uid] ?: 0L) < every) return
        freshAt[p.uid] = System.currentTimeMillis()
        db.collection("users").document(p.uid).get().addOnSuccessListener { s ->
            val d = s.data ?: return@addOnSuccessListener; val n = fromProfile(p.uid, d)
            w { p.name = n.name; p.age = n.age; p.g = n.g; p.bio = n.bio; p.photo = n.photo; p.pics = n.pics; p.seen = n.seen; p.hid = n.hid; p.city = n.city; p.country = n.country; p.vf = n.vf; p.about = n.about }   // (not the coordinates: the jet may be on its way there)
            if (active === p && chatOpen) chatHeader(p)
            chatsLiveUpdate()
        }.addOnFailureListener { freshAt.remove(p.uid) }
    }

    private fun startRealtime() {
        if (started) return; started = true
        if (unsubChats == null) listenChats(true)
        presence()
        scope.launch { while (isActive) { delay(120_000); onScreen.first { it }; presence() } }
    }

    private var chatsRetry = 0; private var chatsLive = false
    /** the chat documents are turned into maps off the main thread, one after the other (50 chats with their messages made the start stutter, 2026-12-22) */
    private val chatsExec = java.util.concurrent.ThreadPoolExecutor(1, 1, 5, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()).apply { allowCoreThreadTimeOut(true) }
    private class ChatChange(val id: String, val removed: Boolean, val d: Map<String, Any?>, val pend: Boolean)
    /** my chats: the newest 50 (needs the index in firestore.indexes.json; without it every chat document is read once, which also works) */
    private fun listenChats(indexed: Boolean) {
        var q: Query = db.collection("chats").whereArrayContains("members", uid!!)
        if (indexed) q = q.orderBy("updatedAt", Query.Direction.DESCENDING).limit(CHATS_LIMIT)
        unsubChats = q.addSnapshotListener(chatsExec, MetadataChanges.INCLUDE) { snap, e ->
            if (snap != null) {
                val live = !snap.metadata.isFromCache
                val l = snap.getDocumentChanges(MetadataChanges.INCLUDE).map { ch -> val doc = ch.document; val gone = ch.type == DocumentChange.Type.REMOVED
                    ChatChange(doc.id, gone, if (gone) emptyMap() else doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE), doc.metadata.hasPendingWrites()) }
                main.post { if (!disposed) { chatsRetry = 0; onChats(l, live) } }
                return@addSnapshotListener
            }
            main.post {
                if (disposed) return@post
                unsubChats?.remove(); unsubChats = null
                if (indexed && e?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) { listenChats(false); return@post }   // the index is not there (yet)
                val wait = minOf(60_000L, 3000L shl minOf(chatsRetry++, 5))
                main.postDelayed({ if (!disposed && unsubChats == null && auth.currentUser != null) listenChats(indexed) }, wait)
            }
        }
    }
    /** pull to refresh on Chats: reconnect to the database (listeners resume and read only what changed) and wait for the server's answer */
    private var chatsLiveWait: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    suspend fun refreshChats() {
        if (uid == null) { delay(900); return }
        val w = kotlinx.coroutines.CompletableDeferred<Unit>(); chatsLiveWait = w
        // both at once, they are done in this order: waiting in between left the database off for good when the page was closed at that moment (2026-12-22)
        try { db.disableNetwork(); db.enableNetwork() } catch (_: Exception) {}
        try { withTimeoutOrNull(8000) { w.await() } } finally { if (chatsLiveWait === w) chatsLiveWait = null }
        chatsLiveUpdate()
    }
    private fun onChats(l: List<ChatChange>, live: Boolean) {
        val s = store ?: return; val mine = uid ?: return; var changed = false
        if (live) chatsLiveWait?.let { chatsLiveWait = null; it.complete(Unit) }
        for (ch in l) {
            val id = ch.id; val d = ch.d; val pend = ch.pend
            if (ch.removed) { realChats.remove(id); continue }
            val other = (d["members"] as? List<*>)?.map { it.toString() }?.firstOrNull { it != mine } ?: continue
            if (id != chatIdOf(other)) continue   // (one chat per person: anything else was not made by our apps)
            val prev = realChats[id]; val mt = minOf(ChatDoc.msgTime(d), Clock.now() + 60_000L); val sm = d["seen"] as? Map<*, *>
            val c = RealChat(id, other, d, pend, mt, (d["lastText"] as? String ?: "").take(200), d["lastFrom"] as? String ?: "", if (mt > 0) mt else ChatDoc.tms(d["updatedAt"]),
                ChatDoc.tms(sm?.get(other)), ChatDoc.tms(sm?.get(mine)), (d["fly"] as? Map<*, *>)?.get("st") == "ok", dlTime(d, other))
            val cv = chatView; val isOpen = cv != null && cv.id == id && chatOpen && visible; val read = s.read[id] ?: 0L
            c.unread = !isOpen && c.lastFrom.isNotEmpty() && c.lastFrom != mine && mt > read && mt > ChatDoc.hidAt(d, mine) && !ChatDoc.ended(d) && !s.blocked.contains("u_$other")
            if (ChatDoc.ended(d) && !pend) s.addUnf(other, ChatDoc.unAt(d))   // one of us left: FLY does not pair us again for a day
            if (isOpen && mt > read) { s.read[id] = mt; changed = true }
            if (c.unread && live && chatsLive && mt > (prev?.mt ?: 0L)) { val p = realById[other] ?: profiles[other]; if (alerts && !s.muted.contains("u_$other")) { toast("chat", T("New message from {name}", "name" to (p?.name ?: T("someone"))), 3000); if (vibrate) buzz() } }
            realChats[id] = c
            if (live && !pend && d["lastFrom"] == other && (d["lastId"] as? String).orEmpty().isNotEmpty() && !ChatDoc.ended(d) && !s.blocked.contains("u_$other")) delivered(id, d)
            if (!pend) frEvent(id, d, other)
            if (!pend && live) leaveBlocked(id, other, d)
            if (!pend && live) flyer?.onFly(d)   // asks for me, and answers to my own ask
            if (cv != null && cv.id == id) chatFromDoc(cv)
        }
        if (live) chatsLive = true
        if (changed) s.persist()
        preloadProfiles(); showUnread(); chatsLiveUpdate()
    }

    /** "last active" for chat headers: written at most every 20 minutes, and only while the app is on screen */
    private fun presence() {
        val m = me ?: return; val sp = Store.global(act); val k = "flyntro_seen_$uid"; val t = Clock.now(); val ref = db.collection("users").document(uid ?: return)
        if (!showOnline) {   // Settings: "Online status" off = the time is taken out of my profile (before, the last one stayed there for everybody to read, 2026-12-31)
            val was = m["lastSeen"] ?: return
            fun put(v: Any?) { me = HashMap(me ?: return).also { it["lastSeen"] = v }; meState.value = me }
            put(null); sp.edit().remove(k).apply(); ref.update("lastSeen", FieldValue.delete()).addOnFailureListener { put(was) }
            return
        }
        if (!visible || t - sp.getLong(k, 0L) in 0 until PRESENCE_EVERY) return   // (a time in the future comes from a phone whose clock was wrong: written again)
        sp.edit().putLong(k, t).apply(); if (m["lastSeen"] == null) { me = HashMap(m).also { it["lastSeen"] = Timestamp.now() }; meState.value = me }
        ref.update("lastSeen", FieldValue.serverTimestamp())
    }

    fun onResume() {
        visible = true
        if (uid == null || disposed) return
        if (pushStarted) { val ok = Push.allowed(act); if (ok != pushAllowed) { pushAllowed = ok; if (ok && push) scope.launch { Push.sync(act, true) } } }   // (back from the phone's notification settings)
        if (mailGate) mailCheck(false)   // back from the email app: check the link at once
        if (graceEnd > 0 && graceJob != null) scope.launch { graceConfirmed() }
        if (rtRetryJob != null) realtimeInit()
        presence(); flyer?.resume()   // a search that paused in the background goes on
        chatView?.let { chatFromDoc(it) }   // messages that came in meanwhile are now seen
        if (gateOn) { pokeGate(); return }
        if (me != null && System.currentTimeMillis() - lastLocCheck > 60000) { lastLocCheck = System.currentTimeMillis(); scope.launch { syncLocation() } }
    }
    fun onPause() {
        if (disposed) return
        if (seenFor != null) flushSeen()   // (they were on screen until now)
        visible = false; prefsPush(); flyer?.pause()   // the search pauses (its queue document is removed) and starts again by itself when the app comes back
    }

    /* ----- real chat -----
       The newest messages of each person are kept in the chat document itself (r.<uid>, up to 100 each; older ones are removed), so opening a
       chat costs no reads and a message is one write. Chats that older app versions also use (no "rs" flag) keep every message in
       chats/{id}/messages as well; for those the newest 40 are read from there, older ones on tap. */
    private class CMsg(val id: String, val from: String, val text: String, var t: Long) { var pend = false; var sub = false; var snap: String? = null; var secs = 0; var q: Quote? = null }
    private class ChatView(val id: String, val p: Person, val isNew: Boolean, val hello: String) {
        val msgs = HashMap<String, CMsg>(); val items = HashMap<String, ChatItem>(); val okIds = HashSet<String>()
        var oldest: DocumentSnapshot? = null; var floor = Long.MIN_VALUE; var sub = false; var seenUpTo = 0L
        var d0: Map<String, Any?>? = null; var painted = false; var unsub: ListenerRegistration? = null; var hid = 0L
    }
    private var chatView: ChatView? = null
    private var seenJob: Job? = null; private var seenFor: ChatView? = null

    private fun stopRealChat() { if (seenFor != null) flushSeen(); chatView?.unsub?.remove(); chatView = null; moreBtn = false; moreBusy = false }
    private fun openRealChat(p: Person, isNew: Boolean) {
        stopRealChat()
        val id = chatIdOf(p.uid); val hello = T("You landed in {city}. Say hi to {name}!", "city" to p.city.ifEmpty { T("their city") }, "name" to p.name)
        val cv = ChatView(id, p, isNew, hello); chatView = cv
        messages.clear(); seenOther = 0; dlOther = 0; snapOpened.clear()
        messages.add(ChatItem("sys", if (isNew) hello else T("Chat with {name}", "name" to p.name), "sys"))
        if (realChats.containsKey(id)) { showChat(cv); return }
        if (me == null) return
        scope.launch {   // an older chat that is not among the newest 50: read its document once
            try {
                val s = db.collection("chats").document(id).get().await()
                if (chatView !== cv) return@launch
                if (s.exists()) cv.d0 = s.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)   // (FLY makes the chat document: without one there is no chat)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { }
            if (chatView === cv) showChat(cv)
        }
    }
    private fun showChat(cv: ChatView) {
        val c = realChats[cv.id]; val d = c?.d ?: cv.d0
        cv.seenUpTo = c?.seenMe ?: ChatDoc.tms((d?.get("seen") as? Map<*, *>)?.get(uid))
        chatFromDoc(cv); scrollToEnd++
        if (c != null) { val s = store!!; if (c.mt > (s.read[cv.id] ?: 0L)) { s.read[cv.id] = c.mt; s.persist() }; c.unread = false; showUnread() }
        freshProfile(cv.p)
    }
    /** the chat document changed (or the chat was just opened): take the newest messages from it */
    private fun chatFromDoc(cv: ChatView) {
        if (chatView !== cv) return
        val c = realChats[cv.id]; val d = c?.d ?: cv.d0 ?: return
        cv.hid = ChatDoc.hidAt(d, uid)
        val left = if (ChatDoc.ended(d) && ChatDoc.unBy(d) != uid) cv.p.name else ""; if (chatLeft != left) { chatLeft = left; if (left.isNotEmpty()) scrollToEnd++ }
        val r = d["r"] as? Map<*, *>; val mine = uid ?: return; val other = cv.p.uid; val pend = c?.pend == true
        var horizon = Long.MIN_VALUE; val now = HashSet<String>(); val lim = Clock.now() + 60_000L   // (no message is from the future: a made-up time would keep it at the end for good)
        for (u in listOf(mine, other)) {
            val arr = r?.get(u) as? List<*> ?: continue
            if (arr.size >= ChatDoc.R_KEEP) (arr[0] as? Map<*, *>)?.let { horizon = maxOf(horizon, minOf((it["a"] as? Number)?.toLong() ?: 0L, lim)) }   // older messages of this person are no longer in the document
            for (x0 in arr) {
                val x = x0 as? Map<*, *> ?: continue; val i = ChatDoc.msgId(x["i"]) ?: continue
                val m = cv.msgs.getOrPut(i) { CMsg(i, u, ChatDoc.text(x["t"]), minOf((x["a"] as? Number)?.toLong() ?: 0L, lim)) }
                if (m.snap == null) ChatDoc.snapId(x["s"])?.let { s -> m.snap = s; m.secs = (x["d"] as? Number)?.toInt()?.coerceIn(1, 60) ?: 5 }   // (a chat photo: also when the same message came from the messages collection first)
                if (m.q == null) (x["q"] as? Map<*, *>)?.let { q -> ChatDoc.msgId(q["i"])?.let { qi -> m.q = Quote(qi, (q["t"] ?: "").toString().take(80), (q["w"] ?: "").toString()) } }   // (a reply: the message it answers)
                if (u == mine) { now.add(i); if (!pend) cv.okIds.add(i); m.pend = pend && i !in cv.okIds }
            }
        }
        // a message of mine that was shown while it was being sent, but did not go through: take it away again
        cv.msgs.values.removeAll { it.pend && it.from == mine && it.id !in now && !it.sub }
        if (ChatDoc.docOnly(d)) cv.floor = maxOf(cv.floor, horizon)
        else if (!cv.sub) startSubChat(cv)   // older versions write to the messages collection: read the newest 40 from there too
        paintChat(cv)
        if (chatOpen && visible) {   // read on this phone, and "seen" for the other person
            val s = store!!
            if (c != null && c.mt > (s.read[cv.id] ?: 0L)) { s.read[cv.id] = c.mt; s.persist() }
            if (c != null && c.unread) { c.unread = false; showUnread() }
            var theirs = 0L; cv.msgs.values.forEach { if (it.from == other && it.t > theirs) theirs = it.t }
            if (d["lastFrom"] == other) theirs = maxOf(theirs, ChatDoc.msgTime(d))
            if (theirs > cv.seenUpTo) { cv.seenUpTo = theirs; markSeen(cv) }
        }
        val op = ((d["op"] as? Map<*, *>)?.get(other) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()   // chat photos of mine that they opened
        if (op != snapOpened.toList()) { snapOpened.clear(); snapOpened.addAll(op) }
        // photos I opened myself, also on another device (op.<me>): they show as Opened here too (owner, 2026-12-16)
        ((d["op"] as? Map<*, *>)?.get(mine) as? List<*>)?.mapNotNull { it as? String }?.forEach { markSnap(it) }
        if (active === cv.p && headerOnline != onlineLevel(cv.p)) chatHeader(cv.p)
        frPaint()
    }
    private fun startSubChat(cv: ChatView) {
        cv.sub = true; var first = true
        cv.unsub = db.collection("chats").document(cv.id).collection("messages").orderBy("at").limitToLast(CHAT_PAGE)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, _ ->
                if (chatView !== cv || snap == null) return@addSnapshotListener
                for (ch in snap.getDocumentChanges(MetadataChanges.INCLUDE)) {
                    if (ch.type == DocumentChange.Type.REMOVED) continue   // (it only left the window of the newest 40)
                    val doc = ch.document; val x = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    val m = cv.msgs.getOrPut(doc.id) { CMsg(doc.id, x["from"]?.toString() ?: "", ChatDoc.text(x["text"]), ChatDoc.tms(x["at"]).takeIf { it > 0 } ?: Clock.now()) }
                    m.sub = true; m.pend = doc.metadata.hasPendingWrites()
                }
                if (first && !snap.metadata.isFromCache) {   // (a copy from this phone may hold fewer messages than the server)
                    first = false
                    val o = snap.documents.firstOrNull()
                    if (snap.size() >= CHAT_PAGE && o != null) { cv.oldest = o; cv.floor = ChatDoc.tms(o.getTimestamp("at", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)); moreBtn = true }
                }
                paintChat(cv)
            }
    }
    /** "Load earlier messages" (chats that keep every message in the messages collection) */
    fun loadEarlier() {
        val cv = chatView ?: return; val od = cv.oldest ?: return; if (moreBusy) return; moreBusy = true
        db.collection("chats").document(cv.id).collection("messages").orderBy("at").endBefore(od).limitToLast(CHAT_PAGE).get()
            .addOnSuccessListener { older ->
                if (chatView !== cv) return@addOnSuccessListener
                older.documents.forEach { o -> if (!cv.msgs.containsKey(o.id)) cv.msgs[o.id] = CMsg(o.id, o.get("from")?.toString() ?: "", ChatDoc.text(o.get("text")), ChatDoc.tms(o.get("at"))).also { it.sub = true } }
                val first = older.documents.firstOrNull()
                if (older.size() < CHAT_PAGE || first == null) { cv.floor = Long.MIN_VALUE; cv.oldest = null; moreBtn = false } else { cv.oldest = first; cv.floor = ChatDoc.tms(first.get("at")) }
                moreBusy = false; paintChat(cv, true)   // (the list keeps the place you were reading)
            }.addOnFailureListener { moreBusy = false }
    }
    /** draw only what changed: bubbles keep their place and state, so the chat never flickers or jumps */
    private fun paintChat(cv: ChatView, keep: Boolean = false) {
        if (chatView !== cv) return
        val list = cv.msgs.values.filter { it.t >= cv.floor && it.t > cv.hid }.sortedWith(compareBy<CMsg>({ it.t }, { it.id }))
        val out = ArrayList<ChatItem>(list.size + 1); var added = false
        val sysText = if (cv.isNew && list.isEmpty()) cv.hello else T("Chat with {name}", "name" to cv.p.name)
        out.add(messages.firstOrNull()?.takeIf { it.id == "sys" && it.text == sysText } ?: ChatItem("sys", sysText, "sys"))
        for (m in list) {
            var it = cv.items[m.id]
            if (it != null && (it.snap != m.snap || it.q != m.q)) { cv.items.remove(m.id); it = null }   // (became a chat photo, or the reply part arrived)
            if (it == null) { it = ChatItem(m.id, m.text, if (m.from == uid) "me" else "them", m.t, m.pend, still = !cv.painted, snap = m.snap, secs = m.secs, q = m.q); cv.items[m.id] = it; added = true }
            else { if (it.pending != m.pend) it.pending = m.pend; if (it.at != m.t) it.at = m.t }
            out.add(it)
        }
        if (cv.items.size > list.size) { val ids = list.mapTo(HashSet()) { it.id }; cv.items.keys.retainAll(ids) }
        if (out.size != messages.size || out.indices.any { out[it] !== messages[it] }) { messages.clear(); messages.addAll(out) }
        if (!keep && (added || !cv.painted)) scrollToEnd++
        cv.painted = true
        // counted like the photos server does it: each person's messages kept in the chat document (r.<uid>); every message from this version goes
        // there, also in older chats that keep a messages collection, so photos unlock in those chats too (they stayed locked before, 2026-12-09)
        val rmap = (realChats[cv.id]?.d ?: cv.d0)?.get("r") as? Map<*, *>
        val mineN = (rmap?.get(uid) as? List<*>)?.size ?: 0; val theirsN = (rmap?.get(cv.p.uid) as? List<*>)?.size ?: 0
        snapMine = mineN; snapTheirs = theirsN; snapOk = mineN >= Photos.SNAP_NEED && theirsN >= Photos.SNAP_NEED
        refreshTicks(cv)
    }
    /** one tick = sent, two ticks = the other person has seen it (their "seen" time is in the chat document, so it costs no extra reads) */
    private fun refreshTicks(cv: ChatView) {
        val so = realChats[cv.id]?.seenOther ?: ChatDoc.tms((cv.d0?.get("seen") as? Map<*, *>)?.get(cv.p.uid))
        if (seenOther != so) seenOther = so
        val dl = realChats[cv.id]?.dlOther ?: (cv.d0?.let { dlTime(it, cv.p.uid) } ?: 0L)
        if (dlOther != dl) dlOther = dl
    }
    /** "seen" for the other person: one small write per burst of messages, only while the chat is on screen */
    private fun markSeen(cv: ChatView) { if (seenFor != null) return; seenFor = cv; seenJob = scope.launch { delay(700); flushSeen() } }   // (was 2.5 s, 2026-12-15)
    private fun flushSeen() {
        val cv = seenFor ?: return; seenFor = null; seenJob?.cancel(); seenJob = null
        if (!visible || !receipts) return   // (read receipts off in Settings: no "seen" time)
        val upd = hashMapOf<String, Any>("seen.$uid" to FieldValue.serverTimestamp()); val d = realChats[cv.id]?.d
        val last = d?.get("lastId") as? String
        if (d != null && d["lastFrom"] == cv.p.uid && !last.isNullOrEmpty() && (d["dl"] as? Map<*, *>)?.get(uid) != last) { upd["dl.$uid"] = last; dlSent[cv.id] = last }   // (seen + delivered in one write)
        db.collection("chats").document(cv.id).update(upd)
    }
    private suspend fun sendReal(p: Person, text0: String, extra: Map<String, Any> = emptyMap()): Boolean {
        if (me == null) { toast("user", T("Finish your profile first"), 2600); return false }
        val text = text0.cut(500); val mine = uid!!
        val id = chatIdOf(p.uid); val ref = db.collection("chats").document(id)
        val d = realChats[id]?.d ?: chatView?.takeIf { it.id == id }?.d0
        if (ChatDoc.ended(d)) { toast("userx", T("{name} left the chat.", "name" to p.name), 3000); return false }
        return try {
            val mref = ref.collection("messages").document(); val st = FieldValue.serverTimestamp()
            val (upd, only) = ChatDoc.sendUpdate(d, mine, mref.id, text, Clock.now(), st, extra, receipts)
            scrollToEnd++
            if (only) ref.update(upd).await()
            else { val b = db.batch(); b.set(mref, hashMapOf("from" to mine, "text" to text, "at" to st)); b.update(ref, upd); b.commit().await() }
            scope.launch { Photos.notify(p.uid, mref.id) }   // (their phone or browser gets a notification if Flyntro is closed there)
            true
        } catch (e: CancellationException) { throw e } catch (e: Exception) { toast("x", T("Message not sent. Check your connection."), 3000); false }
    }
    // ---------- chat photos: view once, shown for a few seconds, then gone from the server; unlock after 5 messages from each person ----------
    var snapMine by mutableIntStateOf(0); var snapTheirs by mutableIntStateOf(0); var snapOk by mutableStateOf(false)
    class SnapDraft(val p: Person, val bytes: ByteArray, val type: String, val preview: android.graphics.Bitmap)   // p = whose chat it was picked in: it can only go there
    class SnapShow(val bmp: android.graphics.Bitmap, val secs: Int)
    var snapDraft by mutableStateOf<SnapDraft?>(null); var snapSecs by mutableIntStateOf(5); var snapBusy by mutableStateOf(false); var snapErr by mutableStateOf("")
    var snapShow by mutableStateOf<SnapShow?>(null)
    var lockOpen by mutableStateOf(false)
    val snapSeen: SnapshotStateList<String> = mutableStateListOf()
    private val snapPrefs get() = act.getSharedPreferences("flyntro_snaps", android.content.Context.MODE_PRIVATE)
    private var snapSeenFor: String? = null   // (whose list is loaded: a mark before applyMe must not lose the saved ones)
    private fun loadSnapSeen() { snapSeenFor = uid; snapSeen.clear(); snapPrefs.getString("seen_$uid", "")?.split(',')?.filter { it.isNotEmpty() }?.let { snapSeen.addAll(it) } }
    private fun markSnap(id: String) { if (snapSeenFor != uid) loadSnapSeen(); if (id in snapSeen) return; snapSeen.add(id); while (snapSeen.size > 400) snapSeen.removeAt(0); snapPrefs.edit().putString("seen_$uid", snapSeen.joinToString(",")).apply() }
    fun snapButton() {
        val p = active ?: return; if (!p.real) return
        if (!snapOk) { lockOpen = true; return }   // (owner chose idea 5, 2026-12-08: a small sheet from below, see LockSheet)
        act.pickImage("snap:" + p.uid) { uri -> if (uri != null) scope.launch { draftSnap(p, uri) } }
    }
    private suspend fun draftSnap(p: Person, uri: android.net.Uri) {
        try {
            val (bytes, type) = Photos.shrink(act, uri)
            val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw Exception("bad image")
            if (!chatOpen || active?.id != p.id) return   // (another chat is open by now: this photo was meant for p)
            snapErr = ""; snapBusy = false; snapDraft = SnapDraft(p, bytes, type, bmp)
        } catch (e: CancellationException) { throw e } catch (e: Throwable) { toast("x", T("This photo could not be used. Try another one."), 3000) }   // (Throwable: a giant photo can also run out of memory)
    }
    fun sendSnap() {
        val dr = snapDraft ?: return; val p = dr.p; if (snapBusy) return
        snapBusy = true; snapErr = ""; val secs = snapSecs
        scope.launch {
            try {
                val id = Photos.snapSend(p.uid, secs, dr.bytes, dr.type)
                if (!sendReal(p, "📷 Photo", mapOf("s" to id, "d" to secs))) { Photos.snapDelete(id); throw Exception(T("Photo not sent. Check your connection.")) }
                if (snapDraft === dr) snapDraft = null
            } catch (e: CancellationException) { throw e } catch (e: Exception) { snapErr = Photos.serverMsg(e.message) ?: if (e is java.io.IOException) T("Photo not sent. Check your connection.") else e.message ?: T("Photo not sent.") } finally { snapBusy = false }
        }
    }
    fun openSnap(it: ChatItem) {
        val id = it.snap ?: return; val p = active ?: return; if (it.who == "me" || id in snapSeen || snapShow != null || snapLoading.isNotEmpty()) return
        snapLoading = id
        scope.launch {
            try {
                // no answer from the server = the photo is still there: it stays unopened and can be tapped again (before, a weak connection lost the photo, 2026-12-22)
                val r = Photos.snapOpen(id)
                markSnap(id); snapOpenedWrite(p, id)   // answered: it is gone from the server either way
                if (r == null) toast("camera", T("This photo was already opened or has expired."), 3000) else snapShow = SnapShow(r.first, r.second)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { toast("x", T("No connection. Try again."), 3000) }
            finally { snapLoading = "" }
        }
    }
    /** the chat photo that is being opened right now (its bubble says "Loading…") */
    var snapLoading by mutableStateOf("")
    /** my own profile as other people see it (with the photos as they are in the form right now) */
    fun previewMe() {
        val u = uid ?: return; val d = HashMap<String, Any?>(me ?: emptyMap()); if (profileOpen) d["pics"] = myPics.toList()
        if ((d["name"] as? String).isNullOrEmpty()) { toast("user", T("Save your profile first"), 2400); return }
        gallery = toPerson(u, d)
    }
    /** tell the sender that the photo was opened: my own field op.<me> = the newest 30 opened photo ids */
    private fun snapOpenedWrite(p: Person, id: String) {
        val me0 = uid ?: return; if (!p.real) return
        val cid = chatIdOf(p.uid); val d = realChats[cid]?.d
        val a = (((d?.get("op") as? Map<*, *>)?.get(me0) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()).filter { it != id } + id
        db.collection("chats").document(cid).update("op.$me0", a.takeLast(30)).addOnFailureListener { }
    }
    /** (the picture is only let go, never recycled by hand: the viewer can be drawn once more before it is gone, for example when the time ran out while the app was in the
     *  background, and drawing a recycled picture crashed the app, 2026-12-23) */
    fun closeSnap() { snapShow = null }

    private fun reportReal(p: Person, reason: String) {
        if (me == null || !p.real) return
        db.collection("reports").add(hashMapOf("from" to uid, "about" to p.uid, "reason" to reason, "at" to FieldValue.serverTimestamp()))
        // the first report sends them an automatic warning (flag/{uid}, made once); the administrator sees a person once 2 different people reported them (owner, 2026-12-11)
        db.collection("flag").document(p.uid).set(mapOf("at" to FieldValue.serverTimestamp())).addOnFailureListener { }   // (refused when it exists already: they were warned)
    }

    // ---------- profile ----------
    fun openProfile(first: Boolean) {
        profileFirst = first; picErr = ""
        Photos.picsOf(me?.get("pics")).forEachIndexed { i, v -> myPics[i] = v; picBusy[i] = false }
        profileOpen = true
    }
    // ---------- my photos (up to 4), uploaded at once; the list of their versions is saved in the profile as "pics" ----------
    val myPics: SnapshotStateList<Long> = mutableStateListOf(0L, 0L, 0L, 0L)
    val picBusy: SnapshotStateList<Boolean> = mutableStateListOf(false, false, false, false)
    var picErr by mutableStateOf("")
    var gallery by mutableStateOf<Person?>(null)
    /** a verified profile whose photos change: the tick is hidden (vr = in review) until the administrator has looked at the new photos (owner, 2026-12-11) */
    private fun tickPatch(next: List<Long>): Map<String, Any> =
        if (me?.get("vf") == true && next.sorted() != Photos.picsOf(me?.get("pics")).sorted()) mapOf("vf" to false, "vr" to FieldValue.serverTimestamp()) else emptyMap()
    private fun tickApplied(patch: Map<String, Any>, n: HashMap<String, Any?>) {
        if (patch.containsKey("vr")) { n["vf"] = false; n["vr"] = Timestamp.now(); toast("vcheck", T("New photos: your blue tick is in review"), 3200) }
    }
    private suspend fun savePics() {
        if (me == null) return   // (a new profile: the photos are saved together with it)
        val pics = myPics.toList(); val tp = tickPatch(pics)
        try {
            withTimeoutOrNull(15_000) { db.collection("users").document(uid!!).update(mapOf<String, Any>("pics" to pics) + tp).await() }   // (no answer: it waits on this phone and is sent with the next connection)
            val n = HashMap(me ?: return); n["pics"] = pics; tickApplied(tp, n); me = n; meState.value = n
        } catch (e: CancellationException) { throw e } catch (e: Exception) { picErr = T("Could not save. Check your connection and try again.") }   // (refused: nobody else would see the photo, so say it)
    }
    // ---------- the blue tick (owner, 2026-12-11): a random pose, a selfie doing it, the administrator compares it with the profile photos ----------
    var verifyOpen by mutableStateOf(false); var verif by mutableStateOf<Photos.Verif?>(null); var verifBusy by mutableStateOf(false); var verifErr by mutableStateOf("")
    fun openVerify() {
        if (me?.get("name") == null) { toast("user", T("Save your profile first"), 2400); return }
        verifyOpen = true; verif = null; verifErr = ""
        scope.launch {
            val v = Photos.verif("GET"); verif = v; verifErr = v.err
            if (v.status == "ok" && me?.get("vf") != true) {   // just approved? (the profile on this phone is older)
                try { val s = db.collection("users").document(uid!!).get(Source.SERVER).await(); if (s.exists()) me?.let { me = HashMap(it).also { m -> m["vf"] = s.getBoolean("vf") == true; m["vr"] = s.get("vr") }; meState.value = me } } catch (e: CancellationException) { throw e } catch (e: Exception) { }
            }
        }
    }
    fun verifStart() {
        if (verifBusy) return; verifBusy = true; verifErr = ""
        scope.launch { val v = Photos.verif("POST"); if (v.status != "err") verif = v; verifErr = v.err; verifBusy = false }
    }
    fun verifCancel() { scope.launch { verif = Photos.verif("DELETE").takeIf { it.status != "err" } ?: verif } }
    fun verifShot() {
        if (verifBusy) return
        if (!act.takeSelfie { uri -> if (uri != null) sendSelfie(uri) }) verifErr = T("No camera app found on this phone.")
    }
    private fun sendSelfie(uri: android.net.Uri) {
        if (verifBusy) return
        verifBusy = true; verifErr = ""
        scope.launch {
            try { val (b, t) = Photos.shrink(act, uri); val v = Photos.verif("PUT", b, t); if (v.status != "err") verif = v; verifErr = v.err; if (v.status == "pending") toast("check", T("Selfie sent for review"), 2600) }
            catch (e: CancellationException) { throw e } catch (e: Throwable) { verifErr = T("This photo could not be sent. Try again.") }
            finally { verifBusy = false; act.forgetSelfie() }
        }
    }
    fun pickPic(slot: Int) { if (!picBusy[slot]) act.pickImage("pic:$slot") { uri -> if (uri != null) addPic(slot, uri) } }
    private fun addPic(slot: Int, uri: android.net.Uri) {
        if (picBusy[slot]) return
        picBusy[slot] = true; picErr = ""
        scope.launch {
            try { 
                val (b, t) = Photos.shrink(act, uri)
                // one person in a profile photo: exactly one clear face, checked on the phone (owner, 2026-12-30)
                val v = withContext(Dispatchers.Default) { com.flyntro.app.data.FaceCheck.check(act, android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)) }
                if (v.isNotEmpty()) { picErr = if (v == "many") T("There are other people in this photo. Choose a photo that shows only you.") else T("We can't see your face in this photo. Choose a photo that shows your face clearly."); return@launch }
                myPics[slot] = Photos.upload(slot, b, t); savePics()
            }
            catch (e: CancellationException) { throw e }
            catch (e: Throwable) { picErr = Photos.serverMsg(e.message) ?: T("This photo could not be added. Try another photo.") }
            finally { picBusy[slot] = false }
        }
    }
    /** Android closed Flyntro in the background while the photo picker or the camera was open (phones with little memory): go on with that photo
     *  as soon as the profile is there again. what = "pic:<slot>", "snap:<uid>" or "selfie" (kept by MainActivity) */
    fun pickedLater(what: String, uri: android.net.Uri) {
        scope.launch {
            withTimeoutOrNull(30_000) { while (me == null || phase != "app") delay(200); true } ?: return@launch
            when (what.substringBefore(':')) {
                "selfie" -> { openVerify(); sendSelfie(uri) }
                "pic" -> what.substringAfter(':').toIntOrNull()?.takeIf { it in 0 until Photos.SLOTS }?.let { openProfile(false); addPic(it, uri) }
                "snap" -> { val u = what.substringAfter(':'); openFromPush(u); withTimeoutOrNull(26_000) { while (!(chatOpen && active?.uid == u)) delay(200) }; active?.takeIf { it.uid == u }?.let { draftSnap(it, uri) } }
            }
        }
    }
    /** press and hold a photo, then move it (owner, 2026-12-12): the photos Worker moves them, the new list is saved in the profile */
    fun movePic(from: Int, to: Int) {
        if (from == to || picBusy.any { it }) return
        val order = (0 until 4).toMutableList().also { it.add(to, it.removeAt(from)) }   // order[new place] = old place
        for (i in 0 until 4) picBusy[i] = true
        scope.launch {
            try { val np = Photos.order(order); np.forEachIndexed { i, v -> myPics[i] = v }; savePics() }
            catch (e: CancellationException) { throw e } catch (e: Exception) { toast("x", T("Could not move the photo. Try again."), 3000) }
            finally { for (i in 0 until 4) picBusy[i] = false }
        }
    }
    fun removePic(slot: Int) {
        val old = myPics[slot]; if (old == 0L || picBusy[slot]) return
        myPics[slot] = 0L; picBusy[slot] = true
        scope.launch {
            try { Photos.delete(slot); savePics() } catch (e: CancellationException) { throw e } catch (e: Exception) { myPics[slot] = old; toast("x", T("Could not remove the photo. Try again."), 3000) }
            finally { picBusy[slot] = false }
        }
    }
    suspend fun saveProfile(name: String, age: Int?, gender: String, bio: String, about: About.Me, age18: Boolean, terms: Boolean): String? {
        val c = myPlace
        if (name.isEmpty()) return T("Please type your first name.")
        if (age == null || age < 18 || age > 99) return T("You must be between 18 and 99 years old.")
        if (gender.isEmpty()) return T("Please choose Woman or Man.")
        if (c == null) { scope.launch { syncLocation() }; return T("Your location is needed. Allow location and try again.") }
        if (profileFirst && !age18) return T("Please confirm that you are 18 or older.")
        if (profileFirst && !terms) return T("Please accept the Terms of Service and Privacy Policy.")
        val data = hashMapOf<String, Any>("name" to name.cut(40), "age" to age, "gender" to gender, "bio" to bio.trim().cut(160), "city" to c.city.take(60),
            "country" to c.country, "lat" to Math.round(c.lat * 100) / 100.0, "lng" to Math.round(c.lng * 100) / 100.0,
            "photo" to okPhoto(auth.currentUser?.photoUrl?.toString() ?: ""), "pics" to myPics.toList(), "updatedAt" to FieldValue.serverTimestamp())
        if (showOnline) data["lastSeen"] = FieldValue.serverTimestamp()   // ("Online status" off: saving the profile says nothing about when)
        data.putAll(About.data(about, c.country))
        if (profileFirst) data["accepted"] = mapOf("terms" to LEGAL_VERSION, "age18" to true, "at" to java.time.Instant.now().toString(), "app" to "android")
        val tp = tickPatch(myPics.toList()); data.putAll(tp)
        return try {
            withTimeoutOrNull(15_000) { db.collection("users").document(uid!!).set(data, SetOptions.merge()).await(); true } ?: return T("Could not save. Check your connection and try again.")   // (without a connection the button stayed busy for ever)
            val m = HashMap(me ?: emptyMap()); m.putAll(data); if (showOnline) m["lastSeen"] = Timestamp.now(); tickApplied(tp, m); applyMe(m)
            profileOpen = false; startRealtime(); sessionName = name
            toast("check", T("Profile saved"), 2400); null
        } catch (e: CancellationException) { throw e } catch (e: Exception) { T("Could not save. Check your connection and try again.") }
    }

    // ---------- location: required, from the device, shown as a city only ----------
    // ---------- one account per device: devices/{id} = the account that owns this phone, priv/{uid}.dev = my device ----------
    private fun devId(): String {
        val aid = android.provider.Settings.Secure.getString(act.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: ""
        val raw = if (aid.isNotEmpty()) "flyntro:$aid" else prefs.getString("dev_rand", null) ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString("dev_rand", it).apply() }
        val h = java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return "a-" + h.joinToString("") { "%02x".format(it) }
    }
    /** "ok", "taken" (another account owns this phone, or it is banned) or "later" (no connection) */
    /** a brand-new account on a phone that already has one is not kept (owner, 2026-12-12, same as the web): no profile yet and made in the
     *  last 30 minutes → its documents and the sign-in account are deleted, so it never shows up anywhere; DevGate then says so */
    var devNew by mutableStateOf(false)
    // who owns this phone (owner, 2026-12-12): DevGate says "LOG IN AS <name>" with their small main photo, and a red line when the phone
    // was banned (devices/{id}.banned). Read with the new account's token BEFORE dropNewAccount deletes it (the photo too).
    var devName by mutableStateOf(""); var devPic by mutableStateOf<android.graphics.Bitmap?>(null); var devBanned by mutableStateOf(false)
    var devLabel by mutableStateOf(T("LOG IN WITH ANOTHER ACCOUNT")); var devRed by mutableStateOf("")
    private suspend fun devOwner() {
        withTimeoutOrNull(6000) {
            try {
                val d = db.collection("devices").document(devId()).get(Source.SERVER).await(); if (!d.exists()) return@withTimeoutOrNull
                val now = Clock.now(); val pz = d.getTimestamp("pause")?.toDate()?.time ?: 0L
                val closed = d.getBoolean("banned") == true; val paused = !closed && pz > now
                if (closed) { devLabel = T("ACCOUNT CLOSED"); devRed = T("The account on this phone was closed for breaking the community rules, so this phone can no longer be used for Flyntro.") }
                else if (paused) {
                    val h = ((pz - now + 3_599_999L) / 3_600_000L).toInt(); val dd = (h + 23) / 24
                    val left = if (h < 24) (if (h == 1) T("1 HOUR") else T("{n} HOURS", "n" to h)) else (if (dd == 1) T("1 DAY") else T("{n} DAYS", "n" to dd))
                    val lft = if (h < 24) (if (h == 1) T("1 hour") else T("{n} hours", "n" to h)) else (if (dd == 1) T("1 day") else T("{n} days", "n" to dd))
                    devLabel = T("SUSPENDED · {t} LEFT", "t" to left)
                    devRed = T("The account on this phone is suspended for breaking the community rules ({t} left). A new account cannot be made on this phone.", "t" to lft)
                }
                devBanned = closed || paused
                val o = d.getString("uid") ?: return@withTimeoutOrNull
                val u = db.collection("users").document(o).get(Source.SERVER).await(); if (!u.exists()) return@withTimeoutOrNull
                devName = (u.getString("name") ?: "").trim().split(Regex("\\s+")).first().take(20)
                if (devName.isNotEmpty() && !devBanned) devLabel = T("LOG IN AS {name}", "name" to I18n.upName(devName))
                com.flyntro.app.data.Photos.main(com.flyntro.app.data.Photos.picsOf(u.get("pics")))?.let { (slot, ver) -> devPic = com.flyntro.app.data.Photos.bitmap(o, slot, ver) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        }
    }
    private suspend fun dropNewAccount() {
        val user = auth.currentUser ?: return
        try {
            val made = user.metadata?.creationTimestamp ?: return
            if (System.currentTimeMillis() - made > 30 * 60_000L) return
            if (db.collection("users").document(user.uid).get(Source.SERVER).await().exists()) return
            prefsOn = false; prefsJob?.cancel()
            for (c in listOf("prefs", "grace")) try { db.collection(c).document(user.uid).delete().await() } catch (e: CancellationException) { throw e } catch (e: Exception) { }
            user.delete().await(); devNew = true
        } catch (e: CancellationException) { throw e } catch (e: Exception) { }
    }
    private suspend fun claimDevice(): String {
        val u = uid ?: return "later"; val id = devId(); val ref = db.collection("devices").document(id)
        val ok = prefs.getString("devok_$u", null)
        return try {
            db.runTransaction { tx ->
                val s = tx.get(ref); var w = ok != id
                if (!s.exists() || s.getString("uid") != u) { tx.set(ref, mapOf("uid" to u, "at" to FieldValue.serverTimestamp())); w = true }   // the rules refuse it when another account owns this phone
                if (w) tx.set(db.collection("priv").document(u), mapOf("dev" to id))
                null
            }.await()
            prefs.edit().putString("devok_$u", id).apply(); "ok"
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            // refused: the lock screen comes only when this phone really has another account. A refusal for another reason (the service itself said no) opened
            // "One account per device" for the owner of the phone (2026-12-23); now it is tried again at the next start, and the rules keep FLY closed until then
            if ((e as? FirebaseFirestoreException)?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) "later"
            else {
                val o = withTimeoutOrNull(8000) { try { ref.get(Source.SERVER).await().getString("uid") } catch (x: CancellationException) { throw x } catch (x: Exception) { null } }
                if (o != null && o != u) "taken" else "later"
            }
        }
    }

    // ---------- email verification gate (Google accounts are verified already) ----------
    private var mailWait: CompletableDeferred<Boolean>? = null
    // A new email/password account may use Flyntro for 1 hour first (owner, 2026-12-11): grace/{uid}.t = when that hour started (server time, written once;
    // the database rules and the photos server allow an unconfirmed email only inside that hour). GraceSheet explains it; GOT IT opens after 10 s.
    var graceSheet by mutableStateOf(false); var graceEnd by mutableStateOf(0L); var graceMsg by mutableStateOf(""); var graceMsgOk by mutableStateOf(true)
    private var graceJob: Job? = null
    private suspend fun graceEndOf(u: String): Long {
        prefs.getLong("grace_$u", 0L).takeIf { it > 0 }?.let { return it }
        val ref = db.collection("grace").document(u)
        return try {
            var s = ref.get(Source.SERVER).await()
            if (!s.exists()) { ref.set(mapOf("t" to FieldValue.serverTimestamp())).await(); s = ref.get(Source.SERVER).await() }
            val t = s.getTimestamp("t")?.toDate()?.time ?: 0L
            if (t > 0) prefs.edit().putLong("grace_$u", t + GRACE_MS).apply()
            if (t > 0) t + GRACE_MS else 0L
        } catch (e: CancellationException) { throw e } catch (e: Exception) { 0L }
    }
    private suspend fun requireVerified() {
        val u = auth.currentUser ?: return
        if (u.isEmailVerified) return
        val end = graceEndOf(u.uid)
        if (end > 0 && Clock.now() < end - 5000) { graceStart(end); return }   // inside the first hour: the app works, the sheet says how long
        mailLock()
    }
    private fun graceStart(end: Long) {
        graceEnd = end; graceMsg = ""; graceSheet = true
        graceJob?.cancel()
        graceJob = scope.launch {
            while (true) {
                delay(minOf(30_000L, maxOf(1000L, graceEnd - Clock.now()))); onScreen.first { it }
                if (graceConfirmed()) return@launch
                if (Clock.now() >= graceEnd) { graceSheet = false; graceJob = null; mailLock(); return@launch }   // the hour is over: locked until the email is confirmed
            }
        }
    }
    /** confirmed meanwhile? (every 30 s and when the app comes back) */
    private suspend fun graceConfirmed(): Boolean {
        try { auth.currentUser?.reload()?.await() } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        val cu = auth.currentUser ?: return false
        if (!cu.isEmailVerified) return false
        try { cu.getIdToken(true).await() } catch (e: Exception) { }
        graceSheet = false; graceEnd = 0L; graceJob?.cancel(); graceJob = null; toast("check", T("Email confirmed. Thank you!"), 2600)
        return true
    }
    fun graceResend() {
        scope.launch {
            try { accountMail("verify"); graceMsgOk = true; graceMsg = T("Email sent again. Check your inbox and spam folder.") }
            catch (e: CancellationException) { throw e } catch (e: Exception) { graceMsgOk = false; graceMsg = authErr(e) }
        }
    }
    private suspend fun mailLock() {
        val u = auth.currentUser ?: return
        if (u.isEmailVerified) return
        mailMsg = ""; mailGate = true
        val poll = scope.launch { while (true) { delay(6000); onScreen.first { it }; mailCheck(false) } }   // notices the click on the link by itself
        try {
            while (true) {
                val wt = CompletableDeferred<Boolean>(); mailWait = wt
                val manual = wt.await()
                try { auth.currentUser?.reload()?.await() } catch (e: CancellationException) { throw e } catch (e: Exception) { }
                val cu = auth.currentUser
                if (cu != null && cu.isEmailVerified) { try { cu.getIdToken(true).await() } catch (e: Exception) { }; mailGate = false; return }
                if (manual) { mailMsgOk = false; mailMsg = T("Not verified yet. Open the link in the email from Flyntro (check spam too), then tap the button again.") }
            }
        } finally { poll.cancel(); mailWait = null }
    }
    fun mailCheck(manual: Boolean) { mailWait?.complete(manual) }
    fun mailResend() {
        scope.launch {
            try { accountMail("verify"); mailMsgOk = true; mailMsg = T("Email sent again. Check your inbox and spam folder.") }
            catch (e: CancellationException) { throw e } catch (e: Exception) { mailMsgOk = false; mailMsg = authErr(e) }
        }
    }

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
                    if (!act.hasLocationPermission()) { if (!act.askLocationPermission()) throw Places.LocError(1) } else act.askPreciseOnce()
                    // the phone's position first; when it gives none (location off, no fix, no city name): the internet connection
                    val ip = suspend { withTimeoutOrNull(20_000) { Places.ipPlace() } }
                    val pos = if (!Places.gpsOn(act)) null else withTimeoutOrNull(35_000) { try { Places.position(act) } catch (e: Places.LocError) { if (e.code == 1) throw e; null } }
                    if (pos != null && Places.isMock(pos)) throw Places.LocError(3)   // fake GPS apps are not allowed
                    val place = (if (pos != null) withTimeoutOrNull(30_000) { Places.placeFromCoords(act, pos.latitude, pos.longitude) } else null) ?: ip()
                        ?: throw Places.LocError(if (pos != null) -1 else if (!Places.gpsOn(act)) 4 else 2)
                    myPlace = place; myPlaceAt = System.currentTimeMillis(); gateOn = false; lastLocCheck = myPlaceAt
                    w { placeAt(place.lat, place.lng) }
                    if (world.last == null && (world.mode == "intro" || world.mode == "idle")) country("pin", place.city + if (place.country.isNotEmpty()) ", " + I18n.cName(place.country) else "")
                    return@async place
                } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    val code = (e as? Places.LocError)?.code ?: 2
                    gateDenied = code == 1
                    gateMsg = if (code == 1) T("Location is blocked for Flyntro. Tap the button below, then Permissions > Location > Allow, and come back here.")
                        else if (code == 3) T("Flyntro cannot use a fake location. Turn off any fake GPS or mock location app (and \"Select mock location app\" in Developer options), then try again.")
                        else if (code == 4) T("Your phone's location is turned off. Tap the button below and turn on Location (Use location), then come back here.")
                        else if (code == -1) T("We found your position but could not find the name of your city. Check your internet connection, then try again.")
                        else T("We could not find your location. Make sure Location is on and Flyntro is allowed to use it, check your internet connection, then try again.")
                    gateBtn = if (code == 1) T("OPEN SETTINGS") else if (code == 4) T("TURN ON LOCATION") else T("TRY AGAIN")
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

    private var myPlaceAt = 0L
    suspend fun syncLocation(): Place {
        val mp = myPlace
        val place = if (mp != null && System.currentTimeMillis() - myPlaceAt < 30_000) mp else requireLocation()   // (just found at the start: not asked twice)
        val m = me ?: return place
        val la = Math.round(place.lat * 100) / 100.0; val lo = Math.round(place.lng * 100) / 100.0
        if (m["city"] != place.city || m["country"] != place.country || num(m["lat"]) != la || num(m["lng"]) != lo) {
            val upd = mapOf("city" to place.city.take(60), "country" to place.country, "lat" to la, "lng" to lo)
            try { db.collection("users").document(uid!!).update(upd).await(); val n = HashMap(m); n.putAll(upd); applyMe(n) } catch (e: Exception) { }
        }
        return place
    }

    // ---------- accounts ----------
    fun authErr(e: Exception?): String = when (e) {
        is FirebaseAuthUserCollisionException -> if (e.errorCode == "ERROR_EMAIL_ALREADY_IN_USE") T("An account with this email already exists. Try logging in.") else T("This email already has an account. Log in with your email and password.")
        is FirebaseAuthWeakPasswordException -> T("Use a password with at least 8 characters.")
        is FirebaseAuthInvalidCredentialsException -> if (e.errorCode == "ERROR_INVALID_EMAIL") T("That email address is not valid.") else T("Wrong email or password.")
        is FirebaseAuthInvalidUserException -> if (e.errorCode == "ERROR_USER_DISABLED") T("Your account is closed") else T("Wrong email or password.")
        is FirebaseAuthRecentLoginRequiredException -> T("For safety, log out, log in again, then delete your account.")
        is FirebaseTooManyRequestsException -> T("Too many tries. Please wait a few minutes.")
        is FirebaseNetworkException, is java.io.IOException -> T("No internet connection.")
        is MainActivity.GoogleSignInError -> e.message ?: T("Google sign-in did not work. Try again, or use your email and password.")
        // (never the raw English text of the library: the code is enough to find the reason)
        else -> T("Something went wrong. Try again.") + ((e as? FirebaseAuthException)?.errorCode ?: (e as? FirebaseFirestoreException)?.code?.name)?.let { " ($it)" }.orEmpty()
    }
    suspend fun signup(name: String, email: String, pw: String) {
        val c = auth.createUserWithEmailAndPassword(email, pw).await()
        // the account exists now: a problem with the name or the email is not a failed sign-up (the name is asked again in the profile, the email can be sent again)
        try { withTimeoutOrNull(8000) { c.user?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build())?.await() } } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        try { withTimeoutOrNull(15_000) { accountMail("verify") } } catch (e: CancellationException) { throw e } catch (e: Exception) { }
    }
    suspend fun login(email: String, pw: String) { auth.signInWithEmailAndPassword(email, pw).await() }
    suspend fun google(idToken: String) { auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await() }
    suspend fun resetPw(email: String) { accountMail("reset", email) }
    /** our own account email through the photos Worker (Photos.mail); Firebase's plain email when the Worker cannot send it */
    private suspend fun accountMail(k: String, email: String? = null) {
        when (val code = Photos.mail(k, email, I18n.lang)) {
            in 200..299 -> return
            429 -> throw FirebaseTooManyRequestsException(T("Too many tries. Please wait a few minutes."))
            400 -> if (k == "reset") throw FirebaseAuthInvalidCredentialsException("ERROR_INVALID_EMAIL", T("That email address is not valid."))
        }
        if (k == "reset") auth.sendPasswordResetEmail(email!!).await() else auth.currentUser?.sendEmailVerification()?.await()
    }
    private var leaving = false
    fun logout() {
        if (leaving) return; leaving = true
        stopSearch(); val saved = prefsPush(); prefsJob?.cancel()
        scope.launch {
            withTimeoutOrNull(2500) {   // with my token, so before signing out: no more notifications on this phone, and what is still on its way (settings, messages) is sent
                launch { Push.off(act) }
                launch { try { saved?.await() } catch (e: CancellationException) { throw e } catch (e: Exception) { } }
                launch { try { db.waitForPendingWrites().await() } catch (e: CancellationException) { throw e } catch (e: Exception) { } }
            }
            auth.signOut(); act.restart(wipe = true)
        }
    }
    // ---------- notifications while Flyntro is closed (data/Push.kt, photos Worker /v1/push + /v1/n) ----------
    private var pushStarted = false
    /** asked once, on a tap (FLY or Send): Android 13+ needs the permission before a notification can show */
    fun pushAskOnce() {
        if (me == null || !push || android.os.Build.VERSION.SDK_INT < 33 || Push.allowed(act) || prefs.getBoolean("push_asked", false)) return
        prefs.edit().putBoolean("push_asked", true).apply()
        scope.launch { pushAllowed = act.askNotifPermission(); if (pushAllowed) Push.sync(act, true) }
    }
    /** a tap on a notification: open that chat (over the Chats page, like opening it from the list) */
    fun openFromPush(u: String) {
        scope.launch {
            val id = withTimeoutOrNull(25000) { while (!(me != null && realChats.containsKey(chatIdOf(u)))) delay(200); chatIdOf(u) } ?: return@launch   // (from this phone's copy too, so it opens at once; the newest message follows)
            val c = realChats[id] ?: return@launch
            if (store?.blocked?.contains("u_$u") == true) return@launch
            val p = try { loadProfile(u, c.d) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } ?: realById[u] ?: profiles[u] ?: return@launch
            if (chatOpen && active?.uid == u) return@launch
            buildChatRows(); chatsOpen = true; openChat(p, false)
        }
    }
    // Delete account: runs here and not in the window, so nothing (Back, turning the phone) can stop it half way (2026-12-22)
    var delBusy by mutableStateOf(false); var delErr by mutableStateOf("")
    fun deleteAccount() {
        if (delBusy) return
        val u = auth.currentUser ?: return
        // Firebase deletes an account only within 5 minutes of signing in: check that first, so nothing is removed when the account itself cannot be
        if (Clock.now() - (u.metadata?.lastSignInTimestamp ?: 0L) > 270_000L) { delErr = T("For safety, log out, log in again, then delete your account."); return }
        delBusy = true; delErr = ""
        scope.launch {
            try {
                stopSearch(); prefsOn = false; prefsJob?.cancel()
                // the photos server first: without a good answer nothing else is removed, so a second try can start again from the beginning
                // ("no connection" is said only when that is the reason)
                try { Photos.deleteAll() } catch (e: CancellationException) { throw e } catch (e: Exception) { throw if (e.message?.startsWith("photos ") == true) IllegalStateException(e.message) else FirebaseNetworkException("photos") }
                suspend fun del(c: String) = withTimeoutOrNull(15_000) { db.collection(c).document(u.uid).delete().await(); true } ?: throw FirebaseNetworkException(c)
                try { del("queue") } catch (e: CancellationException) { throw e } catch (e: Exception) { }
                del("users")   // what other people see: it must be gone before the account is
                for (c in listOf("flights", "priv", "grace", "prefs")) try { del(c) } catch (e: CancellationException) { throw e } catch (e: Exception) { }
                u.delete().await()
            } catch (e: CancellationException) { throw e } catch (e: Exception) { delBusy = false; delErr = authErr(e); prefsStart(); return@launch }   // (the account stays: its settings are saved again)
            forgetAccount(u.uid); act.restart(wipe = true)
        }
    }
    /** nothing of a deleted account stays on this phone (act.restart(wipe) also removes the database's own copy of chats and profiles) */
    private fun forgetAccount(u: String) {
        store?.wipe(); Places.forgetCell(act)
        prefs.edit().apply { for (k in prefs.all.keys) if (u in k) remove(k) }.remove("pushreg").apply()   // grace_, devok_, frask_, frseen_, flyntro_seen_, flyntro_psync_ …
        snapPrefs.edit().remove("seen_$u").apply(); act.forgetSelfie()
        try { androidx.core.app.NotificationManagerCompat.from(act).cancelAll() } catch (e: Exception) { }
    }

    // ---------- camera view saved per account ----------
    private var viewSave: Runnable? = null
    fun saveView() {
        pinchHint = false
        viewSave?.let { main.removeCallbacks(it) }
        viewSave = Runnable { val z = w { tZoom }; store?.let { it.view = SavedView(0.0, 0.0, z); it.persist() } }.also { main.postDelayed(it, 400) }
    }
    fun resetView() { store?.let { it.view = null; it.persist() }; toast("camera", T("Camera reset"), 1600) }

    private var disposed = false
    fun dispose() { if (disposed) return; disposed = true; main.removeCallbacksAndMessages(null); flyer?.dispose(); unsubChats?.remove(); unsubChats = null; admin.dispose(); stopRealChat(); scope.cancel() }   // (also every delayed step of this model, e.g. a chats listener retry after logging out)
}
