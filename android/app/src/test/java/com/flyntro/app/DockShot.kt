package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

/** picture of the bottom bar (build/dock.png): Chats, the round FLY with its two rings, Filters (idle state) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h300dp-xhdpi")
class DockShot {
    @Test fun shot() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Fonts.init(a.assets)
        a.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF0C1D3A)), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.padding(bottom = 24.dp).fillMaxWidth(0.94f).height(70.dp)) {
                    Row(Modifier.fillMaxSize().clip(RoundedCornerShape(35.dp)).background(Color(0xEE0B1626)).border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(35.dp)).padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        DockBtn("chat", "Chats", false, 3) {}; DockBtn("sliders", "Filters", true, 0) {}
                    }
                    RoundFly(false, Modifier.align(Alignment.TopCenter).offset(y = (-18).dp)) {}
                }
            }
        }
        repeat(4) { ShadowLooper.idleMainLooper(); Thread.sleep(200) }
        ShadowLooper.idleMainLooper(600, java.util.concurrent.TimeUnit.MILLISECONDS)
        val v = a.window.decorView
        val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bm))
        File("build/dock.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
