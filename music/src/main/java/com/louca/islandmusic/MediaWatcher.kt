package com.louca.islandmusic

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.launch

/**
 * Watches Spotify's media session on this phone, so the widget follows along by itself
 * (Spotify opened, song changed, paused…) even when Island Music isn't open.
 * Android only gives media sessions to a notification listener: the user grants "Notification access" once.
 */
class MediaWatcher : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private var msm: MediaSessionManager? = null
    private val watched = HashMap<MediaSessionToken, MediaController>()
    private var lastRun = 0L

    private val cb = object : MediaController.Callback() {
        // the widget follows the session at once (no network), the app's state refreshes a moment later
        override fun onMetadataChanged(metadata: MediaMetadata?) { MusicWidget.updateAll(applicationContext); poke() }
        override fun onPlaybackStateChanged(state: PlaybackState?) { MusicWidget.updateAll(applicationContext); poke() }
        override fun onSessionDestroyed() { spotify = null; MusicWidget.updateAll(applicationContext); poke() }
    }

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { list -> attach(list.orEmpty()) }

    private fun attach(list: List<MediaController>) {
        val spotify = list.filter { it.packageName == SPOTIFY }
        val keep = spotify.map { MediaSessionToken(it.sessionToken) }.toSet()
        watched.keys.filter { it !in keep }.forEach { k -> watched.remove(k)?.unregisterCallback(cb) }
        spotify.forEach { c ->
            val k = MediaSessionToken(c.sessionToken)
            if (k !in watched) { c.registerCallback(cb, main); watched[k] = c }
        }
        Companion.spotify = spotify.firstOrNull()
        MusicWidget.updateAll(applicationContext)
        if (spotify.isNotEmpty()) poke()
    }

    /** Several events arrive together (track + state): wait a moment, then refresh once. */
    private val run = Runnable {
        lastRun = System.currentTimeMillis()
        Spotify.init(applicationContext)
        Spotify.scope.launch {
            runCatching { Spotify.refresh() }
            MusicWidget.updateAll(applicationContext)
            runCatching { Updater.check(applicationContext) }  // at most every 3 h
        }
    }

    private fun poke() {
        main.removeCallbacks(run)
        val wait = (1200 - (System.currentTimeMillis() - lastRun)).coerceIn(350, 1200)
        main.postDelayed(run, wait)
    }

    override fun onListenerConnected() {
        val m = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        msm = m
        val me = ComponentName(this, MediaWatcher::class.java)
        runCatching {
            m.addOnActiveSessionsChangedListener(sessions, me, main)
            attach(m.getActiveSessions(me))
        }
    }

    override fun onListenerDisconnected() {
        runCatching { msm?.removeOnActiveSessionsChangedListener(sessions) }
        watched.values.forEach { it.unregisterCallback(cb) }
        watched.clear()
        spotify = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn?.packageName == SPOTIFY && watched.isEmpty()) {
            runCatching { attach(msm?.getActiveSessions(ComponentName(this, MediaWatcher::class.java)).orEmpty()) }
        }
    }

    /** MediaSession.Token as a map key. */
    private data class MediaSessionToken(val t: android.media.session.MediaSession.Token)

    companion object {
        const val SPOTIFY = "com.spotify.music"
        /** Spotify's own media session on this phone (what the lock screen shows), when there is one. */
        @Volatile var spotify: MediaController? = null
        fun granted(ctx: Context) = androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        fun openSettings(ctx: Context) = ctx.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, MediaWatcher::class.java).flattenToString())
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
