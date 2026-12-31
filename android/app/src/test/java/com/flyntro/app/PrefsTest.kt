package com.flyntro.app

import com.flyntro.app.data.Filters
import com.flyntro.app.data.PrefsCopy
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** settings of the account on two devices: both changes stay (PrefsCopy.merge = prefsMerge in index.html; the web side is tested by tests/prefs-e2e.cjs) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrefsTest {
    private fun copy(friends: List<String> = emptyList(), blocked: List<String> = emptyList(), pinned: List<String> = emptyList(), muted: List<String> = emptyList(),
                     set: Set<String> = emptySet(), pref: String = "all", f: Filters = Filters()) = PrefsCopy(pref, f, mapOf("friends" to friends, "blocked" to blocked, "pinned" to pinned, "muted" to muted), set)

    @Test fun bothChangesStay() {
        val base = copy(friends = listOf("u_a", "u_b"), muted = listOf("u_x"), set = setOf("km"))
        val mine = copy(friends = listOf("u_a", "u_b", "u_c"), blocked = listOf("u_troll"), muted = listOf("u_x"), set = setOf("km", "novibrate"))
        val theirs = copy(friends = listOf("u_a"), pinned = listOf("u_a"), set = setOf("clock24"), pref = "f")
        val m = PrefsCopy.merge(base, mine, theirs)
        assertEquals(listOf("u_a", "u_c"), m.list("friends")); assertEquals(listOf("u_troll"), m.list("blocked"))
        assertEquals(listOf("u_a"), m.list("pinned")); assertEquals(emptyList<String>(), m.list("muted"))
        assertEquals(setOf("novibrate", "clock24"), m.set); assertEquals("f", m.pref)
    }
    /** the old way (the newer copy wins) opened a person again who was blocked on the phone while the web app was open in a tab */
    @Test fun aBlockIsNeverLost() {
        val base = copy(friends = listOf("u_troll")); val phone = copy(blocked = listOf("u_troll")); val web = copy(friends = listOf("u_troll", "u_new"), set = setOf("km"))
        for (m in listOf(PrefsCopy.merge(base, phone, web), PrefsCopy.merge(base, web, phone), PrefsCopy.merge(null, web, phone))) {
            assertEquals(listOf("u_troll"), m.list("blocked")); assertEquals("a blocked person is no friend", listOf("u_new"), m.list("friends"))
        }
        // and an unblock holds too
        val b2 = copy(blocked = listOf("u_a", "u_b")); val m = PrefsCopy.merge(b2, copy(blocked = listOf("u_b")), copy(blocked = listOf("u_a", "u_b", "u_c")))
        assertEquals(listOf("u_b", "u_c"), m.list("blocked"))
    }
    @Test fun filtersAndUnknownBase() {
        val a = Filters(20, 40, "only", arrayListOf("Kosovo")); val b = Filters(25, 60)
        assertEquals(20, PrefsCopy.merge(copy(), copy(f = a), copy()).filters.ageMin)                 // changed here
        assertEquals(60, PrefsCopy.merge(copy(), copy(), copy(f = b)).filters.ageMax)                 // changed there
        assertEquals(20, PrefsCopy.merge(copy(), copy(f = a), copy(f = b)).filters.ageMin)            // on both: this one is saved later
        val m = PrefsCopy.merge(null, copy(friends = listOf("u_a"), f = a, set = setOf("km")), copy(friends = listOf("u_b"), f = b))   // no common copy known: nobody is lost, the rest is as in the account
        assertEquals(listOf("u_b", "u_a"), m.list("friends")); assertEquals(25, m.filters.ageMin); assertTrue(m.set.isEmpty())
    }
    @Test fun readAndWrite() {
        val c = copy(listOf("u_a"), listOf("u_b"), listOf("u_c"), listOf("u_d"), setOf("km", "hideonline"), "m", Filters(19, 77, "except", arrayListOf("Albania", "São Tomé \"x\"")))
        assertEquals(c.key, PrefsCopy.ofJson(c.json(), copy())!!.key); assertEquals(c.key, PrefsCopy.of(c.map(), copy()).key)
        // what another app version (or a broken one) wrote: only what makes sense is taken
        val x = PrefsCopy.of(mapOf("pref" to "zzz", "friends" to listOf("u_a", "p3", 7L, null), "filters" to mapOf("ageMin" to 5L, "ageMax" to 40.0, "mode" to "?", "countries" to "no"), "set" to mapOf("km" to true, "cities" to true, "clock24" to "yes")), copy(pref = "f"))
        assertEquals("f", x.pref); assertEquals(listOf("u_a"), x.list("friends")); assertEquals(emptyList<String>(), x.list("blocked")); assertEquals(18, x.filters.ageMin); assertEquals(40, x.filters.ageMax)
        assertEquals("all", x.filters.mode); assertTrue(x.filters.countries.isEmpty()); assertEquals(setOf("km"), x.set)
        assertNull(PrefsCopy.ofJson(null, copy())); assertNull(PrefsCopy.ofJson("{", copy())); assertNull(PrefsCopy.ofJson("{}", copy()))
    }
}
