package com.louca.islandmusic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.io.File

/**
 * A home screen wallpaper that shows your photo and, exactly behind the music widget, the same photo
 * blurred. A widget can't blur what's behind it, and can't be redrawn 60 times a second, but a wallpaper
 * is told the page position at every frame of a swipe: so the blur moves with the widget, live.
 * It only draws when something changes (a swipe, a setting), never in a loop.
 */
class IslandWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = E()

    inner class E : Engine() {
        private var x = 0f
        private var step = 0f
        private var offsetsMove = false  // does this home screen report its pages? (One UI doesn't)

        // following the pages by the finger, for home screens that don't report them:
        // pages = how many pages the widget's page is away from the one shown; drag = the finger's pull
        private var pages = 0f
        private var drag = 0f
        private var downX = 0f; private var downY = 0f
        private var horizontal: Boolean? = null
        private var vt: android.view.VelocityTracker? = null
        private var animFrom = 0f; private var animTo = 0f; private var animStart = 0L
        private val choreo = android.view.Choreographer.getInstance()
        private val frame = object : android.view.Choreographer.FrameCallback {
            override fun doFrame(t: Long) {
                val k = ((t - animStart) / 1e6f / 380f).coerceIn(0f, 1f)
                val e = 1f - (1f - k) * (1f - k) * (1f - k)  // decelerate, like the launcher's snap
                pages = animFrom + (animTo - animFrom) * e
                draw()
                if (k < 1f) choreo.postFrameCallback(this) else pages = animTo
            }
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setOffsetNotificationsEnabled(true)
            setTouchEventsEnabled(true)
            engines.add(this)
        }

        /** Back to the widget's own page (it was just tapped, so it's on screen). */
        fun recenter() { choreo.removeFrameCallback(frame); pages = 0f; drag = 0f; draw() }

        override fun onTouchEvent(ev: android.view.MotionEvent) {
            if (offsetsMove || isPreview) return
            val w = surfaceHolder.surfaceFrame.width().toFloat().coerceAtLeast(1f)
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    choreo.removeFrameCallback(frame); pages = Math.round(pages).toFloat()
                    downX = ev.rawX; downY = ev.rawY; horizontal = null; drag = 0f
                    vt?.recycle(); vt = android.view.VelocityTracker.obtain(); vt?.addMovement(ev)
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    vt?.addMovement(ev)
                    val dx = ev.rawX - downX; val dy = ev.rawY - downY
                    if (horizontal == null && (kotlin.math.abs(dx) > 24 || kotlin.math.abs(dy) > 24)) horizontal = kotlin.math.abs(dx) > kotlin.math.abs(dy)
                    if (horizontal == true) { drag = dx / w; draw() }
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    vt?.addMovement(ev); vt?.computeCurrentVelocity(1000)
                    val vx = vt?.xVelocity ?: 0f
                    vt?.recycle(); vt = null
                    if (horizontal == true) {
                        val start = pages + drag
                        // one page over when pulled past half, or flung
                        val dir = when {
                            kotlin.math.abs(vx) > 900 -> if (vx > 0) 1 else -1
                            kotlin.math.abs(drag) > .5f -> if (drag > 0) 1 else -1
                            else -> 0
                        }
                        animFrom = start; animTo = Math.round(pages).toFloat() + dir; drag = 0f
                        pages = start; animStart = System.nanoTime()
                        choreo.postFrameCallback(frame)
                    }
                    horizontal = null
                }
            }
        }

        override fun onDestroy() { engines.remove(this); super.onDestroy() }
        override fun onVisibilityChanged(visible: Boolean) { if (visible) draw() }
        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { draw() }
        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) { draw() }

        override fun onOffsetsChanged(xOffset: Float, yOffset: Float, xStep: Float, yStep: Float, xPx: Int, yPx: Int) {
            if (xStep > 0f && kotlin.math.abs(xOffset - x) > 1e-4f) offsetsMove = true
            x = xOffset; step = xStep
            lastX = xOffset; lastStep = xStep
            if (!isPreview) draw()
        }

        fun draw() {
            val h = surfaceHolder
            val c = runCatching { h.lockHardwareCanvas() }.getOrNull() ?: runCatching { h.lockCanvas() }.getOrNull() ?: return
            try { LiveWall.render(applicationContext, c, if (offsetsMove) x else Float.NaN, step, isPreview, pages + drag) } catch (_: Throwable) { } finally { runCatching { h.unlockCanvasAndPost(c) } }
        }
    }

    companion object {
        /** Where the home screen is (0 = first page … 1 = last), as last reported. */
        @Volatile var lastX = 0f
        @Volatile var lastStep = 0f
        private val engines = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<E, Boolean>())
        private val main = Handler(Looper.getMainLooper())

        /** Redraw now (a setting changed, the widget moved, a new photo). */
        fun refresh() = main.post { engines.forEach { it.draw() } }

        /** The widget was tapped: it's on the page shown now. */
        fun recenter() = main.post { engines.forEach { it.recenter() } }

        /** Is Island Music the home screen wallpaper right now? */
        fun active(ctx: Context): Boolean =
            runCatching { android.app.WallpaperManager.getInstance(ctx).wallpaperInfo?.packageName == ctx.packageName }.getOrDefault(false)
    }
}

