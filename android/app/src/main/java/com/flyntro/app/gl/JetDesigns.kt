package com.flyntro.app.gl

import kotlin.math.*

/** Parametric private-jet models (smooth lofted fuselage, airfoil wings, winglets, tails, engines, livery painted per vertex).
 *  Model frame: nose +z, up +y, right wing -x / left +x. Same 14-float vertex format as JetModel. */
object JetDesigns {
    class Mat(val color: Int, val shin: Float = 60f, val spec: Int = 0x333333, val unlit: Boolean = false)

    class Spec(
        val name: String,
        val len: Double = 1.16, val radius: Double = 0.082, val noseLen: Double = 0.30, val tailLen: Double = 0.34, val upsweep: Double = 0.035, val noseDroop: Double = 0.0, val nosePointed: Boolean = false,
        val noseTable: List<DoubleArray>? = null, val panes: List<Pair<List<P2>, Double>>? = null,
        // wing
        val wRoot: Double = 0.30, val wTip: Double = 0.09, val wSpan: Double = 0.55, val wSweep: Double = 30.0, val wDihedral: Double = 4.0, val wZ: Double = 0.08, val wY: Double = -0.045, val wThick: Double = 0.12,
        val winglet: String = "blended", val wingletH: Double = 0.10,   // none | blended | raked | sharklet
        val delta: Boolean = false,
        // tail
        val tail: String = "T",   // T | cruciform | V | low
        val finH: Double = 0.24, val finChord: Double = 0.20, val finSweep: Double = 40.0, val stabSpan: Double = 0.22, val stabChord: Double = 0.10,
        // engines
        val engines: String = "rear",   // rear | overwing | top | trijet
        val engLen: Double = 0.22, val engR: Double = 0.045, val engZ: Double = -0.27, val engOut: Double = 0.145,
        // cabin
        val windows: Int = 6, val winW: Double = 0.022, val winH: Double = 0.032, val winStart: Double = 0.22, val winStep: Double = 0.07, val winY: Double = 0.018,
        // livery
        val base: Int = 0xf6f8fb, val belly: Int = 0x14244a, val bellyLine: Double = -0.35, val stripe: Int = 0xc9a24a, val stripe2: Int? = null,
        val tailColor: Int = 0x14244a, val wingColor: Int = 0xeef1f5, val wingletColor: Int = 0x14244a, val engColor: Int = 0xb7c0cb,
        val glass: Int = 0x0c1626, val noseColor: Int? = null, val gradient: Pair<Int, Int>? = null,
        val stripeW: Double = 0.035, val shaderLivery: Boolean = false, val lipColor: Int = 0xd8dee5, val finTipColor: Int? = null, val stripeFromNose: Boolean = false,
    )

    /** Nose traced from the owner's side-view photo of a mid-size business jet: s = distance from the tip / nose length,
     *  top = height of the upper outline, bottom = depth of the lower outline (both in fuselage radii from the cabin centre line). */
    val HAWKER_NOSE: List<DoubleArray> = listOf(
        doubleArrayOf(0.0, -0.16, 0.16), doubleArrayOf(0.025, -0.02, 0.31), doubleArrayOf(0.055, 0.07, 0.42), doubleArrayOf(0.085, 0.15, 0.50), doubleArrayOf(0.136, 0.24, 0.60),
        doubleArrayOf(0.187, 0.30, 0.67), doubleArrayOf(0.238, 0.36, 0.72), doubleArrayOf(0.289, 0.41, 0.77), doubleArrayOf(0.339, 0.46, 0.81), doubleArrayOf(0.39, 0.51, 0.84),
        doubleArrayOf(0.44, 0.58, 0.865), doubleArrayOf(0.49, 0.68, 0.885), doubleArrayOf(0.54, 0.79, 0.90), doubleArrayOf(0.59, 0.89, 0.915), doubleArrayOf(0.64, 0.96, 0.93),
        doubleArrayOf(0.70, 1.00, 0.945), doubleArrayOf(0.80, 1.02, 0.97), doubleArrayOf(0.90, 1.03, 0.995), doubleArrayOf(1.0, 1.04, 1.04))
    /** cockpit windows from the same photos, drawn on the nose surface: s along the nose, angle in degrees down from the top (0 = centre post) */
    val HAWKER_PANES: List<Pair<List<P2>, Double>> = listOf(
        listOf(P2(0.445, 66.0), P2(0.53, 3.5), P2(0.640, 3.5), P2(0.632, 72.0)) to 0.10,     // windshield: raked front edge, meets the other one at a thin centre post
        listOf(P2(0.658, 12.0), P2(0.775, 13.0), P2(0.775, 73.0), P2(0.658, 72.0)) to 0.14,   // square side window
        listOf(P2(0.790, 18.0), P2(0.865, 19.0), P2(0.865, 69.0), P2(0.790, 69.0)) to 0.24)   // small rounded window

