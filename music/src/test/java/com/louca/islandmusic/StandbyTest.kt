package com.louca.islandmusic

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.BatteryManager
import android.view.WindowManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSettings
import java.util.concurrent.TimeUnit

/** The wireless charger: put down, taken off, the coil lost for an instant, a cable instead. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w360dp-h780dp-port-xxhdpi")
class StandbyTest {
    private val c: Application get() = RuntimeEnvironment.getApplication()
    private fun plug(type: Int) { @Suppress("DEPRECATION") c.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_PLUGGED, type)); idle(1) }
    private fun idle(ms: Long) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)
    private val coil = BatteryManager.BATTERY_PLUGGED_WIRELESS

    @Test fun charger() {
        val log = ArrayList<String>()
        plug(0)
        Standby.Charger(c, { log += "on" }, { log += "off" }).start(); idle(3000)
        plug(BatteryManager.BATTERY_PLUGGED_USB); idle(3000); plug(0); idle(3000); assertEquals("a cable does nothing", emptyList<String>(), log)
        plug(coil); idle(3000); assertEquals(listOf("on"), log)
        plug(coil); plug(0); idle(300); plug(coil); idle(3000); assertEquals("a slip of the coil isn't a removal", listOf("on"), log)
        plug(0); idle(3000); assertEquals(listOf("on", "off"), log)
        plug(coil); idle(100); plug(0); idle(3000); assertEquals("a brush over the pad isn't a placement", listOf("on", "off"), log)
        // the app starting while already on the pad: nothing pops up
        plug(coil); idle(3000); log.clear()
        val late = ArrayList<String>(); Standby.Charger(c, { late += "on" }, { late += "off" }).start(); idle(3000)
        assertEquals(emptyList<String>(), late); plug(0); idle(3000); assertEquals(listOf("off"), late)
    }

    @Test fun opensOnlyWhenAllowed() {
        Standby.set(c, true); ShadowSettings.setCanDrawOverlays(false)
        Standby.open(c); assertNull(shadowOf(c).nextStartedActivity)
        ShadowSettings.setCanDrawOverlays(true)
        Standby.set(c, false); Standby.open(c); assertNull(shadowOf(c).nextStartedActivity)
        Standby.set(c, true); Standby.open(c)
        assertTrue(shadowOf(c).nextStartedActivity.getBooleanExtra(Standby.EXTRA, false))
        val am = c.getSystemService(android.media.AudioManager::class.java); am.mode = android.media.AudioManager.MODE_IN_CALL
        Standby.open(c); assertNull("not during a call", shadowOf(c).nextStartedActivity)
    }

    @Test fun screen() {
        plug(coil)
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(c, MainActivity::class.java).putExtra(Standby.EXTRA, true)).setup().get()
        fun awake() = a.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        idle(500)
        assertTrue(Standby.active.value); assertTrue(awake())
        assertEquals("camera on the left, whatever the sensor says", ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, a.requestedOrientation)
        assertTrue(shadowOf(a).showWhenLocked); assertTrue(shadowOf(a).turnScreenOn)
        idle(3_600_000); assertTrue("an hour later still there", Standby.active.value && awake())
        plug(0); idle(3000)
        assertFalse(Standby.active.value); assertFalse(awake()); assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, a.requestedOrientation)
    }

    @Test fun oldIntentOffTheCharger() {
        plug(0)
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(c, MainActivity::class.java).putExtra(Standby.EXTRA, true)).setup().get()
        assertFalse(Standby.active.value); assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, a.requestedOrientation)
    }
}
