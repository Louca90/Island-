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

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setOffsetNotificationsEnabled(true)
            engines.add(this)
        }

        override fun onDestroy() { engines.remove(this); super.onDestroy() }
        override fun onVisibilityChanged(visible: Boolean) { if (visible) draw() }
        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { draw() }
        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) { draw() }

        override fun onOffsetsChanged(xOffset: Float, yOffset: Float, xStep: Float, yStep: Float, xPx: Int, yPx: Int) {
            x = xOffset; step = xStep
            lastX = xOffset; lastStep = xStep
            if (!isPreview) draw()
        }

        fun draw() {
            val h = surfaceHolder
            val c = runCatching { h.lockHardwareCanvas() }.getOrNull() ?: runCatching { h.lockCanvas() }.getOrNull() ?: return
            try { LiveWall.render(applicationContext, c, x, step, isPreview) } catch (_: Throwable) { } finally { runCatching { h.unlockCanvasAndPost(c) } }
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

    fun render(ctx: Context, c: Canvas, x: Float, step: Float, preview: Boolean) {
        val s = WidgetPrefs.style.value.let { if (it == WidgetStyle()) { WidgetPrefs.load(ctx); WidgetPrefs.style.value } else it }
        val w = c.width; val h = c.height
        prepare(ctx, w, h, s)
        val b = base
        if (b == null) { c.drawColor(0xFF1A1426.toInt()); return }
        c.drawBitmap(b, 0f, 0f, null)
        if (!s.blur || preview) return
        val bounds = BlurBackground.bounds(ctx) ?: return
        // the widget moves with its page: shift by how far the pages have scrolled since it was placed
        val placedAt = BlurBackground.placedX(ctx)
        val dx = if (step > 0f) -(x - placedAt) / step * w else 0f
        r.set(bounds); r.offset(dx, 0f)
        if (r.right < 0 || r.left > w) return
        val rad = s.radius * ctx.resources.displayMetrics.density
        clip.reset(); clip.addRoundRect(r, rad, rad, Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        blurred?.let { c.drawBitmap(it, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), paint) }
        c.restore()
        // a thin glass edge, lighter at the top
        edge.strokeWidth = ctx.resources.displayMetrics.density
        edge.shader = android.graphics.LinearGradient(0f, r.top, 0f, r.bottom, 0x40FFFFFF, 0x0FFFFFFF, android.graphics.Shader.TileMode.CLAMP)
        c.drawRoundRect(r, rad, rad, edge)
    }
}
