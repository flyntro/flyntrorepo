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
    // FLY choices and the chat document: the same rules as okFor / oldMsg / docOnly / validCard in index.html
    @Test fun okForMatchesWeb() {
        val all = mapOf("pref" to "all", "ageMin" to 18L, "ageMax" to 99L, "mode" to "all", "countries" to emptyList<String>(), "avoid" to emptyList<String>())
        assertTrue(Fly.okFor(all, "u1", "m", 25L, "Kosovo"))
        assertFalse(Fly.okFor(null, "u1", "m", 25L, "Kosovo"))
        assertFalse(Fly.okFor(all + ("avoid" to listOf("u1")), "u1", "m", 25L, "Kosovo"))
        assertFalse(Fly.okFor(all + ("pref" to "f"), "u1", "m", 25L, "Kosovo"))
        assertTrue(Fly.okFor(all + ("pref" to "f"), "u1", "f", 25L, "Kosovo"))
        assertFalse(Fly.okFor(all + ("ageMin" to 30L), "u1", "m", 25L, "Kosovo"))
        assertFalse(Fly.okFor(all + ("ageMax" to 24L), "u1", "m", 25L, "Kosovo"))
        assertTrue(Fly.okFor(all + ("ageMin" to 25L) + ("ageMax" to 25L), "u1", "m", 25L, "Kosovo"))
        assertFalse(Fly.okFor(all - "ageMin", "u1", "m", 25L, "Kosovo"))   // (incomplete choices never fit, like the web)
        val only = all + ("mode" to "only") + ("countries" to listOf("Kosovo", "Albania"))
        assertTrue(Fly.okFor(only, "u1", "m", 25L, "Albania")); assertFalse(Fly.okFor(only, "u1", "m", 25L, "Japan"))
        val except = only + ("mode" to "except")
        assertFalse(Fly.okFor(except, "u1", "m", 25L, "Albania")); assertTrue(Fly.okFor(except, "u1", "m", 25L, "Japan"))
        // a card: the country name from the map atlas is mapped to our name
        assertTrue(Fly.okFor(all + ("mode" to "only") + ("countries" to listOf("United States")), "u1", mapOf("gender" to "f", "age" to 30L, "country" to "United States of America")))
    }
    @Test fun chatDocMatchesWeb() {
        fun ts(ms: Long) = com.google.firebase.Timestamp(java.util.Date(ms))
        val fly = mapOf("st" to "ok", "u" to ts(1000))
        assertTrue(ChatDoc.docOnly(mapOf("fly" to fly)))                                   // FLY started it, no message yet
        assertFalse(ChatDoc.docOnly(mapOf("fly" to fly, "rs" to false)))
        assertFalse(ChatDoc.docOnly(mapOf("members" to listOf("a", "b"))))                // an older chat
        val mine = mapOf("fly" to fly, "rs" to true, "lastText" to "hi", "lastAt" to ts(2000), "updatedAt" to ts(2000))
        assertTrue(ChatDoc.docOnly(mine)); assertFalse(ChatDoc.oldMsg(mine)); assertEquals(2000L, ChatDoc.msgTime(mine))
        val flyLater = mine + ("updatedAt" to ts(3000)) + ("fly" to mapOf("st" to "ok", "u" to ts(3000)))   // a FLY write moved updatedAt
        assertFalse(ChatDoc.oldMsg(flyLater)); assertEquals(2000L, ChatDoc.msgTime(flyLater))
        val older = mine + ("updatedAt" to ts(4000))                                         // an older app version wrote a message
        assertTrue(ChatDoc.oldMsg(older)); assertFalse(ChatDoc.docOnly(older)); assertEquals(4000L, ChatDoc.msgTime(older))
        assertEquals(mapOf("lastAt" to ts(4000), "rs" to false), ChatDoc.keepMsgTime(older))
        assertTrue(ChatDoc.keepMsgTime(mine).isEmpty())
        val card = mapOf("name" to "Arta", "gender" to "f", "age" to 30L, "lat" to 42.66, "lng" to 21.17)
        assertTrue(ChatDoc.validCard(card)); assertFalse(ChatDoc.validCard(card - "lat")); assertFalse(ChatDoc.validCard(card + ("gender" to "x")))
        assertEquals(card, ChatDoc.cardIn(mapOf("fly" to mapOf("from" to "a", "to" to "b", "p" to card)), "a"))
        assertNull(ChatDoc.cardIn(mapOf("fly" to mapOf("from" to "a", "to" to "b", "p" to card)), "b"))
        assertEquals(18, Fly.rid().length)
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

class HawkerDump {
    @Test fun dumpHawker() {
        val out = java.io.File(System.getProperty("user.dir"), "build/scene"); out.mkdirs()
        val a = Hawker.build(); assertFalse(a.any { it.isNaN() })
        val bb = java.nio.ByteBuffer.allocate(a.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN); a.forEach { bb.putFloat(it) }
        java.io.File(out, "hawker.bin").writeBytes(bb.array())
        val u = Hawker.uniforms
        java.io.File(out, "hawker_u.json").writeText("{\"quad\":${u.quad.toList()},\"quadR\":${u.quadR.toList()},\"quadT\":${u.quadT.toList()},\"nQuad\":${u.nQuad}," +
            "\"seg\":${u.seg.toList()},\"segW\":${u.segW.toList()},\"segC\":${u.segC.toList()},\"nSeg\":${u.nSeg},\"seam\":${u.seam.toList()},\"post\":${u.post}," +
            "\"K\":${Hawker.K},\"X0\":${Hawker.X0},\"YC\":${Hawker.YC},\"verts\":${a.size / JetDesigns.STRIDE}}")
    }
}

/** Exports the jet for the web app: deduplicated, indexed mesh + material table + painted-detail uniforms (jet/flyntro-jet.bin / .json). */
class HawkerExport {
    @Test fun export() {
        val a = Hawker.build(); val S = JetDesigns.STRIDE; val n = a.size / S
        val mats = LinkedHashMap<String, Int>(); val matList = ArrayList<FloatArray>()
        val vIndex = HashMap<String, Int>()
        val pos = ArrayList<Float>(); val nor = ArrayList<Byte>(); val mid = ArrayList<Byte>(); val idx = ArrayList<Int>()
        fun r(x: Float, q: Float) = Math.round(x / q)
        for (k in 0 until n) {
            val b = k * S
            val decal = if (a[b + 14] >= 0f) 1f else 0f
            val mk = "${r(a[b + 6], 1e-5f)},${r(a[b + 7], 1e-5f)},${r(a[b + 8], 1e-5f)},${r(a[b + 9], 1e-5f)},${r(a[b + 10], 1e-5f)},${r(a[b + 11], 1e-5f)},${a[b + 12]},${a[b + 13]},$decal"
            val m = mats.getOrPut(mk) { matList.add(floatArrayOf(a[b + 6], a[b + 7], a[b + 8], a[b + 9], a[b + 10], a[b + 11], a[b + 12], a[b + 13], decal)); matList.size - 1 }
            val nx = Math.round(a[b + 3] * 127f).coerceIn(-127, 127); val ny = Math.round(a[b + 4] * 127f).coerceIn(-127, 127); val nz = Math.round(a[b + 5] * 127f).coerceIn(-127, 127)
            val vk = "${r(a[b], 1e-7f)},${r(a[b + 1], 1e-7f)},${r(a[b + 2], 1e-7f)},$nx,$ny,$nz,$m"
            val vi = vIndex.getOrPut(vk) {
                pos.add(a[b]); pos.add(a[b + 1]); pos.add(a[b + 2]); nor.add(nx.toByte()); nor.add(ny.toByte()); nor.add(nz.toByte()); mid.add(m.toByte()); vIndex.size
            }
            idx.add(vi)
        }
        val nv = pos.size / 3; val big = nv > 65535
        fun pad4(x: Int) = (x + 3) / 4 * 4
        val size = 12 + nv * 12 + pad4(nv * 3) + pad4(nv) + idx.size * (if (big) 4 else 2)
        val bb = java.nio.ByteBuffer.allocate(pad4(size)).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        bb.put("FJT1".toByteArray()); bb.putInt(nv); bb.putInt(idx.size)
        pos.forEach { bb.putFloat(it) }
        nor.forEach { bb.put(it) }; repeat(pad4(nv * 3) - nv * 3) { bb.put(0) }
        mid.forEach { bb.put(it) }; repeat(pad4(nv) - nv) { bb.put(0) }
        idx.forEach { if (big) bb.putInt(it) else bb.putShort(it.toShort()) }
        val out = java.io.File(System.getProperty("user.dir"), "build/scene"); out.mkdirs()
        java.io.File(out, "flyntro-jet.bin").writeBytes(bb.array().copyOf(bb.position()))
        val u = Hawker.uniforms
        val matsJson = matList.joinToString(",") { m -> "[${m.joinToString(",")}]" }
        java.io.File(out, "flyntro-jet.json").writeText("{\"v\":1,\"verts\":$nv,\"indices\":${idx.size},\"index32\":$big,\"mats\":[$matsJson]," +
            "\"quad\":${u.quad.toList()},\"quadR\":${u.quadR.toList()},\"quadT\":${u.quadT.toList()},\"nQuad\":${u.nQuad}," +
            "\"seg\":${u.seg.toList()},\"segW\":${u.segW.toList()},\"segC\":${u.segC.toList()},\"nSeg\":${u.nSeg},\"seam\":${u.seam.toList()},\"post\":${u.post}}")
        println("jet export: verts $nv, indices ${idx.size}, mats ${matList.size}, bytes ${bb.position()}")
        assertTrue(matList.size <= 24)
    }
}

class CameraDrag {
    private val ui = object : WorldUi {
        override fun status(icon: String, text: String) {}
        override fun country(icon: String, text: String) {}
        override fun toast(icon: String, text: String, ms: Long) {}
        override fun flightStarted(p: Person) {}
        override fun landed(p: Person) {}
        override fun visitedCountry(name: String) {}
    }
    @Test fun noDeadZone() {
        for (secs in doubleArrayOf(0.5, 4.0, 12.0, 17.0)) {
            val w = World(ui); w.aspect = 0.5; w.enter()
            val t = Person("x", "f", "Emma", 24, "Tokyo", "Japan", 35.68, 139.65, "#fff", "#000", ""); w.people.add(t); w.flyTo(t, "Kosovo")
            var time = 0.0; while (time < secs) { w.step(1 / 60.0); time += 1 / 60.0 }
            // swipe down as far as it goes, for a long time
            repeat(200) { w.viewDrag(0.0, -30.0); w.step(1 / 60.0) }
            val low = w.tPitch
            assertTrue("target stays inside the possible range ($low)", low > -1.25 + 1e-9 || w.camPos.length() >= 1.0012)
            assertTrue("camera above ground ${w.camPos.length()}", w.camPos.length() >= 1.0011)
            // the very next swipe up must move the camera at once (no dead zone)
            val before = w.camPos.length(); w.viewDrag(0.0, 20.0); repeat(30) { w.step(1 / 60.0) }
            assertTrue("camera rises right away: $before -> ${w.camPos.length()} (t=$secs)", w.camPos.length() > before + 1e-6 || w.uPitch > low + 0.05)
            // swipe up as far as it goes: never flips over the top
            repeat(200) { w.viewDrag(0.0, 30.0); w.step(1 / 60.0) }
            val high = w.tPitch
            assertTrue("top limit $high", high <= 1.45 + 1e-9)
            val d = w.camPos.clone().sub(w.jetPos); val elev = asinD(d.dot(w.p) / d.length())
            assertTrue("never past straight over the top: elevation $elev", elev < 1.5)
            repeat(30) { w.viewDrag(0.0, -20.0); w.step(1 / 60.0) }
            assertTrue("comes back down at once after the top: pitch ${w.tPitch} vs $high", w.tPitch < high - 0.1)
        }
    }
    private fun asinD(x: Double) = kotlin.math.asin(x.coerceIn(-1.0, 1.0))
}

class AutoZoom {
    private val ui = object : WorldUi {
        override fun status(icon: String, text: String) {}
        override fun country(icon: String, text: String) {}
        override fun toast(icon: String, text: String, ms: Long) {}
        override fun flightStarted(p: Person) {}
        override fun landed(p: Person) {}
        override fun visitedCountry(name: String) {}
    }
    private fun flight(lat: Double, lng: Double, country: String, label: String) {
        val w = World(ui); w.aspect = 420.0 / 892.0; w.enter()
        val t = Person("x", "f", "Emma", 24, "City", country, lat, lng, "#fff", "#000", ""); w.people.add(t); w.flyTo(t, "Kosovo")
        assertTrue("pinch zoom works while flying", w.viewOn())
        w.viewZoom(0.01); assertEquals("zoom limited close", 0.35, w.tZoom, 1e-9); w.viewZoom(1000.0); assertEquals("zoom limited far", 8.0, w.tZoom, 1e-9); w.resetView()
        var time = 0.0; var prev = w.zoomScale; var maxRate = 0.0; var minPx = 1e9; var maxPx = 0.0; var maxScale = 0.0
        val sb = StringBuilder("$label: ")
        var next = 0.0
        while (w.mode != "landed" && time < 600) {
            w.step(1 / 60.0); time += 1 / 60.0
            maxRate = maxOf(maxRate, kotlin.math.abs(w.zoomScale - prev) * 60); prev = w.zoomScale
            if (w.mode == "flying") {
                val span = 0.00504 * (w.jetMatrix.e[0].let { kotlin.math.sqrt(it * it + w.jetMatrix.e[1] * w.jetMatrix.e[1] + w.jetMatrix.e[2] * w.jetMatrix.e[2]) } / JetModel.JET_SCALE); val dist = w.camPos.distanceTo(w.jetPos)
                val px = span / dist * (892.0 / 2) / kotlin.math.tan(World.FOV * D / 2)
                minPx = minOf(minPx, px); maxPx = maxOf(maxPx, px); maxScale = maxOf(maxScale, w.zoomScale)
                if (time >= next) { sb.append(String.format("%.0fs:%.2f/%.0fpx ", time, w.zoomScale, px)); next += 3.0 }
            }
        }
        println(sb)
        println("$label: max zoom speed %.3f /s, jet width %.0f..%.0f px, max scale %.2f, %.0f s".format(maxRate, minPx, maxPx, maxScale, time))
        assertTrue("zoom never jumps: $maxRate", maxRate <= 0.31)
        assertTrue("jet stays big enough: $minPx px", minPx >= 24)
    }
    @Test fun longFlight() = flight(43.65, -79.38, "Canada", "Toronto")
    @Test fun mediumFlight() = flight(41.9, 12.5, "Italy", "Rome")
    @Test fun shortHop() = flight(42.21, 20.74, "Kosovo", "Prizren")
    @Test fun worldFlight() = flight(-33.87, 151.21, "Australia", "Sydney")
}

class Surprise {
    @Test fun noCityNameBeforeTouchdown() {
        val seen = ArrayList<String>()
        val ui = object : WorldUi {
            override fun status(icon: String, text: String) { seen.add(text) }
            override fun country(icon: String, text: String) {}
            override fun toast(icon: String, text: String, ms: Long) { seen.add(text) }
            override fun flightStarted(p: Person) {}
            override fun landed(p: Person) {}
            override fun visitedCountry(name: String) {}
        }
        val w = World(ui); w.aspect = 0.47; w.enter()
        val t = Person("x", "f", "Emma", 24, "Toronto", "Canada", 43.65, -79.38, "#fff", "#000", ""); w.people.add(t); w.flyTo(t, "Kosovo")
        assertTrue(w.hideDest)
        var time = 0.0; while (w.mode != "landed" && time < 600) { w.step(1 / 60.0); time += 1 / 60.0 }
        val before = seen.takeWhile { !it.startsWith("Landed") }
        assertTrue("no name / city in any status or toast before the landing: $before", before.none { it.contains("Toronto") || it.contains("Emma") })
    }
}
