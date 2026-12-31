package com.flyntro.app

import android.os.Looper
import com.flyntro.app.gl.Clock
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * The Android FLY and chat code (Fly.kt, ChatDoc) together with the web app's code (index.html, run by node) against the Firebase
 * emulators: both pair with each other and the messages arrive both ways. Runs only when the emulators are up
 * (firebase emulators:start --only firestore,auth --project demo-flyntro) and FLYNTRO_PEER points to the web peer script
 * (tests/webpeer.mjs); see tests/README.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FlyEmulatorTest {
    private val peerScript = System.getenv("FLYNTRO_PEER") ?: ""

    private fun up(port: Int) = try { (URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection).run { connectTimeout = 1000; responseCode; true } } catch (e: Exception) { false }

    /** run the main thread (paused in Robolectric) for a while, with its clock in step with the real one */
    private var lastPump = System.currentTimeMillis()
    private fun pump() { val t = System.currentTimeMillis(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(maxOf(1L, t - lastPump))); lastPump = t; Thread.sleep(15) }
    private fun until(ms: Long, what: String, f: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!f()) { if (System.currentTimeMillis() > end) fail("timeout: $what"); pump() } }
    private fun <T> await(t: Task<T>): T { until(30000, "task") { t.isComplete }; if (!t.isSuccessful) throw t.exception!!; return t.result }

    private class Peer(script: String, args: List<String>) {
        val lines = LinkedBlockingQueue<String>(); val all = ArrayList<String>()
        val proc: Process = ProcessBuilder(listOf("node", script) + args).directory(File(script).parentFile).redirectErrorStream(true).start()
        init { Thread { proc.inputStream.bufferedReader().forEachLine { lines.add(it) } }.apply { isDaemon = true }.start() }
        fun next(prefix: String, test: FlyEmulatorTest, ms: Long = 60000): String {
            var res: String? = null
            test.until(ms, "peer $prefix (${all.takeLast(5)})") {
                while (true) { val l = lines.poll() ?: break; all.add(l); println("  web: $l"); if (res == null && l.startsWith(prefix)) { res = l.removePrefix(prefix).trim(); break } }
                res != null
            }
            return res!!
        }
    }

    /** the rules only let confirmed emails write: confirm it in the Auth emulator */
    private fun verifyEmail(uid: String) {
        (URL("http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key").openConnection() as HttpURLConnection).run {
            requestMethod = "POST"; doOutput = true; setRequestProperty("content-type", "application/json"); setRequestProperty("authorization", "Bearer owner")
            outputStream.use { it.write("{\"localId\":\"$uid\",\"emailVerified\":true}".toByteArray()) }
            assertEquals(200, responseCode)
        }
    }

    /** one account per device: the rules only let the owner of a device search */
    private fun claimDevice(db: FirebaseFirestore, uid: String) {
        val id = "a-" + java.util.UUID.randomUUID().toString().replace("-", "")
        val b = db.batch(); b.set(db.collection("devices").document(id), mapOf("uid" to uid, "at" to FieldValue.serverTimestamp())); b.set(db.collection("priv").document(uid), mapOf("dev" to id))
        await(b.commit())
    }

    private fun run(webDelay: Long, androidDelay: Long, webDeaf: Long = 0, retryMs: Long = Fly.RETRY_MS) {
        assumeTrue("emulators are not running", up(8080) && up(9099) && File(peerScript).exists())
        (URL("http://127.0.0.1:8080/emulator/v1/projects/demo-flyntro/databases/(default)/documents").openConnection() as HttpURLConnection).run { requestMethod = "DELETE"; responseCode }
        val peer = Peer(peerScript, listOf("Wera", "f", webDelay.toString(), webDeaf.toString()))
        val ctx = RuntimeEnvironment.getApplication()
        val app = FirebaseApp.initializeApp(ctx, FirebaseOptions.Builder().setProjectId("demo-flyntro").setApplicationId("1:1:android:1").setApiKey("fake-key").build(), "a" + System.nanoTime())
        val auth = FirebaseAuth.getInstance(app); auth.useEmulator("127.0.0.1", 9099)
        val db = FirebaseFirestore.getInstance(app); db.useEmulator("127.0.0.1", 8080)
        db.firestoreSettings = FirebaseFirestoreSettings.Builder().setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
        val uid = await(auth.createUserWithEmailAndPassword("andy${System.nanoTime()}@test.dev", "password123")).user!!.uid
        verifyEmail(uid); await(auth.currentUser!!.getIdToken(true)); claimDevice(db, uid)
        val card = mapOf<String, Any>("name" to "Andy", "age" to 29L, "gender" to "m", "city" to "Pristina", "country" to "Kosovo", "lat" to 42.66, "lng" to 21.17, "bio" to "android", "photo" to "")
        await(db.collection("users").document(uid).set(card + ("lastSeen" to FieldValue.serverTimestamp())))
        val search = mapOf<String, Any>("pref" to "all", "ageMin" to 18, "ageMax" to 99, "mode" to "all", "countries" to emptyList<String>(), "avoid" to emptyList<String>())
        val webUid = peer.next("UID ", this)
        val scope = MainScope()
        var pairedWith: String? = null; var pairedCard: Map<*, *>? = null; var failed: String? = null
        val fly = Fly(db, uid, scope, card = { card }, search = { search }, blocked = { false }, onPaired = { o, c -> pairedWith = o; pairedCard = c }, onStopped = {}, onFailed = { failed = it }, retryMs = retryMs)
        // the chats listener, the same way AppModel.onChats calls onFly
        val chats = HashMap<String, Map<String, Any?>>()
        val reg = db.collection("chats").whereArrayContains("members", uid).addSnapshotListener(MetadataChanges.INCLUDE) { snap, e ->
            if (snap == null) { println("chats listener: $e"); return@addSnapshotListener }
            val live = !snap.metadata.isFromCache
            for (ch in snap.getDocumentChanges(MetadataChanges.INCLUDE)) {
                if (ch.type == DocumentChange.Type.REMOVED) continue
                val d: Map<String, Any?> = ch.document.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE); chats[ch.document.id] = d
                if (!ch.document.metadata.hasPendingWrites() && live) fly.onFly(d)
            }
        }
        val t0 = System.currentTimeMillis(); until(androidDelay + 100, "start") { System.currentTimeMillis() - t0 >= androidDelay }
        fly.start(true)
        until(60000, "android paired") { pairedWith != null || failed != null }
        assertNull("search failed: $failed", failed)
        assertEquals("android flies to the web person", webUid, pairedWith)
        assertTrue("their card came with the pairing", ChatDoc.validCard(pairedCard) || pairedCard == null)
        assertEquals("the web person flies to android", uid, peer.next("PAIRED ", this))
        assertFalse(fly.on)
        // chat: android writes first (one write, the chat document holds it), the web reads it and answers
        val id = listOf(uid, webUid).sorted().joinToString("_"); val ref = db.collection("chats").document(id)
        until(10000, "chat doc") { chats[id]?.let { (it["fly"] as? Map<*, *>)?.get("st") == "ok" } == true }
        val mref = ref.collection("messages").document()
        val (upd, only) = ChatDoc.sendUpdate(chats[id], uid, mref.id, "hello from android", Clock.now(), FieldValue.serverTimestamp())
        assertTrue("a chat that FLY started keeps its messages in the chat document", only)
        await(ref.update(upd))
        assertEquals("hello from android", peer.next("GOT ", this))
        peer.next("SENT", this)
        until(20000, "web message") { ((chats[id]?.get("r") as? Map<*, *>)?.get(webUid) as? List<*>)?.any { (it as? Map<*, *>)?.get("t") == "hello from web" } == true }
        val d = chats[id]!!
        assertEquals(true, d["rs"]); assertEquals("hello from web", d["lastText"]); assertEquals(webUid, d["lastFrom"])
        assertTrue("the newest message time", ChatDoc.msgTime(d) > 0 && !ChatDoc.oldMsg(d))
        val docLine = peer.next("DOC ", this); println("DOC $docLine")
        assertTrue(docLine.contains("sub=0") && docLine.contains("rs=true") && docLine.contains("fly=ok"))
        assertEquals("0", peer.next("QUEUE ", this))
        assertEquals(0, await(db.collection("queue").get(Source.SERVER)).size())
        peer.next("DONE", this)
        reg.remove(); scope.cancel(); peer.proc.destroy(); peer.proc.waitFor(5, TimeUnit.SECONDS)
    }

    /** both tap FLY at the same moment (they may ask each other at once) */
    @Test fun bothAtOnce() = run(webDelay = 0, androidDelay = 0)

    /** the queue document: there while searching, gone in the background, back (new session) on return, gone after stop */
    @Test fun pauseResumeStop() {
        assumeTrue("emulators are not running", up(8080) && up(9099))
        (URL("http://127.0.0.1:8080/emulator/v1/projects/demo-flyntro/databases/(default)/documents").openConnection() as HttpURLConnection).run { requestMethod = "DELETE"; responseCode }
        val app = FirebaseApp.initializeApp(RuntimeEnvironment.getApplication(), FirebaseOptions.Builder().setProjectId("demo-flyntro").setApplicationId("1:1:android:1").setApiKey("fake-key").build(), "b" + System.nanoTime())
        val auth = FirebaseAuth.getInstance(app); auth.useEmulator("127.0.0.1", 9099)
        val db = FirebaseFirestore.getInstance(app); db.useEmulator("127.0.0.1", 8080)
        db.firestoreSettings = FirebaseFirestoreSettings.Builder().setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
        val uid = await(auth.createUserWithEmailAndPassword("solo${System.nanoTime()}@test.dev", "password123")).user!!.uid
        verifyEmail(uid); await(auth.currentUser!!.getIdToken(true)); claimDevice(db, uid)
        val card = mapOf<String, Any>("name" to "Solo", "age" to 40L, "gender" to "f", "city" to "Tirana", "country" to "Albania", "lat" to 41.33, "lng" to 19.82, "bio" to "", "photo" to "")
        val search = mapOf<String, Any>("pref" to "all", "ageMin" to 18, "ageMax" to 99, "mode" to "all", "countries" to emptyList<String>(), "avoid" to emptyList<String>())
        val scope = MainScope(); var stopped = 0
        val fly = Fly(db, uid, scope, card = { card }, search = { search }, blocked = { false }, onPaired = { _, _ -> fail("nobody to pair with") }, onStopped = { stopped++ }, onFailed = { fail(it) })
        val q = db.collection("queue").document(uid)
        fun sid(): String? = await(q.get(Source.SERVER)).getString("sid")
        fly.start(true)
        until(15000, "in the queue") { await(q.get(Source.SERVER)).getTimestamp("t0") != null }   // (without the time the write is still on its way: the answer then holds my own copy)
        val s1 = sid()!!
        val d = await(q.get(Source.SERVER))
        assertEquals("Solo", d.getString("name")); assertEquals(40L, d.getLong("age")); assertNotNull(d.getTimestamp("t0")); assertNotNull(d.get("s2"))
        fly.pause(); until(15000, "paused: out of the queue") { sid() == null }
        assertTrue(fly.on)
        fly.resume(); until(15000, "back in the queue") { sid() != null }
        val s2 = sid()!!
        assertNotEquals("a new session after the pause", s1, s2)
        fly.restart(true); until(15000, "restarted") { sid().let { it != null && it != s2 } }
        fly.stop(); until(15000, "stopped: out of the queue") { sid() == null }
        assertFalse(fly.on); assertEquals(1, stopped)
        scope.cancel()
    }

    /** android searches first, the web person comes 2.5 s later (the web asks, android says yes) */
    @Test fun webAsksAndroid() = run(webDelay = 2500, androidDelay = 0)
    /** the web person waits, android comes 2.5 s later (android asks, the web says yes) */
    @Test fun androidAsksWeb() = run(webDelay = 0, androidDelay = 2500)
    /** the web person does not see the first ask (no connection for a moment): android asks again a little later */
    @Test fun androidAsksAgain() = run(webDelay = 0, androidDelay = 1500, webDeaf = 12000, retryMs = 2500)
}