    /** cockpit windows for the shader: 3 panes x 4 corners (distance from the nose tip, arc length down from the top) + corner radius, in model units */
    fun panes(sp: Spec): Pair<FloatArray, FloatArray> {
        val list = sp.panes ?: HAWKER_PANES
        val c = FloatArray(24); val r = FloatArray(3)
        list.take(3).forEachIndexed { i, (pts, round) ->
            val q = pts.take(4).map { P2(it.x * sp.noseLen, it.y * D * sp.radius) }
            val minEdge = (0 until 4).minOf { k -> hypot(q[(k + 1) % 4].x - q[k].x, q[(k + 1) % 4].y - q[k].y) }; val rr = min(round * sp.radius, 0.42 * minEdge)
            // shrink the quad by the corner radius (the shader adds it back as a rounded offset)
            var area = 0.0; for (k in 0 until 4) { val a = q[k]; val b = q[(k + 1) % 4]; area += a.x * b.y - b.x * a.y }
            val sg = if (area > 0) 1.0 else -1.0
            fun line(k: Int): DoubleArray { val a = q[k]; val b = q[(k + 1) % 4]; val dx = b.x - a.x; val dy = b.y - a.y; val l = hypot(dx, dy)
                val nx = -dy / l * sg; val ny = dx / l * sg; return doubleArrayOf(a.x + nx * rr, a.y + ny * rr, dx, dy) }   // inward normal for this winding
            for (k in 0 until 4) {
                val l1 = line((k + 3) % 4); val l2 = line(k)
                val den = l1[2] * l2[3] - l1[3] * l2[2]
                val t = if (abs(den) < 1e-12) 0.0 else ((l2[0] - l1[0]) * l2[3] - (l2[1] - l1[1]) * l2[2]) / den
                c[i * 8 + k * 2] = (l1[0] + l1[2] * t).toFloat(); c[i * 8 + k * 2 + 1] = (l1[1] + l1[3] * t).toFloat()
            }
            r[i] = rr.toFloat()
        }
        return c to r
    }

    /** painted details for the shader (crisp at any zoom): navy cheatline + thin gold line from the nose tip to the tail,
     *  the radome seam and the outline of the cabin door (left side), as in the owner's photos. 3 x vec4. */
    fun livery(sp: Spec): FloatArray {
        val R = sp.radius; val L = sp.noseLen
        if (!sp.shaderLivery) return floatArrayOf(9f, 0f, 9f, 0f, -1f, 0f, -1f, -1f, 0f, 0f, 0f, 0f)
        return floatArrayOf((-0.16 * R).toFloat(), (0.032 * R).toFloat(), (-0.27 * R).toFloat(), (0.011 * R).toFloat(),
            (0.30 * L).toFloat(), (0.005 * R).toFloat(), (0.95 * L).toFloat(), (1.11 * L).toFloat(),
            (24.0 * D * R).toFloat(), (122.0 * D * R).toFloat(), (0.16 * R).toFloat(), (0.008 * R).toFloat())
    }