object LiveWall {
    fun photo(ctx: Context) = File(ctx.filesDir, "live_wall.jpg")
    fun hasPhoto(ctx: Context) = photo(ctx).exists()

    /** Keeps a copy of the current wallpaper as the photo (once our live wallpaper is on, the system no longer has it). */
    fun copyCurrent(ctx: Context): Boolean {
        val wm = android.app.WallpaperManager.getInstance(ctx)
        if (wm.wallpaperInfo?.packageName == ctx.packageName) return hasPhoto(ctx)  // already ours: keep the photo we have
        val b = BlurBackground.wallpaperBitmap(ctx) ?: return false
        photo(ctx).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        invalidate(); return true
    }

    /** A photo the user picked in the gallery. */
    fun setPhoto(ctx: Context, uri: android.net.Uri): Boolean {
        val b = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return false
        photo(ctx).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        invalidate(); IslandWallpaper.refresh(); return true
    }

    private var key = ""
    private var base: Bitmap? = null
    private var blurred: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clip = Path()
    private val r = RectF()

    fun invalidate() { key = "" }

    /** The photo cropped to the screen, and its blurred copy (made once, small, scaled up by the GPU). */
    private fun prepare(ctx: Context, w: Int, h: Int, s: WidgetStyle) {
        val f = photo(ctx)
        val k = "$w|$h|${f.lastModified()}|${s.blurRadius}"
        if (k == key && base != null) return
        val src = if (f.exists()) BitmapFactory.decodeFile(f.path) else BlurBackground.wallpaperBitmap(ctx)
        if (src == null) { base = null; blurred = null; key = k; return }
        // centre-crop to the screen, like the system shows a wallpaper
        val sc = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val sw = (w / sc).toInt(); val sh = (h / sc).toInt()
        val sx = (src.width - sw) / 2; val sy = (src.height - sh) / 2
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(b).drawBitmap(src, Rect(sx, sy, sx + sw, sy + sh), Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        // same blur as the widget's still version: shrink, box-blur three times
        val down = (2 + s.blurRadius / 6).coerceIn(3, 20)
        val small = Bitmap.createScaledBitmap(b, (w / down).coerceAtLeast(8), (h / down).coerceAtLeast(8), true)
        repeat(3) { BlurBackground.boxBlur(small, (s.blurRadius / 25).coerceIn(1, 4)) }
        base = b; blurred = small; key = k
    }

    fun render(ctx: Context, c: Canvas, x: Float, step: Float, preview: Boolean, pages: Float = 0f) {
        val s = WidgetPrefs.style.value.let { if (it == WidgetStyle()) { WidgetPrefs.load(ctx); WidgetPrefs.style.value } else it }
        val w = c.width; val h = c.height
        prepare(ctx, w, h, s)
        val b = base
        if (b == null) { c.drawColor(0xFF1A1426.toInt()); return }
        c.drawBitmap(b, 0f, 0f, null)
        if (!s.blur || preview) return
        val bounds = BlurBackground.bounds(ctx) ?: return
        // the widget moves with its page: shift by how far the pages have scrolled since it was placed
        val dx = if (!x.isNaN() && step > 0f) -(x - BlurBackground.placedX(ctx)) / step * w else pages * w
        r.set(BlurBackground.visibleRect(ctx, bounds)); r.offset(dx, 0f)
        if (r.right < 0 || r.left > w) return
        val rad = s.radius * ctx.resources.displayMetrics.density
        clip.reset(); clip.addRoundRect(r, rad, rad, Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        blurred?.let { c.drawBitmap(it, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), paint) }
        c.restore()
    }
}
