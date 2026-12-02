package com.flyntro.app.gl

import com.flyntro.app.gl.JetDesigns.Mat
import com.flyntro.app.gl.JetDesigns.Out
import com.flyntro.app.gl.JetDesigns.Sec
import com.flyntro.app.gl.JetDesigns.grid
import com.flyntro.app.gl.JetDesigns.surface
import com.flyntro.app.gl.JetDesigns.v
import kotlin.math.*

/**
 * The Flyntro jet: a mid-size business jet (Hawker 800XP type), measured from a telephoto side-view photo
 * (fuselage outline, cockpit and cabin windows, fin, tailplane, engines) and from published dimensions
 * (span 15.66 m + winglets, wing area 34.75 m2, 20 deg sweep, tailplane span 6.10 m).
 *
 * All shapes are first given in the photo's pixel frame (x grows toward the nose, y grows downward,
 * fuselage radius = 89.5 px) and converted to model units: nose +z, up +y, left wing +x.
 * Windows, door, cheatlines and seams are painted by the jet shader from the side-view shapes in [uniforms].
 */
object Hawker {
    const val R_PX = 89.5
    const val K = 0.077 / R_PX          // model units per photo pixel (fuselage radius 0.077)
    const val X0 = 693.0                 // model origin: about the wing's quarter chord
    const val YC = 291.5                 // cabin centre line in the photo
    fun mz(x: Double) = (x - X0) * K
    fun my(y: Double) = (YC - y) * K

    private const val WHITE = 0xf5f7fa
    private const val NAVY = 0x1b2f6e

    // ---------------------------------------------------------------- monotone cubic interpolation (Fritsch–Carlson)
    class Curve(xs: DoubleArray, ys: DoubleArray) {
        private val x: DoubleArray; private val y: DoubleArray; private val m: DoubleArray
        init {
            val idx = xs.indices.sortedBy { xs[it] }
            x = DoubleArray(xs.size) { xs[idx[it]] }; y = DoubleArray(xs.size) { ys[idx[it]] }
            val n = x.size; val d = DoubleArray(n - 1) { (y[it + 1] - y[it]) / (x[it + 1] - x[it]) }
            m = DoubleArray(n)
            m[0] = d[0]; m[n - 1] = d[n - 2]
            for (i in 1 until n - 1) m[i] = if (d[i - 1] * d[i] <= 0) 0.0 else (d[i - 1] + d[i]) / 2
            for (i in 0 until n - 1) {
                if (d[i] == 0.0) { m[i] = 0.0; m[i + 1] = 0.0; continue }
                val a = m[i] / d[i]; val b = m[i + 1] / d[i]; val s = a * a + b * b
                if (s > 9) { val t = 3 / sqrt(s); m[i] = t * a * d[i]; m[i + 1] = t * b * d[i] }
            }
        }
        operator fun invoke(q: Double): Double {
            if (q <= x[0]) return y[0]; if (q >= x[x.size - 1]) return y[y.size - 1]
            var i = 0; while (q > x[i + 1]) i++
            val h = x[i + 1] - x[i]; val t = (q - x[i]) / h; val t2 = t * t; val t3 = t2 * t
            return (2 * t3 - 3 * t2 + 1) * y[i] + (t3 - 2 * t2 + t) * h * m[i] + (-2 * t3 + 3 * t2) * y[i + 1] + (t3 - t2) * h * m[i + 1]
        }
    }

