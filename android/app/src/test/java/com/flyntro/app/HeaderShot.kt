package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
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

/** header idea 4 (build/header-top.png, build/header-scrolled.png): big title at the top; scrolled = small solid bar with the title in the middle */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class HeaderShot {
    @Test fun top() = shot(0, "header-top")
    @Test fun scrolled() = shot(500, "header-scrolled")
    private fun shot(at: Int, name: String) {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Fonts.init(a.assets)
        val sc = ScrollState(at)
        a.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) {
                CollapsePage("Settings", {}, Modifier.fillMaxSize(), scroll = sc) {
                    LedFrame { Box(Modifier.fillMaxWidth().height(100.dp).background(Color(0xFF0B1626), androidx.compose.foundation.shape.RoundedCornerShape(21.dp))) }
                    Spacer(Modifier.height(16.dp))
                    repeat(6) { SGroup("Account") { SRow("mail", "Email", value = "arta@example.com", chevron = false); SRow("key", "Change password", sub = "We email you a link to set a new one") {}; SRow("out", "Log out") {} } }
                }
            }
        }
        fun save(n: String) {
            repeat(20) { ShadowLooper.idleMainLooper(32, java.util.concurrent.TimeUnit.MILLISECONDS) }
            val v = a.window.decorView
            val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bm))
            File("build/$n.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        save(name)
    }
}
