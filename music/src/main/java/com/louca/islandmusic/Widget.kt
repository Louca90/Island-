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
    val wall: Boolean = false,  // colours taken from the wallpaper (dark tint behind, light tint on the play button)
    val duotone: Boolean = false, // the cover redrawn in the widget's two colours, like a monochrome home screen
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

/**
 * Colours from the wallpaper: the main colour, made very dark for the background (like One UI's folders)
 * and soft and light for the play button (like tinted icons), so the widget looks part of the home screen.
 */
object WallColors {
    private var key = -1
    private var readAt = 0L
    private var cached: Pair<Int, Int>? = null

    fun get(ctx: Context): Pair<Int, Int>? {
        val wm = android.app.WallpaperManager.getInstance(ctx)
        val id = runCatching { wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM) }.getOrDefault(0)
        // Android works the colours out a moment after the wallpaper changes: read them again now and then,
        // or the previous wallpaper's would stay for good
        val now = android.os.SystemClock.elapsedRealtime()
        if (id == key && cached != null && now - readAt < 10_000) return cached
        val c = runCatching { wm.getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM) }.getOrNull() ?: return cached
        readAt = now
        val main = c.primaryColor.toArgb()
        val hsv = FloatArray(3); android.graphics.Color.colorToHSV(main, hsv)
        val bg = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], (hsv[1] * .9f + .15f).coerceAtMost(.75f), .17f))
        val accent = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], (hsv[1] * .6f + .25f).coerceIn(.3f, .55f), .86f))
        cached = bg to accent; key = id
        return cached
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
            p.getBoolean("wall", false), p.getBoolean("duotone", false),
        )
    }

    fun save(ctx: Context, s: WidgetStyle) {
        style.value = s
        ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).edit()
            .putInt("bg", s.bg).putInt("accent", s.accent).putInt("opacity", s.opacity).putInt("radius", s.radius).putBoolean("pill", s.pill).putBoolean("blur", s.blur).putInt("blurRadius", s.blurRadius)
            .putBoolean("wall", s.wall).putBoolean("duotone", s.duotone).apply()
        MusicWidget.updateAll(ctx)
        IslandWallpaper.refresh()
    }
}

/** What the widget shows, from Spotify's session on the phone (instant) or from the Web API (fallback). */
data class NowPlaying(
    val title: String, val artist: String, val device: String, val playing: Boolean,
    val pos: Long, val at: Long, val speed: Float, val dur: Long,
    val cover: Bitmap?, val coverKey: String?, val local: Boolean,
    val coverUri: String? = null,  // where the session says the cover is, when it has no picture yet
) {
    fun position(): Long = if (!playing) pos else (pos + ((android.os.SystemClock.elapsedRealtime() - at) * speed).toLong()).coerceAtMost(if (dur > 0) dur else Long.MAX_VALUE)
}

