package com.louca.islandmusic

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.StackView
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** The widget's two pages with real views and real swipes: they fill the widget, and always settle on a page. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi", application = android.app.Application::class)
class WidgetPagesTest {
    private val out = File("build/widget-shots").apply { mkdirs() }
    private val lines = (0..20).map { it * 3000L to "Ligne numéro $it de la chanson" }
    private val style = WidgetStyle(bg = 0xFF221A36.toInt(), accent = 0xFFB9A3F2.toInt(), pill = true, opacity = 94, radius = 30)

    private fun now(pos: Long, playing: Boolean = false) = NowPlaying("SPIDER", "GIMS, DYSTINCT", "SM-S921B", playing, pos, SystemClock.elapsedRealtime(), 1f, 180_000, null, "k", true)

    private fun views(ctx: Context, pos: Long): android.widget.RemoteViews {
        val cover = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF8A6FD8.toInt()) }
        return MusicWidget.pagesViews(ctx, AppWidgetManager.getInstance(ctx), 1, style, now(pos), null, cover, lines)
    }

    private fun idle(ms: Long = 700) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    private fun shot(v: View, name: String) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(0xFF6E5A9E.toInt()) ; v.draw(this) }
        File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun swipe(v: View, from: Float, to: Float, ms: Long = 160, release: Boolean = true, mid: (() -> Unit)? = null) {
        val t0 = SystemClock.uptimeMillis(); val x = v.width / 2f; val steps = 12
        fun send(a: Int, y: Float) { MotionEvent.obtain(t0, SystemClock.uptimeMillis(), a, x, y, 0).let { v.dispatchTouchEvent(it); it.recycle() } }
        send(MotionEvent.ACTION_DOWN, from * v.height)
        for (i in 1..steps) { idle(ms / steps); send(MotionEvent.ACTION_MOVE, (from + (to - from) * i / steps) * v.height); if (i == steps / 2) mid?.invoke() }
        if (release) { send(MotionEvent.ACTION_UP, to * v.height); idle() }
    }

    private fun host(w: Int, h: Int, pos: Long = 9_500): Triple<Activity, FrameLayout, View> {
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        val box = android.appwidget.AppWidgetHostView(act)  // what a home screen uses
        val d = act.resources.displayMetrics.density
        act.setContentView(FrameLayout(act).apply { addView(box, ViewGroup.LayoutParams((w * d).toInt(), (h * d).toInt())) })
        val v = views(act, pos).apply(act, box); box.addView(v); idle()
        return Triple(act, box, v)
    }

    private fun rectIn(box: View, v: View): android.graphics.Rect {
        val a = IntArray(2); val b = IntArray(2); v.getLocationInWindow(a); box.getLocationInWindow(b)
        // the page is turned over twice: its real corners, whatever the transforms
        val m = android.graphics.Matrix(); v.transformMatrixToGlobal(m)
        val p = floatArrayOf(0f, 0f, v.width.toFloat(), v.height.toFloat()); m.mapPoints(p)
        return android.graphics.Rect(Math.round(minOf(p[0], p[2])) - b[0], Math.round(minOf(p[1], p[3])) - b[1], Math.round(maxOf(p[0], p[2])) - b[0], Math.round(maxOf(p[1], p[3])) - b[1])
    }

    @Test fun pagesFillAndSnap() {
        for ((w, h) in listOf(146 to 166, 170 to 190, 320 to 160)) {
            val (act, box, v) = host(w, h)
            val stack = v.findViewById<StackView>(R.id.w_list)
            assertEquals(2, stack.adapter.count)
            assertEquals("starts on the player", 0, stack.displayedChild)
            val page = stack.currentView
            val r = rectIn(box, page.findViewById(R.id.w_box))
            println("$w x $h: box ${box.width}x${box.height} page $r")
            shot(box, "${w}x${h}_1_player")
            assertTrue("fills the widget: $r", Math.abs(r.left) <= 2 && Math.abs(r.top) <= 2 && Math.abs(r.right - box.width) <= 2 && Math.abs(r.bottom - box.height) <= 2)

            fun page() = stack.displayedChild
            swipe(box, .75f, .25f) { shot(box, "${w}x${h}_2_during") }
            assertEquals("one swipe up = lyrics", 1, page())
            shot(box, "${w}x${h}_3_lyrics")
            swipe(box, .75f, .2f); assertEquals("nothing after the lyrics", 1, page())
            // a new line arrives: same page
            views(act, 12_500).reapply(act, v); idle()
            assertEquals("a new line doesn't change page", 1, page())
            shot(box, "${w}x${h}_4_nextline")
            // a slow half swipe settles somewhere, never in between
            swipe(box, .4f, .52f, ms = 600); idle()
            shot(box, "${w}x${h}_5_half")
            val rr = rectIn(box, stack.currentView)
            assertTrue("settled: $rr", stack.currentView.rotationX == 0f)
            if (page() == 1) swipe(box, .2f, .8f)
            assertEquals("swipe down = player", 0, page())
            shot(box, "${w}x${h}_6_back")
            assertNotNull("shows the player", stack.currentView.findViewById<View>(R.id.w_progress))
            // many swipes and lines in a row: always a full page, the right one
            repeat(9) { k ->
                if (k % 2 == 0) swipe(box, .8f, .3f) else swipe(box, .2f, .7f)
                views(act, 15_000L + k * 3000).reapply(act, v); idle()
                val lyr = stack.currentView.findViewById<View>(R.id.w_lbox) != null
                assertEquals("swipe $k", k % 2 == 0, lyr)
                val c = rectIn(box, (stack.currentView as ViewGroup).getChildAt(0))
                assertTrue("full page $c", Math.abs(c.left) <= 2 && Math.abs(c.top) <= 2 && Math.abs(c.right - box.width) <= 2)
            }
            // a tap on play reaches the app, on the turned-over page too
            swipe(box, .2f, .8f); assertEquals(0, page())
            val pr = rectIn(box, stack.currentView.findViewById(R.id.w_playbg))
            val sh = org.robolectric.Shadows.shadowOf(act.application as android.app.Application); val had = sh.broadcastIntents.size
            val tt = SystemClock.uptimeMillis()
            MotionEvent.obtain(tt, tt, MotionEvent.ACTION_DOWN, pr.exactCenterX(), pr.exactCenterY(), 0).let { box.dispatchTouchEvent(it) }; idle(40)
            MotionEvent.obtain(tt, tt + 40, MotionEvent.ACTION_UP, pr.exactCenterX(), pr.exactCenterY(), 0).let { box.dispatchTouchEvent(it) }; idle()
            println("tap: " + sh.broadcastIntents.drop(had).map { it.action })
            swipe(box, .8f, .2f)
            // finger down on an empty part
            val t0 = SystemClock.uptimeMillis(); MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, box.width * .5f, box.height * .97f, 0).let { box.dispatchTouchEvent(it) }; idle(250)
            shot(box, "${w}x${h}_7_press")
            MotionEvent.obtain(t0, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 0f, 0f, 0).let { box.dispatchTouchEvent(it) }
        }
    }

    /** The device animation's backdrop only holds the chosen colours, whatever the cover. */
    @Test fun deviceBackdropFollowsTheColours() {
        val cover = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED); Canvas(this).drawCircle(60f, 60f, 60f, android.graphics.Paint().apply { color = Color.GREEN }) }
        val act = Robolectric.buildActivity(Activity::class.java).setup().get(); val d = act.resources.displayMetrics.density
        val styles = listOf(style, style.copy(bg = 0xFF0F2E24.toInt(), accent = 0xFF7FE0B0.toInt()), style.copy(bg = 0xFFF4F2F7.toInt(), accent = 0xFFC9B6FF.toInt()), WidgetStyle())
        val box = android.appwidget.AppWidgetHostView(act)
        act.setContentView(FrameLayout(act).apply { addView(box, ViewGroup.LayoutParams((170 * d).toInt(), (190 * d).toInt())) })
        MusicWidget.devAnim = MusicWidget.Companion.DevAnim("laptop", "Musique sur", "PC de Louca", SystemClock.elapsedRealtime() - 4000)
        var v: View? = null
        styles.forEachIndexed { k, s ->
            val b = MusicWidget.deviceBackdrop(cover, s)
            val c = b.getPixel(80, 80); val far = listOf(16, 8, 0).maxOf { sh -> Math.abs((c shr sh and 255) - (s.bg shr sh and 255)) }
            assertTrue("close to the chosen background: $far", far < 70)
            // changed while the animation shows: same views, new colours
            val rv = MusicWidget.pagesViews(act, AppWidgetManager.getInstance(act), 1, s, now(9_500), null, cover, lines)
            if (v == null) { v = rv.apply(act, box); box.addView(v) } else rv.reapply(act, v)
            idle(1500); shot(box, "dev_$k")
            assertEquals("the animation stays on top after an update", View.VISIBLE, box.findViewById<View>(R.id.w_lov).visibility)
            assertEquals(s.fg, box.findViewById<TextView>(R.id.w_ldevname).currentTextColor)
        }
        MusicWidget.devAnim = null
        MusicWidget.pagesViews(act, AppWidgetManager.getInstance(act), 1, style, now(9_500), null, cover, lines).reapply(act, v); idle()
        assertEquals("and goes away", View.GONE, box.findViewById<View>(R.id.w_lov).visibility)
    }

    @Test fun lyricParsing() {
        val l = LyricsFinder.parseLrc("[offset:+100]\n[00:10.50]Un <00:11.00>deux\n[00:12.00][00:20.00]Trois")
        assertEquals(listOf(10_400L to "Un deux", 11_900L to "Trois", 19_900L to "Trois"), l)
        assertTrue(LyricsFinder.usable(lines, 180_000))
        assertFalse(LyricsFinder.usable((0..20).map { 0L to "x" }, 180_000))
        assertFalse(LyricsFinder.usable(listOf(0L to "a", 9000L to "b"), 180_000))
        val t = Track("1", "", "Où es-tu ? (feat. X)", listOf("Gims"), "", null, null, 180_000)
        val c = LyricsFinder.cleanTitle(t.name)
        assertTrue(LyricsFinder.same(t, c, "Ou es tu", "GIMS & Dystinct"))
        assertFalse(LyricsFinder.same(t, c, "Ou es tu", "Someone"))
        assertFalse(LyricsFinder.same(t, c, "Ou es tu parti", "GIMS"))
        assertEquals(2, MusicWidget.lineAt(lines, 6_000)); assertEquals(1, MusicWidget.lineAt(lines, 5_999)); assertEquals(-1, MusicWidget.lineAt(lines.drop(1), 10))
    }
}
