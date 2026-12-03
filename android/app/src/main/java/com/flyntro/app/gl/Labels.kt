package com.flyntro.app.gl

import android.graphics.Paint
import com.flyntro.app.data.Countries
import com.flyntro.app.data.Geo
import com.flyntro.app.data.Person
import com.flyntro.app.ui.Fonts
import kotlin.math.*

/** One label to draw this frame (all sizes in dp). */
class LabelDraw(val text: String, val city: Boolean, val x: Float, val y: Float, val scale: Float, val alpha: Float)
/** the city name that fades in above the jet while it rolls out after touchdown */
class LandingDraw(val city: String, val country: String, val x: Float, val y: Float, val alpha: Float)
class LabelFrame(val labels: List<LabelDraw>, val landing: LandingDraw?)

/** Country and city names on the globe – the same rules as refreshLayer() / updateLabels() in the web app.
 *  Country names (owner's choice, idea 2): one calm size for all, shown only where the name fits inside its country
 *  (more appear as you zoom in), bigger countries first, never on top of each other, never under the chips at the top,
 *  the dock at the bottom or the screen edge. City names keep out of their way. */
class Labels {
    class Item(val name: String, val lab: V3, val pri: Double, val tier: Int, val bw: Double = 0.0) {
        var active = false; var op = 0.0; var w = 0.0; var h = 0.0; var measured = false
    }
    private class Layer(val city: Boolean, val max: Int, val items: MutableList<Item>) { var active = ArrayList<Item>(); var t = Math.random() * 0.2 }

