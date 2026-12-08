package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** picture of the login page (build/login.png): the Earth at night with borders (Kosovo saved as the country) and the thin-line fields */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class LoginShot {
    @Test fun shot() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Fonts.init(a.assets); println("LS start")
        a.getSharedPreferences("flyntro", 0).edit().putString("geo_cc", "XK").commit()
        a.setContent {
            Box(Modifier.fillMaxSize()) {
                LoginEarth(1000f, Modifier.fillMaxSize(), animate = false)
                Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 54.dp, bottom = 18.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Ticket(30.sp)
                    Spacer(Modifier.weight(1f))
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LineField("mail", "", {}, "Email"); LineField("lock", "", {}, "Password", password = true)
                        FlyButton("LOG IN", null, Modifier.fillMaxWidth()) {}
                    }
                }
            }
        }
        repeat(6) { ShadowLooper.idleMainLooper(); Thread.sleep(300) }
        ShadowLooper.idleMainLooper(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
        println("LS idle done"); val v = a.window.decorView
        val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bm))
        File("build/login.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
