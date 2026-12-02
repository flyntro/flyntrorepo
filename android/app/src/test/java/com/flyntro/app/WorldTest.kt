package com.flyntro.app

import com.flyntro.app.data.Person
import com.flyntro.app.gl.*
import org.junit.Assert.*
import org.junit.Test

class WorldTest {
    private val log = ArrayList<String>()
    private val ui = object : WorldUi {
        override fun status(icon: String, text: String) { if (log.lastOrNull() != text) log.add(text) }
        override fun country(icon: String, text: String) {}
        override fun toast(icon: String, text: String, ms: Long) {}
        override fun flightStarted(p: Person) { log.add("START") }
        override fun landed(p: Person) { log.add("LANDED") }
        override fun visitedCountry(name: String) {}
    }

    private fun fly(lat: Double, lng: Double, country: String): Pair<World, Double> {
        val w = World(ui); w.aspect = 0.5; w.enter()
        val t = Person("x", "f", "Emma", 24, "Tokyo", country, lat, lng, "#fff", "#000", "")
        w.people.add(t)
        w.flyTo(t, "Kosovo")
        var time = 0.0
        while (w.mode != "landed" && time < 600) {
            w.step(1 / 60.0); time += 1 / 60.0
            assertFalse("camera NaN", w.camPos.x.isNaN() || w.viewProj.e.any { it.isNaN() })
            assertTrue("camera inside globe", w.camPos.length() >= 1.0011)
        }
        assertEquals("landed", w.mode)
        // the jet stops right on the person's dot
        assertTrue("stopped near target: " + angDist(w.p, t.v), angDist(w.p, t.v) < 0.003)
        return w to time
    }

    @Test fun flightToTokyo() { val (_, t) = fly(35.68, 139.65, "Japan"); println("Tokyo flight seconds: $t"); println(log.take(12)); assertTrue(t in 5.0..120.0) }
    @Test fun loopFlightSameCity() { val (w, t) = fly(42.67, 21.17, "Kosovo"); println("loop seconds: $t"); assertTrue(w.loop) }
    @Test fun hashMatchesWeb() {
        assertEquals(3517230129L, AppModel.hash32("abc123"))
        assertEquals(2951616963L, AppModel.hash32("Zx9QpLmN0a1234567"))
        assertEquals(3190690715L, AppModel.hash32("ü€x"))
    }
    @Test fun projectionCentersLook() {
        val w = World(ui); w.aspect = 0.5; w.enter(); w.step(0.016)
        val o = V3(); w.viewProj.project(w.camLook, o)
        assertEquals(0.0, o.x, 1e-6); assertEquals(0.0, o.y, 1e-6)
    }
    @Test fun sunNoonOverGreenwich() {
        // 2026-06-21 12:00 UTC: the sun is above about lat 23.4, lng ~0
        val s = Clock.sunDirection(java.time.Instant.parse("2026-06-21T12:00:00Z").toEpochMilli()); val ll = v2ll(s)
        println(ll); assertEquals(23.4, ll.lat, 0.3); assertEquals(0.0, ll.lng, 2.0)
    }
    @Test fun jetBuilds() { val a = JetModel.build(); assertTrue(a.size % JetModel.STRIDE == 0 && a.size > 1000); assertFalse(a.any { it.isNaN() }) }
}

class DumpTest {
    @Test fun dumpScene() {
        val ui = object : WorldUi {
            override fun status(icon: String, text: String) {}
            override fun country(icon: String, text: String) {}
            override fun toast(icon: String, text: String, ms: Long) {}
            override fun flightStarted(p: Person) {}
            override fun landed(p: Person) {}
            override fun visitedCountry(name: String) {}
        }
        val out = java.io.File(System.getProperty("user.dir"), "build/scene"); out.mkdirs()
        val jet = JetModel.build(); val bb = java.nio.ByteBuffer.allocate(jet.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN); jet.forEach { bb.putFloat(it) }
        java.io.File(out, "jet.bin").writeBytes(bb.array())
        val sb = StringBuilder("[")
        for ((k, secs) in listOf(0.0, 0.8, 3.0, 9.0, 21.0).withIndex()) {
            val w = World(ui); w.aspect = 420.0 / 800.0; w.enter()
            val t = Person("x", "f", "Emma", 24, "Tokyo", "Japan", 35.68, 139.65, "#fff", "#000", ""); w.people.add(t)
            if (secs > 0) w.flyTo(t, "Kosovo")
            var time = 0.0; while (time < maxOf(secs, 0.5)) { w.step(1 / 60.0); time += 1 / 60.0 }
            fun v(a: V3) = "[${a.x},${a.y},${a.z}]"
            if (k > 0) sb.append(",")
            val ve = w.view.e
            val xA = V3(ve[0], ve[4], ve[8]); val yA = V3(ve[1], ve[5], ve[9]); val zA = V3(ve[2], ve[6], ve[10])
            val trail = w.trailDraw.joinToString(",") { v(it) }
            sb.append("{\"vp\":${w.viewProj.e.toList()},\"view\":${w.view.e.toList()},\"jet\":${w.jetMatrix.e.toList()},\"cam\":${v(w.camPos)},\"xA\":${v(xA)},\"yA\":${v(yA)},\"zA\":${v(zA)},\"aspect\":${w.aspect},\"trail\":[$trail],\"mode\":\"${w.mode}\"}")
        }
        sb.append("]"); java.io.File(out, "scenes.json").writeText(sb.toString())
    }
}

class DesignDump {
    @Test fun dumpDesigns() {
        val out = java.io.File(System.getProperty("user.dir"), "build/scene"); out.mkdirs()
        JetDesigns.all.forEachIndexed { i, s ->
            val a = JetDesigns.build(s); assertFalse(s.name, a.any { it.isNaN() })
            val bb = java.nio.ByteBuffer.allocate(a.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN); a.forEach { bb.putFloat(it) }
            java.io.File(out, "design$i.bin").writeBytes(bb.array())
        }
    }
}

class PaneDump {
    @Test fun dumpPanes() {
        val (c, r) = JetDesigns.panes(JetDesigns.all[1])
        java.io.File(System.getProperty("user.dir"), "build/scene/panes.json").writeText("{\"c\":${c.toList()},\"r\":${r.toList()}}")
    }
}

class LiveryDump {
    @Test fun dumpLivery() {
        java.io.File(System.getProperty("user.dir"), "build/scene/livery.json").writeText(JetDesigns.livery(JetDesigns.all[1]).toList().toString())
    }
}
