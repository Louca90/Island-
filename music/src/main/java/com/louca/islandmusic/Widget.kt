package com.louca.islandmusic

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.util.TypedValue
import android.widget.RemoteViews
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The widget's look, chosen in the app. The background is a fixed colour: it never follows the cover. */
data class WidgetStyle(
    val bg: Int = 0xFF0E0F12.toInt(),
    val accent: Int = 0xFF1ED760.toInt(),
    val opacity: Int = 100,   // %
    val radius: Int = 28,     // dp
    val pill: Boolean = false, // play button on a coloured disc (else just the icon, like the app)
) {
    /** Text and icons: white on dark backgrounds, near-black on light ones. */
    val fg: Int get() = if (lum(bg) > .6f) 0xFF16151A.toInt() else 0xFFFFFFFF.toInt()
    val onAccent: Int get() = if (lum(accent) > .55f) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    val bgWithAlpha: Int get() = (bg and 0x00FFFFFF) or ((opacity * 255 / 100) shl 24)

    companion object {
        fun lum(c: Int): Float {
            val r = (c shr 16 and 255) / 255f; val g = (c shr 8 and 255) / 255f; val b = (c and 255) / 255f
            return .299f * r + .587f * g + .114f * b
        }
    }
}

object WidgetPrefs {
    val style = MutableStateFlow(WidgetStyle())

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("widget", Context.MODE_PRIVATE)
        style.value = WidgetStyle(
            p.getInt("bg", 0xFF0E0F12.toInt()), p.getInt("accent", 0xFF1ED760.toInt()),
            p.getInt("opacity", 100), p.getInt("radius", 28), p.getBoolean("pill", false),
        )
    }

    fun save(ctx: Context, s: WidgetStyle) {
        style.value = s
        ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).edit()
            .putInt("bg", s.bg).putInt("accent", s.accent).putInt("opacity", s.opacity).putInt("radius", s.radius).putBoolean("pill", s.pill).apply()
        MusicWidget.updateAll(ctx)
    }
}

class MusicWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        updateAll(ctx)
        // a periodic update while the app is closed: read Spotify once
        val pending = goAsync()
        Spotify.init(ctx)
        Spotify.scope.launch {
            runCatching { Spotify.refresh() }
            updateAll(ctx)
            pending.finish()
        }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        val action = intent.action
        if (action == PREV || action == PLAY || action == NEXT) {
            Spotify.init(ctx)
            val pending = goAsync()
            Spotify.scope.launch {
                if (Spotify.playback.value == null) runCatching { Spotify.refresh() }
                when (action) {
                    PREV -> Spotify.prev()
                    NEXT -> Spotify.next()
                    else -> Spotify.playPause()
                }
                updateAll(ctx)       // the new play/pause icon right away
                delay(900)
                runCatching { Spotify.refresh() }
                updateAll(ctx)
                pending.finish()
            }
            return
        }
        super.onReceive(ctx, intent)
    }

    companion object {
        const val PREV = "com.louca.islandmusic.W_PREV"
        const val PLAY = "com.louca.islandmusic.W_PLAY"
        const val NEXT = "com.louca.islandmusic.W_NEXT"

        private var lastCoverUrl: String? = null
        private var lastCover: Bitmap? = null

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, MusicWidget::class.java))
            if (ids.isEmpty()) return
            if (WidgetPrefs.style.value == WidgetStyle()) WidgetPrefs.load(ctx)
            val pb = Spotify.playback.value
            val url = pb?.track?.thumb
            if (url != lastCoverUrl) {
                lastCoverUrl = url
                lastCover = Covers.cached(url)
                if (lastCover == null && url != null) Spotify.scope.launch {
                    lastCover = Covers.load(url)?.let { Bitmap.createScaledBitmap(it, 200, 200, true) }
                    push(ctx, mgr, ids)
                }
            }
            push(ctx, mgr, ids)
        }

        private fun push(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
            val s = WidgetPrefs.style.value
            val pb = Spotify.playback.value
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            val fg = s.fg
            val dim = (fg and 0x00FFFFFF) or (0x9E shl 24)

            v.setColorStateList(R.id.w_root, "setBackgroundTintList", ColorStateList.valueOf(s.bgWithAlpha))
            v.setViewOutlinePreferredRadius(R.id.w_root, s.radius.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            v.setViewOutlinePreferredRadius(R.id.w_cover, (s.radius * .45f).coerceAtLeast(8f), TypedValue.COMPLEX_UNIT_DIP)
            v.setColorStateList(R.id.w_cover, "setBackgroundTintList", ColorStateList.valueOf((fg and 0x00FFFFFF) or (0x22 shl 24)))
            v.setColorStateList(R.id.w_playbg, "setBackgroundTintList", ColorStateList.valueOf(if (s.pill) s.accent else 0))
            val playCol = if (s.pill) s.onAccent else fg
            // the app's own icons (rounded triangles and bars), drawn with the same geometry
            v.setImageViewBitmap(R.id.w_prev, WidgetIcons.skip(ctx, false, fg))
            v.setImageViewBitmap(R.id.w_next, WidgetIcons.skip(ctx, true, fg))
            v.setColorStateList(R.id.w_progress, "setProgressTintList", ColorStateList.valueOf(fg))
            v.setColorStateList(R.id.w_progress, "setProgressBackgroundTintList", ColorStateList.valueOf((fg and 0x00FFFFFF) or (0x33 shl 24)))
            v.setTextColor(R.id.w_title, fg)
            v.setTextColor(R.id.w_artist, dim)
            v.setTextColor(R.id.w_device, dim)

            val t = pb?.track
            v.setTextViewText(R.id.w_title, t?.name ?: "Island Music")
            v.setTextViewText(R.id.w_artist, t?.artists?.joinToString(", ") ?: if (Spotify.signedIn.value) "Rien ne joue" else "Touche pour te connecter")
            v.setTextViewText(R.id.w_device, pb?.device?.name ?: "")
            v.setProgressBar(R.id.w_progress, 1000, if (t != null && t.durationMs > 0) (pb.position() * 1000 / t.durationMs).toInt() else 0, false)
            val playing = pb?.playing == true
            v.setImageViewBitmap(R.id.w_play, WidgetIcons.playPause(ctx, playing, playCol, big = !s.pill))
            v.setContentDescription(R.id.w_play, if (playing) "Pause" else "Lecture")
            if (lastCover != null && t != null) v.setImageViewBitmap(R.id.w_cover, lastCover) else v.setImageViewBitmap(R.id.w_cover, null)

            fun bc(action: String, code: Int) = PendingIntent.getBroadcast(
                ctx, code, Intent(ctx, MusicWidget::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            v.setOnClickPendingIntent(R.id.w_prev, bc(PREV, 1))
            v.setOnClickPendingIntent(R.id.w_playbg, bc(PLAY, 2))
            v.setOnClickPendingIntent(R.id.w_next, bc(NEXT, 3))
            val open = PendingIntent.getActivity(ctx, 4, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.w_root, open)
            v.setOnClickPendingIntent(R.id.w_cover, open)
            mgr.updateAppWidget(ids, v)
        }
    }
}


/** Bitmaps of the app's play/pause and skip icons (same shapes and rounded corners as in the player). */
object WidgetIcons {
    private fun px(ctx: Context, dp: Float) = (dp * ctx.resources.displayMetrics.density).toInt()

    private fun roundPoly(c: android.graphics.Canvas, pts: List<Pair<Float, Float>>, color: Int, corner: Float) {
        val path = android.graphics.Path().apply {
            moveTo(pts[0].first, pts[0].second); pts.drop(1).forEach { lineTo(it.first, it.second) }; close()
        }
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; style = android.graphics.Paint.Style.FILL_AND_STROKE
            strokeJoin = android.graphics.Paint.Join.ROUND; strokeWidth = corner * 2
        }
        c.drawPath(path, p)
    }

    fun playPause(ctx: Context, playing: Boolean, color: Int, big: Boolean): Bitmap {
        val s = px(ctx, if (big) 30f else 22f)
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        val w = s.toFloat()
        val corner = w * .075f
        // inset so the rounded stroke isn't cut at the edges
        fun o(x: Float, y: Float) = (corner + x * (w - 2 * corner)) to (corner + y * (w - 2 * corner))
        if (playing) {
            roundPoly(c, listOf(o(.22f, .17f), o(.415f, .17f), o(.415f, .83f), o(.22f, .83f)), color, corner)
            roundPoly(c, listOf(o(.585f, .17f), o(.78f, .17f), o(.78f, .83f), o(.585f, .83f)), color, corner)
        } else roundPoly(c, listOf(o(.27f, .15f), o(.87f, .5f), o(.27f, .85f)), color, corner)
        return b
    }

    fun skip(ctx: Context, forward: Boolean, color: Int): Bitmap {
        val s = px(ctx, 24f)
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        val w = s.toFloat()
        if (!forward) c.scale(-1f, 1f, w / 2, w / 2)
        fun tri(x0: Float) = listOf((x0 * w) to (.24f * w), ((x0 + .40f) * w) to (.5f * w), (x0 * w) to (.76f * w))
        roundPoly(c, tri(.10f), color, w * .06f)
        roundPoly(c, tri(.50f), color, w * .06f)
        return b
    }
}
