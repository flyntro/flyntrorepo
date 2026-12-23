package com.flyntro.app.gl

import com.flyntro.app.T

import com.flyntro.app.data.Countries
import com.flyntro.app.data.Geo
import com.flyntro.app.data.Person
import kotlin.math.*

/** What the 3D world tells the screen around it. Called on the GL thread. */
interface WorldUi {
    fun status(icon: String, text: String)
    fun country(icon: String, text: String)
    fun toast(icon: String, text: String, ms: Long = 2400)
    fun flightStarted(p: Person)
    fun landed(p: Person)
    fun visitedCountry(name: String)
    /** false = the screen has no status line: the texts are not even made (they were built for every frame of a flight) */
    val wantsStatus: Boolean get() = true
}

/** Flight, camera and globe state: a direct port of the web app's S / step() / updateFlight(). All access under synchronized(world). */
class World(val ui: WorldUi) {
    companion object {
        /** pinch zoom range while flying: 0.35x (close) to 8x (the whole globe) the automatic distance */
        const val ZOOM_MAX = 8.0
        val GEAR_H = 0.09 * JetModel.JET_SCALE + 0.0003
        const val RW_LEN = 0.07
        const val TRAIL = 110
        const val TRAIL_STEP = 0.0045
        const val FOV = 55.0
    }

    // ---- people (markers) ----
    val people = ArrayList<Person>()
    var pref = "all"
    var blocked: Set<String> = emptySet()
    var km = false; var cities = true   // Settings: distance in km, city names on the map
    var signedInWithProfile = false

    // ---- flight state S ----
    var explore = false
    private var rig = false; private val rigPos = V3(); private val rigLook = V3(); private val rigUp = V3(); private var rigD0 = 1.07
    val p = ll2v(42.6629, 21.1655)
    val f = V3()
    var alt = GEAR_H
    var mode = "intro"       // intro | idle | searching | flying | landed
    var target: Person? = null
    var last: Person? = null
    var A = V3(); var axis = V3(0.0, 1.0, 0.0); var total = 0.0; var s = 0.0; var v = 0.0; var vc = 0.0; var hMax = 0.0
    var sTD = 0.0; var climbD = 0.0; var descD = 0.0; var rollV = 0.0; var dec = 0.0; var phase = ""; var country: String? = "Kosovo"; var cTimer = 0.0
    /** the city you fly to stays off the map until the chat has opened and been closed (owner) */
    @Volatile var hideDest = false
    var roll0 = 0.0245; var loop = false; var f0 = V3(); var searchT = 0.0
    var pitch = 0.0
    private var spin = 0.0
    private var camBlend = 0.0
    private var autoScale = 0.75

    // ---- camera ----
    val camPos = V3(0.0, 0.0, 4.0); val camUp = V3(0.0, 1.0, 0.0); val camLook = V3()
    var aspect = 1.0
    val view = M4(); var proj = M4(); val viewProj = M4()
    var nearPlane = 0.001; var farPlane = 10.0

    // explore orbit
    var oLat = 30.0; var oLng = 20.0; var oDist = 2.6; var tLat = 30.0; var tLng = 20.0; var tDist = 2.6
    // user view around the jet
    var uYaw = 0.0; var uPitch = 0.0; var uZoom = 1.0; var tYaw = 0.0; var tPitch = 0.0; var tZoom = 1.0

    // ---- contrail ----
    val trailPts = ArrayList<V3>()
    private var trailShed = 0.0; private var trailN0 = 0
    /** current ribbon points (head included) for the renderer */
    val trailDraw = ArrayList<V3>()

    // ---- jet transform ----
    val jetMatrix = M4()
    val jetPos = V3()

    init {
        f.copy(ll2v(42.6629, 21.6655)).sub(p).normalize()
    }

    /** no dots or rings for people on the globe (owner, 2026-12-03): nobody sees where others are; you only meet them through FLY and the chat */
    @Suppress("UNUSED_PARAMETER") fun visibleNow(x: Person) = false
    fun highlight() { for (x in people) { x.markerVisible = visibleNow(x); x.highlighted = x === target } }

