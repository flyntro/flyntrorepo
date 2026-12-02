package com.flyntro.app.gl

import kotlin.math.*

/** Triangle soup with smooth / flat normals (positions + normals). */
class Geo {
    val pos = ArrayList<Double>()
    val nor = ArrayList<Double>()
    fun v(p: V3, n: V3) { pos.add(p.x); pos.add(p.y); pos.add(p.z); nor.add(n.x); nor.add(n.y); nor.add(n.z) }
    fun tri(a: V3, na: V3, b: V3, nb: V3, c: V3, nc: V3) { v(a, na); v(b, nb); v(c, nc) }
    fun flatTri(a: V3, b: V3, c: V3, outward: V3? = null) {
        var n = b.clone().sub(a).cross(c.clone().sub(a)); if (n.lengthSq() < 1e-30) n = V3(0.0, 1.0, 0.0)
        n.normalize(); if (outward != null && n.dot(outward) < 0) n.negate()
        tri(a, n, b, n, c, n)
    }
    val count get() = pos.size / 3
}

data class P2(val x: Double, val y: Double)

object Meshes {
    /** three.js LatheGeometry: profile (x = radius, y = height) turned around the y axis */
    fun lathe(prof: List<P2>, segments: Int, phiStart: Double = 0.0, phiLength: Double = 2 * PI): Geo {
        val g = Geo(); val n = prof.size
        val pn = Array(n) { i ->
            val a = prof[max(0, i - 1)]; val b = prof[min(n - 1, i + 1)]
            val dx = b.x - a.x; val dy = b.y - a.y; val l = hypot(dx, dy).takeIf { it > 0 } ?: 1.0
            P2(-dy / l, dx / l)
        }
        fun vert(i: Int, s: Int): Pair<V3, V3> {
            val phi = phiStart + s.toDouble() / segments * phiLength; val sp = sin(phi); val cp = cos(phi)
            return V3(prof[i].x * sp, prof[i].y, prof[i].x * cp) to V3(pn[i].x * sp, pn[i].y, pn[i].x * cp).normalize()
        }
        for (s in 0 until segments) for (i in 0 until n - 1) {
            val (a, na) = vert(i, s); val (b, nb) = vert(i + 1, s); val (c, nc) = vert(i + 1, s + 1); val (d, nd) = vert(i, s + 1)
            g.tri(a, na, b, nb, d, nd); g.tri(b, nb, c, nc, d, nd)
        }
        return g
    }

    /** three.js CylinderGeometry (y axis, top at +h/2) */
    fun cylinder(rTop: Double, rBot: Double, h: Double, radial: Int, open: Boolean = false, thetaStart: Double = 0.0, thetaLength: Double = 2 * PI): Geo {
        val g = Geo(); val slope = (rBot - rTop) / h
        fun pt(r: Double, y: Double, t: Double) = V3(r * sin(t), y, r * cos(t))
        fun nm(t: Double) = V3(sin(t), slope, cos(t)).normalize()
        for (s in 0 until radial) {
            val t0 = thetaStart + s.toDouble() / radial * thetaLength; val t1 = thetaStart + (s + 1).toDouble() / radial * thetaLength
            val a = pt(rTop, h / 2, t0); val b = pt(rBot, -h / 2, t0); val c = pt(rBot, -h / 2, t1); val d = pt(rTop, h / 2, t1)
            g.tri(a, nm(t0), b, nm(t0), d, nm(t1)); g.tri(b, nm(t0), c, nm(t1), d, nm(t1))
            if (!open) {
                val up = V3(0.0, 1.0, 0.0); val dn = V3(0.0, -1.0, 0.0)
                if (rTop > 0) g.tri(V3(0.0, h / 2, 0.0), up, a, up, d, up)
                if (rBot > 0) g.tri(V3(0.0, -h / 2, 0.0), dn, c, dn, b, dn)
            }
        }
        return g
    }

