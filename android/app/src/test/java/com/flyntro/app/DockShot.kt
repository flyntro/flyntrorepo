package com.flyntro.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** picture of the bottom bar (build/dock.png): one capsule: Chats | FLY pill | Filters (idle state) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h300dp-xhdpi")
class DockShot {
    @Test fun shot() {
        val a = Frames.activity()
        a.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF0C1D3A)), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.padding(bottom = 24.dp).fillMaxWidth(0.94f)) { DockBar(3, false, false, {}, {}) {} }
            }
        }
        repeat(4) { Frames.run(160, 200) }
        Frames.save(a, "dock")
    }
}
