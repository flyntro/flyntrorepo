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

/** the tight places in every language (build/lang-<code>.png): page titles next to Save, the FLY pill (FLY, VERIFY TO FLY), Settings rows with choices,
 *  the MAIN label on a photo, the four numbers on top of the Admin page */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h1500dp-xhdpi")
class LangShot {
    @Test fun sq() = shot("sq")
    @Test fun de() = shot("de")
    @Test fun es() = shot("es")
    @Test fun esMX() = shot("es-MX")
    @Test fun fr() = shot("fr")
    @Test fun it() = shot("it")
    @Test fun tr() = shot("tr")
    @Test fun sr() = shot("sr")
    @Test fun srLatn() = shot("sr-Latn")
    @Test fun ru() = shot("ru")
    @Test fun pl() = shot("pl")
    @Test fun el() = shot("el")
    @Test fun fi() = shot("fi")
    @Test fun ja() = shot("ja")
    @Test fun zhHans() = shot("zh-Hans")
    @Test fun zhHant() = shot("zh-Hant")
    @Test fun ptBR() = shot("pt-BR")
    @Test fun ptPT() = shot("pt-PT")
    @Test fun id() = shot("id")
    @Test fun nl() = shot("nl")
    @Test fun da() = shot("da")
    @Test fun sv() = shot("sv")
    @Test fun nb() = shot("nb")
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
                            SRow("clock", T("Clock"), right = { SSeg(listOf("12" to T("{n}h##clock", "n" to 12), "24" to T("{n}h##clock", "n" to 24)), "12") {} })
                            SRow("ruler", T("Distance"), right = { SSeg(listOf("mi" to T("mi##unit"), "km" to T("km##unit")), "km") {} })
                            SRow("map", T("City names on the map"), right = { SSwitch(true) }) {}
                        }
                        Text(distText(true, 1234.4) + "   " + distText(false, 1234.4) + "   " + T("{n}h##clock", "n" to 24), style = Ui.sans(14.sp, 600, Color.White), modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                        // the photo tiles of Edit profile (same sizes as PhotoRow) with the MAIN label on the first one
                        Spacer(Modifier.height(10.dp))
                        PfCard(Modifier.padding(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                for (i in 0 until 4) Box(Modifier.weight(1f).aspectRatio(0.75f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A3A52))) {
                                    if (i == 0) MainLabel()
                                }
                            }
                        }
                        Column(Modifier.padding(top = 12.dp)) { AdmTop(listOf("128", "3", "12", "2"), "reports", null) {} }
                        // the example poses of the blue tick sheet (380 dp wide like the sheet), long poses: "call me" sign, salute
                        Box(Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp)) { PoseExamples(listOf(15, 0, 16, 7), "m") }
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
