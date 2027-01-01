package com.flyntro.app

import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import com.flyntro.app.ui.AdminPanel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration

/**
 * The real Admin page (Admin.kt + AdminPanel) against the Firebase emulators, signed in as the administrator: New and People read 10 profiles at a time,
 * "Show more" adds the next ones, going from tab to tab reads nothing again (owner, 2027-01-01). Skipped when FLYNTRO_ADMIN_TEST is not set; pictures build/admin-new.png, admin-people.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class AdminEmulatorTest {
    private val fs = (System.getenv("FLYNTRO_FS") ?: "8080").toInt(); private val au = (System.getenv("FLYNTRO_AUTH") ?: "9099").toInt()
    private fun http(method: String, url: String, body: String?): Int = (URL(url).openConnection() as HttpURLConnection).run {
        requestMethod = method; setRequestProperty("content-type", "application/json"); setRequestProperty("authorization", "Bearer owner")
        if (body != null) { doOutput = true; outputStream.use { it.write(body.toByteArray()) } }; responseCode }
    private fun until(what: String, f: () -> Boolean) { val end = System.currentTimeMillis() + 30_000; while (!f()) { if (System.currentTimeMillis() > end) fail("timeout: $what"); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(15) } }

    @Test fun newAndPeople() {
        assumeTrue(System.getenv("FLYNTRO_ADMIN_TEST") != null)
        val docs = "http://127.0.0.1:$fs/v1/projects/demo-flyntro/databases/(default)/documents"
        assertEquals(200, http("DELETE", "http://127.0.0.1:$fs/emulator/v1/projects/demo-flyntro/databases/(default)/documents", null))
        http("POST", "http://127.0.0.1:$au/identitytoolkit.googleapis.com/v1/projects/demo-flyntro/accounts", "{\"localId\":\"${Admin.ADMIN_UID}\",\"email\":\"admin@test.dev\",\"password\":\"password123\"}")
        assertEquals(200, http("POST", "http://127.0.0.1:$au/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key", "{\"localId\":\"${Admin.ADMIN_UID}\",\"password\":\"password123\",\"emailVerified\":true}"))
        for (i in 0 until 23) {
            val at = java.time.Instant.parse("2027-01-01T08:00:00Z").plusSeconds(i * 60L); val seen = java.time.Instant.parse("2027-01-01T09:00:00Z").minusSeconds(i * 60L)
            val (city, country) = listOf("Berlin" to "Germany", "Gjilan" to "Kosovo", "Oslo" to "Norway")[i % 3]
            assertEquals(200, http("POST", "$docs/users?documentId=u$i", """{"fields":{"name":{"stringValue":"P$i"},"age":{"integerValue":30},"gender":{"stringValue":"${if (i % 2 == 0) "m" else "f"}"},"city":{"stringValue":"$city"},"country":{"stringValue":"$country"},
                "lat":{"doubleValue":1},"lng":{"doubleValue":1},"lastSeen":{"timestampValue":"$seen"},"accepted":{"mapValue":{"fields":{"at":{"stringValue":"$at"}}}}}}"""))
        }
        val ctx = RuntimeEnvironment.getApplication()
        if (FirebaseApp.getApps(ctx).none { it.name == FirebaseApp.DEFAULT_APP_NAME }) FirebaseApp.initializeApp(ctx, FirebaseOptions.Builder().setProjectId("demo-flyntro").setApplicationId("1:1:android:1").setApiKey("fake-key").build())
        val auth = com.google.firebase.auth.FirebaseAuth.getInstance(); auth.useEmulator("127.0.0.1", au)   // (the app reads the account when it starts: sign in first)
        com.google.firebase.firestore.FirebaseFirestore.getInstance().useEmulator("127.0.0.1", fs)
        val t = auth.signInWithEmailAndPassword("admin@test.dev", "password123"); until("sign in") { t.isComplete }; assertTrue("${t.exception}", t.isSuccessful)
        val m = AppModel(Robolectric.buildActivity(MainActivity::class.java).get())
        val a = m.admin; assertTrue(a.isMe)
        val act = Frames.activity(); act.setContent { Box(Modifier.fillMaxSize()) { AdminPanel(m) } }
        fun names() = a.rows.map { a.profs[it.uid]!!.p.name }
        a.openPage(); a.pickTab("new"); until("new ${a.listMsg}") { a.rows.size == 10 }
        assertEquals((22 downTo 13).map { "P$it" }, names())
        assertEquals(listOf("Kosovo", "Germany", "Norway"), a.rows.map { it.group }.distinct())
        assertTrue(a.rows[0].note, a.rows[0].note.contains("2027")); assertTrue(a.morePeople)
        Frames.run(600); Frames.save(act, "admin-new")
        a.showMore(); until("more") { a.rows.size == 20 }; a.showMore(); until("the last ones") { a.rows.size == 23 }
        assertFalse(a.morePeople); assertEquals(23, names().toSet().size)
        a.pickTab("people"); until("people") { a.rows.size == 10 }
        assertEquals((0..9).map { "P$it" }, names()); Frames.run(600); Frames.save(act, "admin-people")
        a.pickTab("new"); assertEquals("from memory, at once", 23, a.rows.size)
        a.pickTab("people"); assertEquals(10, a.rows.size)
        a.search("P2"); until("search") { a.rows.isNotEmpty() && names().all { it.startsWith("P2") } }; assertFalse(a.morePeople)
        a.search(""); until("the list again") { a.rows.size == 10 }; assertEquals("P0", names()[0]); assertTrue(a.morePeople)
        a.pickTab("log"); until("log") { a.listMsg.isNotEmpty() && a.listMsg != "Loading…" }; assertFalse("no Show more on other tabs", a.morePeople)
    }
}
