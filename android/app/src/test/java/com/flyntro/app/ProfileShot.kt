package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.flyntro.app.data.About
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** pictures of the Edit profile rows (build/profile.png) and the interests sheet (build/profile-pick.png), idea 5 of 2026-12-12 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h1400dp-xhdpi")
class ProfileShot {
    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Fonts.init(a.assets)
        a.setContent { content() }
        ShadowLooper.idleMainLooper(); repeat(20) { ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS) }
        val v = a.window.decorView
        val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bm))
        File("build/$name.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private val me = About.Me(from = "", work = "Architect", next = "Japan", talk = "Old movies", langs = listOf("sq", "en", "de"), ints = listOf("travel", "music", "coffee"), here = listOf("friends", "practice"))
    @Test fun rows() = shot("profile") {
        Column(Modifier.fillMaxSize().background(Color(0xFF06101D)).padding(16.dp).verticalScroll(rememberScrollState())) {
            PfLabel("Basics")
            PfCard {
                InputRow("user", "First name", "Arta", {})
                InputRow("cake", "Age", "", {})
                PRow("pin", "City", "From your location, updates by itself") { AddText() }
                PRow("home", "From", "Where you grew up (if different)", onClick = {}) { CountryValue("") }
                PRow("work", "Work or study", onClick = {}, sep = false) { androidx.compose.material3.Text(me.work, style = Ui.sans(androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp), 400, Color(0xFF8AA0B8))) }
            }
            PfLabel("About you")
            PfCard {
                TextRow("chat", "About you", "I like meeting people from new places. Coffee, old maps and long walks.") {}
                PRow("lang", "Languages I speak", onClick = {}, sep = false) {}
                Chips(About.byKey(About.LANGS, me.langs))
                PRow("spark", "Interests", onClick = {}, sep = false) {}
                Chips(About.byKey(About.INTS, me.ints))
                TextRow("bulb", "I’d like to talk about", "", last = true) {}
            }
            PfLabel("Trust")
            PfCard { PRow("vcheck", "Verified profile", "One quick selfie gets you the blue tick", onClick = {}, chev = false, sep = false) { AddText() } }
        }
    }
    @Test fun lines() = shot("profile-lines") {
        val vs = Ui.sans(androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp), 600, Color(0xFFEEF4FB))
        val txt = @androidx.compose.runtime.Composable { r: androidx.compose.foundation.layout.RowScope, t: String -> with(r) { androidx.compose.material3.Text(t, style = vs, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f, false).padding(start = 16.dp)) } }
        Column(Modifier.fillMaxSize().background(Color(0xFF05080F)).padding(20.dp)) {
            GalLine("CITY") { androidx.compose.material3.Text("Gjilan", style = vs) }
            GalLine("LOCAL TIME") { androidx.compose.material3.Text("1:49 PM", style = vs) }
            GalLine("HERE TO") { txt(this, "Just chat") }
            GalLine("INTERESTS") { GalChips(listOf("💻 Tech", "🎮 Games", "🎵 Music")) }
            GalLine("SPEAKS") { txt(this, "Albanian · English · German · Italian · Turkish") }
            GalLine("HERE TO") { txt(this, "Make friends · Practice a language · Learn about cultures") }
            GalLine("INTERESTS") { GalChips(listOf("✈️ Travel", "⚽ Football", "🎵 Music", "📷 Photography", "🍳 Cooking", "☕ Coffee")) }
        }
    }
    @Test fun langs() = shot("profile-langs") {
        Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) { PickSheet("langs", me, {}) {} }
    }
    @Test fun work() = shot("profile-work") {
        Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) { TextSheet("chat", "About you", "A few words about you.", "I like long walks by the sea.\nAnd good coffee.", 160, true, {}) {} }
    }
    @Test fun pick() = shot("profile-pick") {
        Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) { PickSheet("ints", me, {}) {} }
    }
}
