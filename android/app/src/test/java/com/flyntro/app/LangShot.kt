package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** the tight places in every language (build/lang-<code>.png): page titles next to Save, the FLY pill (FLY, VERIFY TO FLY), Settings rows with choices */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h900dp-xhdpi")
class LangShot {
    @Test fun sq() = shot("sq")
    @Test fun de() = shot("de")
    @Test fun es() = shot("es")
    @Test fun fr() = shot("fr")
    @Test fun it() = shot("it")
    @Test fun tr() = shot("tr")
    private fun shot(l: String) {
        run {
            val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            Fonts.init(a.assets); I18n.init(a); I18n.pick(l)
            a.setContent {
                Column(Modifier.fillMaxSize().background(Color(0xFF06101D))) {
                    for (t in listOf(T("Edit profile"), T("Create your profile"), T("Settings"), T("Chats"))) {
                        Box(Modifier.fillMaxWidth().height(64.dp)) {
                            CollapsePage(t, if (t == T("Create your profile")) null else ({}), Modifier.fillMaxSize(), scroll = ScrollState(300), right = if (t == T("Settings") || t == T("Chats")) null else ({
                                Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF5FF0FF), Color(0xFF3A8BFF)))).padding(horizontal = 18.dp, vertical = 10.dp)) { Text(T("Save"), style = Ui.sans(14.sp, 800, Color(0xFF04121F))) }
                            })) {}
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { Box(Modifier.fillMaxWidth(0.94f)) { DockBar(3, false, false, {}, {}) {} } }
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { Box(Modifier.fillMaxWidth(0.94f)) { DockBar(0, false, false, {}, {}, verify = true) {} } }
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        SGroup(T("Meeting people")) {
                            SRow("users", T("Interested in"), right = { SSeg(listOf("f" to T("Women"), "m" to T("Men"), "all" to T("All##people")), "all") {} })
                            SRow("sliders", T("Age range"), value = "18–99") {}
                        }
                        SGroup(T("Display")) {
                            SRow("globe", T("Language"), value = I18n.NAMES.first { it.first == I18n.lang }.second) {}
                            SRow("clock", T("Clock"), right = { SSeg(listOf("12" to "12h", "24" to "24h"), "12") {} })
                            SRow("text", T("Text size"), right = { SSeg(listOf("n" to T("Normal"), "s" to T("Small")), "n") {} })
                            SRow("map", T("City names on the map"), right = { SSwitch(true) }) {}
                        }
                    }
                }
            }
            ShadowLooper.idleMainLooper(); repeat(6) { ShadowLooper.idleMainLooper(32, java.util.concurrent.TimeUnit.MILLISECONDS) }
            val v = a.window.decorView
            val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bm))
            File("build/lang-$l.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
            I18n.pick("")   // back to the phone's language (English here) for the tests that run after this one
        }
    }
}