    val all: List<Spec> = listOf(
        Spec("Classic"),
        // Hawker 900XP style (owner's reference): long pointed drooped nose, T-tail with a strongly swept fin and a navy cap,
        // small upturned winglets, rear engines with navy intakes, a navy cheatline from the nose to the tail
        Spec("Mid-size classic", len = 1.25, radius = 0.077, noseLen = 0.351, noseTable = HAWKER_NOSE, panes = HAWKER_PANES, tailLen = 0.36, upsweep = 0.03,
            wRoot = 0.29, wTip = 0.09, wSpan = 0.60, wSweep = 25.0, wDihedral = 3.5, wZ = 0.07, winglet = "sharklet", wingletH = 0.055,
            tail = "T", finH = 0.21, finChord = 0.24, finSweep = 48.0, stabSpan = 0.24, stabChord = 0.10,
            engLen = 0.24, engR = 0.045, engZ = -0.31, engOut = 0.142, windows = 6, winW = 0.022, winH = 0.028, winStart = 0.17, winStep = 0.075,
            base = 0xf5f7fa, belly = 0xdfe4ea, bellyLine = -0.62, stripe = 0xf5f7fa, stripeFromNose = true, stripeW = 0.06, shaderLivery = true,
            tailColor = 0xf5f7fa, finTipColor = 0x1b2f6e, wingColor = 0xeef1f5, wingletColor = 0x1b2f6e, engColor = 0xeef1f5, lipColor = 0x1b2f6e),
        Spec("Light jet", len = 0.92, radius = 0.078, noseLen = 0.24, tailLen = 0.28, wRoot = 0.26, wTip = 0.11, wSpan = 0.44, wSweep = 12.0, wZ = 0.05, winglet = "sharklet", wingletH = 0.07,
            finH = 0.20, finChord = 0.18, engLen = 0.18, engR = 0.04, engZ = -0.20, engOut = 0.13, windows = 4, winStart = 0.15, winStep = 0.075,
            belly = 0x1f6fd1, stripe = 0x1f6fd1, stripe2 = 0x9bd3ff, tailColor = 0x1f6fd1, wingletColor = 0x1f6fd1),
        Spec("Over-wing engines", len = 1.0, radius = 0.08, noseLen = 0.30, tailLen = 0.27, wRoot = 0.26, wTip = 0.09, wSpan = 0.50, wSweep = 8.0, wZ = 0.02, winglet = "sharklet", wingletH = 0.06,
            tail = "low", finH = 0.20, finChord = 0.22, engines = "overwing", engLen = 0.19, engR = 0.042, engOut = 0.2, windows = 5, winStart = 0.2,
            belly = 0x0f7c86, stripe = 0x0f7c86, tailColor = 0x0f7c86, wingletColor = 0x0f7c86, noseColor = 0x0f7c86),
        Spec("Trijet", len = 1.22, radius = 0.086, wRoot = 0.32, wSpan = 0.58, wSweep = 33.0, winglet = "blended", tail = "cruciform", finH = 0.25, finChord = 0.26,
            engines = "trijet", engZ = -0.30, windows = 7, belly = 0xc8ced6, bellyLine = -0.4, stripe = 0x8a1c2b, tailColor = 0xf6f8fb, wingletColor = 0x8a1c2b, engColor = 0xe7ebef),
        Spec("Supersonic", len = 1.40, radius = 0.06, noseLen = 0.50, tailLen = 0.28, upsweep = 0.0, wRoot = 0.62, wTip = 0.05, wSpan = 0.36, wSweep = 62.0, wDihedral = 0.0, wZ = 0.12, wY = -0.03, wThick = 0.04,
            winglet = "none", delta = true, tail = "low", finH = 0.22, finChord = 0.32, finSweep = 55.0, engines = "rear", engLen = 0.30, engR = 0.04, engZ = -0.36, engOut = 0.12,
            windows = 6, winW = 0.016, winH = 0.022, winStart = 0.18, winStep = 0.07, base = 0xdfe3e8, belly = 0x101418, bellyLine = -0.2, stripe = 0x101418, tailColor = 0x101418, engColor = 0x6b737d),
        Spec("Midnight", base = 0x121a2c, belly = 0x0a0f1a, stripe = 0xd4af5a, tailColor = 0x0a0f1a, wingColor = 0x1a2338, wingletColor = 0xd4af5a, engColor = 0x2a3346, glass = 0x050a12),
        Spec("Personal V-tail", len = 0.86, radius = 0.075, noseLen = 0.26, tailLen = 0.30, upsweep = 0.02, wRoot = 0.24, wTip = 0.10, wSpan = 0.50, wSweep = 2.0, wDihedral = 5.0, wZ = 0.12, winglet = "none",
            tail = "V", finH = 0.17, finChord = 0.17, engines = "top", engLen = 0.20, engR = 0.048, engZ = -0.13, windows = 3, winW = 0.03, winH = 0.03, winStart = 0.12, winStep = 0.075,
            belly = 0xf0602b, bellyLine = -0.55, stripe = 0xf0602b, tailColor = 0xf6f8fb, wingletColor = 0xf0602b, engColor = 0xf6f8fb),
        Spec("Sky gradient", len = 1.20, wSweep = 32.0, winglet = "raked", wingletH = 0.0, windows = 7,
            belly = 0x4389ff, bellyLine = -0.5, stripe = 0x54e1ff, tailColor = 0x4389ff, wingletColor = 0x4389ff, engColor = 0xf6f8fb),
        Spec("Flyntro signature", base = 0x0d1b33, belly = 0x07101f, bellyLine = -0.3, stripe = 0x54e1ff, stripe2 = 0x4389ff, tailColor = 0x54e1ff, wingColor = 0xd9e2ec,
            wingletColor = 0x54e1ff, engColor = 0xe9eef4, noseColor = 0x07101f, glass = 0x050a12),
    )

