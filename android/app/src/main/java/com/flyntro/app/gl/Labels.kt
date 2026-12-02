package com.flyntro.app.gl

import android.graphics.Paint
import com.flyntro.app.data.Countries
import com.flyntro.app.data.Geo
import com.flyntro.app.data.Person
import com.flyntro.app.ui.Fonts
import kotlin.math.*

/** One label to draw this frame (all sizes in dp). */
class LabelDraw(val text: String, val city: Boolean, val x: Float, val y: Float, val scale: Float, val alpha: Float)
class TargetDraw(val p: Person, val x: Float, val y: Float)
class LabelFrame(val labels: List<LabelDraw>, val target: TargetDraw?)

/** Country and city names on the globe – port of refreshLayer() / updateLabels():
 *  country names are fitted inside their country and fixed to its middle, city names keep out of their way. */
class Labels {
    class Item(val name: String, val lab: V3, val pri: Double, val tier: Int, val bw: Double = 0.0, val bh: Double = 0.0) {
        var active = false; var op = 0.0; var sc = Double.NaN; var two = false
        var w = 0.0; var h = 0.0; var w2 = 0.0; var h2 = 0.0; var t2: String? = null; var measured = false
    }
    private class Layer(val city: Boolean, val max: Int, val items: List<Item>) { var active = ArrayList<Item>(); var t = Math.random() * 0.2 }

