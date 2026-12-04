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
import com.flyntro.app.ui.FlyButton
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h300dp-xhdpi")
class BtnShot {
    @Test fun shot() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        com.flyntro.app.ui.Fonts.init(a.assets)
        a.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF071425)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(30.dp)) {
                FlyButton("LOG IN", null, Modifier.fillMaxWidth()) {}
                FlyButton("LOG IN", null, Modifier.fillMaxWidth(), dim = true) {}
                FlyButton("FLY", "plane", Modifier.fillMaxWidth()) {}
            }
        }
        ShadowLooper.idleMainLooper(); ShadowLooper.idleMainLooper()
        val v = a.window.decorView
        val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bm))
        File("build/btn.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
