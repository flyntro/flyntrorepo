package com.flyntro.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** a chat opens at its newest message (2026-12-15: toEnd() alone ran before the list was measured and the chat stayed at the top) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-xhdpi")
class ChatEndProbe {
    @Test fun probe() {
        val a = Frames.activity()
        var seen = -1; var last = -1; var total = -1
        a.setContent {
            val list = rememberLazyListState()
            suspend fun toEnd() { val n = list.layoutInfo.totalItemsCount; if (n > 0) list.scrollToItem(n - 1, 100_000) }
            LaunchedEffect(Unit) { seen = list.layoutInfo.totalItemsCount; toEnd() }   // (the old way alone: sees 0 items)
            com.flyntro.app.ui.FollowEnd(list, { true }) { toEnd() }
            LazyColumn(Modifier.fillMaxSize(), state = list) { items(80) { Text("message $it", Modifier.height(48.dp)) } }
            last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1; total = list.layoutInfo.totalItemsCount
        }
        Frames.run(160)
        println("PROBE toEnd saw items=$seen ; after open last visible=$last of $total")
        org.junit.Assert.assertEquals("the chat opens at the newest message", total - 1, last)
    }
}