    private val countryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; letterSpacing = 1f / 10.5f }
    private val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; letterSpacing = 0.2f / 11f }
    private var layers: List<Layer> = emptyList()
    private var fontsReady = false

    private fun ensure() {
        if (!fontsReady) { countryPaint.typeface = Fonts.typeface(Fonts.GROTESK, 700); cityPaint.typeface = Fonts.typeface(Fonts.DMSANS, 600); fontsReady = true }
        if (layers.isEmpty() && Countries.list.isNotEmpty()) {
            layers = listOf(
                Layer(false, 140, Countries.list.map { Item(it.name, it.lab, it.area, 0, it.bw, it.bh) }),
                Layer(true, 30, Geo.cities.map { Item(it.name, it.lab, (10 - it.tier).toDouble(), it.tier) }))
        }
    }

    private fun measure(L: Layer, c: Item) {
        if (c.measured) return; c.measured = true
        if (!L.city) {
            val up = c.name.uppercase()
            val lh = countryPaint.fontSpacing.toDouble()
            c.w = countryPaint.measureText(up).toDouble(); c.h = lh
            val sp = c.name.indexOf(' ')
            if (sp > 0) {
                val mid = c.name.length / 2.0; var cut = sp
                for (i in c.name.indices) if (c.name[i] == ' ' && abs(i - mid) < abs(cut - mid)) cut = i
                c.t2 = c.name.substring(0, cut) + "\n" + c.name.substring(cut + 1)
                val l1 = c.name.substring(0, cut).uppercase(); val l2 = c.name.substring(cut + 1).uppercase()
                c.w2 = max(countryPaint.measureText(l1), countryPaint.measureText(l2)).toDouble(); c.h2 = lh * 2
            }
        } else { c.w = 10 + cityPaint.measureText(c.name).toDouble(); c.h = cityPaint.fontSpacing.toDouble() }
    }

    private val proj = V3()
    private var topDp = 0.0

    fun update(w: World, dt: Double, W: Double, H: Double, top: Double = 0.0): LabelFrame {
        topDp = top
        ensure()
        val out = ArrayList<LabelDraw>()
        val camAlt = max(0.0005, w.camPos.length() - 1)
        val focus = if (w.explore) w.camPos.clone().normalize() else w.p
        val camDir = w.camPos.clone().normalize(); val horizon = 1 / (1 + camAlt)
        val placed = ArrayList<DoubleArray>(); val PAD = 4.0
        val ls = clamp(1.25 - camAlt * 0.3, 0.6, 1.0)
        for (L in layers) {
            if (w.mode == "intro") { L.active.forEach { it.active = false }; L.active = ArrayList(); continue }
            L.t -= dt
            if (L.t <= 0) { L.t = 0.25; refresh(L, w, camAlt, focus, camDir, horizon, W, H) }
            for (c in L.active) {
                w.viewProj.project(c.lab, proj)
                val x = (proj.x + 1) / 2 * W; val y = (1 - proj.y) / 2 * H
                val facing = (c.lab.dot(camDir) - horizon) / (0.03 + 0.22 * (1 - horizon))
                var want = clamp(facing, 0.0, 1.0)
                if (proj.z > 1 || x < -60 || x > W + 60 || y < 150 + topDp || y > H + 20) want = 0.0
                var sc = ls
                if (!L.city) {
                    val dist = w.camPos.distanceTo(c.lab); val pxRad = (H / 2) / tan(World.FOV * D / 2) / dist
                    val ndv = clamp(c.lab.clone().normalize().dot(w.camPos.clone().sub(c.lab).normalize()), 0.2, 1.0); val fore = 0.35 + 0.65 * ndv
                    val aw = c.bw * pxRad * fore; val ah = c.bh * pxRad * fore
                    val s1 = min(aw / c.w, ah / c.h); val s2 = if (c.t2 != null) min(aw / c.w2, ah / c.h2) else 0.0
                    val two = c.t2 != null && (if (c.two) s2 > s1 * 0.95 else s2 > s1 * 1.15)
                    c.two = two
                    var target = clamp(if (two) s2 else s1, 0.0, 1.25)
                    val cw = if (two) c.w2 else c.w; val ch = if (two) c.h2 else c.h
                    var k = 0
                    while (k < 7 && want > 0.05) {
                        val hw = cw * target / 2 + 1; val hh = ch * target / 2 + 1
                        if (placed.none { x - hw < it[2] && x + hw > it[0] && y - hh < it[3] && y + hh > it[1] }) break
                        target *= 0.88; k++
                    }
                    c.sc = if (c.sc.isNaN()) target else c.sc + (target - c.sc) * min(1.0, dt * 8)
                    sc = c.sc; if (sc * 10.5 < 3.8) want = 0.0
                }
                if (want > 0.05 && !L.city) { val bw = (if (c.two) c.w2 else c.w) * sc; val bh = (if (c.two) c.h2 else c.h) * sc; placed.add(doubleArrayOf(x - bw / 2, y - bh / 2, x + bw / 2, y + bh / 2)) }
                else if (want > 0.05) {
                    val bw = c.w * ls; val bh = c.h * ls; val box = doubleArrayOf(x - bw / 2 - PAD, y - bh / 2 - PAD / 2, x + bw / 2 + PAD, y + bh / 2 + PAD / 2)
                    if (placed.any { box[0] < it[2] && box[2] > it[0] && box[1] < it[3] && box[3] > it[1] }) want = 0.0 else placed.add(box)
                }
                c.op += (want - c.op) * min(1.0, dt * 9)
                if (c.op >= 0.02) out.add(LabelDraw(if (!L.city && c.two) c.t2!! else c.name, L.city, x.toFloat(), y.toFloat(), sc.toFloat(), c.op.toFloat()))
            }
        }
        return LabelFrame(out, target(w, W, H))
    }

    private fun refresh(L: Layer, w: World, camAlt: Double, focus: V3, camDir: V3, horizon: Double, W: Double, H: Double) {
        val list = ArrayList<Item>()
        for (c in L.items) {
            if (L.city && !(if (c.tier == 1) camAlt < 0.5 else if (c.tier == 2) camAlt < 0.18 else camAlt < 0.07)) continue
            if (c.lab.dot(camDir) <= horizon) continue
            w.viewProj.project(c.lab, proj)
            val x = (proj.x + 1) / 2 * W; val y = (1 - proj.y) / 2 * H
            if (proj.z > 1 || x < -40 || x > W + 40 || y < 140 + topDp || y > H + 20) continue
            list.add(c)
        }
        list.sortWith { a, b -> val d = b.pri.compareTo(a.pri); if (d != 0) d else angDist(focus, a.lab).compareTo(angDist(focus, b.lab)) }
        val next = list.take(L.max)
        val nextSet = HashSet(next)
        for (c in L.active) if (c !in nextSet) c.active = false
        for (c in next) if (!c.active) { c.active = true; c.op = 0.0; measure(L, c) }
        L.active = ArrayList(next.sortedWith { a, b -> val d = b.pri.compareTo(a.pri); if (d != 0) d else a.name.compareTo(b.name) })
    }

    private fun target(w: World, W: Double, H: Double): TargetDraw? {
        val t = w.target ?: return null
        if (w.mode != "flying") return null
        if (w.camPos.clone().sub(t.v).dot(t.v) < 0) return null
        w.viewProj.project(t.v.clone().mul(1.004), proj)
        if (proj.z > 1 || abs(proj.x) > 1.05 || abs(proj.y) > 1.05) return null
        val sy = (1 - proj.y) / 2 * H
        if (sy < 170 + topDp) return null
        return TargetDraw(t, ((proj.x + 1) / 2 * W).toFloat(), sy.toFloat())
    }
}
