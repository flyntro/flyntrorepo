package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.flyntro.app.data.Looks
import com.flyntro.app.data.Person
import com.flyntro.app.ui.ChatRowView
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** picture of the Chats rows (build/chats.png): unread with count, mine seen / sent, left the chat, friend */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h520dp-xhdpi")
class ChatsShot {
    private fun p(n: String, city: String, country: String, g: String = "m", s: Int = 1) = Person("u_$n", g, n, 30, city, country, 0.0, 0.0, Looks.SKIN[s], Looks.HAIR[0], "", real = true, uid = n)
    @Test fun shot() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        com.flyntro.app.ui.Fonts.init(a.assets)
        val rows = listOf(
            ChatRow(p("Mateo", "Buenos Aires", "Argentina", s = 2), "Hiii, how is your day going?", 0, 2, false, false, false, false, true) to "5:14 PM",
            ChatRow(p("Aiko", "Tokyo", "Japan", "f", 0), "Sure, send me the photo", 0, 0, true, true, false, true, false) to "4:02 PM",
            ChatRow(p("Wei", "Shanghai", "China", s = 0), "Hello!", 0, 0, true, false, false, false, false) to "Yesterday",
            ChatRow(p("Ana", "Tirana", "Albania", "f", 1), "Ana left the chat", 0, 0, false, false, true, false, false) to "Mon",
        )
        a.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF06101D))) { rows.forEachIndexed { i, (r, t) -> ChatRowView(r, t, i == rows.lastIndex, {}) {} } }
        }
        ShadowLooper.idleMainLooper(); ShadowLooper.idleMainLooper()
        val v = a.window.decorView
        val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bm))
        File("build/chats.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
