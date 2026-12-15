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

/** pull to refresh (build/pull-*.png): the Earth stays inside the pulled gap, never under the search box */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class PullShot {
    @Test fun half() = shot(32, "pull-half")
    @Test fun full() = shot(64, "pull-full")
    private fun shot(at: Int, name: String) {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Fonts.init(a.assets)
        val st = PullState().apply { pull = at * a.resources.displayMetrics.density }
        a.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) {
                CollapsePage("Chats", {}, Modifier.fillMaxSize(), belowTitle = { PullIndicator(st) }) {
                    Box(Modifier.fillMaxWidth().height(52.dp).background(Color(0xFF1A2638), androidx.compose.foundation.shape.RoundedCornerShape(26.dp)))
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
