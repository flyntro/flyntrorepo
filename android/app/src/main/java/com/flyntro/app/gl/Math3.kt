package com.flyntro.app.gl

import kotlin.math.*

/** Small double-precision 3D vector (same conventions as three.js Vector3). */
class V3(@JvmField var x: Double = 0.0, @JvmField var y: Double = 0.0, @JvmField var z: Double = 0.0) {
    fun set(a: Double, b: Double, c: Double): V3 { x = a; y = b; z = c; return this }
    fun copy(v: V3): V3 { x = v.x; y = v.y; z = v.z; return this }
    fun clone() = V3(x, y, z)
    fun add(v: V3): V3 { x += v.x; y += v.y; z += v.z; return this }
    fun sub(v: V3): V3 { x -= v.x; y -= v.y; z -= v.z; return this }
    fun mul(s: Double): V3 { x *= s; y *= s; z *= s; return this }
    fun addScaled(v: V3, s: Double): V3 { x += v.x * s; y += v.y * s; z += v.z * s; return this }
    fun dot(v: V3) = x * v.x + y * v.y + z * v.z
    fun lengthSq() = x * x + y * y + z * z
    fun length() = sqrt(lengthSq())
    fun normalize(): V3 { val l = length(); if (l > 0) { x /= l; y /= l; z /= l }; return this }
    fun setLength(l: Double): V3 { normalize(); return mul(l) }
    fun negate(): V3 { x = -x; y = -y; z = -z; return this }
    fun lerp(v: V3, t: Double): V3 { x += (v.x - x) * t; y += (v.y - y) * t; z += (v.z - z) * t; return this }
    fun cross(v: V3): V3 = crossVectors(this.clone(), v)
    fun crossVectors(a: V3, b: V3): V3 { val ax = a.x; val ay = a.y; val az = a.z; val bx = b.x; val by = b.y; val bz = b.z
        x = ay * bz - az * by; y = az * bx - ax * bz; z = ax * by - ay * bx; return this }
    fun distanceTo(v: V3): Double { val dx = x - v.x; val dy = y - v.y; val dz = z - v.z; return sqrt(dx * dx + dy * dy + dz * dz) }
    /** rotate around a unit axis by an angle (Rodrigues) */
    fun applyAxisAngle(axis: V3, ang: Double): V3 {
        val c = cos(ang); val s = sin(ang); val d = dot(axis)
        val cx = axis.y * z - axis.z * y; val cy = axis.z * x - axis.x * z; val cz = axis.x * y - axis.y * x
        val nx = x * c + cx * s + axis.x * d * (1 - c); val ny = y * c + cy * s + axis.y * d * (1 - c); val nz = z * c + cz * s + axis.z * d * (1 - c)
        x = nx; y = ny; z = nz; return this
    }
    override fun toString() = "($x, $y, $z)"
}

const val D = PI / 180.0
const val R_KM = 6371.0

fun ll2v(lat: Double, lng: Double, r: Double = 1.0): V3 {
    val phi = (90 - lat) * D; val th = (lng + 180) * D
    return V3(-r * sin(phi) * cos(th), r * cos(phi), r * sin(phi) * sin(th))
}

data class LatLng(val lat: Double, val lng: Double)

fun v2ll(v: V3): LatLng {
    val n = v.clone().normalize()
    val lat = 90 - acos(n.y.coerceIn(-1.0, 1.0)) / D
    var lng = atan2(n.z, -n.x) / D - 180
    if (lng < -180) lng += 360; if (lng >= 180) lng -= 360
    return LatLng(lat, lng)
}

fun clamp(x: Double, a: Double, b: Double) = max(a, min(b, x))
fun smooth(x0: Double): Double { val x = clamp(x0, 0.0, 1.0); return x * x * (3 - 2 * x) }
fun angDist(a: V3, b: V3) = acos(clamp(a.dot(b), -1.0, 1.0))

/** move a point toward another one along the globe, never through it */
fun sphereLerp(a: V3, b: V3, t: Double): V3 {
    val la = a.length(); val lb = b.length()
    if (la < 1e-6 || lb < 1e-6) return a.lerp(b, t)
    val d = a.clone().mul(1 / la).lerp(b.clone().mul(1 / lb), t)
    if (d.lengthSq() < 1e-8) return a.lerp(b, t)
    return a.copy(d.normalize().mul(la + (lb - la) * t))
}