    fun pathPos(sv: Double): V3 = A.clone().applyAxisAngle(axis, sv).normalize()
    private fun prof(x0: Double): Double { val x = clamp(x0, 0.0, 1.0); return 0.5 - 0.5 * cos(PI * x) }
    fun altAt(sv: Double): Double {
        if (sv <= roll0 || sv >= sTD) return 0.0
        return hMax * min(prof((sv - roll0) / climbD), prof((sTD - sv) / descD))
    }

    /** while the jet flies the person can only zoom (pinch), never rotate; the rest is automatic (owner, 2026-12-03) */
    fun viewOn() = mode == "flying" || mode == "searching"
    /** current automatic zoom (camera distance factor), for tests */
    val zoomScale get() = autoScale

    // ---------- explore ----------
    fun startExplore() {
        if (explore) return
        val ll = v2ll(camPos); val d = camPos.length()
        oLat = clamp(ll.lat, -85.0, 85.0); tLat = oLat; oLng = ll.lng; tLng = oLng
        if (mode == "landed") {   // parked after a flight: the view starts exactly as it is (the chase camera) and the drag moves it from there: no jump
            rig = true; rigPos.copy(camPos); rigLook.copy(camLook); rigUp.copy(camUp); rigD0 = max(d, 1.002); oDist = rigD0; tDist = rigD0
        } else { rig = false; oDist = clamp(d, 1.04, 4.0); tDist = oDist }
        explore = true
    }

    /** put the jet, the camera and the globe on the person's own place */
    fun placeAt(lat: Double, lng: Double) {
        if (last != null || !(mode == "intro" || mode == "idle")) return
        p.copy(ll2v(lat, lng)); f.copy(ll2v(lat, lng + 0.5)).sub(p).normalize(); f.addScaled(p, -f.dot(p)).normalize()
        if (mode == "intro") camPos.copy(ll2v(lat - 6, lng, 2.6))
        if (explore) { tLat = clamp(lat - 6, -85.0, 85.0); tLng = lng }
    }

    fun enter() { mode = "idle"; startExplore() }

    // ---------- flight ----------
    fun flyTo(t: Person, here: String) {
        if (explore) { explore = false; camBlend = 0.0 }
        target = t; hideDest = true
        A = p.clone()
        axis = A.clone().cross(t.v); if (axis.lengthSq() < 1e-12) axis = V3(0.0, 1.0, 0.0).cross(A); axis.normalize()
        val dist = angDist(A, t.v)
        loop = dist < 0.12 || (t.country.isNotEmpty() && t.country == here && dist < 0.35)
        if (loop) axis.negate()
        f0 = axis.clone().cross(A).normalize()
        total = if (loop) 2 * PI - dist else max(dist, RW_LEN * 1.6)
        val cruise = total - RW_LEN
        sTD = total - RW_LEN * 0.62
        hMax = 0.010 + min(1.0, cruise / 0.6) * 0.075
        climbD = clamp(cruise * 0.4, 0.03, 0.55)
        descD = clamp(cruise * 0.5, 0.04, 0.7)
        vc = if (loop) 0.34 else clamp(total / 6, 0.025, 0.15)
        roll0 = RW_LEN * 0.35
        s = 0.0; v = 0.0; phase = "taxi"; searchT = 1.4
        trailPts.clear()
        mode = "searching"
        highlight()
    }

    /** the country name (canonical) where the jet is now */
    fun hereCountry(): String { val ll = v2ll(p); return Geo.canon(Countries.countryAt(ll.lat, ll.lng) ?: country ?: "") }

    private fun startFlight() {
        val t = target ?: return; highlight()
        mode = "flying"; ui.status("takeoff", "Rolling for takeoff…")
        ui.flightStarted(t)
    }

    private fun mi(d: Double) = com.flyntro.app.I18n.num((if (km) d else d * 0.621371).roundToLong()) + if (km) " km" else " mi"

