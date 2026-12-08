package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** picture of the Settings rows (build/settings.png): groups, switches, segmented choices, values, a danger row */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class SettingsShot {
    @Test fun shot() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Fonts.init(a.assets)
        a.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF06101D)).padding(16.dp)) {
                LedFrame { Box(Modifier.fillMaxWidth().height(80.dp).background(Color(0xFF0B1626), androidx.compose.foundation.shape.RoundedCornerShape(21.dp))) }
                Spacer(Modifier.height(16.dp))
                SGroup("Account") { SRow("mail", "Email", value = "arta@example.com", chevron = false); SRow("key", "Change password", sub = "We email you a link to set a new one") {}; SRow("out", "Log out") {} }
                SGroup("Meeting people") { SRow("users", "Who to meet", right = { SSeg(listOf("f" to "Women", "m" to "Men", "all" to "All"), "all") {} }); SRow("sliders", "Age range", value = "18–99") {} }
                SGroup("Privacy", note = "If you turn these off, you also won't see them for other people.") { SRow("eye", "Show when I'm online", right = { SSwitch(true) }) {}; SRow("ticks", "Read receipts", right = { SSwitch(false) }) {} }
                SGroup(null) { SRow("trash", "Delete account", chevron = false, danger = true) {} }
                MadeIn("1.20.2")
            }
        }
        ShadowLooper.idleMainLooper(); ShadowLooper.idleMainLooper()
        val v = a.window.decorView
        val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bm))
        File("build/settings.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
