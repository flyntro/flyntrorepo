package com.flyntro.app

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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** header 4b (build/header-top.png, build/header-scrolled.png): chevron + title in the bar; scrolled = the bar turns solid */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class HeaderShot {
    @Test fun top() = shot(0, "header-top")
    @Test fun scrolled() = shot(500, "header-scrolled")
    /** a tablet: the page stays 520 dp wide in the middle, the back button stands over its left edge */
    @Test @Config(qualifiers = "w900dp-h600dp-mdpi") fun tablet() = shot(0, "header-tablet")
    private fun shot(at: Int, name: String) {
        val a = Frames.activity()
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
            Frames.run(640)
            Frames.save(a, "$n")
        }
        save(name)
    }
}