    /** three.js SphereGeometry */
    fun sphere(r: Double, ws: Int, hs: Int): Geo {
        val g = Geo()
        fun p(i: Int, j: Int): V3 { val u = i.toDouble() / ws; val v = j.toDouble() / hs
            return V3(-cos(u * 2 * PI) * sin(v * PI), cos(v * PI), sin(u * 2 * PI) * sin(v * PI)) }
        for (j in 0 until hs) for (i in 0 until ws) {
            val a = p(i, j); val b = p(i, j + 1); val c = p(i + 1, j + 1); val d = p(i + 1, j)
            g.tri(a.clone().mul(r), a, b.clone().mul(r), b, d.clone().mul(r), d)
            g.tri(b.clone().mul(r), b, c.clone().mul(r), c, d.clone().mul(r), d)
        }
        return g
    }

    fun box(w: Double, h: Double, d: Double): Geo {
        val g = Geo(); val x = w / 2; val y = h / 2; val z = d / 2
        val c = arrayOf(V3(-x, -y, -z), V3(x, -y, -z), V3(x, y, -z), V3(-x, y, -z), V3(-x, -y, z), V3(x, -y, z), V3(x, y, z), V3(-x, y, z))
        val faces = arrayOf(intArrayOf(0, 1, 2, 3), intArrayOf(4, 5, 6, 7), intArrayOf(0, 1, 5, 4), intArrayOf(3, 2, 6, 7), intArrayOf(0, 3, 7, 4), intArrayOf(1, 2, 6, 5))
        for (f in faces) {
            val ctr = V3(); for (k in f) ctr.add(c[k]); ctr.mul(0.25)
            g.flatTri(c[f[0]], c[f[1]], c[f[2]], ctr); g.flatTri(c[f[0]], c[f[2]], c[f[3]], ctr)
        }
        return g
    }

    /** three.js ExtrudeGeometry of a convex shape along +z, optional one-step bevel */
    fun extrude(shape: List<P2>, depth: Double, bevelT: Double = 0.0, bevelS: Double = 0.0): Geo {
        val g = Geo(); val n = shape.size
        var area = 0.0; for (i in 0 until n) { val a = shape[i]; val b = shape[(i + 1) % n]; area += a.x * b.y - b.x * a.y }
        val ccw = area > 0
        val cx = shape.sumOf { it.x } / n; val cy = shape.sumOf { it.y } / n
        // outline grown outward by the bevel size (miter offset)
        val grown = if (bevelS > 0) List(n) { i ->
            val p = shape[i]; val a = shape[(i + n - 1) % n]; val b = shape[(i + 1) % n]
            fun en(u: P2, v: P2): P2 { val dx = v.x - u.x; val dy = v.y - u.y; val l = hypot(dx, dy); return if (ccw) P2(dy / l, -dx / l) else P2(-dy / l, dx / l) }
            val n1 = en(a, p); val n2 = en(p, b); var mx = n1.x + n2.x; var my = n1.y + n2.y; val ml = hypot(mx, my); mx /= ml; my /= ml
            val k = bevelS / max(0.3, mx * n1.x + my * n1.y)
            P2(p.x + mx * k, p.y + my * k)
        } else shape
        val c3 = V3(cx, cy, depth / 2)
        fun ring(s: List<P2>, z: Double) = s.map { V3(it.x, it.y, z) }
        val rings = if (bevelT > 0 || bevelS > 0) listOf(ring(shape, -bevelT), ring(grown, 0.0), ring(grown, depth), ring(shape, depth + bevelT)) else listOf(ring(shape, 0.0), ring(shape, depth))
        for (r in 0 until rings.size - 1) for (i in 0 until n) {
            val a = rings[r][i]; val b = rings[r][(i + 1) % n]; val c = rings[r + 1][(i + 1) % n]; val d = rings[r + 1][i]
            val mid = a.clone().add(b).add(c).add(d).mul(0.25); val out = mid.clone().sub(V3(cx, cy, mid.z))
            if (r == 0 && rings.size == 4) out.z = -1.0; if (r == 2) out.z = 1.0
            g.flatTri(a, b, c, out); g.flatTri(a, c, d, out)
        }
        val bot = rings.first(); val top = rings.last()
        for (i in 1 until n - 1) {
            g.flatTri(bot[0], bot[i], bot[i + 1], V3(0.0, 0.0, -1.0))
            g.flatTri(top[0], top[i], top[i + 1], V3(0.0, 0.0, 1.0))
        }
        @Suppress("UNUSED_VARIABLE") val unused = c3
        return g
    }
}
