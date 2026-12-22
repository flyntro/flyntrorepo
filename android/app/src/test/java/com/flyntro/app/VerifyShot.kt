package com.flyntro.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flyntro.app.data.Poses
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** picture of all 20 poses for the blue tick + the tick itself (build/poses.png) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h900dp-xhdpi")
class VerifyShot {
    @Test fun shot() {
        val a = Frames.activity()
        a.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF0B1626)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row { Text("Bora, 30", style = Ui.grotesk(17.sp)); Spacer(Modifier.width(5.dp)); VTick(16.dp) }
                Poses.list.indices.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { i -> PoseArt(i, "m", 94.dp, Modifier.clip(RoundedCornerShape(12.dp))) } }
                }
            }
        }
        repeat(4) { Frames.run(160, 200) }
        Frames.save(a, "poses")
    }
}
