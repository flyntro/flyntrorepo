package com.flyntro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.snapshots.Snapshot
import com.flyntro.app.ui.Fonts
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext

/**
 * The screen of a picture test: one frame every 16 ms, and only while the test lets time pass. (Without this every frame moves the clock by itself,
 * so an endless animation, like the light around the Settings card, never lets the looper rest: HeaderShot took 13 minutes, BtnShot 6.)
 */
object Frames {
    fun activity(): ComponentActivity {
        ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)); newClock()
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        Fonts.init(a.assets)
        return a
    }
    /** Compose keeps one frame clock for the whole process, but every test has a new Choreographer: the clock is made again, or only the first test of a run moves */
    private fun newClock() {
        val c = Class.forName("androidx.compose.ui.platform.AndroidUiDispatcher")
        val d = c.getDeclaredConstructor(Choreographer::class.java, Handler::class.java).apply { isAccessible = true }.newInstance(Choreographer.getInstance(), Handler.createAsync(Looper.getMainLooper())) as CoroutineContext
        val main = c.getDeclaredField("Main\$delegate").apply { isAccessible = true }.get(null) as Lazy<*>; main.value
        main.javaClass.getDeclaredField("_value").apply { isAccessible = true }.set(main, d + (c.getMethod("getFrameClock").invoke(d) as CoroutineContext))
        val g = Class.forName("androidx.compose.ui.platform.GlobalSnapshotManager")
        for (f in listOf("started", "sent")) (g.getDeclaredField(f).apply { isAccessible = true }.get(null) as AtomicBoolean).set(false)
    }
    /** lets [ms] pass, frame by frame; [wait] = real milliseconds before it, for work on other threads (assets, fonts). Changed states are announced here before every
     *  frame: the announcer of a test that ran before in the same process could swallow the change, and then nothing moved (seen once in the full run, 2026-12-23) */
    fun run(ms: Int = 480, wait: Long = 0) {
        if (wait > 0) { ShadowLooper.idleMainLooper(); Thread.sleep(wait) }
        repeat(ms / 16) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS) }
    }
    /** build/[name].png */
    fun save(a: ComponentActivity, name: String): Bitmap {
        val v = a.window.decorView
        val bm = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bm))
        File("build/$name.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bm
    }
    /** a finger from ([x], [y0]) to [y1] in [steps] frames, then [after] ms for the animations */
    fun drag(a: ComponentActivity, x: Float, y0: Float, y1: Float, steps: Int = 20, after: Int = 960) {
        val v = a.window.decorView; val t0 = SystemClock.uptimeMillis()
        fun ev(act: Int, y: Float) { val e = MotionEvent.obtain(t0, SystemClock.uptimeMillis(), act, x, y, 0); v.dispatchTouchEvent(e); e.recycle(); run(16) }
        ev(MotionEvent.ACTION_DOWN, y0); for (i in 1..steps) ev(MotionEvent.ACTION_MOVE, y0 + (y1 - y0) * i / steps); ev(MotionEvent.ACTION_UP, y1); run(after)
    }
    fun tap(a: ComponentActivity, x: Float, y: Float, after: Int = 480) = drag(a, x, y, y, 1, after)
}