    private fun updateFlight(dt: Double) {
        val prevAlt = alt
        val toTD = sTD - s
        val t = target ?: return
        if (phase == "taxi" || phase == "air") {
            val accel = vc * (0.18 + 0.82 * smooth(s / (roll0 + climbD * 0.6)))
            val appr = vc * (0.32 + 0.68 * smooth(toTD / descD))
            val want = min(accel, appr)
            v += (want - v) * min(1.0, dt * 2.2)
            v = max(v, 0.006)
            s += v * dt
            if (phase == "taxi" && s > roll0) { phase = "air"; ui.status("takeoff", "Taking off…") }
            if (s >= sTD) { s = sTD; phase = "roll"; rollV = v; dec = v * v / (2 * (total - sTD)); ui.status("land", "Touchdown · Braking") }
        } else if (phase == "roll") {
            rollV = max(0.0, rollV - dec * dt); v = rollV; s = min(total, s + v * dt)
            if (rollV < 0.0015 || s >= total - 1e-5) { land(); return }
        }
        p.copy(pathPos(s)); f.crossVectors(axis, p).normalize()
        alt = GEAR_H + altAt(s)
        val slope = (alt - prevAlt) / max(v * dt, 1e-6)
        var wantPitch = clamp(slope * 2.2, -0.12, 0.28)
        if (phase == "air" && toTD < descD * 0.06) wantPitch = 0.12
        if (phase == "roll") wantPitch = 0.0
        pitch += (wantPitch - pitch) * min(1.0, dt * 3)
        if (phase == "air" && ui.wantsStatus) {
            val km = max(0.0, total - s) * R_KM
            if (toTD < descD) ui.status("land", "Descending to land · ${mi(km)} to go")
            else if (s < climbD) ui.status("takeoff", "Climbing · ${mi(km)} to go")
            else ui.status("plane", "Flying · ${mi(km)} to go")
        }
    }

    private fun land() {
        mode = "landed"; phase = ""; v = 0.0; val t = target ?: return; last = t
        country = t.country
        ui.country("pin", t.city + if (t.country.isNotEmpty()) ", " + com.flyntro.app.I18n.cName(t.country) else "")
        ui.status("clock", "")   // no "Landed" chip: the chip shows the local time of the city once the app knows it
        ui.landed(t)
    }

    // ---------- contrail ----------
    private fun updateTrail(dt: Double, headPos: V3, ph: String) {
        val head = headPos.clone().addScaled(f, -0.004)   // (a slow phone can stop the jet before the line is gone: the rest stays at its tail while it disappears, no gap)
        val attached = ph == "air" || ph == "roll" || (trailPts.isNotEmpty() && trailPts.last().distanceTo(head) < 0.05)
        if (ph == "air") {
            trailShed = 0.0; trailN0 = trailPts.size
            if (trailPts.isEmpty() || trailPts.last().distanceTo(head) > TRAIL_STEP) { trailPts.add(head); if (trailPts.size > TRAIL) trailPts.removeAt(0); trailN0 = trailPts.size }
        } else if (ph == "roll") {
            val frac = clamp((total - s) / max(1e-6, total - sTD), 0.0, 1.0); val keep = floor(trailN0 * frac).toInt()
            while (trailPts.size > keep) trailPts.removeAt(0)
        } else if (trailPts.isNotEmpty()) {
            trailShed += dt * 60; while (trailShed >= 1 && trailPts.isNotEmpty()) { trailPts.removeAt(0); trailShed-- }
        }
        trailDraw.clear(); trailDraw.addAll(trailPts); if (attached && trailPts.isNotEmpty()) trailDraw.add(head)
    }