    // ---------------------------------------------------------------- mesh output
    /** growable float buffer without boxing (the jet has ~1.2 M floats) */
    internal class FloatList(cap: Int) {
        private var a = FloatArray(cap); var size = 0; private set
        fun add(x: Float) { if (size == a.size) a = a.copyOf(a.size * 2); a[size++] = x }
        operator fun get(i: Int) = a[i]
        operator fun set(i: Int, x: Float) { a[i] = x }
        fun toFloatArray() = a.copyOf(size)
    }
    internal class Out { val f = FloatList(1 shl 20); var decal: ((V3) -> FloatArray)? = null }
    const val STRIDE = 16
    internal fun lin(hex: Int): FloatArray {
        fun c(v: Int): Float { val s = v / 255.0; return (if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)).toFloat() }
        return floatArrayOf(c((hex shr 16) and 255), c((hex shr 8) and 255), c(hex and 255))
    }
    internal fun Out.v(p: V3, n: V3, m: Mat) {
        val c = lin(m.color); val s = lin(m.spec)
        f.add(p.x.toFloat()); f.add(p.y.toFloat()); f.add(p.z.toFloat()); f.add(n.x.toFloat()); f.add(n.y.toFloat()); f.add(n.z.toFloat())
        f.add(c[0]); f.add(c[1]); f.add(c[2]); f.add(s[0]); f.add(s[1]); f.add(s[2]); f.add(m.shin); f.add(if (m.unlit) 1f else 0f)
        val d = decal?.invoke(p); f.add(d?.get(0) ?: -1f); f.add(d?.get(1) ?: -1f)
    }

    /** smooth surface through rows of points; ring = rows are closed loops. paint(p, n) chooses the material per vertex */
    internal fun Out.grid(rows: List<List<V3>>, ring: Boolean, capStart: Boolean, capEnd: Boolean, paint: (V3, V3) -> Mat) {
        val R = rows.size; val C = rows[0].size
        val nor = Array(R) { Array(C) { V3() } }
        val cols = if (ring) C else C - 1
        for (r in 0 until R - 1) for (c in 0 until cols) {
            val c1 = (c + 1) % C
            val a = rows[r][c]; val b = rows[r + 1][c]; val cc = rows[r + 1][c1]; val d = rows[r][c1]
            val n = b.clone().sub(a).cross(d.clone().sub(a)).add(cc.clone().sub(b).cross(d.clone().sub(b)))
            for ((i, j) in listOf(r to c, r + 1 to c, r + 1 to c1, r to c1)) nor[i][j].add(n)
        }
        val ctr = rows.map { row -> V3().also { s -> row.forEach { s.add(it) }; s.mul(1.0 / row.size) } }
        for (r in 0 until R) for (c in 0 until C) {
            val n = nor[r][c]; if (n.lengthSq() < 1e-30) n.copy(rows[r][c]).sub(ctr[r])
            n.normalize(); if (n.dot(rows[r][c].clone().sub(ctr[r])) < 0) n.negate()
        }
        for (r in 0 until R - 1) for (c in 0 until cols) {
            val c1 = (c + 1) % C
            val q = listOf(r to c, r + 1 to c, r + 1 to c1, r to c, r + 1 to c1, r to c1)
            for ((i, j) in q) v(rows[i][j], nor[i][j], paint(rows[i][j], nor[i][j]))
        }
        fun cap(r: Int, other: Int) {
            val n = ctr[r].clone().sub(ctr[other]).normalize(); if (n.lengthSq() < 1e-20) return
            for (c in 0 until C) { val c1 = (c + 1) % C; if (!ring && c1 == 0) break
                for (p in listOf(ctr[r], rows[r][c], rows[r][c1])) v(p, n, paint(p, n)) }
        }
        if (capStart) cap(0, 1); if (capEnd) cap(R - 1, R - 2)
    }

    // ---------------------------------------------------------------- parts
    internal fun airfoil(n: Int, t: Double): List<P2> {   // closed loop: upper TE -> LE -> lower TE (x 0..1, y thickness)
        val up = (0..n).map { i -> val x = (1 - cos(PI * i / n)) / 2; P2(x, 5 * t * (0.2969 * sqrt(x) - 0.126 * x - 0.3516 * x * x + 0.2843 * x * x * x - 0.1036 * x.pow(4))) }
        return up.reversed() + up.drop(1).dropLast(1).map { P2(it.x, -it.y) }
    }
    /** lifting surface through sections: leading edge point, chord direction (to the trailing edge), thickness direction */
    internal class Sec(val le: V3, val chordDir: V3, val upDir: V3, val chord: Double, val t: Double)
    internal fun Out.surface(secs: List<Sec>, paint: (V3, V3) -> Mat) {
        val af = airfoil(14, 1.0)
        val rows = secs.map { s -> af.map { q -> s.le.clone().addScaled(s.chordDir, q.x * s.chord).addScaled(s.upDir, q.y * s.chord * s.t) } }
        grid(rows, true, true, true, paint)
    }

    internal fun mirror(o: Out, from: Int) {   // copy the vertices written since `from`, mirrored across x = 0
        val n = (o.f.size - from) / STRIDE
        for (k in 0 until n) { val b = from + k * STRIDE; for (i in 0 until STRIDE) o.f.add(if (i == 0 || i == 3) -o.f[b + i] else o.f[b + i]) }
    }

    fun build(s: Spec): FloatArray {
        val o = Out()
        val zN = s.len * 0.534; val zT = zN - s.len
        val glass = Mat(s.glass, 140f, 0xffffff)
        val white = Mat(s.base, 90f, 0x8899aa)
        // ---- fuselage: elliptic sections, ogive nose, upswept tail cone
        fun radAt(z: Double): Double {
            val fromNose = (zN - z) / s.noseLen; val fromTail = (z - zT) / s.tailLen
            return when {
                fromNose < 1 -> if (s.nosePointed) s.radius * (1 - (1 - fromNose).pow(1.8)).coerceAtLeast(0.0).pow(0.72) else s.radius * sqrt(max(0.0, 1 - (1 - fromNose).pow(2))).pow(0.85)
                fromTail < 1 -> s.radius * (0.12 + 0.88 * (1 - (1 - fromTail).pow(2)).pow(0.9))
                else -> s.radius
            }
        }
        fun cyAt(z: Double): Double {
            val ft = (z - zT) / s.tailLen; val fn = (zN - z) / s.noseLen
            return (if (ft < 1) s.upsweep * (1 - ft).pow(1.6) else 0.0) - (if (fn < 1) s.noseDroop * s.radius * (1 - fn).pow(1.35) else 0.0)
        }
        /** cross-section at z: centre height, vertical half-size, horizontal half-size */
        fun sec(z: Double): DoubleArray {
            val tbl = s.noseTable; val fn = (zN - z) / s.noseLen
            if (tbl != null && fn < 1) {
                val f = clamp(fn, 0.0, 1.0); var k = 0; while (k < tbl.size - 2 && tbl[k + 1][0] < f) k++
                val a = tbl[k]; val b = tbl[k + 1]; val t = clamp((f - a[0]) / (b[0] - a[0]), 0.0, 1.0); val tt = t * t * (3 - 2 * t) * 0.35 + t * 0.65
                val top = (a[1] + (b[1] - a[1]) * tt) * s.radius; val bot = (a[2] + (b[2] - a[2]) * tt) * s.radius
                val hy = max((top + bot) / 2, 0.0006); return doubleArrayOf((top - bot) / 2 + cyAt(z), hy, hy / 1.04)
            }
            val r = max(radAt(z), 0.0006); return doubleArrayOf(cyAt(z), r * 1.04, r)
        }
        fun pt(z: Double, ang: Double): V3 { val c = sec(z); return V3(sin(ang) * c[2], c[0] + cos(ang) * c[1], z) }
        fun nrm(z: Double, ang: Double): V3 {
            val e = 1e-4; val dz = pt(z + e, ang).sub(pt(z - e, ang)); val da = pt(z, ang + e).sub(pt(z, ang - e))
            val n = da.cross(dz).normalize(); val c = sec(z)
            if (n.dot(pt(z, ang).sub(V3(0.0, c[0], z))) < 0) n.negate(); return n
        }
        val N = 180; val A = 72
        val rows = (0..N).map { i ->
            val u = i.toDouble() / N; val z = zN - (1 - cos(PI * u)) / 2 * s.len   // more sections at both ends
            (0 until A).map { a -> pt(z, 2 * PI * a / A) }
        }
        val winZ = (0 until s.windows).map { s.winStart - it * s.winStep }
        o.decal = { p -> val c = sec(p.z); floatArrayOf((zN - p.z).toFloat(), (atan2(abs(p.x) / c[2], (p.y - c[0]) / c[1]) * s.radius).toFloat()) }
        o.grid(rows, true, false, false) { p, n ->
            val z = p.z; val sc = sec(z); val rel = (p.y - sc[0]) / max(sc[1] / 1.04, 1e-4)
            val nose = (zN - z) / s.noseLen
            // cockpit windshield: dark band across the top front of the nose
            if (s.noseColor != null && nose < 0.14) return@grid Mat(s.noseColor, 80f, 0x8899aa)
            if (rel < s.bellyLine) return@grid Mat(s.belly, 70f, 0x667788)
            val sy = s.winY / s.radius
            if (abs(rel - (sy - 0.42)) < s.stripeW && z < zN - s.noseLen * (if (s.stripeFromNose) 0.12 else 0.55) && z > zT + s.tailLen * 0.3) return@grid Mat(s.stripe, 90f, 0xaaaaaa)
            if (s.stripe2 != null && abs(rel - (sy - 0.42 - s.stripeW - 0.05)) < (if (s.stripeFromNose) 0.018 else 0.03) && z < zN - s.noseLen * (if (s.stripeFromNose) 0.2 else 0.6) && z > zT + s.tailLen * 0.35) return@grid Mat(s.stripe2, 90f, 0xaaaaaa)
            if (s.gradient != null) {
                val k = clamp((zT + s.len * 0.55 - z) / (s.len * 0.45), 0.0, 1.0) * clamp((0.2 - rel) * 2, 0.0, 1.0)
                if (k > 0.02) {
                    val (a, b) = s.gradient; fun mix(x: Int, y: Int) = (x + (y - x) * k).toInt()
                    val base = s.base; val c = if (k > 0.5) b else a
                    val t = k * 2 - (if (k > 0.5) 1 else 0)
                    val from = if (k > 0.5) a else base
                    fun ch(sh: Int) = (((from shr sh) and 255) + (((c shr sh) and 255) - ((from shr sh) and 255)) * t).toInt().coerceIn(0, 255)
                    @Suppress("UNUSED_VARIABLE") val unused = ::mix
                    return@grid Mat((ch(16) shl 16) or (ch(8) shl 8) or ch(0), 90f, 0x8899aa)
                }
            }
            white
        }
        o.decal = null
        // ---- cockpit windows: drawn by the jet shader as crisp 'decals' on the nose (see panes())
        // ---- cabin windows (small raised ovals on both sides)
        val winG = Meshes.sphere(1.0, 12, 8)
        for (z in winZ) for (side in intArrayOf(1, -1)) {
            val r = radAt(z); val ang = acos(clamp(s.winY / (r * 1.04), -1.0, 1.0)); val cy = cyAt(z)
            val px = sin(ang) * r * side; val py = cy + cos(ang) * r * 1.04
            val nrm = V3(sin(ang) * side, cos(ang) / 1.04, 0.0).normalize()
            val tz = V3(0.0, 0.0, 1.0); val ty = nrm.clone().cross(tz).normalize()
            val m = M4.basis(nrm.clone().mul(0.003), ty.clone().mul(s.winH / 2), tz.clone().mul(s.winW / 2), V3(px, py, z))
            for (k in 0 until winG.count) {
                val p = m.transformPoint(V3(winG.pos[k * 3], winG.pos[k * 3 + 1], winG.pos[k * 3 + 2]))
                val nn = V3(winG.nor[k * 3] / 0.003, winG.nor[k * 3 + 1] / (s.winH / 2), winG.nor[k * 3 + 2] / (s.winW / 2))
                val n = nrm.clone().mul(nn.x).addScaled(ty, nn.y).addScaled(tz, nn.z).normalize()
                o.v(p, n, glass)
            }
        }
        // ---- wings (+ winglets), built for the right side (+x) and mirrored
        val wingStart = o.f.size
        val wingMat = Mat(s.wingColor, 70f, 0x667788); val wlMat = Mat(s.wingletColor, 80f, 0x8899aa)
        val dirC = V3(0.0, 0.0, -1.0); val up = V3(0.0, 1.0, 0.0)
        val tanS = tan(s.wSweep * D); val tanD = tan(s.wDihedral * D)
        val root = s.radius * 0.6
        fun wingLE(x: Double) = V3(x, s.wY + (x - root) * tanD, s.wZ - (x - root) * tanS)
        val wsecs = ArrayList<Sec>()
        val steps = 6
        for (i in 0..steps) {
            val u = i.toDouble() / steps; val x = root + u * s.wSpan
            val chord = if (s.delta) s.wRoot + (s.wTip - s.wRoot) * u.pow(0.8) else s.wRoot + (s.wTip - s.wRoot) * u
            val le = if (s.delta) V3(x, s.wY, s.wZ - (x - root) * tanS) else wingLE(x)
            wsecs.add(Sec(le, dirC, up, chord, s.wThick * (1 - 0.35 * u)))
        }
        // fillet into the fuselage
        wsecs.add(0, Sec(wsecs[0].le.clone().add(V3(-root * 0.9, 0.0, s.wRoot * 0.08)), dirC, up, s.wRoot * 1.12, s.wThick))
        val last = wsecs.last()
        when (s.winglet) {
            "blended", "sharklet" -> {
                val h = s.wingletH; val k = if (s.winglet == "blended") 4 else 2
                for (i in 1..k) {
                    val a = (PI / 2) * i / k * 0.92
                    val bend = if (s.winglet == "blended") 0.035 else 0.012
                    val le = last.le.clone().add(V3(bend * sin(a) + 0.002, (h * (i.toDouble() / k)).let { it * sin(a).coerceAtLeast(0.3) }, -h * 0.55 * i / k))
                    val nx = V3(-sin(a), cos(a), 0.0)
                    wsecs.add(Sec(le, dirC, nx, last.chord * (1 - 0.45 * i / k), last.t))
                }
            }
            "raked" -> {
                for (i in 1..2) { val le = last.le.clone().add(V3(0.05 * i, 0.004 * i, -0.06 * i)); wsecs.add(Sec(le, dirC, up, last.chord * (1 - 0.38 * i), last.t)) }
            }
        }
        val tipX = wsecs.last().le.x
        o.surface(wsecs) { p, _ -> if (s.winglet != "none" && p.x > tipX - 0.002 - (if (s.winglet == "raked") 0.1 else 0.0) && p.x > root + s.wSpan - 0.004) wlMat else wingMat }
        // nav light at the tip
        val tipP = wsecs.last().le.clone().add(V3(0.0, 0.004, -wsecs.last().chord * 0.2))
        val nl = Meshes.sphere(0.008, 8, 6)
        for (k in 0 until nl.count) o.v(V3(nl.pos[k * 3] + tipP.x, nl.pos[k * 3 + 1] + tipP.y, nl.pos[k * 3 + 2] + tipP.z), V3(nl.nor[k * 3], nl.nor[k * 3 + 1], nl.nor[k * 3 + 2]), Mat(0xff3344, unlit = true))
        val wingEnd = o.f.size
        mirror(o, wingStart)
        // left wing (+x) red, right wing (mirrored, -x) green, like real aircraft
        recolorUnlit(o, wingEnd, 0x33ff77)

        // ---- tail
        val tailMat = Mat(s.tailColor, 80f, 0x8899aa)
        val finRootZ = zT + s.finChord * 1.05 + 0.02; val topY = cyAt(finRootZ) + radAt(finRootZ) * 0.7
        val tanF = tan(s.finSweep * D)
        val side = V3(1.0, 0.0, 0.0)
        when (s.tail) {
            "V" -> {
                for (sg in intArrayOf(1, -1)) {
                    val dir = V3(0.70 * sg, 0.71, 0.0).normalize(); val nrm = V3(-dir.y * sg, dir.x * sg, 0.0).let { V3(dir.y, -dir.x, 0.0) }
                    val secs = (0..3).map { i -> val u = i / 3.0; Sec(V3(0.0, topY, finRootZ).addScaled(dir, u * s.finH).add(V3(0.0, 0.0, -u * s.finH * tanF)), dirC, nrm, s.finChord * (1 - 0.45 * u), 0.10) }
                    o.surface(secs) { _, _ -> tailMat }
                }
            }
            else -> {
                val finSecs = (0..4).map { i -> val u = i / 4.0; Sec(V3(0.0, topY + u * s.finH, finRootZ - u * s.finH * tanF), dirC, side, s.finChord * (1 - 0.42 * u), 0.10) }
                o.surface(finSecs) { p, _ -> if (s.finTipColor != null && p.y > topY + s.finH * 0.62) Mat(s.finTipColor, 80f, 0x8899aa) else tailMat }
                val stabY = when (s.tail) { "T" -> topY + s.finH * 0.97; "cruciform" -> topY + s.finH * 0.45; else -> cyAt(zT + 0.08) + 0.0 }
                val stabZ = when (s.tail) { "T" -> finRootZ - s.finH * tanF - 0.005; "cruciform" -> finRootZ - s.finH * 0.45 * tanF - 0.01; else -> zT + s.stabChord + 0.05 }
                val st = o.f.size
                val stabSecs = (0..3).map { i -> val u = i / 3.0; Sec(V3(0.006 + u * s.stabSpan, stabY + u * 0.01, stabZ - u * s.stabSpan * 0.45), dirC, up, s.stabChord * (1 - 0.4 * u) * 1.3, 0.09) }
                o.surface(stabSecs) { _, _ -> if (s.tail == "T") tailMat else white }
                mirror(o, st)
            }
        }
        // ---- engines
        val engMat = Mat(s.engColor, 80f, 0x99a2ad); val dark = Mat(0x1b2029, 30f); val lip = Mat(s.lipColor, 90f, 0xaaaaaa)
        fun nacelle(c: V3, len: Double, r: Double) {
            val prof = listOf(P2(r * 0.70, len * 0.5), P2(r * 0.95, len * 0.49), P2(r, len * 0.4), P2(r, len * 0.05), P2(r * 0.88, -len * 0.4), P2(r * 0.74, -len * 0.5))
            val rows = prof.map { q -> (0 until 28).map { a -> val ang = 2 * PI * a / 28; V3(c.x + sin(ang) * q.x, c.y + cos(ang) * q.x, c.z + q.y) } }
            o.grid(rows, true, false, false) { p, _ -> if (p.z > c.z + len * (if (s.lipColor != 0xd8dee5) 0.30 else 0.46)) lip else engMat }
            // dark inlet and exhaust with a cone
            fun disc(z: Double, rr: Double, front: Boolean) {
                val n = V3(0.0, 0.0, if (front) 1.0 else -1.0)
                for (a in 0 until 28) { val a0 = 2 * PI * a / 28; val a1 = 2 * PI * (a + 1) / 28
                    for (p in listOf(V3(c.x, c.y, z), V3(c.x + sin(a0) * rr, c.y + cos(a0) * rr, z), V3(c.x + sin(a1) * rr, c.y + cos(a1) * rr, z))) o.v(p, n, dark) }
            }
            disc(c.z + len * 0.47, r * 0.72, true); disc(c.z - len * 0.47, r * 0.75, false)
            val cone = listOf(P2(r * 0.42, -len * 0.47), P2(r * 0.25, -len * 0.56), P2(0.001, -len * 0.62))
            o.grid(cone.map { q -> (0 until 16).map { a -> val ang = 2 * PI * a / 16; V3(c.x + sin(ang) * q.x, c.y + cos(ang) * q.x, c.z + q.y) } }, true, false, false) { _, _ -> engMat }
        }
        when (s.engines) {
            "rear", "trijet" -> {
                val st = o.f.size
                val c = V3(s.engOut, cyAt(s.engZ) + radAt(s.engZ) * 0.35, s.engZ)
                nacelle(c, s.engLen, s.engR)
                o.surface((0..2).map { i -> val u = i / 2.0; Sec(V3(radAt(s.engZ) * 0.6 + u * (s.engOut - s.engR * 0.6 - radAt(s.engZ) * 0.6), c.y - 0.004, s.engZ + s.engLen * 0.25), dirC, up, s.engLen * 0.55, 0.12) }) { _, _ -> white }
                mirror(o, st)
                if (s.engines == "trijet") {   // centre engine at the base of the fin
                    nacelle(V3(0.0, cyAt(s.engZ - 0.04) + radAt(s.engZ - 0.04) * 0.95 + s.engR * 0.55, s.engZ - 0.06), s.engLen * 0.9, s.engR * 0.95)
                }
            }
            "overwing" -> {
                val st = o.f.size
                val x = root + s.wSpan * 0.36; val le = wingLE(x)
                val c = V3(x, le.y + s.wRoot * s.wThick * 0.5 + s.engR + 0.03, le.z - s.wRoot * 0.55)
                nacelle(c, s.engLen, s.engR)
                o.surface((0..1).map { i -> Sec(V3(x - 0.012 + i * 0.024, c.y - s.engR * 0.6, c.z + s.engLen * 0.15), dirC, side, s.engLen * 0.45, 0.25) }) { _, _ -> white }
                mirror(o, st)
            }
            "top" -> {
                val z = s.engZ; val c = V3(0.0, cyAt(z) + radAt(z) * 0.85 + s.engR * 0.55, z)
                nacelle(c, s.engLen, s.engR)
            }
        }
        // centre the model like the old jet (gear height / pivot): nothing else to do
        return o.f.toFloatArray()
    }

    internal fun recolorUnlit(o: Out, from: Int, hex: Int) {
        val c = lin(hex); val n = (o.f.size - from) / STRIDE
        for (k in 0 until n) { val b = from + k * STRIDE; if (o.f[b + 13] > 0.5f) { o.f[b + 6] = c[0]; o.f[b + 7] = c[1]; o.f[b + 8] = c[2] } }
    }
}
