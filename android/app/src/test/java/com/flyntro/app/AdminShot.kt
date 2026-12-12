package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.flyntro.app.data.Person
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** picture of the Admin page parts (build/admin.png): numbers, tabs, report rows, a history row, and the warning sheet a person sees */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class AdminShot {
    @Test fun shot() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Fonts.init(a.assets)
        val arta = Person("u_a", "f", "Arta", 30, "Tirana", "Albania", 41.3, 19.8, "#eab894", "#2a1a12", "", real = true, uid = "a")
        val leon = Person("u_l", "m", "Leon", 27, "Berlin", "Germany", 52.5, 13.4, "#f6d2b8", "#8b5a2b", "", real = true, uid = "l")
        a.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    AdmTop(listOf("128", "3", "2", "1"), "reports", true to "OK, real token") {}
                    SGroup(null) {
                        AdmRowView(arta, "Arta, 30", "Tirana, Albania", listOf("Harassment ×2" to "red", "Spam" to "red"), "", "9:14 PM", 3, true, null, false) {}
                        AdmRowView(leon, "Leon, 27", "Berlin, Germany", listOf("Closed" to "red"), "Insults in chat", "Yesterday", 0, true, null, false) {}
                        AdmRowView(null, "Warning sent · Arta", "Please be respectful to other people on Flyntro.", emptyList(), "", "9:20 PM", 0, true, "flag", true) {}
                    }
                }
                Box(Modifier.align(Alignment.BottomCenter)) { WarnBody("Please be respectful to other people on Flyntro. Insults, threats and harassment are not allowed.", 2) {} }
            }
        }
        ShadowLooper.idleMainLooper(); ShadowLooper.idleMainLooper()
        val v = a.window.decorView
        val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bm))
        File("build/admin.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
