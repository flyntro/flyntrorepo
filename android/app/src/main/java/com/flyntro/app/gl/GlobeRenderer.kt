package com.flyntro.app.gl

import android.content.Context
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.zip.GZIPInputStream
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

/** Draws the globe exactly like the web app's three.js scene: SDF land texture, day/night shader, borders, stars, sun, markers, contrail and the jet. */
class GlobeRenderer(private val ctx: Context, val world: World, private val onReady: () -> Unit) : GLSurfaceView.Renderer {
    var densityDp = 1f
    private var wPx = 1; private var hPx = 1
    private val labels = Labels()
    private var sprites: LabelSprites? = null
    @Volatile var topInsetDp = 0f
    /** space at the bottom the names keep clear of: the dock while it is shown, the gesture bar otherwise (dp) */
    @Volatile var bottomDp = 24f
    /** bottom of the city name / chips at the top (dp from the screen top; 0 = hidden): names stay below it */
    @Volatile var chipsDp = 0f
    private var lastNs = 0L
    private var framesDrawn = 0
    @Volatile var landReady = false
    /** true while something on the globe moves (camera, jet, contrail, names fading): GlobeView then draws every frame, otherwise about once a second */
    @Volatile var busy = true
    /** keep drawing every frame until this time (SystemClock.uptimeMillis), after a touch or a change from the app */
    @Volatile var wakeUntil = 0L
    private val sig = DoubleArray(40); private var stillFrames = 0

