package com.louca.islandmusic

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * On the wireless charger the app shows by itself: screen woken up, over the lock screen, in landscape, for as long
 * as the phone sits there. [MediaWatcher] keeps the process alive to notice the charger even with the screen off;
 * opening a screen from the background needs « display over other apps ».
 */
object Standby {
    const val EXTRA = "standby"
    val enabled = MutableStateFlow(false)
    /** The app is on screen because of the charger. */
    val active = MutableStateFlow(false)
    private val main = Handler(Looper.getMainLooper())

    private fun prefs(c: Context) = c.getSharedPreferences("standby", Context.MODE_PRIVATE)
    fun init(c: Context) { enabled.value = prefs(c).getBoolean("on", false) }
    fun set(c: Context, on: Boolean) { enabled.value = on; prefs(c).edit().putBoolean("on", on).apply() }

    fun canShow(c: Context) = Settings.canDrawOverlays(c)
    fun askShow(c: Context) = c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun isWireless(battery: Intent?) = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == BatteryManager.BATTERY_PLUGGED_WIRELESS
    fun onCharger(c: Context) = isWireless(c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))

    /**
     * Says when the phone is put on the wireless charger and when it's taken off. A phone being placed loses and
     * finds the coil again several times: a change counts once it has held for a moment.
     */
    class Charger(private val ctx: Context, private val onPlaced: () -> Unit, private val onRemoved: () -> Unit) : BroadcastReceiver() {
        private var placed: Boolean? = null
        private var seen = false
        private val settle = Runnable {
            if (seen == placed) return@Runnable
            placed = seen
            if (seen) onPlaced() else onRemoved()
        }

        fun start() {
            // the current state comes at once: already on the charger isn't "just placed"
            val now = ctx.registerReceiver(this, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            seen = isWireless(now); placed = seen
        }
        fun stop() { main.removeCallbacks(settle); runCatching { ctx.unregisterReceiver(this) } }

        override fun onReceive(c: Context, i: Intent) {
            val w = isWireless(i)
            if (placed == null || w == seen) return
            seen = w
            main.removeCallbacks(settle)
            if (w == placed) return
            awake(ctx, 6_000)  // asleep, the phone would doze off again before the delay ends
            main.postDelayed(settle, if (w) 400L else 1200L)
        }
    }

    private fun awake(c: Context, ms: Long) {
        runCatching { c.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "IslandMusic:charger").acquire(ms) }
    }

    fun open(c: Context) {
        if (!enabled.value || !canShow(c)) return
        // not in the middle of a call
        val mode = c.getSystemService(android.media.AudioManager::class.java).mode
        if (mode == android.media.AudioManager.MODE_IN_CALL || mode == android.media.AudioManager.MODE_IN_COMMUNICATION || mode == android.media.AudioManager.MODE_RINGTONE) return
        runCatching { c.startActivity(Intent(c, MainActivity::class.java).putExtra(EXTRA, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
        // the activity turns the screen on itself; if the phone stayed dark, wake it the old way
        main.postDelayed({
            val pm = c.getSystemService(PowerManager::class.java)
            @Suppress("DEPRECATION")
            if (!pm.isInteractive) runCatching {
                pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "IslandMusic:screen").acquire(3_000)
            }
        }, 900)
    }
}