object NowSource {
    private fun localState(c: android.media.session.MediaController): NowPlaying? {
        val m = c.metadata ?: return null
        val st = c.playbackState
        val title = m.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: return null
        // changing song (skipping, connecting, buffering) still counts as playing: no pause icon in between
        val playing = st?.state in setOf(android.media.session.PlaybackState.STATE_PLAYING, android.media.session.PlaybackState.STATE_BUFFERING,
            android.media.session.PlaybackState.STATE_SKIPPING_TO_NEXT, android.media.session.PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            android.media.session.PlaybackState.STATE_CONNECTING)
        val art = m.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART)
        val remote = c.playbackInfo?.playbackType == android.media.session.MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE
        val web = Spotify.playback.value
        val dev = if (web?.track?.name == title) web.device?.name ?: "" else if (remote) "" else "Ce téléphone"
        return NowPlaying(
            title, m.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST) ?: "", dev, playing,
            st?.position ?: 0, st?.lastPositionUpdateTime ?: android.os.SystemClock.elapsedRealtime(), st?.playbackSpeed?.takeIf { it > 0 } ?: 1f,
            m.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION), art,
            "local:" + (m.getString(android.media.MediaMetadata.METADATA_KEY_MEDIA_ID) ?: title), true,
            listOf(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART_URI, android.media.MediaMetadata.METADATA_KEY_ART_URI,
                ).firstNotNullOfOrNull { m.getString(it)?.takeIf { u -> u.isNotBlank() } },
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
        // the phone's session is live (it also follows Spotify Connect); the Web API lags several seconds,
        // so it only wins when it plays another song than the one the session still shows
        return when {
            local == null -> web
            local.playing -> local
            web != null && web.playing && web.title != local.title -> web
            else -> local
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
        if (action == PLAY || action == PREV || action == NEXT) quietUntil = android.os.SystemClock.uptimeMillis() + 380
        if (action == TICK) {
            Spotify.init(ctx)
            val pending = goAsync()
            Spotify.scope.launch {
                if (MediaWatcher.spotify == null && (Spotify.playback.value == null || ticks % 10 == 0)) runCatching { Spotify.refresh() }
                ticks++
                if (ticks % 100 == 0) runCatching { Updater.check(ctx) }
                updateAll(ctx)
                pending.finish()
            }
            return
        }
        if (action == LIB_OPEN || action == LIB_CLOSE || action == LIB_PLAY) {
            libOpen = action == LIB_OPEN
            Spotify.init(ctx)
            updateAll(ctx)
            // Android hands this widget's taps over one at a time: never keep this one busy while the library
            // and its covers load, or the ✕ (and every other tap) would wait behind it
            Spotify.scope.launch {
                if (action == LIB_PLAY) {
                    val uri = intent.getStringExtra("uri").orEmpty()
                    if (uri.isBlank()) Spotify.playLiked() else Spotify.playContext(uri)
                } else if (action == LIB_OPEN) {
                    libLoading = true
                    updateAll(ctx)  // the saved library shows at once
                    // fetch the covers of what we already have, side by side
                    fun covers() = (Spotify.playlists.value.take(40).map { it.image } + Spotify.albums.value.take(15).map { it.image })
                        .filterNotNull().filter { Covers.cached(it) == null }
                        .map { url -> Spotify.scope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { Covers.load(url) } } }
                    covers()
                    runCatching { Spotify.refreshLibrary { if (libOpen) updateAll(ctx) } }  // each page shows as it arrives
                    covers().forEach { it.join() }
                    libLoading = false
                    if (libOpen) updateAll(ctx)
                }
            }
            return
        }
        if (action == OPEN) {
            runCatching { ctx.startActivity(Intent(ctx, MainActivity::class.java).putExtra("fromWidget", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        if (action == SEEK) {
            Spotify.init(ctx)
            val pending = goAsync()
            Spotify.scope.launch {
                val tc = NowSource.control()
                val np = NowSource.current()
                val d = np?.dur ?: 0
                val to = if (intent.hasExtra("ms")) intent.getLongExtra("ms", 0) else (d * intent.getFloatExtra("frac", 0f)).toLong()
                if (d > 0 || intent.hasExtra("ms")) { if (np?.local == true && tc != null) tc.seekTo(to) else Spotify.seek(to) }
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
                    holdPlaying = if (action == PLAY) want else null; holdUntil = android.os.SystemClock.elapsedRealtime() + 6000
                    updateAll(ctx)
                } else {
                    if (Spotify.playback.value == null) runCatching { Spotify.refresh() }
                    when (action) {
                        PREV -> Spotify.prev()
                        NEXT -> Spotify.next()
                        else -> Spotify.setPlaying(want)
                    }
                    holdPlaying = if (action == PLAY) want else null; holdUntil = android.os.SystemClock.elapsedRealtime() + 6000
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
        const val OPEN = "com.louca.islandmusic.W_OPEN"
        const val LIB_OPEN = "com.louca.islandmusic.W_LIB_OPEN"
        const val LIB_CLOSE = "com.louca.islandmusic.W_LIB_CLOSE"
        const val LIB_PLAY = "com.louca.islandmusic.W_LIB_PLAY"
        /** The widget shows the library page instead of the player. */
        @Volatile var libOpen = false
        @Volatile var libLoading = false
        private val LINE_IDS = intArrayOf(R.id.w_l0, R.id.w_l1, R.id.w_l2, R.id.w_l3, R.id.w_l4, R.id.w_l5, R.id.w_l6, R.id.w_l7, R.id.w_l8)
        private val SEEK_IDS = intArrayOf(R.id.w_seek0, R.id.w_seek1, R.id.w_seek2, R.id.w_seek3, R.id.w_seek4,
            R.id.w_seek5, R.id.w_seek6, R.id.w_seek7, R.id.w_seek8, R.id.w_seek9)
        private var ticks = 0
        /** What a play/pause tap asked for, kept briefly so a late state can't flip the icon back. */
        @Volatile private var holdPlaying: Boolean? = null
        @Volatile private var holdUntil = 0L

        private fun np(): NowPlaying? {
            val n = NowSource.current() ?: return null
            val h = holdPlaying ?: return n
            // after a tap, keep what was asked until Spotify confirms it (or 6 s): no flicker back to the old state
            if (n.playing == h || android.os.SystemClock.elapsedRealtime() >= holdUntil) { holdPlaying = null; return n }
            return n.copy(playing = h, pos = n.position(), at = android.os.SystemClock.elapsedRealtime())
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
            // with the lyrics each line redraws the widget (bar included) already; the alarm is only a safety net,
            // or the timer itself when nothing keeps the app awake (no access to Spotify's session)
            val lines = ly?.lines?.takeIf { Spotify.lyricsOn.value }
            val np = if (lines != null) np() else null
            val wait = if (lines == null || np == null) 3000L else if (MediaWatcher.spotify != null) 7000L else {
                val p = lyricPos(np); ((lines.firstOrNull { it.first > p }?.first ?: (p + 7000)) - p).coerceIn(400, 7000)
            }
            val at = android.os.SystemClock.elapsedRealtime() + wait
            if (am.canScheduleExactAlarms()) am.setExact(android.app.AlarmManager.ELAPSED_REALTIME, at, pi)
            else am.set(android.app.AlarmManager.ELAPSED_REALTIME, at, pi)
        }

        private var lastCoverUrl: String? = null
        private var lastCover: Bitmap? = null
        private var lastSrc: Bitmap? = null
        private var tinted: Pair<String, Bitmap>? = null

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, MusicWidget::class.java))
            val n = np()
            runCatching { History.observe(ctx, n) }
            if (ids.isEmpty()) { schedule(ctx, false, false); return }
            if (WidgetPrefs.style.value == WidgetStyle()) WidgetPrefs.load(ctx)
            // the phone's session has the cover right away; when it doesn't (yet), the Web API's for the same song
            val key = n?.coverKey
            if (n?.local == true && n.cover != null) {
                // Spotify first gives a stand-in picture (a disc), then the real cover under the same song:
                // follow the picture itself, not just the song
                if (key != lastCoverUrl || n.cover !== lastSrc) {
                    lastCoverUrl = key; lastSrc = n.cover
                    lastCover = Bitmap.createScaledBitmap(n.cover, 240, 240, true)
                }
            } else {
                // no picture in the session yet: fetch every source at once and take the first that answers
                val web = if (n?.local == true) Spotify.playback.value?.track?.takeIf { it.name == n.title }?.thumb else key
                val want = if (n?.local == true) key else web
                if (want != lastCoverUrl || (lastCover == null && want != null)) {
                    val first = want != lastCoverUrl
                    lastCoverUrl = want
                    lastCover = Covers.cached(web)?.let { Bitmap.createScaledBitmap(it, 240, 240, true) }
                    if (lastCover == null && first) {
                        val sources = listOfNotNull(web, n?.coverUri)
                        sources.forEach { src ->
                            Spotify.scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                val got = runCatching { fetchCover(ctx, src) }.getOrNull()?.let { Bitmap.createScaledBitmap(it, 240, 240, true) }
                                if (got != null && lastCoverUrl == want && lastCover == null) { lastCover = got; push(ctx, mgr, ids) }
                            }
                        }
                        // the Web API knows the new song's cover a moment later: ask it now rather than at the next poll
                        if (n?.local == true && web == null) Spotify.scope.launch {
                            runCatching { Spotify.refresh() }
                            if (lastCover == null) updateAll(ctx)
                        }
                    }
                }
            }
            push(ctx, mgr, ids)
            schedule(ctx, n?.playing == true, true)
        }

        /** A cover from a web address (Spotify's image server) or from the phone (content://…). */
        private suspend fun fetchCover(ctx: Context, src: String): Bitmap? = when {
            src.startsWith("http") -> Covers.load(src)
            src.startsWith("content:") || src.startsWith("android.resource:") || src.startsWith("file:") ->
                ctx.contentResolver.openInputStream(android.net.Uri.parse(src))?.use { android.graphics.BitmapFactory.decodeStream(it) }
            else -> null
        }

        /** The style with the wallpaper's colours applied, when that's what was chosen. */
        private fun effective(ctx: Context): WidgetStyle {
            val s = WidgetPrefs.style.value.copy(blur = false)  // the blur option was removed
            if (!s.wall) return s
            val (bg, acc) = WallColors.get(ctx) ?: return s
            return s.copy(bg = bg, accent = acc, pill = true)
        }

        /** No cover (yet): a soft square in the widget's colours with a note, never an empty circle. */
        private fun placeholder(s: WidgetStyle): Bitmap {
            val n = 240
            val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            val top = if (s.pill) s.accent else s.fg
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, n.toFloat(), n.toFloat(),
                (top and 0x00FFFFFF) or (0x55 shl 24), (top and 0x00FFFFFF) or (0x18 shl 24), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, n.toFloat(), n.toFloat(), p)
            p.shader = null; p.color = (top and 0x00FFFFFF) or (0xCC shl 24)
            // a quaver: head + stem + flag
            c.drawOval(android.graphics.RectF(n * .30f, n * .58f, n * .50f, n * .74f), p)
            c.drawRect(n * .47f, n * .26f, n * .51f, n * .67f, p)
            val flag = android.graphics.Path().apply {
                moveTo(n * .51f, n * .26f); cubicTo(n * .60f, n * .30f, n * .70f, n * .34f, n * .66f, n * .48f)
                cubicTo(n * .64f, n * .40f, n * .58f, n * .37f, n * .51f, n * .36f); close()
            }
            c.drawPath(flag, p)
            return b
        }

        /** For the app's preview: the same colours and cover treatment as on the home screen. */
        fun previewStyle(ctx: Context, s: WidgetStyle): WidgetStyle =
            if (!s.wall) s else WallColors.get(ctx)?.let { (bg, acc) -> s.copy(bg = bg, accent = acc, pill = true) } ?: s
        fun previewCover(src: Bitmap?, s: WidgetStyle): Bitmap =
            if (src == null) placeholder(s) else if (s.duotone) duotone(Bitmap.createScaledBitmap(src, 240, 240, true), s, "preview") else src

        /** The cover in two colours: its shadows become the background, its lights the accent. */
        private fun duotone(src: Bitmap, s: WidgetStyle, key: String): Bitmap {
            val k = "$key|${s.bg}|${s.accent}"
            tinted?.let { if (it.first == k) return it.second }
            val w = src.width; val h = src.height
            val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
            val dark = s.bg; val light = if (s.pill) s.accent else s.fg
            fun ch(c: Int, sh: Int) = c shr sh and 255
            for (i in px.indices) {
                val c = px[i]
                val l = (.299f * ch(c, 16) + .587f * ch(c, 8) + .114f * ch(c, 0)) / 255f
                val t = (l * 1.15f - .05f).coerceIn(0f, 1f)
                fun mix(sh: Int) = (ch(dark, sh) + (ch(light, sh) - ch(dark, sh)) * t).toInt()
                px[i] = (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
            }
            val out = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            tinted = k to out
            return out
        }

        private fun push(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
            val s = effective(ctx)
            val n = np()
            val blurBmp = if (s.blur) BlurBackground.get(ctx, s) else null
            val cover = when {
                n == null || lastCover == null -> placeholder(s)
                s.duotone -> duotone(lastCover!!, s, (lastCoverUrl ?: "") + "#" + System.identityHashCode(lastCover))
                else -> lastCover!!
            }
            if (libOpen) { ids.forEach { id -> mgr.updateAppWidget(id, libViews(ctx, s)) }; return }
            val lines = if (Spotify.lyricsOn.value && n != null) lyricsFor(ctx, n) else null
            if (lines != null && n != null) {
                val quiet = quietUntil - android.os.SystemClock.uptimeMillis()
                if (quiet > 0) {
                    main.removeCallbacksAndMessages(LYRIC)
                    val app = ctx.applicationContext
                    main.postAtTime({ updateAll(app) }, LYRIC, quietUntil + 5)
                    return
                }
                // two pages, one swipe apart: the player, and the synced lyrics
                ids.forEach { id -> mgr.updateAppWidget(id, pagesViews(ctx, mgr, id, s, n, blurBmp, cover, lines)) }
                devAnim?.applied = true
                followLyrics(ctx, n, lines)
                return
            }
            main.removeCallbacksAndMessages(LYRIC)
            // one look for a square widget, another (cover on the left, times shown) once it's wide
            val square = fill(ctx, RemoteViews(ctx.packageName, R.layout.widget), s, n, blurBmp, cover)
            val wide = fill(ctx, RemoteViews(ctx.packageName, R.layout.widget_wide), s, n, blurBmp, cover)
            dev(square, s); dev(wide, s)
            val v = RemoteViews(mapOf(android.util.SizeF(100f, 100f) to square, android.util.SizeF(230f, 100f) to wide))
            mgr.updateAppWidget(ids, v)
            devAnim?.applied = true
        }

        /** Until then the pages aren't redrawn: the tapped button plays its animation first. */
        @Volatile private var quietUntil = 0L

        // ---- library page

        private val thumbs = HashMap<String, Bitmap>()
        private var likedThumb: Bitmap? = null

        private fun thumb(url: String?): Bitmap? = url?.let { u -> thumbs[u] ?: Covers.cached(u)?.let { Bitmap.createScaledBitmap(it, 72, 72, true).also { b -> thumbs[u] = b } } }

        /** The « Titres likés » tile: a violet-blue gradient with a heart. */
        private fun liked(): Bitmap = likedThumb ?: Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 72f, 72f, 0xFF4B2BD6.toInt(), 0xFF8FB6E8.toInt(), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 72f, 72f, p); p.shader = null; p.color = 0xFFFFFFFF.toInt()
            val h = android.graphics.Path().apply {
                moveTo(36f, 52f); cubicTo(14f, 38f, 18f, 18f, 30f, 22f); cubicTo(33f, 23f, 35f, 25f, 36f, 28f)
                cubicTo(37f, 25f, 39f, 23f, 42f, 22f); cubicTo(54f, 18f, 58f, 38f, 36f, 52f); close()
            }
            c.drawPath(h, p); likedThumb = b
        }

        private fun libViews(ctx: Context, s: WidgetStyle): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_lib)
            v.setColorStateList(R.id.w_root, "setBackgroundTintList", ColorStateList.valueOf(s.bgWithAlpha))
            v.setViewOutlinePreferredRadius(R.id.w_root, s.radius.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            v.setTextColor(R.id.w_libtitle, s.fg)
            v.setInt(R.id.w_libicon, "setColorFilter", s.fg); v.setInt(R.id.w_libcloseimg, "setColorFilter", s.fg)
            v.setOnClickPendingIntent(R.id.w_libclose, PendingIntent.getBroadcast(ctx, 61, Intent(ctx, MusicWidget::class.java).setAction(LIB_CLOSE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            v.setColorStateList(R.id.w_libcloseimg, "setBackgroundTintList", ColorStateList.valueOf((s.fg and 0x00FFFFFF) or (0x1F shl 24)))
            val lists = Spotify.playlists.value
            v.setPendingIntentTemplate(R.id.w_liblist, PendingIntent.getBroadcast(ctx, 62, Intent(ctx, MusicWidget::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
            val dim = (s.fg and 0x00FFFFFF) or (0x99 shl 24)
            fun row(title: String, sub: String, cover: Bitmap?, uri: String): RemoteViews = RemoteViews(ctx.packageName, R.layout.widget_lib_item).apply {
                setTextViewText(R.id.w_lititle, title); setTextColor(R.id.w_lititle, s.fg)
                setTextViewText(R.id.w_lisub, sub); setTextColor(R.id.w_lisub, dim)
                if (cover != null) setImageViewBitmap(R.id.w_licover, cover)
                setColorStateList(R.id.w_licover, "setBackgroundTintList", ColorStateList.valueOf((s.fg and 0x00FFFFFF) or (0x1F shl 24)))
                setViewOutlinePreferredRadius(R.id.w_licover, 8f, TypedValue.COMPLEX_UNIT_DIP)
                setOnClickFillInIntent(R.id.w_li, Intent().setAction(LIB_PLAY).putExtra("uri", uri))
            }
            val b = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(2)
            if (!Spotify.signedIn.value) {
                b.addItem(0, row("Connecte Spotify", "dans l'app Island Music", liked(), ""))
                v.setRemoteAdapter(R.id.w_liblist, b.build()); return v
            }
            val n = Spotify.likedCount.value
            b.addItem(0, row("Titres likés", if (n > 0) "Playlist · $n titres" else "Playlist", liked(), ""))
            lists.take(40).forEachIndexed { i, p ->
                b.addItem(i + 1L, row(p.name, "Playlist · ${p.owner}", thumb(p.image), p.uri))
            }
            Spotify.albums.value.take(15).forEachIndexed { i, a -> b.addItem(1000L + i, row(a.name, "Album · ${a.artist}", thumb(a.image), a.uri)) }
            // still loading: a spinning circle as the last row, what's there can already be played
            if (libLoading) b.addItem(9999L, RemoteViews(ctx.packageName, R.layout.widget_lib_loading).apply {
                setColorStateList(R.id.w_spin, "setIndeterminateTintList", ColorStateList.valueOf((s.fg and 0x00FFFFFF) or (0xCC shl 24)))
            })
            v.setRemoteAdapter(R.id.w_liblist, b.build())
            return v
        }

        // ---- "the sound moved": the device's animation over the widget for ~5 s

        class DevAnim(val kind: String, val small: String, val name: String, val start: Long, @Volatile var applied: Boolean = false)
        @Volatile var devAnim: DevAnim? = null
        private val main = android.os.Handler(android.os.Looper.getMainLooper())
        private var lastAnnounce = ""

        private val DEV_RES = mapOf("buds" to R.drawable.sel_dev_buds, "phones" to R.drawable.sel_dev_phones, "speaker" to R.drawable.sel_dev_speaker,
            "phone" to R.drawable.sel_dev_phone, "phone2" to R.drawable.sel_dev_phone2, "laptop" to R.drawable.sel_dev_laptop)
        /** When the name shows, once the icon has done its part. */
        private val TEXT_AT = mapOf("buds" to 2900L, "phones" to 1500L, "speaker" to 1600L, "phone" to 1500L, "phone2" to 3100L, "laptop" to 1900L)

        /** Plays [kind]'s animation in the widget with [small] / [name] under it (from Bluetooth or Spotify Connect). */
        fun announce(ctx: Context, kind: String, small: String, name: String) {
            val key = "$kind|$name"
            val now = android.os.SystemClock.elapsedRealtime()
            if (key == lastAnnounce && devAnim != null) return
            lastAnnounce = key
            val a = DevAnim(kind, small, name, now)
            devAnim = a
            val app = ctx.applicationContext
            updateAll(app)
            main.postDelayed({ if (devAnim === a) updateAll(app) }, TEXT_AT[kind] ?: 1600L)
            main.postDelayed({ if (devAnim === a) { devAnim = null; updateAll(app) } }, 5100)
        }

        /**
         * The backdrop of the device animation: the cover's soft shapes, redrawn only in the colours chosen for the
         * widget (its background, lightened a little toward the play button's colour), whatever the cover's own.
         */
        internal fun deviceBackdrop(src: Bitmap?, s: WidgetStyle): Bitmap {
            val n = 24
            val px = IntArray(n * n)
            if (src != null) {
                val small = Bitmap.createScaledBitmap(src, n, n, true).copy(Bitmap.Config.ARGB_8888, true)
                repeat(3) { BlurBackground.boxBlur(small, 3) }
                small.getPixels(px, 0, n, 0, 0, n, n)
            } else px.fill(0xFF808080.toInt())
            val l = FloatArray(px.size) { WidgetStyle.lum(px[it]) }
            val lo = l.min(); val span = (l.max() - lo).coerceAtLeast(.04f)
            val to = if (s.pill) s.accent else s.fg
            val most = if (s.pill) .30f else .12f  // the text on top stays easy to read
            for (k in px.indices) {
                val t = (l[k] - lo) / span * most
                fun mix(sh: Int) = ((s.bg shr sh and 255) + ((to shr sh and 255) - (s.bg shr sh and 255)) * t).toInt().coerceIn(0, 255)
                px[k] = (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
            }
            return Bitmap.createScaledBitmap(Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888), 160, 160, true)
        }

        /** [pages]: the overlay above the two pages. It has ids of its own: the player page inside holds one too, and an update would find that one first. */
        private fun dev(v: RemoteViews, s: WidgetStyle, pages: Boolean = false) {
            val ov = if (pages) R.id.w_lov else R.id.w_ov
            val ovBlur = if (pages) R.id.w_lovblur else R.id.w_ovblur
            val icon = if (pages) R.id.w_ldev else R.id.w_dev
            val small = if (pages) R.id.w_ldevsmall else R.id.w_devsmall
            val name = if (pages) R.id.w_ldevname else R.id.w_devname
            val a = devAnim
            if (a == null) {
                v.setViewVisibility(ov, android.view.View.GONE)
                v.setCompoundButtonChecked(icon, false)
                return
            }
            v.setViewVisibility(ov, android.view.View.VISIBLE)
            v.setColorStateList(ov, "setBackgroundTintList", ColorStateList.valueOf(s.bg or (0xFF shl 24)))
            // every time, not just at the start: a colour changed (or a cover arriving) meanwhile shows at once
            v.setImageViewBitmap(ovBlur, deviceBackdrop(lastCover, s))
            v.setViewOutlinePreferredRadius(ov, s.radius.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            v.setColorStateList(icon, "setBackgroundTintList", ColorStateList.valueOf(s.fg))
            // a new animation: put its drawable, then check the box, which plays it once
            if (!a.applied) { v.setInt(icon, "setBackgroundResource", DEV_RES[a.kind] ?: R.drawable.sel_dev_phone) }
            v.setCompoundButtonChecked(icon, true)
            val showText = android.os.SystemClock.elapsedRealtime() - a.start >= (TEXT_AT[a.kind] ?: 1600L) - 50
            v.setTextViewText(small, a.small); v.setTextViewText(name, a.name)
            v.setTextColor(name, s.fg); v.setTextColor(small, (s.fg and 0x00FFFFFF) or (0x99 shl 24))
            val vis = if (showText) android.view.View.VISIBLE else android.view.View.INVISIBLE
            v.setViewVisibility(small, vis); v.setViewVisibility(name, vis)
        }

        // ---- lyrics page

        private class SongLyrics(val key: String, val lines: List<Pair<Long, String>>?, val retryAt: Long = 0L)
        @Volatile private var ly: SongLyrics? = null
        @Volatile private var lyLoading: String? = null
        private val LYRIC = Any()

        private fun songKey(title: String, artist: String) = "$title|${artist.substringBefore(',')}"

        /**
         * The song's synced lines, or null when it has none: no lyrics, or lyrics without timings, means no
         * lyrics page at all. While a new song's are being looked up, the page stays (empty) if it was there,
         * so the widget doesn't jump back and forth between songs.
         */
        private fun lyricsFor(ctx: Context, n: NowPlaying): List<Pair<Long, String>>? {
            val key = songKey(n.title, n.artist)
            val have = ly
            val now = android.os.SystemClock.elapsedRealtime()
            if (have?.key == key && (have.retryAt == 0L || now < have.retryAt)) return have.lines
            if (lyLoading != key) {
                lyLoading = key
                val web = Spotify.playback.value?.track?.takeIf { it.name == n.title }
                val t = web ?: Track("w:$key", "", n.title, n.artist.split(", ").filter { it.isNotBlank() }, "", null, null, n.dur)
                val app = ctx.applicationContext
                Spotify.scope.launch {
                    val r = runCatching { LyricsFinder.lookupOrThrow(t) }
                    if (lyLoading != key) return@launch  // another song since
                    // no network: not "no lyrics", try again a bit later
                    ly = SongLyrics(key, r.getOrNull()?.synced, if (r.isFailure) android.os.SystemClock.elapsedRealtime() + 20_000 else 0L)
                    lyLoading = null
                    updateAll(app)
                    // the next song's, ahead of time: its lines are there from its first second
                    Spotify.queue.value.firstOrNull { it.name != n.title }?.let { runCatching { LyricsFinder.lookupOrThrow(it) } }
                }
            }
            return if (have?.lines != null && have.key != key) emptyList() else null
        }

        /** The line being sung at [pos] (-1 before the first one). */
        internal fun lineAt(lines: List<Pair<Long, String>>, pos: Long): Int = lines.indexOfLast { it.first <= pos }

        /** Drawing takes the home screen a moment: a line is sent that much before it's sung. */
        private const val DRAW_MS = 130L

        /**
         * Redraws exactly when the next line starts. The app keeps running (it listens to Spotify's session), so a
         * plain timer is right to the millisecond, where an alarm can come seconds late. Nothing while the screen is off.
         */
        private fun followLyrics(ctx: Context, n: NowPlaying, lines: List<Pair<Long, String>>) {
            main.removeCallbacksAndMessages(LYRIC)
            if (!n.playing || lines.isEmpty()) return
            if (ctx.getSystemService(android.os.PowerManager::class.java)?.isInteractive != true) return
            val pos = lyricPos(n)
            val next = lines.firstOrNull { it.first > pos }?.first ?: return
            val app = ctx.applicationContext
            main.postAtTime({ updateAll(app) }, LYRIC, android.os.SystemClock.uptimeMillis() + ((next - pos) / n.speed).toLong().coerceAtLeast(30) + 5)
        }

        private fun lyricPos(n: NowPlaying): Long = n.position() + (if (n.playing) DRAW_MS else 0L) + Spotify.lyricsShift.value

        private fun sizeDp(mgr: AppWidgetManager, id: Int, ctx: Context): Pair<Int, Int> {
            val o = mgr.getAppWidgetOptions(id)
            val land = ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val w = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 160
            val h = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 160
            return w to h
        }

        internal fun pagesViews(ctx: Context, mgr: AppWidgetManager, id: Int, s: WidgetStyle, n: NowPlaying, blurBmp: Bitmap?, cover: Bitmap,
                                lines: List<Pair<Long, String>>): RemoteViews {
            val (wdp, hdp) = sizeDp(mgr, id, ctx)
            val root = RemoteViews(ctx.packageName, R.layout.widget_list)
            // the pages are opaque: the lyrics wait right behind the player
            val solid = ColorStateList.valueOf(s.bg or (0xFF shl 24))
            root.setColorStateList(R.id.w_root, "setBackgroundTintList", solid)
            root.setViewVisibility(R.id.w_blur, android.view.View.GONE)
            root.setViewOutlinePreferredRadius(R.id.w_root, s.radius.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            // every tap inside the pages goes through one template (the system's rule for scrolling widgets)
            root.setPendingIntentTemplate(R.id.w_list, PendingIntent.getBroadcast(ctx, 50, Intent(ctx, MusicWidget::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))

            val player = fill(ctx, RemoteViews(ctx.packageName, if (wdp >= 230) R.layout.widget_wide else R.layout.widget), s, n, null, cover, list = true)
            player.setColorStateList(R.id.w_root, "setBackgroundTintList", solid)
            player.setViewVisibility(R.id.w_strut, android.view.View.INVISIBLE); player.setViewVisibility(R.id.w_strut2, android.view.View.INVISIBLE)

            val lv = RemoteViews(ctx.packageName, R.layout.widget_lyrics)
            lv.setColorStateList(R.id.w_lroot, "setBackgroundTintList", solid)
            lv.setViewOutlinePreferredRadius(R.id.w_lroot, s.radius.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            lv.setImageViewBitmap(R.id.w_lcover, cover)
            lv.setViewOutlinePreferredRadius(R.id.w_lcover, 6f, TypedValue.COMPLEX_UNIT_DIP)
            lv.setTextViewText(R.id.w_ltitle, n.title + if (n.artist.isNotBlank()) " · ${n.artist}" else "")
            lv.setTextColor(R.id.w_ltitle, (s.fg and 0x00FFFFFF) or (0xCC shl 24))
            lv.setOnClickFillInIntent(R.id.w_lhead, Intent().setAction(OPEN))
            // the line being sung second from the top, bright; the others dimmer the further they are
            val cur = lineAt(lines, lyricPos(n))
            // the sung line may take two rows, the others one: nothing cut in half at the bottom
            val fit = (1 + (hdp - 58 - 48) / 24).coerceIn(2, LINE_IDS.size)
            val start = (cur - 1).coerceIn(0, (lines.size - 2).coerceAtLeast(0))
            val hi = if (s.pill) s.accent else s.fg
            LINE_IDS.forEachIndexed { k, vid ->
                val li = start + k
                if (k >= fit || li >= lines.size) { lv.setViewVisibility(vid, android.view.View.GONE); return@forEachIndexed }
                lv.setViewVisibility(vid, android.view.View.VISIBLE)
                lv.setTextViewText(vid, lines[li].second.ifBlank { "♪" })
                val now = li == cur
                lv.setInt(vid, "setMaxLines", if (now) 2 else 1)
                val alpha = if (li < cur) 0x4D else (0xA6 - 0x18 * (li - cur - 1)).coerceAtLeast(0x4D)
                lv.setTextColor(vid, if (now) hi else (s.fg and 0x00FFFFFF) or (alpha shl 24))
                lv.setTextViewTextSize(vid, TypedValue.COMPLEX_UNIT_SP, if (now) 17f else 13f)
                // tap a line: jump there in the song
                lv.setOnClickFillInIntent(vid, Intent().setAction(SEEK).putExtra("ms", lines[li].first))
            }

            // the empty parts of a page open the app too (else the StackView draws a blue outline when they're touched)
            player.setOnClickFillInIntent(R.id.w_box, Intent().setAction(OPEN))
            lv.setOnClickFillInIntent(R.id.w_lbox, Intent().setAction(OPEN))
            // the pager is upside down (see widget_list.xml): its pages are turned back
            player.setFloat(R.id.w_root, "setScaleY", -1f); lv.setFloat(R.id.w_lroot, "setScaleY", -1f)
            // no loop: a looping StackView loses its pages after an update (Android bug)
            val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(2)
                .addItem(1, player).addItem(2, lv).build()
            root.setRemoteAdapter(R.id.w_list, items)
            dev(root, s, pages = true)
            return root
        }

        private fun fill(ctx: Context, v: RemoteViews, s: WidgetStyle, n: NowPlaying?, blurBmp: Bitmap?, cover: Bitmap, list: Boolean = false): RemoteViews {
            val fg = s.fg
            val dim = (fg and 0x00FFFFFF) or (0x9E shl 24)
            val live = s.blur && IslandWallpaper.active(ctx)
            // live blur: the wallpaper draws the blurred photo behind; the widget is only a light tint over it
            val tint = (s.bg and 0x00FFFFFF) or ((s.opacity * 255 / 100 * 55 / 100) shl 24)
            // in the scrolling version, the list's frame draws the background: the page itself stays clear
            v.setColorStateList(R.id.w_root, "setBackgroundTintList", ColorStateList.valueOf(when { list -> 0; live -> tint; blurBmp != null -> 0; else -> s.bgWithAlpha }))
            if (blurBmp != null) { v.setViewVisibility(R.id.w_blur, android.view.View.VISIBLE); v.setImageViewBitmap(R.id.w_blur, blurBmp) }
            else v.setViewVisibility(R.id.w_blur, android.view.View.GONE)
            v.setViewOutlinePreferredRadius(R.id.w_root, s.radius.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            v.setViewOutlinePreferredRadius(R.id.w_cover, (s.radius * .55f).coerceAtLeast(10f), TypedValue.COMPLEX_UNIT_DIP)
            // the play button: a rounded square like the home screen's icons (or just the icon)
            v.setColorStateList(R.id.w_playbg, "setBackgroundTintList", ColorStateList.valueOf(if (s.pill) s.accent else 0))
            v.setViewOutlinePreferredRadius(R.id.w_playbg, (s.radius * .55f).coerceIn(12f, 22f), TypedValue.COMPLEX_UNIT_DIP)
            val playCol = if (s.pill) s.onAccent else fg
            v.setColorStateList(R.id.w_prev, "setBackgroundTintList", ColorStateList.valueOf(fg))
            v.setColorStateList(R.id.w_next, "setBackgroundTintList", ColorStateList.valueOf(fg))
            v.setColorStateList(R.id.w_play, "setBackgroundTintList", ColorStateList.valueOf(playCol))
            val bar = if (s.pill) s.accent else fg
            v.setColorStateList(R.id.w_progress, "setProgressTintList", ColorStateList.valueOf(bar))
            v.setColorStateList(R.id.w_progress, "setProgressBackgroundTintList", ColorStateList.valueOf((fg and 0x00FFFFFF) or (0x2E shl 24)))
            v.setTextColor(R.id.w_title, fg)
            v.setTextColor(R.id.w_artist, dim)
            v.setTextColor(R.id.w_device, (fg and 0x00FFFFFF) or (0xD0 shl 24))
            v.setColorStateList(R.id.w_device, "setBackgroundTintList", ColorStateList.valueOf((fg and 0x00FFFFFF) or (0x1F shl 24)))
            v.setTextColor(R.id.w_tl, dim); v.setTextColor(R.id.w_tr, dim)

            v.setTextViewText(R.id.w_title, n?.title ?: "Island Music")
            v.setTextViewText(R.id.w_artist, n?.artist ?: if (Spotify.signedIn.value || MediaWatcher.spotify != null) "Rien ne joue" else "Touche pour te connecter")
            val dev = n?.device.orEmpty()
            v.setTextViewText(R.id.w_device, dev)
            v.setViewVisibility(R.id.w_device, if (dev.isBlank()) android.view.View.GONE else android.view.View.VISIBLE)
            v.setProgressBar(R.id.w_progress, 1000, if (n != null && n.dur > 0) (n.position() * 1000 / n.dur).toInt().coerceIn(0, 1000) else 0, false)
            // the times run by themselves on the home screen (Chronometer), so they're exact to the second
            val now = android.os.SystemClock.elapsedRealtime()
            if (n != null && n.dur > 0) {
                val pos = n.position()
                v.setChronometer(R.id.w_tl, now - pos, null, n.playing)
                v.setChronometerCountDown(R.id.w_tr, true)
                v.setChronometer(R.id.w_tr, now + (n.dur - pos), "-%s", n.playing)
                v.setViewVisibility(R.id.w_tl, android.view.View.VISIBLE); v.setViewVisibility(R.id.w_tr, android.view.View.VISIBLE)
            } else {
                v.setViewVisibility(R.id.w_tl, android.view.View.INVISIBLE); v.setViewVisibility(R.id.w_tr, android.view.View.INVISIBLE)
            }
            val playing = n?.playing == true
            // checked = playing: changing it morphs play ⇄ pause like in the app
            v.setCompoundButtonChecked(R.id.w_play, playing)
            v.setContentDescription(R.id.w_play, if (playing) "Pause" else "Lecture")
            v.setImageViewBitmap(R.id.w_cover, cover)

            fun bc(action: String, code: Int) = PendingIntent.getBroadcast(
                ctx, code, Intent(ctx, MusicWidget::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val pill = ColorStateList.valueOf((fg and 0x00FFFFFF) or (0x1F shl 24))
            v.setColorStateList(R.id.w_libimg, "setBackgroundTintList", pill)
            v.setInt(R.id.w_libimg, "setColorFilter", (fg and 0x00FFFFFF) or (0xD0 shl 24))
            if (list) {
                v.setOnClickFillInIntent(R.id.w_lib, Intent().setAction(LIB_OPEN))
                // inside the scrolling pages: the same actions, through the list's template
                v.setOnCheckedChangeResponse(R.id.w_prev, RemoteViews.RemoteResponse.fromFillInIntent(Intent().setAction(PREV)))
                v.setOnCheckedChangeResponse(R.id.w_play, RemoteViews.RemoteResponse.fromFillInIntent(Intent().setAction(PLAY)))
                v.setOnCheckedChangeResponse(R.id.w_next, RemoteViews.RemoteResponse.fromFillInIntent(Intent().setAction(NEXT)))
                SEEK_IDS.forEachIndexed { i, id -> v.setOnClickFillInIntent(id, Intent().setAction(SEEK).putExtra("frac", (i + .5f) / 10f)) }
                v.setOnClickFillInIntent(R.id.w_cover, Intent().setAction(OPEN))
                v.setViewVisibility(R.id.w_blur, android.view.View.GONE)
                return v
            }
            v.setOnClickPendingIntent(R.id.w_lib, bc(LIB_OPEN, 60))
            // a tap flips the checkbox on the home screen at once (animation), then tells the app
            v.setOnCheckedChangeResponse(R.id.w_prev, RemoteViews.RemoteResponse.fromPendingIntent(bc(PREV, 1)))
            v.setOnCheckedChangeResponse(R.id.w_play, RemoteViews.RemoteResponse.fromPendingIntent(bc(PLAY, 2)))
            v.setOnCheckedChangeResponse(R.id.w_next, RemoteViews.RemoteResponse.fromPendingIntent(bc(NEXT, 3)))
            SEEK_IDS.forEachIndexed { i, id ->
                v.setOnClickPendingIntent(id, PendingIntent.getBroadcast(ctx, 10 + i,
                    Intent(ctx, MusicWidget::class.java).setAction(SEEK).putExtra("frac", (i + .5f) / 10f),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            // mutable on purpose: that's how the home screen can add where the widget sits (for the blur)
            val open = PendingIntent.getActivity(ctx, 4, Intent(ctx, MainActivity::class.java).putExtra("fromWidget", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            v.setOnClickPendingIntent(R.id.w_root, open)
            return v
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
        // also where the home screen pages were at that moment, so the live wallpaper can follow swipes
        ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putString("bounds", r.flattenToString())
            .putFloat("placedX", IslandWallpaper.lastX).apply()
        key = ""
        MusicWidget.updateAll(ctx)
        IslandWallpaper.recenter()
    }

    /**
     * The widget as it's really drawn. The home screen reports the whole cell it gave the widget, but
     * One UI draws widgets a bit smaller, from the same top-left corner: the real size is in the
     * widget's options (in dp; portrait = smallest width, tallest height).
     */
    fun visibleRect(ctx: Context, b: android.graphics.Rect): android.graphics.Rect {
        val mgr = AppWidgetManager.getInstance(ctx)
        val id = mgr.getAppWidgetIds(ComponentName(ctx, MusicWidget::class.java)).firstOrNull() ?: return b
        val o = mgr.getAppWidgetOptions(id)
        val d = ctx.resources.displayMetrics.density
        val land = ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val wdp = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val hdp = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        if (wdp <= 0 || hdp <= 0) return b
        val w = (wdp * d).toInt().coerceAtMost(b.width()); val h = (hdp * d).toInt().coerceAtMost(b.height())
        // centred in the cell when smaller (that's how launchers place a widget in its cell)
        val l = b.left + (b.width() - w) / 2; val t = b.top + (b.height() - h) / 2
        return android.graphics.Rect(l, t, l + w, t + h)
    }

    fun placedX(ctx: Context): Float = ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).getFloat("placedX", 0f)

    fun wallpaperBitmap(ctx: Context): Bitmap? = wallpaper(ctx)

    fun bounds(ctx: Context): android.graphics.Rect? =
        ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).getString("bounds", null)?.let { android.graphics.Rect.unflattenFromString(it) }

    fun get(ctx: Context, s: WidgetStyle): Bitmap? {
        if (IslandWallpaper.active(ctx)) return null  // the live wallpaper draws the blur itself, behind a see-through widget
        if (!hasAccess()) return null
        val b = bounds(ctx) ?: return null
        val wm = android.app.WallpaperManager.getInstance(ctx)
        val wid = runCatching { wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM) }.getOrDefault(0)
        val k = "$b|$wid|${s.blurRadius}|${s.bg}|${s.opacity}"
        if (k == key && cached != null) return cached
        val wall = wallpaper(ctx) ?: return null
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
        // (at most ~55 % even at full opacity: an opaque tint would hide the blur completely)
        android.graphics.Canvas(small).drawColor((s.bg and 0x00FFFFFF) or ((s.opacity * 255 / 100 * 55 / 100) shl 24))
        val out = Bitmap.createScaledBitmap(small, (w * 4).coerceAtMost(600), (h * 4).coerceAtMost(600), true)
        cached = out; key = k
        return out
    }

    private var wallKey = -1
    private var wallBmp: Bitmap? = null

    /** The home screen wallpaper: from the file first (works on One UI), else the drawable. Kept small. */
    private fun wallpaper(ctx: Context): Bitmap? {
        val wm = android.app.WallpaperManager.getInstance(ctx)
        val id = runCatching { wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM) }.getOrDefault(0)
        if (id == wallKey && wallBmp != null) return wallBmp
        val fromFile = runCatching {
            wm.getWallpaperFile(android.app.WallpaperManager.FLAG_SYSTEM)?.use { pfd ->
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, o)
                var sample = 1; while (maxOf(o.outWidth, o.outHeight) / sample > 1600) sample *= 2
                android.os.ParcelFileDescriptor.dup(pfd.fileDescriptor).use { p2 ->
                    android.graphics.BitmapFactory.decodeFileDescriptor(p2.fileDescriptor, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                }
            }
        }.getOrNull()
        val b = fromFile ?: runCatching { (wm.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap }.getOrNull()
            ?: runCatching {
                wm.drawable?.let { d ->
                    val bm = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888)
                    d.setBounds(0, 0, 1080, 2340); d.draw(android.graphics.Canvas(bm)); bm
                }
            }.getOrNull()
        if (b != null) { wallBmp = b; wallKey = id }
        return b
    }

    /** Why the blur isn't showing, in words, or null when it works. */
    fun problem(ctx: Context): String? = when {
        IslandWallpaper.active(ctx) -> if (bounds(ctx) == null || !ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).contains("placedX"))
            "Touche une fois le widget sur l'écran d'accueil pour placer le flou." else null
        !hasAccess() -> "Autorise « Accès à tous les fichiers » : Android ne laisse lire le fond d'écran qu'avec ça."
        bounds(ctx) == null -> "Touche une fois le widget sur l'écran d'accueil : l'app saura où il est et découpera le bon morceau de ton fond."
        wallpaper(ctx) == null -> "Ton téléphone ne laisse pas lire le fond d'écran (fond animé ou thème ?). Mets une photo comme fond."
        else -> null
    }

    internal fun boxBlur(bmp: Bitmap, r: Int) {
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

/**
 * Reads a screenshot of the home screen and finds its two colours: the one that covers the most
 * (the wallpaper's tone → a dark background) and the vivid one repeated on many small shapes
 * (the icons' colour → the play button). Colours are grouped by hue / saturation / brightness so
 * shades of the same colour count together; the icons are what's left once the background tones are set aside.
 */
object ThemeFromImage {
    data class Proposal(val wallpaper: Int, val icons: Int, val bg: Int, val accent: Int)

    fun analyze(src: Bitmap): Proposal? {
        val w = 160; val h = (src.height * w / src.width.coerceAtLeast(1)).coerceIn(40, 400)
        val b = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        // skip the status bar and the navigation bar
        val from = (h * .04f).toInt() * w; val to = (h * .97f).toInt() * w
        data class Bin(var n: Int = 0, var r: Long = 0, var g: Long = 0, var bl: Long = 0)
        val bins = HashMap<Int, Bin>()
        val hsv = FloatArray(3)
        for (i in from until to) {
            val c = px[i]
            android.graphics.Color.colorToHSV(c, hsv)
            val key = (hsv[0] / 15f).toInt() * 100 + (hsv[1] * 4).toInt().coerceAtMost(3) * 10 + (hsv[2] * 5).toInt().coerceAtMost(4)
            val bin = bins.getOrPut(key) { Bin() }
            bin.n++; bin.r += c shr 16 and 255; bin.g += c shr 8 and 255; bin.bl += c and 255
        }
        if (bins.isEmpty()) return null
        fun avg(bn: Bin) = android.graphics.Color.rgb((bn.r / bn.n).toInt(), (bn.g / bn.n).toInt(), (bn.bl / bn.n).toInt())
        val sorted = bins.entries.sortedByDescending { it.value.n }
        val wall = avg(sorted.first().value)
        val wallHsv = FloatArray(3); android.graphics.Color.colorToHSV(wall, wallHsv)
        // the icons: vivid and fairly bright, but not the wallpaper's own most common tones
        val bigTones = sorted.take(3).map { it.key }.toSet()
        val icon = sorted.filter { (k, v) ->
            val sat = (k / 10 % 10) / 4f; val v5 = (k % 10) / 5f
            k !in bigTones && sat >= .4f && v5 >= .4f && v.n > (to - from) / 400
        }.maxByOrNull { (k, v) -> v.n * (1f + (k / 10 % 10) / 3f) }?.value?.let(::avg)
            ?: android.graphics.Color.HSVToColor(floatArrayOf(wallHsv[0], .45f, .85f))
        val iconHsv = FloatArray(3); android.graphics.Color.colorToHSV(icon, iconHsv)
        val bg = android.graphics.Color.HSVToColor(floatArrayOf(wallHsv[0], (wallHsv[1] * .9f + .15f).coerceAtMost(.7f), .16f))
        val accent = android.graphics.Color.HSVToColor(floatArrayOf(iconHsv[0], iconHsv[1].coerceIn(.3f, .7f), iconHsv[2].coerceIn(.7f, .92f)))
        return Proposal(wall, icon, bg, accent)
    }
}


/** What kind of audio device a name / output type is, for the widget's animation. */
object DeviceKind {
    fun ofOutput(name: String, type: Int): String {
        val n = name.lowercase()
        return when {
            type == android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER -> "speaker"
            listOf("speaker", "enceinte", "jbl", "flip", "charge", "boom", "sonos", "soundlink", "marshall", "xboom", "partybox", "soundcore motion", "beosound", "homepod")
                .any { it in n } -> "speaker"
            listOf("buds", "pods", "earbud", "ear (", "tws", "elite", "freebuds", "liberty", "pixel buds", "beats fit", "beats studio buds", "ecouteur", "écouteur")
                .any { it in n } -> "buds"
            else -> "phones"  // headphones, a headset, wired headphones
        }
    }

    /** A Spotify Connect device type → animation (or null for this phone itself). */
    fun ofSpotify(type: String): String = when (type.lowercase()) {
        "computer" -> "laptop"
        "smartphone", "tablet" -> "phone2"
        else -> "speaker"  // speakers, TVs, cast devices, cars, consoles
    }
}