    // programs
    private var pEarth = 0; private var pLine = 0; private var pStar = 0; private var pSun = 0; private var pMark = 0; private var pTrail = 0; private var pJet = 0
    private var earthVbo = 0; private var earthIbo = 0; private var earthCount = 0; private var landTex = 0
    private var borderVbo = 0; private var borderCount = 0
    private var starVbo = 0; private val STARS = 2200
    private var quadVbo = 0
    private var jetVbo = 0; private var jetCount = 0
    private var trailVbo = 0
    private val trailData = FloatArray((World.TRAIL + 2) * 2 * 7)
    private val trailBuf: FloatBuffer = ByteBuffer.allocateDirect(trailData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        glClearColor(0.0118f, 0.0314f, 0.0627f, 1f)   // #030810
        locs.clear()
        pEarth = GlUtil.program(EARTH_VS, EARTH_FS)
        pLine = GlUtil.program(LINE_VS, LINE_FS)
        pStar = GlUtil.program(STAR_VS, STAR_FS)
        pSun = GlUtil.program(SUN_VS, SUN_FS)
        pMark = GlUtil.program(MARK_VS, MARK_FS)
        pTrail = GlUtil.program(TRAIL_VS, TRAIL_FS)
        pJet = GlUtil.program(JET_VS, JET_FS)
        buildEarth(); buildStars(); buildBorders(); buildLand()
        quadVbo = GlUtil.vbo(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        val jet = Hawker.build(); jetCount = jet.size / JetDesigns.STRIDE; jetVbo = GlUtil.vbo(jet)
        setJetUniforms()
        val b = IntArray(1); glGenBuffers(1, b, 0); trailVbo = b[0]
        glBindBuffer(GL_ARRAY_BUFFER, trailVbo); glBufferData(GL_ARRAY_BUFFER, trailData.size * 4, null, GL_DYNAMIC_DRAW)
        sprites = LabelSprites(densityDp)
        landReady = true
        lastNs = 0L; framesDrawn = 0
    }

    /** windows, door, cheatlines and seams of the jet (see Hawker.uniforms): set once per GL context */
    private fun setJetUniforms() {
        val u = Hawker.uniforms
        glUseProgram(pJet)
        glUniform2fv(glGetUniformLocation(pJet, "uQ"), 64, u.quad, 0); glUniform1fv(glGetUniformLocation(pJet, "uQR"), 16, u.quadR, 0)
        glUniform2fv(glGetUniformLocation(pJet, "uQT"), 16, u.quadT, 0); glUniform1i(glGetUniformLocation(pJet, "uNQ"), u.nQuad)
        glUniform4fv(glGetUniformLocation(pJet, "uS"), 16, u.seg, 0); glUniform1fv(glGetUniformLocation(pJet, "uSW"), 16, u.segW, 0)
        glUniform1fv(glGetUniformLocation(pJet, "uSC"), 16, u.segC, 0); glUniform1i(glGetUniformLocation(pJet, "uNS"), u.nSeg)
        glUniform2fv(glGetUniformLocation(pJet, "uSeam"), 1, u.seam, 0); glUniform1f(glGetUniformLocation(pJet, "uPost"), u.post)
    }

    private fun buildEarth() {
        val ws = 256; val hs = 192; val n = (ws + 1) * (hs + 1); val v = FloatArray(n * 5)
        var k = 0
        for (j in 0..hs) for (i in 0..ws) {
            val u = i.toDouble() / ws; val vv = j.toDouble() / hs
            v[k++] = (-cos(u * 2 * PI) * sin(vv * PI)).toFloat(); v[k++] = cos(vv * PI).toFloat(); v[k++] = (sin(u * 2 * PI) * sin(vv * PI)).toFloat()
            v[k++] = u.toFloat(); v[k++] = (1 - vv).toFloat()
        }
        val idx = ShortArray(ws * hs * 6); var q = 0
        for (j in 0 until hs) for (i in 0 until ws) {
            val a = j * (ws + 1) + i; val b = a + ws + 1; val c = b + 1; val d = a + 1
            idx[q++] = a.toShort(); idx[q++] = b.toShort(); idx[q++] = d.toShort(); idx[q++] = b.toShort(); idx[q++] = c.toShort(); idx[q++] = d.toShort()
        }
        earthVbo = GlUtil.vbo(v); earthIbo = GlUtil.ibo(idx); earthCount = idx.size
    }

    /** the build tools store "x.gz" assets unpacked as "x"; read whichever is there */
    private fun asset(name: String): ByteArray = try { ctx.assets.open(name).use { it.readBytes() } } catch (e: java.io.IOException) {
        GZIPInputStream(ctx.assets.open("$name.gz"), 1 shl 16).use { it.readBytes() } }

    private fun buildLand() {
        val bytes = asset("land_sdf.bin")
        val buf = ByteBuffer.allocateDirect(bytes.size).put(bytes); buf.position(0)
        val t = IntArray(1); glGenTextures(1, t, 0); landTex = t[0]
        glBindTexture(GL_TEXTURE_2D, landTex)
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, 4096, 2048, 0, GL_RED, GL_UNSIGNED_BYTE, buf)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR)
        glGenerateMipmap(GL_TEXTURE_2D)
        val ext = glGetString(GL_EXTENSIONS) ?: ""
        if (ext.contains("GL_EXT_texture_filter_anisotropic")) {
            val mx = FloatArray(1); glGetFloatv(0x84FF, mx, 0); glTexParameterf(GL_TEXTURE_2D, 0x84FE, min(8f, mx[0]))
        }
    }

    private fun buildBorders() {
        val bytes = asset("borders.bin")
        val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer(); val a = FloatArray(fb.remaining()); fb.get(a)
        borderCount = a.size / 3; borderVbo = GlUtil.vbo(a)
    }

    private fun buildStars() {
        val r = java.util.Random(7); val a = FloatArray(STARS * 3)
        for (i in 0 until STARS) {
            // three.js randomDirection: uniform on the sphere
            val u = (r.nextDouble() - 0.5) * 2; val t = r.nextDouble() * PI * 2; val f = sqrt(1 - u * u); val d = 60 + r.nextDouble() * 40
            a[i * 3] = (f * cos(t) * d).toFloat(); a[i * 3 + 1] = (u * d).toFloat(); a[i * 3 + 2] = (f * sin(t) * d).toFloat()
        }
        starVbo = GlUtil.vbo(a)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        wPx = width; hPx = height; glViewport(0, 0, width, height)
        synchronized(world) { world.aspect = width.toDouble() / max(1, height) }
    }

    private val f16 = FloatArray(16)
    /** uniform locations, looked up once per program (not every frame) */
    private val locs = HashMap<Int, HashMap<String, Int>>()
    private fun loc(p: Int, n: String): Int = locs.getOrPut(p) { HashMap() }.getOrPut(n) { glGetUniformLocation(p, n) }
    private fun u3(p: Int, n: String, v: V3) = glUniform3f(loc(p, n), v.x.toFloat(), v.y.toFloat(), v.z.toFloat())
    private fun mat(p: Int, n: String, m: M4) = glUniformMatrix4fv(loc(p, n), 1, false, m.toFloat(f16), 0)

    /** did anything that is drawn change since the last frame? (tiny changes of a camera that is settling do not count for long) */
    private fun moved(frame: LabelFrame): Boolean {
        var k = 0; var ch = false
        fun put(v: Double, eps: Double) { if (abs(sig[k] - v) > eps) { ch = true; sig[k] = v }; k++ }
        val vp = world.viewProj.e; for (i in 0 until 16) put(vp[i], 1e-6)
        val jm = world.jetMatrix.e; for (i in 0 until 16) put(jm[i], 1e-7)
        put(world.trailDraw.size.toDouble(), 0.5)
        var a = 0.0; for (l in frame.labels) a += l.alpha
        put(a, 0.004); put(frame.labels.size.toDouble(), 0.5); put(frame.landing?.alpha?.toDouble() ?: -1.0, 0.004)
        return ch
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = SystemClock.elapsedRealtimeNanos()
        val dt = if (lastNs == 0L) 0.016 else min(0.05, (now - lastNs) / 1e9); lastNs = now
        val frame: LabelFrame
        synchronized(world) {
            world.step(dt)
            frame = labels.update(world, dt, wPx / densityDp.toDouble(), hPx / densityDp.toDouble(), topInsetDp.toDouble(), bottomDp.toDouble(), chipsDp.toDouble())
            draw()
        }
        val pending = sprites?.draw(frame, wPx, hPx, quadVbo) ?: 0
        if (++framesDrawn == 2) onReady()
        stillFrames = if (moved(frame) || pending > 0) 0 else stillFrames + 1
        busy = framesDrawn < 3 || stillFrames < 8 || SystemClock.uptimeMillis() < wakeUntil
    }

    private val tmpT = V3(); private val tmpV = V3(); private val tmpS = V3()
    private fun draw() {
        val w = world
        val sun = Clock.sunDirection(Clock.now())
        // the scene light is attached to the camera (like the web app): from the camera position, a bit up and right
        val ve = w.view.e
        val xA = V3(ve[0], ve[4], ve[8]); val yA = V3(ve[1], ve[5], ve[9]); val zA = V3(ve[2], ve[6], ve[10])
        val lightDir = w.camPos.clone().addScaled(xA, 0.4).addScaled(yA, 0.8).addScaled(zA, 1.0).normalize()

        glDepthMask(true)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glDisable(GL_CULL_FACE)

        // ---- background: stars and the sun far away in space ----
        val bgVP = M4().multiply(M4.perspective(World.FOV, w.aspect, 0.5, 250.0), w.view)
        glDisable(GL_DEPTH_TEST)
        glUseProgram(pStar); mat(pStar, "uVP", bgVP); glUniform1f(loc(pStar, "uScale"), hPx / 2f)
        glBindBuffer(GL_ARRAY_BUFFER, starVbo); glEnableVertexAttribArray(0); glVertexAttribPointer(0, 3, GL_FLOAT, false, 12, 0)
        glDrawArrays(GL_POINTS, 0, STARS)
        glEnable(GL_BLEND); glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glUseProgram(pSun); mat(pSun, "uVP", bgVP); u3(pSun, "uC", sun.clone().mul(40.0)); u3(pSun, "uR", xA.clone().mul(3.0)); u3(pSun, "uU", yA.clone().mul(3.0))
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo); glVertexAttribPointer(0, 2, GL_FLOAT, false, 8, 0)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        glDisable(GL_BLEND)

        // ---- the globe ----
        glClear(GL_DEPTH_BUFFER_BIT)
        glEnable(GL_DEPTH_TEST); glDepthFunc(GL_LEQUAL)
        glUseProgram(pEarth); mat(pEarth, "uVP", w.viewProj); u3(pEarth, "sunDir", sun); u3(pEarth, "camPosW", w.camPos); u3(pEarth, "lightDir", lightDir)
        glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, landTex); glUniform1i(loc(pEarth, "map"), 0)
        glBindBuffer(GL_ARRAY_BUFFER, earthVbo); glEnableVertexAttribArray(0); glEnableVertexAttribArray(1)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, 0); glVertexAttribPointer(1, 2, GL_FLOAT, false, 20, 12)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, earthIbo)
        glEnable(GL_POLYGON_OFFSET_FILL); glPolygonOffset(1f, 1f)
        glDrawElements(GL_TRIANGLES, earthCount, GL_UNSIGNED_SHORT, 0)
        glDisable(GL_POLYGON_OFFSET_FILL)
        glDisableVertexAttribArray(1)

        // ---- the jet (opaque) ----
        glUseProgram(pJet); mat(pJet, "uVP", w.viewProj); mat(pJet, "uM", w.jetMatrix); u3(pJet, "camPosW", w.camPos); u3(pJet, "lightDir", lightDir)
        glBindBuffer(GL_ARRAY_BUFFER, jetVbo)
        val st = JetDesigns.STRIDE * 4
        for (a in 0..6) glEnableVertexAttribArray(a)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, st, 0); glVertexAttribPointer(1, 3, GL_FLOAT, false, st, 12); glVertexAttribPointer(2, 3, GL_FLOAT, false, st, 24)
        glVertexAttribPointer(3, 3, GL_FLOAT, false, st, 36); glVertexAttribPointer(4, 1, GL_FLOAT, false, st, 48); glVertexAttribPointer(5, 1, GL_FLOAT, false, st, 52); glVertexAttribPointer(6, 2, GL_FLOAT, false, st, 56)
        glDrawArrays(GL_TRIANGLES, 0, jetCount)
        for (a in 1..6) glDisableVertexAttribArray(a)

        // ---- transparent: borders, markers, contrail ----
        glEnable(GL_BLEND); glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA); glDepthMask(false)
        glUseProgram(pLine); mat(pLine, "uVP", w.viewProj)
        glLineWidth(max(1f, densityDp / 2f))
        glBindBuffer(GL_ARRAY_BUFFER, borderVbo); glVertexAttribPointer(0, 3, GL_FLOAT, false, 12, 0)
        glDrawArrays(GL_LINES, 0, borderCount)

        glUseProgram(pMark); mat(pMark, "uVP", w.viewProj)
        glBindBuffer(GL_ARRAY_BUFFER, quadVbo); glVertexAttribPointer(0, 2, GL_FLOAT, false, 8, 0)
        val t = SystemClock.elapsedRealtime() / 1000.0
        val locC = loc(pMark, "uC"); val locT1 = loc(pMark, "uT1"); val locT2 = loc(pMark, "uT2")
        val locCol = loc(pMark, "uCol"); val locRing = loc(pMark, "uRing")
        w.people.forEachIndexed { i, p ->
            if (!p.markerVisible) return@forEachIndexed
            val v = p.v; val c = v.clone().mul(1.0003)
            val t1 = (if (abs(v.y) < 0.9) V3(0.0, 1.0, 0.0) else V3(1.0, 0.0, 0.0)).cross(v).normalize(); val t2 = v.clone().cross(t1).normalize()
            val ph = (t * 0.7 + i * 0.13) % 1.0
            val col = if (p.highlighted) 0xffd34d else if (p.g == "f") 0xff6fa8 else 0x4f9dff
            glUniform3f(locC, c.x.toFloat(), c.y.toFloat(), c.z.toFloat())
            glUniform3f(locT1, t1.x.toFloat(), t1.y.toFloat(), t1.z.toFloat()); glUniform3f(locT2, t2.x.toFloat(), t2.y.toFloat(), t2.z.toFloat())
            glUniform3f(locCol, ((col shr 16) and 255) / 255f, ((col shr 8) and 255) / 255f, (col and 255) / 255f)
            glUniform2f(locRing, (1 + ph * 1.6).toFloat(), (0.75 * (1 - ph)).toFloat())
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        }

        val n = w.trailDraw.size
        if (n > 1) {
            var k = 0; val cp = w.camPos; val tt = tmpT; val vv = tmpV; val side = tmpS
            for (i in 0 until n) {
                val p = w.trailDraw[i]; val a = w.trailDraw[max(0, i - 1)]; val b = w.trailDraw[min(n - 1, i + 1)]
                tt.copy(b).sub(a); vv.copy(cp).sub(p); side.crossVectors(tt, vv)
                if (side.lengthSq() < 1e-18) side.set(0.0, 0.0, 0.0) else side.normalize()
                val wd = max(0.00012, vv.length() * 0.0013)
                val kk = i.toDouble() / (n - 1); val al = kk.pow(1.6).toFloat() * 0.85f
                for (sgi in 0..1) { val sg = 1 - 2 * sgi
                    trailData[k++] = (p.x + side.x * wd * sg).toFloat(); trailData[k++] = (p.y + side.y * wd * sg).toFloat(); trailData[k++] = (p.z + side.z * wd * sg).toFloat()
                    trailData[k++] = 0.82f; trailData[k++] = 0.92f; trailData[k++] = 1f; trailData[k++] = al
                }
            }
            trailBuf.position(0); trailBuf.put(trailData, 0, k); trailBuf.position(0)
            glUseProgram(pTrail); mat(pTrail, "uVP", w.viewProj)
            glBindBuffer(GL_ARRAY_BUFFER, trailVbo); glBufferSubData(GL_ARRAY_BUFFER, 0, k * 4, trailBuf)
            glEnableVertexAttribArray(1)
            glVertexAttribPointer(0, 3, GL_FLOAT, false, 28, 0); glVertexAttribPointer(1, 4, GL_FLOAT, false, 28, 12)
            glEnable(GL_POLYGON_OFFSET_FILL); glPolygonOffset(-2f, -2f)
            glDrawArrays(GL_TRIANGLE_STRIP, 0, n * 2)
            glDisable(GL_POLYGON_OFFSET_FILL)
            glDisableVertexAttribArray(1)
        }
        glDepthMask(true); glDisable(GL_BLEND)
    }

    companion object {
        /** the jet the owner chose: design 2, mid-size business jet traced from their reference photos */
        const val EARTH_VS = """#version 300 es
layout(location=0) in vec3 aPos; layout(location=1) in vec2 aUv;
uniform mat4 uVP; out vec3 vWN; out vec2 vMapUv;
void main() { vWN = aPos; vMapUv = aUv; gl_Position = uVP * vec4(aPos, 1.0); }"""
        const val EARTH_FS = """#version 300 es
precision highp float;
in vec3 vWN; in vec2 vMapUv; out vec4 o;
uniform sampler2D map; uniform vec3 sunDir; uniform vec3 camPosW; uniform vec3 lightDir;
""" + GlUtil.SRGB + """
void main() {
  float sd = (texture(map, vMapUv).r - 0.5) * 16.0;
  float aa = max(fwidth(sd), 1e-4) * 0.7;
  float land = smoothstep(-aa, aa, sd);
  float lat = abs(vMapUv.y - 0.5) * 2.0;
  vec3 ocean = mix(vec3(0.0075, 0.141, 0.479), vec3(0.004, 0.050, 0.188), lat);
  vec3 N = normalize(vWN), V = normalize(camPosW - vWN), Ls = normalize(sunDir);
  float d = dot(N, Ls);
  float light = smoothstep(-0.30, 0.55, d);
  float dayness = smoothstep(-0.12, 0.30, d);
  vec3 night = ocean * vec3(0.07, 0.09, 0.17);
  vec3 dayc = ocean * (0.85 + 0.65 * light) + vec3(0.02, 0.05, 0.08);
  ocean = mix(night, dayc, light);
  float dusk = smoothstep(-0.22, 0.0, d) * (1.0 - smoothstep(0.0, 0.22, d));
  ocean += vec3(0.55, 0.22, 0.30) * dusk * 0.18;
  vec3 Hh = normalize(Ls + V);
  ocean += vec3(1.0, 0.93, 0.78) * pow(max(dot(N, Hh), 0.0), 140.0) * dayness * 0.75;
  vec3 col = mix(ocean, vec3(0.0), land);
  float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0);
  col += vec3(0.20, 0.45, 0.95) * rim * (0.08 + 0.55 * dayness);
  // three.js MeshPhongMaterial lighting: ambient 0.8 + directional 1.6 (attached to the camera), shininess 6, specular #1a2a3a
  vec3 L = normalize(lightDir); float nl = max(dot(N, L), 0.0);
  vec3 outc = col * (0.8 + 1.6 * nl) / 3.14159265;
  vec3 H = normalize(L + V); float nh = max(dot(N, H), 0.0), vh = max(dot(V, H), 0.0);
  vec3 f0 = vec3(0.0103, 0.0232, 0.0423); float fr = exp2((-5.55473 * vh - 6.98316) * vh);
  vec3 F = f0 * (1.0 - fr) + fr;
  outc += 1.6 * nl * F * 0.25 * (0.31831 * (6.0 * 0.5 + 1.0) * pow(nh, 6.0));
  o = vec4(toSRGB(outc), 1.0);
}"""
        const val LINE_VS = """#version 300 es
layout(location=0) in vec3 aPos; uniform mat4 uVP;
void main() { gl_Position = uVP * vec4(aPos, 1.0); }"""
        const val LINE_FS = """#version 300 es
precision mediump float; out vec4 o;
void main() { o = vec4(0.949, 1.0, 0.941, 0.6); }"""
        const val STAR_VS = """#version 300 es
layout(location=0) in vec3 aPos; uniform mat4 uVP; uniform float uScale;
void main() { gl_Position = uVP * vec4(aPos, 1.0); gl_PointSize = max(1.0, 0.18 * uScale / gl_Position.w); }"""
        const val STAR_FS = """#version 300 es
precision mediump float; out vec4 o;
void main() { o = vec4(0.812, 0.902, 1.0, 1.0); }"""
        const val SUN_VS = """#version 300 es
layout(location=0) in vec2 aQ; uniform mat4 uVP; uniform vec3 uC; uniform vec3 uR; uniform vec3 uU; out vec2 vQ;
void main() { vQ = aQ; gl_Position = uVP * vec4(uC + uR * aQ.x + uU * aQ.y, 1.0); }"""
        const val SUN_FS = """#version 300 es
precision mediump float; in vec2 vQ; out vec4 o;
""" + GlUtil.SRGB + """
void main() {
  float r = length(vQ);
  vec4 c0 = vec4(1.0), c1 = vec4(1.0, 0.965, 0.690, 1.0), c2 = vec4(1.0, 0.827, 0.302, 0.667), c3 = vec4(1.0, 0.690, 0.125, 0.0);
  vec4 c = r < 0.18 ? mix(c0, c1, r / 0.18) : r < 0.4 ? mix(c1, c2, (r - 0.18) / 0.22) : mix(c2, c3, clamp((r - 0.4) / 0.6, 0.0, 1.0));
  o = vec4(toSRGB(c.rgb), c.a);
}"""
        const val MARK_VS = """#version 300 es
layout(location=0) in vec2 aQ; uniform mat4 uVP; uniform vec3 uC; uniform vec3 uT1; uniform vec3 uT2; out vec2 vP;
void main() { vP = aQ * 0.0075; gl_Position = uVP * vec4(uC + uT1 * vP.x + uT2 * vP.y, 1.0); }"""
        const val MARK_FS = """#version 300 es
precision highp float; in vec2 vP; out vec4 o; uniform vec3 uCol; uniform vec2 uRing;
void main() {
  float r = length(vP); float aa = max(fwidth(r), 1e-7);
  float dd = (1.0 - smoothstep(0.0016 - aa, 0.0016 + aa, r)) * 0.95;
  float r0 = 0.0022 * uRing.x, r1 = 0.0028 * uRing.x;
  float ring = smoothstep(r0 - aa, r0 + aa, r) * (1.0 - smoothstep(r1 - aa, r1 + aa, r)) * uRing.y;
  float a = dd + ring; if (a < 0.004) discard;
  o = vec4(uCol, min(1.0, a));
}"""
        const val TRAIL_VS = """#version 300 es
layout(location=0) in vec3 aPos; layout(location=1) in vec4 aCol; uniform mat4 uVP; out vec4 vC;
void main() { vC = aCol; gl_Position = uVP * vec4(aPos, 1.0); }"""
        const val TRAIL_FS = """#version 300 es
precision mediump float; in vec4 vC; out vec4 o;
""" + GlUtil.SRGB + """
void main() { o = vec4(toSRGB(vC.rgb), vC.a); }"""
        const val JET_VS = """#version 300 es
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aN; layout(location=2) in vec3 aCol; layout(location=3) in vec3 aSpec;
layout(location=4) in float aShin; layout(location=5) in float aUnlit; layout(location=6) in vec2 aDecal;
uniform mat4 uVP; uniform mat4 uM; out vec3 vW; out vec3 vN; out vec3 vCol; out vec3 vSpec; out float vShin; out float vUnlit; out vec2 vDecal; out vec3 vM;
void main() { vM = aPos; vec4 w = uM * vec4(aPos, 1.0); vW = w.xyz; vN = normalize(mat3(uM) * aN); vCol = aCol; vSpec = aSpec; vShin = aShin; vUnlit = aUnlit; vDecal = aDecal; gl_Position = uVP * w; }"""
        const val JET_FS = """#version 300 es
precision highp float; in vec3 vW; in vec3 vN; in vec3 vCol; in vec3 vSpec; in float vShin; in float vUnlit; in vec2 vDecal; in vec3 vM; out vec4 o;
uniform vec3 camPosW; uniform vec3 lightDir;
uniform vec2 uQ[64]; uniform float uQR[16]; uniform vec2 uQT[16]; uniform int uNQ;
uniform vec4 uS[16]; uniform float uSW[16]; uniform float uSC[16]; uniform int uNS;
uniform vec2 uSeam; uniform float uPost;
""" + GlUtil.SRGB + """
// signed distance to a convex quad given in side view (negative inside)
float sdQuad(vec2 p, int b) {
  float d = 1e9; float s = 1.0;
  for (int i = 0; i < 4; i++) {
    int j = (i + 3) % 4; vec2 vi = uQ[b + i], vj = uQ[b + j];
    vec2 e = vj - vi, w = p - vi; vec2 q = w - e * clamp(dot(w, e) / dot(e, e), 0.0, 1.0); d = min(d, dot(q, q));
    bvec3 c = bvec3(p.y >= vi.y, p.y < vj.y, e.x * w.y > e.y * w.x); if (all(c) || all(not(c))) s = -s;
  }
  return s * sqrt(d);
}
float sdSeg(vec2 p, vec2 a, vec2 b) { vec2 pa = p - a, ba = b - a; float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0); return length(pa - ba * h); }
void main() {
  if (vUnlit > 0.5) { o = vec4(toSRGB(vCol), 1.0); return; }
  vec3 col = vCol, spc = vSpec; float shin = vShin;
  if (vDecal.x >= 0.0) {   // fuselage: paint the side-view details, crisp at any zoom
    vec2 p = vec2(vM.z, vM.y);
    for (int i = 0; i < 16; i++) {   // cheatlines
      if (i >= uNS) break;
      float d = sdSeg(p, uS[i].xy, uS[i].zw) - uSW[i]; float aa = max(fwidth(d), 1e-7);
      col = mix(col, uSC[i] < 0.5 ? vec3(0.0103, 0.0284, 0.157) : vec3(0.434, 0.266, 0.045), 1.0 - smoothstep(-aa, aa, d));
    }
    { float d = abs(vM.z - uSeam.x) - uSeam.y; float aa = max(fwidth(vM.z), 1e-7); col *= mix(0.80, 1.0, smoothstep(-aa, aa, d)); }   // radome seam
    float px = max(fwidth(vM.x), 1e-7);
    for (int i = 0; i < 16; i++) {
      if (i >= uNQ) break;
      float sd = uQT[i].y; if ((sd > 0.5 && vM.x < 0.0) || (sd < -0.5 && vM.x > 0.0)) continue;
      float d = sdQuad(p, i * 4) - uQR[i]; float aa = max(fwidth(d), 1e-7);
      int t = int(uQT[i].x + 0.5);
      if (t == 2) { float m = 1.0 - smoothstep(-aa, aa, abs(d) - 0.0009); col = mix(col, vec3(0.30, 0.32, 0.35), m * 0.9); continue; }
      float m = 1.0 - smoothstep(-aa, aa, d);
      if (t == 1) m *= smoothstep(uPost - px, uPost + px, abs(vM.x));   // thin centre post between the two windshields
      if (t == 3) { col = mix(col, vec3(0.020, 0.022, 0.026), m); continue; }
      col = mix(col, vec3(0.0037, 0.0080, 0.0194), m); spc = mix(spc, vec3(1.0), m); shin = mix(shin, 140.0, m);
    }
  }
  vec3 N = normalize(vN), V = normalize(camPosW - vW);
  if (dot(N, V) < 0.0) N = -N;
  vec3 L = normalize(lightDir); float nl = max(dot(N, L), 0.0);
  vec3 c = col * (0.8 + 1.6 * nl) / 3.14159265;
  vec3 H = normalize(L + V); float nh = max(dot(N, H), 0.0), vh = max(dot(V, H), 0.0);
  float fr = exp2((-5.55473 * vh - 6.98316) * vh); vec3 F = spc * (1.0 - fr) + fr;
  c += 1.6 * nl * F * 0.25 * (0.31831 * (shin * 0.5 + 1.0) * pow(nh, shin));
  o = vec4(toSRGB(c), 1.0);
}"""

    }
}
