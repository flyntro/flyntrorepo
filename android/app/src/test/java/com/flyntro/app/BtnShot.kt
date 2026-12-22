package com.flyntro.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.flyntro.app.ui.FlyButton
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h300dp-xhdpi")
class BtnShot {
    @Test fun shot() {
        val a = Frames.activity()
        a.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF071425)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(30.dp)) {
                FlyButton("LOG IN", null, Modifier.fillMaxWidth()) {}
                FlyButton("LOG IN", null, Modifier.fillMaxWidth(), dim = true) {}
                FlyButton("FLY", "plane", Modifier.fillMaxWidth()) {}
            }
        }
        Frames.run()
        Frames.save(a, "btn")
    }
}
