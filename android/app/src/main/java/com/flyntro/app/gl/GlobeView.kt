package com.flyntro.app.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.GestureDetector
import android.view.MotionEvent
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.hypot

/** The OpenGL globe. One finger spins the globe (explore) or moves the camera around the jet, two fingers zoom, double-tap resets the view. */
@SuppressLint("ViewConstructor")
class GlobeView(ctx: Context, val world: World, onReady: () -> Unit,
                private val canExplore: () -> Boolean, private val screenFree: () -> Boolean,
                private val onViewChanged: () -> Unit, private val onReset: () -> Unit,
                /** true while a full page covers the whole globe (the chat, Chats, Settings…): nothing is drawn meanwhile */
                private val covered: () -> Boolean = { false }) : GLSurfaceView(ctx) {
    val renderer: GlobeRenderer
    private val density = resources.displayMetrics.density

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(MsaaChooser())
        renderer = GlobeRenderer(ctx, world, onReady)
        renderer.densityDp = density
        renderer.onBusy = { main.post(kickR) }
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY   // frames are asked for by the ticker below
        preserveEGLContextOnPause = true
    }

    /* Drawing on demand: every frame while something moves (renderer.busy), otherwise about once a second (the sun moves slowly),
       and nothing while a page covers the globe. This saves most of the battery and heat while the globe stands still.
       Between two drawings nothing runs at all (2026-12-22; before, the main thread was woken for every frame of the screen, 60-120 times a second,
       only to find out that there was nothing to do): the next tick is either the next frame or a timer, and wake() brings it forward. */
    private val IDLE_MS = 1000L; private val COVERED_MS = 66L
    private val main = Handler(Looper.getMainLooper())
    private var ticking = false; private var onFrame = false; private var nextIdle = 0L; private var lastCovStep = 0L
    private val frameTick = Choreographer.FrameCallback { onFrame = false; tick() }
    private val laterTick = Runnable { tick() }
    private val kickR = Runnable { kick() }
    private fun tick() {
        if (!ticking) return
        val now = SystemClock.uptimeMillis()
        if (covered()) {
            // nothing is drawn behind a page, but the flight / landing roll goes on (about 15 steps a second), so the jet has really arrived when the chat is closed
            if (lastCovStep == 0L) lastCovStep = now
            val moves = synchronized(world) {
                if (now - lastCovStep >= COVERED_MS - 6) { var r = minOf((now - lastCovStep) / 1000.0, 2.0); lastCovStep = now; while (r > 1e-6) { val s = minOf(r, 0.05); world.step(s); r -= s } }
                world.mode == "flying" || world.mode == "searching"
            }
            later(if (moves) COVERED_MS else IDLE_MS); return
        }
        val uncovered = lastCovStep != 0L; lastCovStep = 0L
        val moving = renderer.busy || now < renderer.wakeUntil
        if (uncovered || moving || now >= nextIdle) { requestRender(); nextIdle = now + IDLE_MS }   // (at once when the page over it has closed)
        if (moving) nextFrame() else later(nextIdle - now)
    }
    private fun nextFrame() { main.removeCallbacks(laterTick); if (!onFrame) { onFrame = true; Choreographer.getInstance().postFrameCallback(frameTick) } }
    private fun later(ms: Long) { main.removeCallbacks(laterTick); main.postDelayed(laterTick, ms) }
    private fun kick() { if (ticking) nextFrame() }
    override fun onResume() {
        super.onResume(); ticking = true; wake()
    }
    override fun onPause() {
        ticking = false; onFrame = false; Choreographer.getInstance().removeFrameCallback(frameTick); main.removeCallbacks(laterTick)
        super.onPause()
    }
    /** something changed (a touch, the app changed the world, a page opened or closed): draw every frame for a moment. From any thread. */
    fun wake() {
        renderer.wakeUntil = SystemClock.uptimeMillis() + 700; renderer.busy = true
        if (Looper.myLooper() == Looper.getMainLooper()) kick() else main.post(kickR)
    }

    private class MsaaChooser : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
            val EGL_OPENGL_ES3_BIT = 0x40
            for (samples in intArrayOf(4, 0)) {
                val attrs = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 0, EGL10.EGL_DEPTH_SIZE, 24,
                    EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT, EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL10.EGL_NONE)
                val n = IntArray(1); val cfgs = arrayOfNulls<EGLConfig>(1)
                if (egl.eglChooseConfig(display, attrs, cfgs, 1, n) && n[0] > 0 && cfgs[0] != null) return cfgs[0]!!
            }
            // simpler phones: any color depth, smaller depth buffer
            for (depth in intArrayOf(24, 16)) {
                val attrs = intArrayOf(EGL10.EGL_DEPTH_SIZE, depth, EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT, EGL10.EGL_NONE)
                val n = IntArray(1); val cfgs = arrayOfNulls<EGLConfig>(1)
                if (egl.eglChooseConfig(display, attrs, cfgs, 1, n) && n[0] > 0 && cfgs[0] != null) return cfgs[0]!!
            }
            throw IllegalStateException("This phone has no OpenGL ES 3.0 display mode")
        }
    }

    private val ptrs = HashMap<Int, FloatArray>()
    private var pinch0 = 0.0
    private var exploring = false; private var viewing = false
    private val gd = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (!screenFree()) return false
            var ok = false
            synchronized(world) { if (world.viewOn()) { world.resetView(); ok = true } }
            if (ok) onReset()
            return ok
        }
    })

    private fun pinchDist(): Double { val v = ptrs.values.toList(); return hypot((v[0][0] - v[1][0]).toDouble(), (v[0][1] - v[1][1]).toDouble()).takeIf { it > 0 } ?: 1.0 }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        wake()
        gd.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (!screenFree()) return true
                val i = e.actionIndex
                synchronized(world) {
                    if (canExplore()) { world.startExplore(); exploring = true }
                    if (world.viewOn()) viewing = true
                }
                ptrs[e.getPointerId(i)] = floatArrayOf(e.getX(i) / density, e.getY(i) / density)
                if (ptrs.size == 2) pinch0 = pinchDist()
            }
            MotionEvent.ACTION_MOVE -> {
                if (ptrs.isEmpty()) return true
                val hDp = height / density.toDouble()
                if (ptrs.size == 1) {
                    val id = ptrs.keys.first(); val idx = e.findPointerIndex(id); if (idx < 0) return true; val prev = ptrs[id] ?: return true
                    val x = e.getX(idx) / density; val y = e.getY(idx) / density
                    val dx = (x - prev[0]).toDouble(); val dy = (y - prev[1]).toDouble(); prev[0] = x; prev[1] = y
                    synchronized(world) {
                        if (exploring && world.explore) world.exploreDrag(dx, dy, hDp)
                    }
                } else {
                    for (k in 0 until e.pointerCount) ptrs[e.getPointerId(k)]?.let { it[0] = e.getX(k) / density; it[1] = e.getY(k) / density }
                    if (ptrs.size == 2) {
                        val d = pinchDist(); val f = pinch0 / d; pinch0 = d
                        synchronized(world) {
                            if (exploring && world.explore) world.exploreZoom(f)
                            if (viewing && world.viewOn()) world.viewZoom(f)
                        }
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                ptrs.remove(e.getPointerId(e.actionIndex)); if (ptrs.size == 2) pinch0 = pinchDist()
                if (viewing) onViewChanged()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                ptrs.clear(); if (viewing) onViewChanged(); exploring = false; viewing = false
            }
        }
        return true
    }
}