    companion object {
        const val COUNTRY_SIZE = 10f
        const val COUNTRY_TRACKING = 1.8f / 10f   // 1.8 px letter spacing, in em
        const val COUNTRY_ALPHA = 0.82f
        const val CITY_SIZE = 11f
        const val CITY_TRACKING = 0.2f / 11f
    }
    private val countryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = COUNTRY_SIZE; letterSpacing = COUNTRY_TRACKING }
    private val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = CITY_SIZE; letterSpacing = CITY_TRACKING }
    private var layers: List<Layer> = emptyList()
    private var fontsReady = false

    private fun ensure() {
        if (!fontsReady) { countryPaint.typeface = Fonts.typeface(Fonts.DMSANS, 600); cityPaint.typeface = Fonts.typeface(Fonts.DMSANS, 600); fontsReady = true }
        if (layers.isEmpty() && Countries.list.isNotEmpty()) {
            layers = listOf(
                Layer(false, 60, Countries.list.map { Item(it.name, it.lab, it.area, 0, it.bw) }.toMutableList()),
                Layer(true, 30, Geo.cities.map { Item(it.name, it.lab, (10 - it.tier).toDouble(), it.tier) }.toMutableList()))
        }
    }

    private fun measure(L: Layer, c: Item) {
        if (c.measured) return; c.measured = true
        if (!L.city) { c.w = countryPaint.measureText(c.name.uppercase()).toDouble(); c.h = countryPaint.fontSpacing.toDouble() }
        else { c.w = 10 + cityPaint.measureText(c.name).toDouble(); c.h = cityPaint.fontSpacing.toDouble() }
    }

    private val proj = V3()
    private var topDp = 0.0

    /** W, H: screen size in dp; top: status bar / cutout inset; bottom: space taken at the bottom (the dock when it is shown) */
    fun update(w: World, dt: Double, W: Double, H: Double, top: Double = 0.0, bottom: Double = 24.0): LabelFrame {
        topDp = top
        ensure()
        val out = ArrayList<LabelDraw>()
        val camAlt = max(0.0005, w.camPos.length() - 1)
        val focus = if (w.explore) w.camPos.clone().normalize() else w.p
        val camDir = w.camPos.clone().normalize(); val horizon = 1 / (1 + camAlt)
        val placed = ArrayList<DoubleArray>(); val PAD = 4.0
        val landing = landing(w, dt, W, H)
        landing?.let { l ->   // the landing name (city + country) keeps its place: other names that touch it fade away
            val bw = max(l.city.length * 22.0, l.country.length * 8.5) + 58; val bh = 76.0
            placed.add(doubleArrayOf(l.x - bw / 2, l.y - bh / 2, l.x + bw / 2, l.y + bh / 2))
        }
        val ls = clamp(1.25 - camAlt * 0.3, 0.6, 1.0)   // city names: smaller when zoomed out
        val pxPerRad = (H / 2) / tan(World.FOV * D / 2)
        fun uiFree(x: Double, y: Double, bw: Double) = y > 165 + top && y < H - bottom && x - bw / 2 > 4 && x + bw / 2 < W - 4
        syncDest(w)
        for (L in layers) {
            if (w.mode == "intro") { L.active.forEach { it.active = false }; L.active = ArrayList(); continue }
            L.t -= dt
            if (L.t <= 0) { L.t = 0.25; refresh(L, w, camAlt, focus, camDir, horizon, W, H) }
            for (c in L.active) {
                w.viewProj.project(c.lab, proj)
                val x = (proj.x + 1) / 2 * W; var y = (1 - proj.y) / 2 * H
                if (L.city && w.mode == "landed" && w.target != null && c.name == w.target!!.city) y -= 20.0   // the parked jet stands on the city: its name sits just above it
                var want = clamp((c.lab.dot(camDir) - horizon) / (0.03 + 0.22 * (1 - horizon)), 0.0, 1.0)   // fade near the horizon
                val sc = if (L.city) ls else 1.0; val bw = c.w * sc; val bh = c.h * sc
                if (proj.z > 1 || !uiFree(x, y, bw)) want = 0.0
                if (L.city && w.target != null && c.name == w.target!!.city && (w.hideDest || (c === destExtra && w.mode != "landed"))) want = 0.0   // the destination stays off the map until the chat was closed
                if (!L.city && c.bw * pxPerRad / w.camPos.distanceTo(c.lab) < c.w * 0.85) want = 0.0   // the name must fit inside its country
                val box = doubleArrayOf(x - bw / 2 - PAD, y - bh / 2 - PAD / 2, x + bw / 2 + PAD, y + bh / 2 + PAD / 2)
                if (want > 0.05 && placed.any { box[0] < it[2] && box[2] > it[0] && box[1] < it[3] && box[3] > it[1] }) want = 0.0   // a bigger country took the spot
                if (want > 0.05) placed.add(box)
                c.op += (want - c.op) * min(1.0, dt * 9)
                if (c.op >= 0.02) out.add(LabelDraw(c.name, L.city, x.toFloat(), y.toFloat(), sc.toFloat(), (c.op * (if (L.city) 1f else COUNTRY_ALPHA)).toFloat()))
            }
        }
        return LabelFrame(out, landing)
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

    private var destExtra: Item? = null; private var destFor: Person? = null
    /** a city that is not in our list (a small town) gets a temporary entry, so its name shows where the jet is parked after the chat */
    private fun syncDest(w: World) {
        val t = w.target
        if (t === destFor) return
        destFor = t
        val city = layers.firstOrNull { it.city } ?: return
        destExtra?.let { e -> city.items.remove(e); if (e.active) { e.active = false; city.active.remove(e) } }
        destExtra = null
        if (t != null && t.city.isNotEmpty() && city.items.none { it.name == t.city }) {
            destExtra = Item(t.city, ll2v(t.lat, t.lng, 1.0012), 9.0, 1).also { city.items.add(it) }
        }
    }

    private var landA = 0.0
    private fun landing(w: World, dt: Double, W: Double, H: Double): LandingDraw? {
        val t = w.target
        val on = t != null && w.mode == "flying" && w.phase == "roll"
        landA += ((if (on) 1.0 else 0.0) - landA) * min(1.0, dt * 6)
        if (landA < 0.02 || t == null) return null
        w.viewProj.project(w.jetPos, proj)
        if (proj.z > 1) return null
        val sy = max(190.0 + topDp, (1 - proj.y) / 2 * H - 64)
        return LandingDraw(t.city, t.country, ((proj.x + 1) / 2 * W).toFloat(), sy.toFloat(), landA.toFloat())
    }
}
