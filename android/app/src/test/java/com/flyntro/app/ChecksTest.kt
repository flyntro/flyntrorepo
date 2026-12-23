package com.flyntro.app

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.flyntro.app.data.Net
import com.flyntro.app.ui.cut
import com.flyntro.app.ui.fitted
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.ServerSocket

/** what another person's app writes is checked before it is used (audit of 2026-12-22) */
class ChecksTest {
    private val card = mapOf<String, Any?>("name" to "Ana", "age" to 30L, "gender" to "f", "lat" to 41.3, "lng" to 19.8)
    @Test fun cards() {
        assertTrue(ChatDoc.validCard(card))
        fun bad(vararg p: Pair<String, Any?>) = assertFalse(p.toList().toString(), ChatDoc.validCard(card + p))
        bad("name" to ""); bad("name" to "  "); bad("name" to 5L); bad("name" to "x".repeat(81)); bad("gender" to "x"); bad("gender" to null)
        bad("age" to 17L); bad("age" to 100L); bad("age" to "30"); bad("lat" to Double.NaN); bad("lat" to 91.0); bad("lng" to Double.POSITIVE_INFINITY); bad("lng" to null)
        assertFalse(ChatDoc.validCard(null)); assertFalse(ChatDoc.validCard(emptyMap<String, Any>()))
    }
    @Test fun ids() {
        assertEquals("a-B9", ChatDoc.msgId("a-B9")); for (x in listOf(null, "", "a b", "../x", "x".repeat(65), 7L)) assertNull(ChatDoc.msgId(x))
        val s = "0123456789abcdef".repeat(2); assertEquals(s, ChatDoc.snapId(s)); for (x in listOf(null, "", s.uppercase(), s.dropLast(1), "$s/x")) assertNull(ChatDoc.snapId(x))
        assertEquals(500, ChatDoc.text("y".repeat(9000)).length); assertEquals("", ChatDoc.text(null))
    }
    @Test fun emojiAreNeverCutInHalf() {
        assertEquals("ab", "ab😀".cut(3)); assertEquals("ab😀", "ab😀".cut(4)); assertEquals("abc", "abcdef".cut(3)); assertEquals("", "😀".cut(1)); assertEquals("", "abc".cut(0))
    }
    /** a server that takes the connection and never answers (a dead Wi-Fi): an ordinary error in time. As a "cancellation" it went past every catch and the start stood still (2026-12-23) */
    @Test fun noAnswerIsAnOrdinaryError() {
        ServerSocket(0).use { s ->
            runBlocking {
                val t0 = System.nanoTime()
                val r = async { try { Net.get("http://127.0.0.1:${s.localPort}/", 300); "answer" } catch (e: IOException) { "error" } }.await()
                assertEquals("error", r); assertTrue((System.nanoTime() - t0) / 1_000_000 < 3000)
            }
        }
    }
    @Test fun pasteIsCutToWhatFits() {
        fun tv(t: String, at: Int = t.length) = TextFieldValue(t, TextRange(at))
        assertEquals("hello", fitted(tv("hello"), tv("hell"), 10).text)
        val p = fitted(tv("aaa12345bbb", 8), tv("aaabbb", 3), 8); assertEquals("aaa12bbb", p.text); assertEquals(TextRange(5), p.selection)   // pasted in the middle: the text after it stays
        assertEquals("abcdefgh", fitted(tv("abcdefghX"), tv("abcdefgh"), 8).text)
        assertEquals("ab", fitted(tv("ab😀"), tv("ab"), 3).text)
    }
}
