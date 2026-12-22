package com.flyntro.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

/** picture of the login page (build/login.png): the Earth at night with borders (Kosovo saved as the country) and the thin-line fields */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class LoginShot {
    @Test fun shot() {
        val a = Frames.activity()
        a.getSharedPreferences("flyntro", 0).edit().putString("geo_cc", "XK").commit()
        a.setContent {
            Box(Modifier.fillMaxSize()) {
                LoginEarth(1000f, Modifier.fillMaxSize(), animate = false)
                Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 54.dp, bottom = 18.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Ticket(30.sp)
                    Spacer(Modifier.weight(1f))
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LineField("mail", "", {}, "Email"); LineField("lock", "", {}, "Password", password = true)

                    }
                }
            }
        }
        repeat(6) { Frames.run(300, 300) }
        Frames.save(a, "login")
    }
}
