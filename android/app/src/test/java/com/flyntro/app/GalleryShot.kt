package com.flyntro.app

import android.graphics.*
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** picture of the dark part behind the details of a profile (Gallery): only at the bottom */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class GalleryShot {
    @Test fun closed() = shade(false, "gallery-closed")
    @Test fun open() = shade(true, "gallery-open")
    private fun shade(open: Boolean, name: String) {
        val a = Frames.activity(); val pic = a.assets.open("poses/f01.webp").use { BitmapFactory.decodeStream(it) }.asImageBitmap()
        a.setContent {
            Box(Modifier.fillMaxSize()) {
                Image(pic, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().galShade().padding(18.dp)) { GalHead("Gjilan", "Kosovo", "1:49 PM", open) {}; if (open) for ((l, v) in listOf("LOCAL TIME" to "1:49 PM", "WORK" to "Architect")) GalLine(l) { androidx.compose.material3.Text(v, color = androidx.compose.ui.graphics.Color.White) } }
            }
        }
        Frames.run(600); Frames.save(a, name)
    }
}
