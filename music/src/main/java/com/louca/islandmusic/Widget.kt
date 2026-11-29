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
    val blur: Boolean = false, // blurred wallpaper behind, tinted with bg at opacity (One UI look)
    val blurRadius: Int = 60,  // 10..100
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
            p.getBoolean("blur", false), p.getInt("blurRadius", 60),
        )
    }

    fun save(ctx: Context, s: WidgetStyle) {
        style.value = s
        ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).edit()
            .putInt("bg", s.bg).putInt("accent", s.accent).putInt("opacity", s.opacity).putInt("radius", s.radius).putBoolean("pill", s.pill).putBoolean("blur", s.blur).putInt("blurRadius", s.blurRadius).apply()
        MusicWidget.updateAll(ctx)
    }
}

/** What the widget shows, from Spotify's session on the phone (instant) or from the Web API (fallback). */
data class NowPlaying(
    val title: String, val artist: String, val device: String, val playing: Boolean,
    val pos: Long, val at: Long, val speed: Float, val dur: Long,
    val cover: Bitmap?, val coverKey: String?, val local: Boolean,
) {
    fun position(): Long = if (!playing) pos else (pos + ((android.os.SystemClock.elapsedRealtime() - at) * speed).toLong()).coerceAtMost(if (dur > 0) dur else Long.MAX_VALUE)
}

