package com.flyntro.app

import com.flyntro.app.data.Person
import com.flyntro.app.gl.*
import org.junit.Test

/** where is the jet on the screen right after landing (scratch check) */
class AfterLanding {
    private val ui = object : WorldUi {
        override fun status(icon: String, text: String) {}
        override fun country(icon: String, text: String) {}
        override fun toast(icon: String, text: String, ms: Long) {}
        override fun flightStarted(p: Person) {}
        override fun landed(p: Person) {}
        override fun visitedCountry(name: String) {}
    }
    private fun scr(w: World): String { val q = V3(); w.viewProj.project(w.jetPos, q); val x = ((q.x + 1) * 50).toInt(); val y = ((1 - q.y) * 50).toInt(); return "jet at x=$x% y=$y% of the screen; cam dist ${"%.4f".format(w.camPos.distanceTo(w.jetPos))}; zoom ${"%.2f".format(w.zoomScale)}" }
    @Test fun trace() {
        val w = World(ui); w.aspect = 420.0 / 892.0; w.enter()
        val t = Person("x", "f", "Emma", 24, "Mexico City", "Mexico", 19.43, -99.13, "#fff", "#000", ""); w.people.add(t); w.flyTo(t, "Kosovo")
        var time = 0.0; while (w.mode != "landed" && time < 900) { w.step(1 / 60.0); time += 1 / 60.0 }
        println("LANDED after ${time.toInt()} s: ${scr(w)}")
        for (i in 1..360) { w.step(1 / 60.0); if (i % 30 == 0) println("  +${i / 60.0} s: ${scr(w)}") }
    }
}

class AfterLandingTouch {
    private val ui = object : WorldUi {
        override fun status(icon: String, text: String) {}
        override fun country(icon: String, text: String) {}
        override fun toast(icon: String, text: String, ms: Long) {}
        override fun flightStarted(p: Person) {}
        override fun landed(p: Person) {}
        override fun visitedCountry(name: String) {}
    }
    @Test fun touchKeepsTheJetInView() {
        val w = World(ui); w.aspect = 420.0 / 892.0; w.enter()
        val t = Person("x", "f", "Emma", 24, "Mexico City", "Mexico", 19.43, -99.13, "#fff", "#000", ""); w.people.add(t); w.flyTo(t, "Kosovo")
        var time = 0.0; while (w.mode != "landed" && time < 900) { w.step(1 / 60.0); time += 1 / 60.0 }
        repeat(180) { w.step(1 / 60.0) }
        w.startExplore(); repeat(60) { w.step(1 / 60.0) }
        val q = V3(); w.viewProj.project(w.jetPos, q)
        val x = (q.x + 1) * 50; val y = (1 - q.y) * 50
        println("AFTER TOUCH: jet at x=${x.toInt()}% y=${y.toInt()}%")
        org.junit.Assert.assertTrue("jet stays near the middle of the screen after a touch: $x,$y", x in 30.0..70.0 && y in 30.0..70.0)
    }
}
