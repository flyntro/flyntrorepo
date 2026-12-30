package com.flyntro.app.data

import android.content.Context
import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Is there exactly one clear face in a photo? (owner, 2026-12-30) Runs on the phone, nothing is sent anywhere and nobody is recognised.
 * The net is YuNet (OpenCV Zoo, face_detection_yunet_2023mar, MIT licence, assets/face-yunet-LICENSE.txt); the asset holds its weights in the
 * order they are used here. The web does the same steps with the same numbers: lib/face-1.js.
 */
object FaceCheck {
    /** score and box in parts of the picture */
    class Face(val s: Float, val x: Float, val y: Float, val w: Float, val h: Float)
    private class M(val a: FloatArray, val c: Int, val w: Int, val h: Int)

    private fun weights(ctx: Context): FloatArray = ctx.assets.open("face-yunet-2023mar.bin").use { it.readBytes() }.let { b ->
        FloatArray(b.size / 4).also { ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it) }
    }
    /** "" = one clear face, "none" = no clear face, "many" = more people */
    fun check(ctx: Context, b: Bitmap): String = verdict(faces(ctx, b), b.width, b.height)

    /** small faces far behind the person do not count */
    fun verdict(f: List<Face>, w0: Int, h0: Int): String {
        val m = max(w0, h0).toFloat(); fun size(p: Face) = p.w * w0 / m
        val big = f.filter { it.s >= 0.8f && size(it) >= 0.045f }.maxByOrNull { size(it) } ?: return "none"
        return if (f.any { it !== big && it.s >= 0.7f && size(it) >= 0.045f && size(it) >= size(big) / 2 }) "many" else ""
    }
    fun faces(ctx: Context, bmp: Bitmap): List<Face> {
        val w0 = bmp.width; val h0 = bmp.height; val d = IntArray(w0 * h0); bmp.getPixels(d, 0, w0, 0, 0, w0, h0)
        return Net(weights(ctx)).run(d, w0, h0)
    }

    private class Net(private val wt: FloatArray) {
        private var at = 0
        private fun take(n: Int) = at.also { at += n }
        private fun relu(t: M): M { val a = t.a; for (i in a.indices) if (a[i] < 0f) a[i] = 0f; return t }

        /** 3x3, every second pixel, 3 -> 16 */
        private fun first(inp: FloatArray, w: Int, h: Int): M {
            val k = take(16 * 27); val b = take(16); val w2 = w / 2; val h2 = h / 2; val a = FloatArray(16 * w2 * h2)
            for (c in 0 until 16) for (y in 0 until h2) for (x in 0 until w2) {
                var s = wt[b + c]
                for (i in 0 until 3) for (v in 0 until 3) {
                    val yy = 2 * y + v - 1; if (yy < 0 || yy >= h) continue
                    for (u in 0 until 3) { val xx = 2 * x + u - 1; if (xx in 0 until w) s += wt[k + c * 27 + i * 9 + v * 3 + u] * inp[(i * h + yy) * w + xx] }
                }
                a[(c * h2 + y) * w2 + x] = s
            }
            return relu(M(a, 16, w2, h2))
        }
        /** 1x1 over all channels, then 3x3 in each channel */
        private fun unit(t: M, co: Int): M {
            val n = t.w * t.h; val ci = t.c; val k = take(co * ci); val b = take(co); val m = FloatArray(co * n); val src = t.a
            for (o in 0 until co) {
                val q = o * n; java.util.Arrays.fill(m, q, q + n, wt[b + o])
                for (i in 0 until ci) { val f = wt[k + o * ci + i]; val s = i * n; for (j in 0 until n) m[q + j] += f * src[s + j] }
            }
            val dk = take(co * 9); val e = take(co); val a = FloatArray(co * n); val cw = t.w; val ch = t.h
            for (o in 0 until co) for (v in 0 until 3) for (u in 0 until 3) {
                val f = wt[dk + o * 9 + v * 3 + u]; val off = (v - 1) * cw + u - 1; val x0 = max(0, 1 - u); val x1 = min(cw, cw + 1 - u)
                for (y in max(0, 1 - v) until min(ch, ch + 1 - v)) { val l = o * n + y * cw; for (x in l + x0 until l + x1) a[x] += f * m[x + off] }
            }
            for (o in 0 until co) { val f = wt[e + o]; for (j in o * n until o * n + n) a[j] += f }
            return M(a, co, cw, ch)
        }
        private fun ru(t: M, co: Int) = relu(unit(t, co))
        private fun pool(t: M): M {
            val w2 = t.w / 2; val h2 = t.h / 2; val a = FloatArray(t.c * w2 * h2); var o = 0
            for (c in 0 until t.c) for (y in 0 until h2) for (x in 0 until w2) { val p = (c * t.h + 2 * y) * t.w + 2 * x; a[o++] = max(max(t.a[p], t.a[p + 1]), max(t.a[p + t.w], t.a[p + t.w + 1])) }
            return M(a, t.c, w2, h2)
        }
        private fun upAdd(t: M, s: M): M {
            val a = FloatArray(t.a.size); var o = 0
            for (c in 0 until t.c) for (y in 0 until t.h) for (x in 0 until t.w) { a[o] = t.a[o] + s.a[(c * s.h + (y shr 1)) * s.w + (x shr 1)]; o++ }
            return M(a, t.c, t.w, t.h)
        }
        fun run(d: IntArray, w0: Int, h0: Int): List<Face> {
            // the picture made smaller (every pixel is the average of the area under it) so that its longest side is 320; black up to a multiple of 32
            val k = min(1.0, 320.0 / max(w0, h0)); val iw = max(1, floor(w0 * k + 0.5).toInt()); val ih = max(1, floor(h0 * k + 0.5).toInt())
            val w = ceil(iw / 32.0).toInt() * 32; val h = ceil(ih / 32.0).toInt() * 32; val inp = FloatArray(3 * w * h)
            for (y in 0 until ih) {
                val y0 = y * h0 / ih; val y1 = max(y0 + 1, (y + 1) * h0 / ih)
                for (x in 0 until iw) {
                    val x0 = x * w0 / iw; val x1 = max(x0 + 1, (x + 1) * w0 / iw); var r = 0; var g = 0; var b = 0
                    for (j in y0 until y1) for (i in x0 until x1) { val c = d[j * w0 + i]; r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255 }
                    val n = ((y1 - y0) * (x1 - x0)).toFloat(); val o = y * w + x; inp[o] = b / n; inp[o + w * h] = g / n; inp[o + 2 * w * h] = r / n   // (blue, green, red)
                }
            }
            var t = pool(ru(first(inp, w, h), 16)); t = ru(ru(t, 16), 32); t = pool(ru(ru(t, 32), 64))
            val a8 = ru(ru(t, 64), 64); val a16 = ru(ru(pool(a8), 64), 64); val a32 = ru(ru(pool(a16), 64), 64)
            val f32 = ru(a32, 64); val f16 = ru(upAdd(a16, f32), 64); val f8 = ru(upAdd(a8, f16), 64); val l = listOf(f8, f16, f32)
            val cls = l.map { unit(it, 1) }; val box = l.map { unit(it, 4) }; val obj = l.map { unit(it, 1) }; fun sg(v: Float) = 1f / (1f + exp(-v))
            val all = ArrayList<Face>()
            l.forEachIndexed { i, m ->
                val st = 8 shl i; val n = m.w * m.h; val b = box[i].a
                for (j in 0 until n) {
                    val s = sqrt(sg(cls[i].a[j]) * sg(obj[i].a[j])); if (s < 0.6f) continue
                    val bw = exp(b[2 * n + j]) * st; val bh = exp(b[3 * n + j]) * st
                    all += Face(s, ((j % m.w + b[j]) * st - bw / 2) / iw, ((j / m.w + b[n + j]) * st - bh / 2) / ih, bw / iw, bh / ih)
                }
            }
            val out = ArrayList<Face>()   // (the same face found several times counts once)
            for (p in all.sortedByDescending { it.s }) if (out.none { q ->
                    val x = min(p.x + p.w, q.x + q.w) - max(p.x, q.x); val y = min(p.y + p.h, q.y + q.h) - max(p.y, q.y); val i = if (x > 0 && y > 0) x * y else 0f
                    i / (p.w * p.h + q.w * q.h - i) > 0.3f }) out += p
            return out
        }
    }
}