    // ---------------------------------------------------------------- fuselage outline (photo px): x, top y, bottom y, half-width
    private val tailH = { x: Double -> 9.5 + 80.75 * ((x - 173) / 367).coerceIn(0.0, 1.0).pow(1.15) }
    private val tailC = { x: Double -> 279.5 + 12 * ((x - 173) / 367).coerceIn(0.0, 1.0).pow(1.5) }
    private val FUS: List<DoubleArray> = listOf(
        doubleArrayOf(1310.0, 343.6, 343.6, 0.0),
        doubleArrayOf(1306.0, 338.2, 347.6, 6.2),
        doubleArrayOf(1300.0, 330.9, 350.9, 10.5),
        doubleArrayOf(1290.0, 322.7, 355.5, 17.0),
        doubleArrayOf(1280.0, 316.4, 358.2, 21.5),
        doubleArrayOf(1270.0, 310.9, 360.0, 25.5),
        doubleArrayOf(1260.0, 305.5, 361.8, 29.0),
        doubleArrayOf(1250.0, 300.9, 363.6, 32.5),
        doubleArrayOf(1240.0, 297.3, 365.5, 35.5),
        doubleArrayOf(1230.0, 293.5, 367.3, 38.5),
        doubleArrayOf(1220.0, 290.0, 369.0, 41.0),
        doubleArrayOf(1200.0, 284.5, 371.5, 46.0),
        doubleArrayOf(1180.0, 278.6, 373.6, 51.0),
        doubleArrayOf(1160.0, 262.2, 374.5, 57.0),
        doubleArrayOf(1140.0, 246.3, 375.5, 63.0),
        doubleArrayOf(1128.0, 237.0, 376.0, 66.5),
        doubleArrayOf(1113.0, 226.7, 377.0, 71.0),
        doubleArrayOf(1100.0, 221.0, 378.0, 75.0),
        doubleArrayOf(1080.0, 215.8, 379.0, 80.0),
        doubleArrayOf(1060.0, 212.5, 380.0, 83.5),
        doubleArrayOf(1040.0, 210.8, 380.5, 86.0),
        doubleArrayOf(1000.0, 210.0, 381.0, 88.5),
        doubleArrayOf(950.0, 208.5, 381.3, 89.5),
        doubleArrayOf(900.0, 207.0, 381.5, 89.5),
        doubleArrayOf(800.0, 203.5, 382.0, 89.5),
        doubleArrayOf(700.0, 202.0, 382.3, 89.5),
        doubleArrayOf(600.0, 201.5, 382.0, 89.5),
    ) + listOf(540.0, 500.0, 450.0, 400.0, 361.0, 323.0, 277.0, 238.0, 200.0, 173.0).map { x ->
        val c = tailC(x); val h = tailH(x); doubleArrayOf(x, c - h, c + h, h)
    }
    private val top = Curve(FUS.map { it[0] }.toDoubleArray(), FUS.map { it[1] }.toDoubleArray())
    private val bot = Curve(FUS.map { it[0] }.toDoubleArray(), FUS.map { it[2] }.toDoubleArray())
    private val wid = Curve(FUS.map { it[0] }.toDoubleArray(), FUS.map { it[3] }.toDoubleArray())

    /** cross-section at photo x: model centre y, half-height, half-width */
    fun section(x: Double): DoubleArray {
        val t = top(x); val b = bot(x)
        return doubleArrayOf(my((t + b) / 2), (b - t) / 2 * K, wid(x) * K)
    }

    // ---------------------------------------------------------------- painted details (side view, photo px)
    class Pane(val pts: List<P2>, val r: Double, val type: Int, val side: Int)   // type 0 glass, 1 windshield (centre post), 2 outline, 3 dark
    private fun box(x0: Double, y0: Double, x1: Double, y1: Double, r: Double, type: Int, side: Int = 0) =
        Pane(listOf(P2(x0, y0), P2(x1, y0), P2(x1, y1), P2(x0, y1)), r, type, side)
    val panes: List<Pane> = listOf(
        // cockpit: big windshield (front edge on the nose outline), middle window, rear rounded window
        Pane(listOf(P2(1097.5, 237.7), P2(1128.3, 236.6), P2(1178.6, 277.4), P2(1108.3, 275.8)), 2.5, 1, 0),
        Pane(listOf(P2(1062.4, 238.2), P2(1093.0, 238.2), P2(1098.8, 272.4), P2(1062.4, 272.4)), 4.0, 0, 0),
        box(1032.0, 238.2, 1057.6, 270.3, 5.5, 0),
        // six oval cabin windows (both sides)
        box(600.4, 246.2, 620.8, 275.4, 8.5, 0), box(648.5, 246.9, 668.8, 276.2, 8.5, 0), box(699.2, 248.5, 720.0, 277.7, 8.5, 0),
        box(748.5, 249.0, 769.6, 279.0, 8.5, 0), box(795.4, 250.4, 816.5, 280.0, 8.5, 0), box(839.6, 251.5, 860.8, 281.2, 8.5, 0),
        // cabin door (left side) and over-wing emergency exit (right side): outlines
        box(944.0, 249.4, 1005.0, 370.3, 16.0, 2, +1),
        box(686.9, 236.9, 732.3, 315.4, 10.0, 2, -1),
        // small dark panel under the windshield, landing light lens on the lower nose
        box(1137.5, 290.0, 1148.0, 298.0, 1.0, 3),
        box(1246.0, 356.0, 1269.0, 364.0, 3.8, 0),
    )
    private val NAVY_LINE = listOf(P2(1310.0, 343.6), P2(1270.0, 336.0), P2(1218.0, 328.0), P2(1150.0, 320.0), P2(1050.0, 315.0), P2(900.0, 311.5),
        P2(700.0, 309.0), P2(560.0, 306.5), P2(450.0, 300.5), P2(330.0, 292.0), P2(236.0, 285.0))
    private val GOLD_LINE = listOf(P2(1150.0, 330.6), P2(1050.0, 325.4), P2(900.0, 321.8), P2(700.0, 319.2), P2(560.0, 316.6), P2(450.0, 310.6), P2(330.0, 302.0))
    private const val SEAM_X = 1218.5