object NowSource {
    private fun localState(c: android.media.session.MediaController): NowPlaying? {
        val m = c.metadata ?: return null
        val st = c.playbackState
        val title = m.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: return null
        val playing = st?.state == android.media.session.PlaybackState.STATE_PLAYING || st?.state == android.media.session.PlaybackState.STATE_BUFFERING
        val art = m.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART)
        val remote = c.playbackInfo?.playbackType == android.media.session.MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE
        val web = Spotify.playback.value
        val dev = if (web?.track?.name == title) web.device?.name ?: "" else if (remote) "" else "Ce téléphone"
        return NowPlaying(
            title, m.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST) ?: "", dev, playing,
            st?.position ?: 0, st?.lastPositionUpdateTime ?: android.os.SystemClock.elapsedRealtime(), st?.playbackSpeed?.takeIf { it > 0 } ?: 1f,
            m.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION), art,
            "local:" + (m.getString(android.media.MediaMetadata.METADATA_KEY_MEDIA_ID) ?: title), true,
        )
    }

    private fun webState(): NowPlaying? {
        val pb = Spotify.playback.value ?: return null
        val t = pb.track ?: return null
        return NowPlaying(t.name, t.artists.joinToString(", "), pb.device?.name ?: "", pb.playing, pb.position(),
            android.os.SystemClock.elapsedRealtime(), 1f, t.durationMs, null, t.thumb, false)
    }

    /** Phone session first (it's what Spotify really does right now); the Web API only when it plays elsewhere without one. */
    fun current(): NowPlaying? {
        val local = MediaWatcher.spotify?.let { runCatching { localState(it) }.getOrNull() }
        val web = webState()
        return when {
            local != null && local.playing -> local
            web != null && web.playing -> web
            local != null -> local
            else -> web
        }
    }

    /** Controls go through the same session as the lock screen when there is one. */
    fun control(): android.media.session.MediaController.TransportControls? = MediaWatcher.spotify?.transportControls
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
        if (action == TICK) {
            Spotify.init(ctx)
            val pending = goAsync()
            Spotify.scope.launch {
                if (MediaWatcher.spotify == null && (Spotify.playback.value == null || ticks % 10 == 0)) runCatching { Spotify.refresh() }
                ticks++
                if (ticks % 200 == 0) runCatching { Updater.check(ctx) }
                updateAll(ctx)
                pending.finish()
            }
            return
        }
        if (action == SEEK) {
            Spotify.init(ctx)
            val pending = goAsync()
            Spotify.scope.launch {
                val tc = NowSource.control()
                val np = NowSource.current()
                val d = np?.dur ?: 0
                val to = (d * intent.getFloatExtra("frac", 0f)).toLong()
                if (d > 0) { if (np?.local == true && tc != null) tc.seekTo(to) else Spotify.seek(to) }
                updateAll(ctx)
                pending.finish()
            }
            return
        }
        if (action == PREV || action == PLAY || action == NEXT) {
            Spotify.init(ctx)
            val pending = goAsync()
            Spotify.scope.launch {
                val tc = NowSource.control()
                // the checkbox already shows what was asked: follow it, never a stale state
                val want = intent.getBooleanExtra(RemoteViews.EXTRA_CHECKED, NowSource.current()?.playing != true)
                if (tc != null) {
                    // same path as the lock-screen controls: instant, and the session tells us the result
                    when (action) { PREV -> tc.skipToPrevious(); NEXT -> tc.skipToNext(); else -> if (want) tc.play() else tc.pause() }
                    holdPlaying = if (action == PLAY) want else null; holdUntil = android.os.SystemClock.elapsedRealtime() + 1500
                    updateAll(ctx)
                } else {
                    if (Spotify.playback.value == null) runCatching { Spotify.refresh() }
                    when (action) {
                        PREV -> Spotify.prev()
                        NEXT -> Spotify.next()
                        else -> Spotify.setPlaying(want)
                    }
                    holdPlaying = if (action == PLAY) want else null; holdUntil = android.os.SystemClock.elapsedRealtime() + 2500
                    updateAll(ctx)
                    delay(900)
                    runCatching { Spotify.refresh() }
                    updateAll(ctx)
                }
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
        const val SEEK = "com.louca.islandmusic.W_SEEK"
        const val TICK = "com.louca.islandmusic.W_TICK"
        private val SEEK_IDS = intArrayOf(R.id.w_seek0, R.id.w_seek1, R.id.w_seek2, R.id.w_seek3, R.id.w_seek4,
            R.id.w_seek5, R.id.w_seek6, R.id.w_seek7, R.id.w_seek8, R.id.w_seek9)
        private var ticks = 0
        /** What a play/pause tap asked for, kept briefly so a late state can't flip the icon back. */
        @Volatile private var holdPlaying: Boolean? = null
        @Volatile private var holdUntil = 0L

        private fun np(): NowPlaying? {
            val n = NowSource.current() ?: return null
            val h = holdPlaying
            if (h != null && android.os.SystemClock.elapsedRealtime() < holdUntil && n.playing != h) return n.copy(playing = h, pos = n.position(), at = android.os.SystemClock.elapsedRealtime())
            if (android.os.SystemClock.elapsedRealtime() >= holdUntil) holdPlaying = null
            return n
        }

        /**
         * Moves the bar along while a song plays: a widget can't animate by itself, so the app
         * re-draws it every few seconds (non-wake alarm: nothing runs while the screen is off,
         * it catches up as soon as the screen turns on). Spotify is re-read every 30 s.
         */

        private fun schedule(ctx: Context, playing: Boolean, hasWidgets: Boolean) {
            val am = ctx.getSystemService(android.app.AlarmManager::class.java)
            val pi = PendingIntent.getBroadcast(ctx, 30, Intent(ctx, MusicWidget::class.java).setAction(TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (!playing || !hasWidgets) { am.cancel(pi); return }
            val at = android.os.SystemClock.elapsedRealtime() + 3000
            if (am.canScheduleExactAlarms()) am.setExact(android.app.AlarmManager.ELAPSED_REALTIME, at, pi)
            else am.set(android.app.AlarmManager.ELAPSED_REALTIME, at, pi)
        }

        private var lastCoverUrl: String? = null
        private var lastCover: Bitmap? = null
        private val blank: Bitmap by lazy { Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888) }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, MusicWidget::class.java))
            val n = np()
            schedule(ctx, n?.playing == true, ids.isNotEmpty())
            if (ids.isEmpty()) return
            if (WidgetPrefs.style.value == WidgetStyle()) WidgetPrefs.load(ctx)
            if (n?.local == true) {
                if (n.coverKey != lastCoverUrl && n.cover != null) { lastCoverUrl = n.coverKey; lastCover = Bitmap.createScaledBitmap(n.cover, 200, 200, true) }
                push(ctx, mgr, ids); return
            }
            val url = n?.coverKey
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
            val n = np()
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            val fg = s.fg
            val dim = (fg and 0x00FFFFFF) or (0x9E shl 24)

            val blurBmp = if (s.blur) BlurBackground.get(ctx, s) else null
            v.setColorStateList(R.id.w_root, "setBackgroundTintList", ColorStateList.valueOf(if (blurBmp != null) 0 else s.bgWithAlpha))
            if (blurBmp != null) { v.setViewVisibility(R.id.w_blur, android.view.View.VISIBLE); v.setImageViewBitmap(R.id.w_blur, blurBmp) }
            else v.setViewVisibility(R.id.w_blur, android.view.View.GONE)
            v.setViewOutlinePreferredRadius(R.id.w_root, s.radius.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            v.setViewOutlinePreferredRadius(R.id.w_cover, (s.radius * .45f).coerceAtLeast(8f), TypedValue.COMPLEX_UNIT_DIP)
            v.setColorStateList(R.id.w_cover, "setBackgroundTintList", ColorStateList.valueOf((fg and 0x00FFFFFF) or (0x22 shl 24)))
            v.setColorStateList(R.id.w_playbg, "setBackgroundTintList", ColorStateList.valueOf(if (s.pill) s.accent else 0))
            val playCol = if (s.pill) s.onAccent else fg
            // the app's own icons (rounded triangles and bars), drawn with the same geometry
            v.setColorStateList(R.id.w_prev, "setButtonTintList", ColorStateList.valueOf(fg))
            v.setColorStateList(R.id.w_next, "setButtonTintList", ColorStateList.valueOf(fg))
            v.setColorStateList(R.id.w_play, "setButtonTintList", ColorStateList.valueOf(playCol))
            v.setColorStateList(R.id.w_progress, "setProgressTintList", ColorStateList.valueOf(fg))
            v.setColorStateList(R.id.w_progress, "setProgressBackgroundTintList", ColorStateList.valueOf((fg and 0x00FFFFFF) or (0x33 shl 24)))
            v.setTextColor(R.id.w_title, fg)
            v.setTextColor(R.id.w_artist, dim)
            v.setTextColor(R.id.w_device, dim)

            v.setTextViewText(R.id.w_title, n?.title ?: "Island Music")
            v.setTextViewText(R.id.w_artist, n?.artist ?: if (Spotify.signedIn.value || MediaWatcher.spotify != null) "Rien ne joue" else "Touche pour te connecter")
            v.setTextViewText(R.id.w_device, n?.device ?: "")
            v.setProgressBar(R.id.w_progress, 1000, if (n != null && n.dur > 0) (n.position() * 1000 / n.dur).toInt().coerceIn(0, 1000) else 0, false)
            val playing = n?.playing == true
            // checked = playing: changing it morphs play ⇄ pause like in the app
            v.setCompoundButtonChecked(R.id.w_play, playing)
            v.setContentDescription(R.id.w_play, if (playing) "Pause" else "Lecture")
            v.setImageViewBitmap(R.id.w_cover, if (lastCover != null && n != null) lastCover else blank)

            fun bc(action: String, code: Int) = PendingIntent.getBroadcast(
                ctx, code, Intent(ctx, MusicWidget::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            // a tap flips the checkbox on the home screen at once (animation), then tells the app
            v.setOnCheckedChangeResponse(R.id.w_prev, RemoteViews.RemoteResponse.fromPendingIntent(bc(PREV, 1)))
            v.setOnCheckedChangeResponse(R.id.w_play, RemoteViews.RemoteResponse.fromPendingIntent(bc(PLAY, 2)))
            v.setOnCheckedChangeResponse(R.id.w_next, RemoteViews.RemoteResponse.fromPendingIntent(bc(NEXT, 3)))
            SEEK_IDS.forEachIndexed { i, id ->
                v.setOnClickPendingIntent(id, PendingIntent.getBroadcast(ctx, 10 + i,
                    Intent(ctx, MusicWidget::class.java).setAction(SEEK).putExtra("frac", (i + .5f) / 10f),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            val open = PendingIntent.getActivity(ctx, 4, Intent(ctx, MainActivity::class.java).putExtra("fromWidget", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.w_root, open)
            mgr.updateAppWidget(ids, v)
        }
    }
}




/**
 * Fake One UI blur: a launcher never lets an app blur what's behind its widget, so the app cuts the
 * piece of wallpaper the widget sits on, blurs it and tints it. Its position comes from a tap on the
 * widget (Android gives the tapped widget's rectangle on screen).
 */
object BlurBackground {
    private var key = ""
    private var cached: Bitmap? = null

    fun hasAccess() = android.os.Environment.isExternalStorageManager()

    fun saveBounds(ctx: Context, r: android.graphics.Rect) {
        ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putString("bounds", r.flattenToString()).apply()
        key = ""
        MusicWidget.updateAll(ctx)
    }

    fun bounds(ctx: Context): android.graphics.Rect? =
        ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).getString("bounds", null)?.let { android.graphics.Rect.unflattenFromString(it) }

    fun get(ctx: Context, s: WidgetStyle): Bitmap? {
        if (!hasAccess()) return null
        val b = bounds(ctx) ?: return null
        val wm = android.app.WallpaperManager.getInstance(ctx)
        val wid = runCatching { wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM) }.getOrDefault(0)
        val k = "$b|$wid|${s.blurRadius}|${s.bg}|${s.opacity}"
        if (k == key && cached != null) return cached
        val wall = runCatching { (wm.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap }.getOrNull() ?: return null
        val screen = ctx.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
        // the wallpaper is shown scaled to cover the screen, centred
        val sc = maxOf(screen.width().toFloat() / wall.width, screen.height().toFloat() / wall.height)
        val ox = (wall.width * sc - screen.width()) / 2f
        val oy = (wall.height * sc - screen.height()) / 2f
        val src = android.graphics.Rect(
            ((b.left + ox) / sc).toInt(), ((b.top + oy) / sc).toInt(), ((b.right + ox) / sc).toInt(), ((b.bottom + oy) / sc).toInt(),
        ).apply { intersect(0, 0, wall.width, wall.height) }
        if (src.width() < 4 || src.height() < 4) return null
        // blur: shrink a lot, box-blur a few times (≈ gaussian), let the ImageView scale it back up smoothly
        val down = (2 + s.blurRadius / 6).coerceIn(3, 20)
        val w = (b.width() / down).coerceAtLeast(8); val h = (b.height() / down).coerceAtLeast(8)
        val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(small).drawBitmap(wall, src, android.graphics.Rect(0, 0, w, h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        repeat(3) { boxBlur(small, (s.blurRadius / 25).coerceIn(1, 4)) }
        // tint, like One UI's coloured frosted glass
        android.graphics.Canvas(small).drawColor(s.bgWithAlpha)
        val out = Bitmap.createScaledBitmap(small, (w * 4).coerceAtMost(600), (h * 4).coerceAtMost(600), true)
        cached = out; key = k
        return out
    }

    private fun boxBlur(bmp: Bitmap, r: Int) {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h); bmp.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        fun pass(src: IntArray, dst: IntArray, horizontal: Boolean) {
            val n = if (horizontal) w else h; val m = if (horizontal) h else w
            for (j in 0 until m) for (i in 0 until n) {
                var a = 0; var rr = 0; var g = 0; var bb = 0; var c = 0
                for (k in -r..r) {
                    val ii = (i + k).coerceIn(0, n - 1)
                    val p = if (horizontal) src[j * w + ii] else src[ii * w + j]
                    a += p ushr 24; rr += p shr 16 and 255; g += p shr 8 and 255; bb += p and 255; c++
                }
                val idx = if (horizontal) j * w + i else i * w + j
                dst[idx] = (a / c shl 24) or (rr / c shl 16) or (g / c shl 8) or (bb / c)
            }
        }
        pass(px, tmp, true); pass(tmp, px, false)
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }
}
