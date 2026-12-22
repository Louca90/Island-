package com.louca.islandmusic

import android.graphics.*
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** Pictures of the recap and the library, upright and in landscape (build/screen-shots). */
abstract class Screens {
    protected fun shoot(name: String, wait: Long = 2500, ui: @androidx.compose.runtime.Composable () -> Unit) {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { ui() }
        repeat((wait / 16).toInt()) { ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS); if (it % 20 == 0) Thread.sleep(15) }
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(0xFF0E1119.toInt()); v.draw(this) }
        File("build/screen-shots").mkdirs()
        File("build/screen-shots/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun data() {
        val c = RuntimeEnvironment.getApplication()
        Spotify.init(c)
        val now = System.currentTimeMillis(); val h = 3600_000L
        val songs = listOf("SPIDER" to listOf("GIMS", "DYSTINCT"), "Ciel" to listOf("GIMS"), "Un titre vraiment très long qui dépasse" to listOf("Artiste Test"), "Nuit" to listOf("Luna"), "Route" to listOf("Kilo"), "Sable" to listOf("Mer"), "Autre" to listOf("Luna"))
        val f = File(c.filesDir, "plays.jsonl"); f.parentFile!!.mkdirs()
        f.writeText((0 until 160).joinToString("") { i ->
            val (t, a) = songs[(i * i + i / 3) % songs.size]
            org.json.JSONObject().put("s", now - i * 2 * h - (i % 5) * 600_000).put("t", t).put("a", org.json.JSONArray(a)).put("m", 120_000 + (i * 37 % 90) * 1000).put("u", "").put("i", "").toString() + "\n" })
        Spotify.playlists.value = (1..14).map { Spotify.Playlist("spotify:playlist:$it", "Playlist numéro $it", "Louca", null, it * 7) }
    }

    protected val from = androidx.compose.ui.geometry.Rect(40f, 300f, 1000f, 500f)
}

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class PortraitTest : Screens() {
    @Test @Config(qualifiers = "w360dp-h780dp-port-xxhdpi") fun portrait() { data(); shoot("recap_port") { RecapPage(from) {} }; shoot("recap_port_mid", 230) { RecapPage(from) {} }; shoot("lib_port") { LibrarySheet {} } }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class LandscapeTest : Screens() {
    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi") fun landscape() { data(); shoot("recap_land") { RecapPage(from) {} }; shoot("lib_land") { LibrarySheet {} } }
}