    // ---------- user view around the jet ----------
    private fun applyUserView(wp: V3, wl: V3, dt: Double) {
        val k = min(1.0, dt * 10)
        uYaw += (tYaw - uYaw) * k; uPitch += (tPitch - uPitch) * k; uZoom += (tZoom - uZoom) * k
        if (abs(uYaw) + abs(uPitch) < 1e-4 && abs(uZoom - 1) < 1e-4) return
        val d = wp.clone().sub(wl); val len = d.length() * uZoom
        d.applyAxisAngle(p, uYaw)
        // the camera moves on a ball around the jet; the up/down range is limited to what is possible (above the ground, below straight over the top)
        // and the target is pulled back into that range, so there is no "dead" part of the swipe where nothing moves
        val h = d.clone().addScaled(p, -d.dot(p)); val hl = h.length()
        if (hl < 1e-9) { wp.copy(wl).add(d.setLength(len)); return }
        h.mul(1 / hl)
        val e0 = asin(clamp(d.dot(p) / d.length(), -1.0, 1.0))
        fun at(pt: Double) = wl.clone().addScaled(h, len * cos(e0 + pt)).addScaled(p, len * sin(e0 + pt))
        val pMax = max(0.0, 1.42 - e0)
        var pMin = -1.25
        if (at(pMin).length() < 1.0018) { var lo = -1.25; var hi = 0.0; repeat(22) { val m = (lo + hi) / 2; if (at(m).length() < 1.0018) lo = m else hi = m }; pMin = hi }
        tPitch = clamp(tPitch, pMin, pMax); uPitch = clamp(uPitch, pMin, pMax)
        wp.copy(at(uPitch))
    }

    // ---------- one frame ----------
    fun step(dt: Double) {
        if (mode == "flying") updateFlight(dt)
        else if (mode == "searching") {
            val ang = atan2(f.clone().cross(f0).dot(p), f.dot(f0))
            f.applyAxisAngle(p, sign(ang) * min(abs(ang), dt * 1.6))
            f.addScaled(p, -f.dot(p)).normalize()
            searchT -= dt; if (searchT <= 0 && abs(ang) < 0.02) startFlight()
        }
        // jet transform
        val pos = p.clone().mul(1 + alt); jetPos.copy(pos)
        val right = p.clone().cross(f)
        // a little bigger while far away, so the jet stays easy to see
        val js = JetModel.JET_SCALE * (1 + clamp((autoScale - 0.75) / 1.65, 0.0, 1.0))
        jetMatrix.copy(M4.basis(right, p, f, pos).mul(M4.rotX(-pitch)).mul(M4.scale(js, js, js)))

        updateTrail(dt, pos, if (mode == "flying") phase else "")

        // camera
        if (explore) {
            val k = min(1.0, dt * 10)
            oLat += (tLat - oLat) * k; oLng += (tLng - oLng) * k; oDist += (tDist - oDist) * k
            if (rig) {   // the whole view (camera, target, up) is turned around the globe's centre like the camera moved over the map; the pinch scales its distance from the jet
                val a0 = rigPos.clone().normalize(); val a = ll2v(oLat, oLng, 1.0).normalize()
                val ax = a0.clone().cross(a); val s = ax.length(); val ang = atan2(s, a0.dot(a))
                val pos = rigPos.clone(); val look = rigLook.clone(); val up = rigUp.clone()
                if (s > 1e-9) { ax.mul(1 / s); pos.applyAxisAngle(ax, ang); look.applyAxisAngle(ax, ang); up.applyAxisAngle(ax, ang) }
                val ratio = max(oDist - 1, 1e-4) / max(rigD0 - 1, 1e-4)
                camPos.copy(pos.sub(look).mul(ratio).add(look)); camLook.copy(look); camUp.copy(up).normalize()
            } else {
                camPos.copy(ll2v(oLat, oLng, oDist)); camLook.set(0.0, 0.0, 0.0)
                camUp.lerp(V3(0.0, 1.0, 0.0), min(1.0, dt * 5)).normalize()
            }
        } else if (mode == "intro") {
            spin += dt * 0.08; val ll = v2ll(p)
            sphereLerp(camPos, ll2v(ll.lat - 6, ll.lng + sin(spin) * 6, 2.6), min(1.0, dt * 1.5)); camUp.set(0.0, 1.0, 0.0); camLook.set(0.0, 0.0, 0.0)
        } else {
            val north = V3(0.0, 1.0, 0.0).addScaled(p, -p.y)
            if (north.lengthSq() < 1e-6) north.copy(f); north.normalize()
            val nw = 1.0
            var fr = f.clone().mul(1 - nw).addScaled(north, nw)
            if (fr.lengthSq() < 0.01) fr = north.clone()
            fr.addScaled(p, -fr.dot(p)).normalize()
            val rgt = fr.clone().cross(p)
            val lift = if (mode == "flying" && hMax > 0) clamp((alt - GEAR_H) / hMax, 0.0, 1.0) else 0.0
            // automatic zoom: close on the ground, gradually farther as the jet climbs (long flights go farther than short hops), back in for the
            // descent and the landing roll. The jet always stays big enough to see (about 40 px wide at the farthest); the zoom never jumps.
            val farZoom = 1.3 + 1.1 * min(1.0, total / 0.5); val wantScale = 0.75 + (farZoom - 0.75) * smooth(min(1.0, lift * 1.2))   // far enough to see the whole country below
            autoScale += clamp((wantScale - autoScale) * (1 - exp(-dt * 1.8)), -0.3 * dt, 0.3 * dt)
            val wp = pos.clone().addScaled(rgt, 0.02 * autoScale).addScaled(p, 0.07 * autoScale).addScaled(fr, -0.08 * autoScale)
            if (wp.length() < 1.0015) wp.setLength(1.0015)
            val wl = pos.clone()
            var wu: V3
            run {
                val vd = wl.clone().sub(wp).normalize(); val tt = smooth(clamp((abs(vd.y) - 0.85) / 0.12, 0.0, 1.0))
                wu = V3(0.0, 1.0, 0.0).mul(1 - tt).addScaled(fr, tt).normalize()
            }
            if (viewOn()) applyUserView(wp, wl, dt)
            camBlend = min(1.0, camBlend + dt * 0.8)
            val b = if (camBlend >= 1) 1.0 else min(1.0, dt * 2.5)
            sphereLerp(camPos, wp, b); camLook.lerp(wl, b); camUp.lerp(wu, b).normalize()
        }
        if (camPos.length() < 1.0012) camPos.setLength(1.0012)

        // country under the jet
        if (mode == "flying") {
            cTimer -= dt
            if (cTimer <= 0 && Countries.list.isNotEmpty()) {
                cTimer = 0.25; val ll = v2ll(p); val c = Countries.countryAt(ll.lat, ll.lng)
                if (c != country) {
                    country = c
                    if (c != null) ui.country("pin", com.flyntro.app.I18n.cName(c)) else ui.country("waves", T("Over the ocean"))
                    if (c != null) ui.visitedCountry(c)
                }
            }
        }
        updateCamera()
    }