    /** uniforms for the jet shader: quads (16 x 4 corners, shrunk by the corner radius), radii, (type, side), line segments, seam */
    class Uniforms(val quad: FloatArray, val quadR: FloatArray, val quadT: FloatArray, val nQuad: Int,
                   val seg: FloatArray, val segW: FloatArray, val segC: FloatArray, val nSeg: Int, val seam: FloatArray, val post: Float)
    val uniforms: Uniforms by lazy {
        val quad = FloatArray(16 * 8); val quadR = FloatArray(16); val quadT = FloatArray(16 * 2)
        panes.forEachIndexed { i, p ->
            val q = p.pts.map { P2(mz(it.x), my(it.y)) }; val rr = p.r * K
            val minEdge = (0 until 4).minOf { k -> hypot(q[(k + 1) % 4].x - q[k].x, q[(k + 1) % 4].y - q[k].y) }
            val r = min(rr, 0.45 * minEdge)
            var area = 0.0; for (k in 0 until 4) { val a = q[k]; val b = q[(k + 1) % 4]; area += a.x * b.y - b.x * a.y }
            val sg = if (area > 0) 1.0 else -1.0
            fun line(k: Int): DoubleArray { val a = q[k]; val b = q[(k + 1) % 4]; val dx = b.x - a.x; val dy = b.y - a.y; val l = hypot(dx, dy)
                return doubleArrayOf(a.x - dy / l * sg * r, a.y + dx / l * sg * r, dx, dy) }
            for (k in 0 until 4) {
                val l1 = line((k + 3) % 4); val l2 = line(k)
                val den = l1[2] * l2[3] - l1[3] * l2[2]
                val t = if (abs(den) < 1e-14) 0.0 else ((l2[0] - l1[0]) * l2[3] - (l2[1] - l1[1]) * l2[2]) / den
                quad[i * 8 + k * 2] = (l1[0] + l1[2] * t).toFloat(); quad[i * 8 + k * 2 + 1] = (l1[1] + l1[3] * t).toFloat()
            }
            quadR[i] = r.toFloat(); quadT[i * 2] = p.type.toFloat(); quadT[i * 2 + 1] = p.side.toFloat()
        }
        val seg = FloatArray(16 * 4); val segW = FloatArray(16); val segC = FloatArray(16); var n = 0
        fun addLine(pts: List<P2>, hw: Double, c: Int) {
            for (k in 0 until pts.size - 1) {
                seg[n * 4] = mz(pts[k].x).toFloat(); seg[n * 4 + 1] = my(pts[k].y).toFloat(); seg[n * 4 + 2] = mz(pts[k + 1].x).toFloat(); seg[n * 4 + 3] = my(pts[k + 1].y).toFloat()
                segW[n] = (hw * K).toFloat(); segC[n] = c.toFloat(); n++
            }
        }
        addLine(NAVY_LINE, 3.4, 0); addLine(GOLD_LINE, 1.2, 1)
        Uniforms(quad, quadR, quadT, panes.size, seg, segW, segC, n, floatArrayOf(mz(SEAM_X).toFloat(), (0.7 * K).toFloat()), (0.035 * R_PX * K).toFloat())
    }

