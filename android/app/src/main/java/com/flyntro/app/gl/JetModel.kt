package com.flyntro.app.gl

import kotlin.math.PI
import kotlin.math.pow

/** The private jet, same geometry as buildJet() in the web app. Baked into one vertex array:
 *  pos(3) normal(3) color(3, linear) specular(3, linear) shininess(1) unlit(1) = 14 floats per vertex. */
object JetModel {
    const val STRIDE = 14
    const val JET_SCALE = 0.0042

    private fun lin(hex: Int): FloatArray {
        fun c(v: Int): Float { val s = v / 255.0; return (if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)).toFloat() }
        return floatArrayOf(c((hex shr 16) and 255), c((hex shr 8) and 255), c(hex and 255))
    }

    class Mat(val color: Int, val shin: Float = 30f, val spec: Int = 0x111111, val unlit: Boolean = false)

    fun build(): FloatArray {
        val out = ArrayList<Float>(200000)
        fun add(g: Geo, m: Mat, t: M4) {
            val col = lin(m.color); val sp = lin(m.spec)
            // normal matrix = inverse transpose of the upper 3x3 (handles mirrored parts)
            val e = t.e
            val a = e[0]; val b = e[4]; val c = e[8]; val d = e[1]; val ee = e[5]; val f = e[9]; val gg = e[2]; val h = e[6]; val i = e[10]
            val det = a * (ee * i - f * h) - b * (d * i - f * gg) + c * (d * h - ee * gg)
            // inverse(M)^T
            val n00 = (ee * i - f * h) / det; val n01 = -(d * i - f * gg) / det; val n02 = (d * h - ee * gg) / det
            val n10 = -(b * i - c * h) / det; val n11 = (a * i - c * gg) / det; val n12 = -(a * h - b * gg) / det
            val n20 = (b * f - c * ee) / det; val n21 = -(a * f - c * d) / det; val n22 = (a * ee - b * d) / det
            for (k in 0 until g.count) {
                val p = t.transformPoint(V3(g.pos[k * 3], g.pos[k * 3 + 1], g.pos[k * 3 + 2]))
                val nx = g.nor[k * 3]; val ny = g.nor[k * 3 + 1]; val nz = g.nor[k * 3 + 2]
                val n = V3(n00 * nx + n01 * ny + n02 * nz, n10 * nx + n11 * ny + n12 * nz, n20 * nx + n21 * ny + n22 * nz).normalize()
                out.add(p.x.toFloat()); out.add(p.y.toFloat()); out.add(p.z.toFloat())
                out.add(n.x.toFloat()); out.add(n.y.toFloat()); out.add(n.z.toFloat())
                out.add(col[0]); out.add(col[1]); out.add(col[2])
                out.add(sp[0]); out.add(sp[1]); out.add(sp[2])
                out.add(m.shin); out.add(if (m.unlit) 1f else 0f)
            }
        }
        val white = Mat(0xf6f8fb, 90f, 0x8899aa)
        val navy = Mat(0x14244a, 60f)
        val gold = Mat(0xc9a24a, 80f)
        val metal = Mat(0x9aa6b4, 70f)
        val glass = Mat(0x0c1626, 140f, 0xffffff)
        val dark = Mat(0x222831)

        val prof = listOf(P2(0.0, 0.62), P2(0.02, 0.6), P2(0.045, 0.55), P2(0.065, 0.48), P2(0.078, 0.38), P2(0.082, 0.25), P2(0.082, -0.1), P2(0.075, -0.25), P2(0.058, -0.38), P2(0.035, -0.48), P2(0.012, -0.53), P2(0.0, -0.54))
        add(Meshes.lathe(prof, 28), white, M4.trs(rx = PI / 2))
        add(Meshes.cylinder(0.0835, 0.0835, 0.5, 28, true, -PI * 0.4, PI * 0.8), navy, M4.trs(pz = 0.05, rx = PI / 2))
        add(Meshes.cylinder(0.0838, 0.0838, 0.52, 28, true, PI / 2 - 0.1325, 0.025), gold, M4.trs(pz = 0.05, rx = PI / 2))
        add(Meshes.cylinder(0.0838, 0.0838, 0.52, 28, true, -PI / 2 + 0.1075, 0.025), gold, M4.trs(pz = 0.05, rx = PI / 2))
        // cockpit windshield
        fun radAt(z: Double): Double { for (k in 0 until prof.size - 1) { val p = prof[k]; val q = prof[k + 1]; if (z <= p.y && z >= q.y) return q.x + (p.x - q.x) * (z - q.y) / (p.y - q.y) }; return 0.0 }
        val wsPts = (0..8).map { k -> val z = 0.36 + k * 0.02; P2(radAt(z) * 1.012 + 0.0015, z) }
        add(Meshes.lathe(wsPts, 24, PI - 0.62, 1.24), glass, M4.trs(rx = PI / 2))
        // cabin windows
        val winG = Meshes.sphere(0.012, 10, 8)
        for (i in 0 until 6) for (s in intArrayOf(1, -1)) add(winG, glass, M4.trs(s * 0.0805, 0.022, 0.26 - i * 0.07, sx = 0.5, sy = 1.0, sz = 1.3))
        // wings with winglets
        val wingGeo = Meshes.extrude(listOf(P2(0.0, 0.1), P2(0.5, -0.1), P2(0.52, -0.17), P2(0.48, -0.19), P2(0.0, -0.12)), 0.018, 0.004, 0.004)
        for (s in intArrayOf(1, -1)) {
            add(wingGeo, white, M4.trs(0.0, -0.04, 0.02, rx = PI / 2, sx = s.toDouble()))
            add(Meshes.box(0.01, 0.09, 0.07), navy, M4.trs(s * 0.505, 0.0, -0.13, rx = -0.35))
        }
        // T-tail
        add(Meshes.extrude(listOf(P2(0.0, 0.0), P2(0.16, 0.0), P2(0.08, 0.24), P2(-0.02, 0.24)), 0.014), navy, M4.trs(-0.007, 0.05, -0.32, ry = PI / 2))
        val hGeo = Meshes.extrude(listOf(P2(0.0, 0.04), P2(0.2, -0.04), P2(0.2, -0.09), P2(0.0, -0.06)), 0.012)
        for (s in intArrayOf(1, -1)) add(hGeo, white, M4.trs(0.0, 0.296, -0.49, rx = PI / 2, sx = s.toDouble()))
        // rear engines
        for (s in intArrayOf(1, -1)) {
            add(Meshes.cylinder(0.042, 0.036, 0.2, 18), metal, M4.trs(s * 0.14, 0.05, -0.3, rx = PI / 2))
            add(Meshes.cylinder(0.03, 0.03, 0.01, 18), dark, M4.trs(s * 0.14, 0.05, -0.198, rx = PI / 2))
            add(Meshes.box(0.07, 0.015, 0.08), white, M4.trs(s * 0.09, 0.045, -0.3))
        }
        // nav lights
        val nl = Meshes.sphere(0.008, 8, 6)
        add(nl, Mat(0xff3344, unlit = true), M4.trs(0.505, 0.045, -0.14))
        add(nl, Mat(0x33ff77, unlit = true), M4.trs(-0.505, 0.045, -0.14))
        return out.toFloatArray()
    }
}