    /** view / projection for this frame; the near plane follows the closest thing to the camera so depth stays precise */
    fun updateCamera() {
        view.copy(M4.lookAt(camPos, camLook, camUp))
        val camAlt = max(1e-6, camPos.length() - 1)
        val jetD = camPos.distanceTo(jetPos)
        nearPlane = clamp(min(camAlt, jetD) * 0.25, 0.00003, 0.5)
        farPlane = camPos.length() + 1.2
        proj = M4.perspective(FOV, aspect, nearPlane, farPlane)
        viewProj.multiply(proj, view)
    }

    // ---------- touch (main thread, under the lock) ----------
    fun canDrag(uiFree: Boolean) = uiFree && (mode == "idle" || mode == "landed")
    fun exploreDrag(dx: Double, dy: Double, hDp: Double) {
        val k = (tDist - 1) * 60 / hDp
        tLng -= dx * k / max(0.25, cos(tLat * D))
        tLat = clamp(tLat + dy * k, -85.0, 85.0)
    }
    fun exploreZoom(factor: Double) { tDist = clamp(tDist * factor, if (rig) 1.0 + 0.25 * (rigD0 - 1.0) else 1.04, 4.0) }
    fun viewDrag(dx: Double, dy: Double) { tYaw -= dx * 0.0075; tPitch = clamp(tPitch + dy * 0.0065, -1.25, 1.45) }
    fun viewZoom(factor: Double) { tZoom = clamp(tZoom * factor, 0.35, ZOOM_MAX) }
    fun resetView() { tYaw = 0.0; tPitch = 0.0; tZoom = 1.0 }
}