    // ---------------------------------------------------------------- mesh
    fun build(): FloatArray {
        val o = Out()
        val white = Mat(WHITE, 90f, 0x8899aa)
        val navy = Mat(NAVY, 80f, 0x8899aa)
        val wingMat = Mat(0xeef1f5, 70f, 0x667788)

        // ---- fuselage: elliptic sections through the measured outline, tail cone closed with a small dome
        val xTip = 1310.0; val xEnd = 173.0
        val N = 150; val A = 64
        val xs = ArrayList<Double>()
        for (i in 0..N) { val u = i.toDouble() / N; xs.add(xEnd + (xTip - xEnd) * (1 - (1 - cos(PI * u)) / 2)) }   // tip first, dense at both ends
        val rows = ArrayList<List<V3>>()
        for (x in xs) {
            val s = section(x); val z = mz(x)
            rows.add((0 until A).map { a -> val ang = 2 * PI * a / A; V3(sin(ang) * s[2], s[0] + cos(ang) * s[1], z) })
        }
        // dome at the tail end
        run {
            val s = section(xEnd); val r = max(s[1], s[2])
            for (k in 1..4) {
                val a = k / 4.0 * PI / 2; val f = cos(a); val z = mz(xEnd) - sin(a) * r * 0.9
                rows.add((0 until A).map { q -> val ang = 2 * PI * q / A; V3(sin(ang) * s[2] * f + 0.0, s[0] + cos(ang) * s[1] * f, z) })
            }
        }
        o.decal = { _ -> floatArrayOf(0f, 0f) }   // the shader paints windows / lines on these vertices
        o.grid(rows, true, false, false) { _, _ -> white }
        o.decal = null

        // ---- ventral wing-to-body fairing
        run {
            val cz = mz(680.0); val cy = my(372.0); val hz = 165 * K; val hy = 25 * K; val hx = 72 * K
            val fr = (0..16).map { i -> val t = PI * i / 16; (0 until 32).map { a -> val ang = 2 * PI * a / 32
                V3(sin(ang) * hx * sin(t), cy + cos(ang) * hy * sin(t), cz + cos(t) * hz) } }
            o.grid(fr, true, false, false) { _, _ -> white }
        }

        // ---- wings (left = +x, mirrored), with blended winglets
        val wingStart = o.f.size
        val dirC = V3(0.0, 0.0, -1.0); val up = V3(0.0, 1.0, 0.0)
        fun leX(s: Double) = 804.0 - s * 0.4327
        fun chordPx(s: Double) = 289.0 - 188.0 * (s / 687.0)
        fun yPx(s: Double) = 377.0 - s * 0.0524   // 3 deg dihedral
        val wsecs = ArrayList<Sec>()
        for (s in doubleArrayOf(20.0, 89.5, 200.0, 350.0, 500.0, 620.0, 687.0)) {
            val t = 0.14 - 0.04 * (s / 687.0)
            wsecs.add(Sec(V3(s * K, my(yPx(s)), mz(leX(s))), dirC, up, chordPx(s) * K, t))
        }
        // blended winglet: turns up through a tight curve, then a swept, slightly canted blade
        val tipLe = wsecs.last().le; val tipC = wsecs.last().chord
        val wl = listOf(   // turn angle, out, up, back (px), chord factor
            doubleArrayOf(30.0, 8.0, 4.5, 7.0, 0.92), doubleArrayOf(60.0, 13.0, 14.0, 15.0, 0.84),
            doubleArrayOf(82.0, 16.0, 30.0, 25.0, 0.76), doubleArrayOf(86.0, 19.0, 75.0, 52.0, 0.58), doubleArrayOf(86.0, 21.0, 118.0, 80.0, 0.40))
        for ((deg, out, upPx, back, cf) in wl.map { arrayOf(it[0], it[1], it[2], it[3], it[4]) }) {
            val a = deg * D
            wsecs.add(Sec(tipLe.clone().add(V3(out * K, upPx * K, -back * K)), dirC, V3(-sin(a), cos(a), 0.0), tipC * cf, 0.09))
        }
        val tipX = tipLe.x
        o.surface(wsecs) { p, _ -> if (p.x > tipX + 2 * K) navy else wingMat }
        // nav light (red on the left wing; the mirrored copy becomes green)
        run {
            val c = tipLe.clone().add(V3(6 * K, 3 * K, -tipC * 0.35)); val g = Meshes.sphere(0.0065, 8, 6)
            for (k in 0 until g.count) o.v(V3(g.pos[k * 3] + c.x, g.pos[k * 3 + 1] + c.y, g.pos[k * 3 + 2] + c.z), V3(g.nor[k * 3], g.nor[k * 3 + 1], g.nor[k * 3 + 2]), Mat(0xff3344, unlit = true))
        }
        val wingEnd = o.f.size
        JetDesigns.mirror(o, wingStart)
        JetDesigns.recolorUnlit(o, wingEnd, 0x33ff77)

        // ---- fin with dorsal fillet (horizontal slices: photo y, leading edge x, trailing edge x, thickness px)
        val finSecs = listOf(
            doubleArrayOf(268.0, 560.0, 201.2, 30.0), doubleArrayOf(240.0, 560.0, 180.7, 30.0), doubleArrayOf(205.0, 560.0, 155.2, 28.0),
            doubleArrayOf(201.0, 540.0, 152.2, 24.0), doubleArrayOf(196.0, 530.0, 148.6, 22.0), doubleArrayOf(191.0, 505.0, 145.0, 21.0),
            doubleArrayOf(186.0, 420.0, 141.3, 21.0), doubleArrayOf(180.0, 378.0, 136.9, 21.0), doubleArrayOf(172.0, 361.1, 131.0, 20.0),
            doubleArrayOf(150.0, 325.8, 115.0, 19.0), doubleArrayOf(100.0, 245.5, 78.4, 15.5), doubleArrayOf(60.0, 181.3, 49.2, 12.5),
            doubleArrayOf(41.0, 150.8, 35.3, 10.5), doubleArrayOf(39.0, 147.6, 33.8, 10.3), doubleArrayOf(20.0, 117.1, 19.9, 8.8),
            doubleArrayOf(2.0, 88.2, 6.8, 7.0), doubleArrayOf(0.0, 85.0, 5.3, 4.0)).reversed()   // bottom (inside the fuselage) first
        o.surface(finSecs.map { r -> val chord = (r[1] - r[2]) * K
            Sec(V3(0.0, my(r[0]), mz(r[1])), dirC, V3(1.0, 0.0, 0.0), chord, (r[3] * K) / chord) }) { p, _ -> if (p.y > my(40.0)) navy else white }

        // ---- horizontal tailplane at 56 % of the fin height (photo y 86), swept 39 deg at the leading edge
        val stabStart = o.f.size
        val stab = listOf(0.0, 12.0, 100.0, 200.0, 267.0).map { s ->
            val c = 155.0 - 89.0 * (s / 267.0)
            Sec(V3(s * K, my(86.0) + s * K * 0.017, mz(223.0 - 0.804 * s)), dirC, up, c * K, 0.09) }
        o.surface(stab) { _, _ -> white }
        JetDesigns.mirror(o, stabStart)

        // ---- engines on short pylons beside the tail cone (photo: intake at x 498, exhaust at x 238, centre y 285, radius 44 px)
        val engStart = o.f.size
        run {
            val rn = 44.0 * K; val cx = 154.8 * K; val cy = my(285.0); val zf = mz(498.0); val len = 260.0 * K
            val prof = listOf(0.0 to 0.80, 0.02 to 0.90, 0.06 to 0.97, 0.12 to 1.0, 0.55 to 1.0, 0.75 to 0.92, 0.88 to 0.78, 1.0 to 0.62)
            val nrows = prof.map { (t, r) -> (0 until 40).map { a -> val ang = 2 * PI * a / 40; V3(cx + sin(ang) * r * rn, cy + cos(ang) * r * rn, zf - t * len) } }
            o.grid(nrows, true, false, false) { p, _ -> if (p.z > zf - 0.065 * len) navy else Mat(0xeef1f5, 85f, 0x99a2ad) }
            val dark = Mat(0x1b2029, 30f); val metal = Mat(0xb8c0ca, 90f, 0xaaaaaa)
            fun disc(z: Double, r: Double, n: V3) {
                for (a in 0 until 40) { val a0 = 2 * PI * a / 40; val a1 = 2 * PI * (a + 1) / 40
                    for (p in listOf(V3(cx, cy, z), V3(cx + sin(a0) * r, cy + cos(a0) * r, z), V3(cx + sin(a1) * r, cy + cos(a1) * r, z))) o.v(p, n, dark) }
            }
            disc(zf - 0.03 * len, 0.80 * rn, V3(0.0, 0.0, 1.0))                  // fan face
            disc(zf - len + 0.002, 0.62 * rn, V3(0.0, 0.0, -1.0))              // exhaust
            val spin = listOf(0.0 to 0.24, 0.5 to 0.14, 1.0 to 0.001).map { (t, r) -> (0 until 16).map { a -> val ang = 2 * PI * a / 16
                V3(cx + sin(ang) * r * rn, cy + cos(ang) * r * rn, zf - 0.03 * len + (0.12 * rn) * t) } }
            o.grid(spin, true, false, false) { _, _ -> metal }
            val cone = listOf(0.0 to 0.40, 1.0 to 0.001).map { (t, r) -> (0 until 16).map { a -> val ang = 2 * PI * a / 16
                V3(cx + sin(ang) * r * rn, cy + cos(ang) * r * rn, zf - len + 0.12 * rn - t * 0.35 * rn) } }
            o.grid(cone, true, false, false) { _, _ -> Mat(0x6b737d, 60f) }
            // pylon from the tail cone to the nacelle
            val pyl = listOf(60.0, 122.0).map { lx -> Sec(V3(lx * K, cy, mz(440.0)), dirC, up, 150 * K, 0.14) }
            o.surface(pyl) { _, _ -> white }
        }
        JetDesigns.mirror(o, engStart)
        return o.f.toFloatArray()
    }
}
