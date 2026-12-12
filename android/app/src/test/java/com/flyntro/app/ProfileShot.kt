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
        ShadowLooper.idleMainLooper(); ShadowLooper.idleMainLooper()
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
                InputRow("work", "Work or study", me.work, {}, last = true)
            }
            PfLabel("About you")
            PfCard {
                TextBlock("chat", "About you", "I like meeting people from new places.", {}, 160, "A few words about you", minH = 64)
                PRow("lang", "Languages I speak", onClick = {}, sep = false) {}
                Chips(About.byKey(About.LANGS, me.langs))
                PRow("spark", "Interests", onClick = {}, sep = false) {}
                Chips(About.byKey(About.INTS, me.ints))
                PRow("compass", "Next place I want to see", onClick = {}) { CountryValue(me.next) }
                TextBlock("bulb", "I’d love to talk about", me.talk, {}, 80, "Old movies, football, food from home…", last = true)
            }
            PfLabel("Trust")
            PfCard { PRow("vcheck", "Verified profile", "One quick selfie gets you the blue tick", onClick = {}, chev = false, sep = false) { AddText() } }
        }
    }
    @Test fun pick() = shot("profile-pick") {
        Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) { PickSheet("ints", me, {}) {} }
    }
}
