package com.flyntro.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.flyntro.app.data.Person
import com.flyntro.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** picture of the Admin page parts (build/admin.png): numbers, tabs, report rows, a history row, and the warning sheet a person sees */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class AdminShot {
    @Test fun shot() {
        val a = Frames.activity(); val up = androidx.compose.runtime.mutableStateOf(false)
        val arta = Person("u_a", "f", "Arta", 30, "Tirana", "Albania", 41.3, 19.8, "#eab894", "#2a1a12", "", real = true, uid = "a")
        val leon = Person("u_l", "m", "Leon", 27, "Berlin", "Germany", 52.5, 13.4, "#f6d2b8", "#8b5a2b", "", real = true, uid = "l")
        a.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF06101D))) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    AdmTop(listOf("128", "3", "2", "1"), "reports", true to "OK, real token") {}
                    SGroup(null) {
                        AdmRowView(arta, "Arta, 30", "Tirana, Albania", listOf("Harassment ×2" to "red", "Spam" to "red"), "", "9:14 PM", 3, true, null, false) {}
                        AdmRowView(leon, "Leon, 27", "Berlin, Germany", listOf("Closed" to "red"), "Insults in chat", "Yesterday", 0, true, null, false) {}
                        AdmRowView(null, "Warning sent · Arta", "Please be respectful to other people on Flyntro.", emptyList(), "", "9:20 PM", 0, true, "flag", true) {}
                    }
                }
                Sheet(up.value, {}, closable = false) { WarnBody("Please be respectful to other people on Flyntro. Insults, threats and harassment are not allowed.", 2) {} }
            }
        }
        up.value = true; Frames.run()
        Frames.save(a, "admin")
    }
}