/** Column-major 4x4 matrix in doubles (like three.js Matrix4.elements). */
class M4(@JvmField val e: DoubleArray = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0)) {
    fun identity(): M4 { e.fill(0.0); e[0] = 1.0; e[5] = 1.0; e[10] = 1.0; e[15] = 1.0; return this }
    fun copy(m: M4): M4 { System.arraycopy(m.e, 0, e, 0, 16); return this }
    fun mul(b: M4): M4 = M4().multiply(this, b)
    fun multiply(a: M4, b: M4): M4 {
        val ae = a.e; val be = b.e; val r = DoubleArray(16)
        for (c in 0 until 4) for (rr in 0 until 4) {
            var s = 0.0
            for (k in 0 until 4) s += ae[k * 4 + rr] * be[c * 4 + k]
            r[c * 4 + rr] = s
        }
        System.arraycopy(r, 0, e, 0, 16); return this
    }
    fun toFloat(out: FloatArray = FloatArray(16)): FloatArray { for (i in 0 until 16) out[i] = e[i].toFloat(); return out }

    /** p (x,y,z,1) -> NDC (three.js Vector3.project) ; returns w */
    fun project(v: V3, out: V3): Double {
        val x = v.x; val y = v.y; val z = v.z
        val w = e[3] * x + e[7] * y + e[11] * z + e[15]
        out.set((e[0] * x + e[4] * y + e[8] * z + e[12]) / w, (e[1] * x + e[5] * y + e[9] * z + e[13]) / w, (e[2] * x + e[6] * y + e[10] * z + e[14]) / w)
        return w
    }
    fun transformPoint(v: V3): V3 {
        val x = v.x; val y = v.y; val z = v.z
        return V3(e[0] * x + e[4] * y + e[8] * z + e[12], e[1] * x + e[5] * y + e[9] * z + e[13], e[2] * x + e[6] * y + e[10] * z + e[14])
    }
    fun transformDir(v: V3): V3 {
        val x = v.x; val y = v.y; val z = v.z
        return V3(e[0] * x + e[4] * y + e[8] * z, e[1] * x + e[5] * y + e[9] * z, e[2] * x + e[6] * y + e[10] * z)
    }

    companion object {
        fun perspective(fovYDeg: Double, aspect: Double, near: Double, far: Double): M4 {
            val f = 1.0 / tan(fovYDeg * D / 2); val m = M4(DoubleArray(16))
            m.e[0] = f / aspect; m.e[5] = f; m.e[10] = (far + near) / (near - far); m.e[11] = -1.0; m.e[14] = 2 * far * near / (near - far)
            return m
        }
        /** view matrix (inverse of the camera's world matrix), camera looks down -z like three.js */
        fun lookAt(eye: V3, target: V3, up: V3): M4 {
            val zA = eye.clone().sub(target); if (zA.lengthSq() < 1e-30) zA.z = 1.0; zA.normalize()
            var xA = up.clone().cross(zA)
            if (xA.lengthSq() < 1e-20) { // up parallel to view: nudge like three.js
                val z2 = zA.clone(); if (abs(up.z) == 1.0) z2.x += 1e-4 else z2.z += 1e-4; z2.normalize(); xA = up.clone().cross(z2)
            }
            xA.normalize(); val yA = zA.clone().cross(xA)
            val m = M4()
            m.e[0] = xA.x; m.e[4] = xA.y; m.e[8] = xA.z
            m.e[1] = yA.x; m.e[5] = yA.y; m.e[9] = yA.z
            m.e[2] = zA.x; m.e[6] = zA.y; m.e[10] = zA.z
            m.e[12] = -xA.dot(eye); m.e[13] = -yA.dot(eye); m.e[14] = -zA.dot(eye)
            return m
        }
        fun translation(x: Double, y: Double, z: Double) = M4().also { it.e[12] = x; it.e[13] = y; it.e[14] = z }
        fun scale(x: Double, y: Double, z: Double) = M4().also { it.e[0] = x; it.e[5] = y; it.e[10] = z }
        fun rotX(a: Double) = M4().also { val c = cos(a); val s = sin(a); it.e[5] = c; it.e[6] = s; it.e[9] = -s; it.e[10] = c }
        fun rotY(a: Double) = M4().also { val c = cos(a); val s = sin(a); it.e[0] = c; it.e[2] = -s; it.e[8] = s; it.e[10] = c }
        fun rotZ(a: Double) = M4().also { val c = cos(a); val s = sin(a); it.e[0] = c; it.e[1] = s; it.e[4] = -s; it.e[5] = c }
        /** basis columns x, y, z + position */
        fun basis(x: V3, y: V3, z: V3, p: V3) = M4(doubleArrayOf(x.x, x.y, x.z, 0.0, y.x, y.y, y.z, 0.0, z.x, z.y, z.z, 0.0, p.x, p.y, p.z, 1.0))
        /** three.js Object3D: T * R(euler XYZ) * S */
        fun trs(px: Double = 0.0, py: Double = 0.0, pz: Double = 0.0, rx: Double = 0.0, ry: Double = 0.0, rz: Double = 0.0, sx: Double = 1.0, sy: Double = 1.0, sz: Double = 1.0): M4 =
            translation(px, py, pz).mul(rotX(rx)).mul(rotY(ry)).mul(rotZ(rz)).mul(scale(sx, sy, sz))
    }
}
