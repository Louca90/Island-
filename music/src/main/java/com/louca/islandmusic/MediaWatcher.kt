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
            runCatching { Updater.check(applicationContext) }  // at most every 20 min
        }
    }

    private fun poke() {
        main.removeCallbacks(run)
        val wait = (900 - (System.currentTimeMillis() - lastRun)).coerceIn(120, 900)
        main.postDelayed(run, wait)
    }

    /**
     * Music started on another device (the PC, a speaker…) has no session on the phone: then the widget
     * asks Spotify itself, often while the screen is on, and right away when it turns on. Nothing runs
     * while the screen is off.
     */
    private val poll = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            val pm = getSystemService(android.os.PowerManager::class.java)
            val hasWidgets = android.appwidget.AppWidgetManager.getInstance(applicationContext)
                .getAppWidgetIds(ComponentName(applicationContext, MusicWidget::class.java)).isNotEmpty()
            if (!pm.isInteractive || !hasWidgets) return
            val localPlaying = spotify?.playbackState?.state == PlaybackState.STATE_PLAYING
            if (!localPlaying) {  // the phone's own session already tells us everything when it plays
                Spotify.init(applicationContext)
                Spotify.scope.launch { runCatching { Spotify.refresh() }; MusicWidget.updateAll(applicationContext) }
            }
            main.postDelayed(this, if (Spotify.playback.value?.playing == true) 8_000 else 15_000)
        }
    }

    private val screen = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: android.content.Intent) {
            if (i.action == android.content.Intent.ACTION_SCREEN_OFF) { main.removeCallbacks(poll); return }
            // screen on / unlocked: re-attach to Spotify (it may have started meanwhile) and refresh at once
            runCatching { attach(msm?.getActiveSessions(ComponentName(this@MediaWatcher, MediaWatcher::class.java)).orEmpty()) }
            main.post(poll)
        }
    }

    /** Headphones, earbuds or a speaker connecting (or going away) → the widget's device animation. */
    private var outputsReady = false
    private val outputs = object : android.media.AudioDeviceCallback() {
        private val kinds = setOf(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
            android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER, android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_USB_HEADSET)
        override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>) {
            if (!outputsReady) return  // the first call lists what's already there
            val d = added.firstOrNull { it.isSink && it.type in kinds } ?: return
            val name = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Écouteurs"
            // while the music plays on the PC, say so: the earbuds are connected, the music stays where it is
            val elsewhere = Spotify.playingElsewhere()
            MusicWidget.announce(applicationContext, DeviceKind.ofOutput(name, d.type),
                if (elsewhere) "Connecté · musique sur ${Spotify.playback.value?.device?.name ?: "un autre appareil"}" else "Connecté", name)
        }
        override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>) {
            if (removed.none { it.isSink && it.type in kinds }) return
            val am = getSystemService(android.media.AudioManager::class.java)
            val still = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any { it.type in kinds }
            // the sound only "comes back to the phone" if the music actually plays here, not on the PC
            if (!still && !Spotify.playingElsewhere()) MusicWidget.announce(applicationContext, "phone", "Retour sur", "Ce téléphone")
        }
    }

    private var charger: Standby.Charger? = null

    override fun onListenerConnected() {
        Standby.init(applicationContext)
        charger?.stop()
        charger = Standby.Charger(applicationContext, onPlaced = { Standby.open(applicationContext) }, onRemoved = { }).also { c -> runCatching { c.start() } }
        val m = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        msm = m
        runCatching {
            outputsReady = false
            getSystemService(android.media.AudioManager::class.java).registerAudioDeviceCallback(outputs, main)
            main.postDelayed({ outputsReady = true }, 1500)
        }
        runCatching {
            registerReceiver(screen, android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_SCREEN_ON); addAction(android.content.Intent.ACTION_SCREEN_OFF)
                addAction(android.content.Intent.ACTION_USER_PRESENT)
            }, if (android.os.Build.VERSION.SDK_INT >= 33) Context.RECEIVER_NOT_EXPORTED else 0)
        }
        main.post(poll)
        val me = ComponentName(this, MediaWatcher::class.java)
        runCatching {
            m.addOnActiveSessionsChangedListener(sessions, me, main)
            attach(m.getActiveSessions(me))
        }
    }

    override fun onDestroy() { charger?.stop(); charger = null; super.onDestroy() }

    override fun onListenerDisconnected() {
        charger?.stop(); charger = null
        runCatching { getSystemService(android.media.AudioManager::class.java).unregisterAudioDeviceCallback(outputs) }
        runCatching { unregisterReceiver(screen) }
        main.removeCallbacks(poll)
        runCatching { msm?.removeOnActiveSessionsChangedListener(sessions) }
        watched.values.forEach { it.unregisterCallback(cb) }
        watched.clear()
        spotify = null
        // Android (or the battery saver) cut us off: ask to be connected again, or the widget would freeze
        runCatching { NotificationListenerService.requestRebind(ComponentName(this, MediaWatcher::class.java)) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Spotify posts (or updates) its notification on every play, pause and new song: a sure signal
        if (sbn?.packageName != SPOTIFY) return
        if (watched.isEmpty()) runCatching { attach(msm?.getActiveSessions(ComponentName(this, MediaWatcher::class.java)).orEmpty()) }
        MusicWidget.updateAll(applicationContext)
        poke()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName == SPOTIFY) { MusicWidget.updateAll(applicationContext); poke() }
    }

    /** MediaSession.Token as a map key. */
    private data class MediaSessionToken(val t: android.media.session.MediaSession.Token)

    companion object {
        const val SPOTIFY = "com.spotify.music"
        /** Spotify's own media session on this phone (what the lock screen shows), when there is one. */
        @Volatile var spotify: MediaController? = null
        /** Called when the app opens: reconnects the watcher if Android had dropped it. */
        fun rebind(ctx: Context) {
            if (granted(ctx)) runCatching { NotificationListenerService.requestRebind(ComponentName(ctx, MediaWatcher::class.java)) }
        }
        fun granted(ctx: Context) = androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        fun openSettings(ctx: Context) = ctx.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, MediaWatcher::class.java).flattenToString())
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
