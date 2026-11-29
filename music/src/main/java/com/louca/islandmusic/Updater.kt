package com.louca.islandmusic

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Island Music updates itself: it checks on its own (each time the app opens, and every 20 min from the widget / Spotify changes),
 * downloads the new APK and installs it. The first time Android asks to confirm; after that,
 * since the app installed itself, Android lets it update silently (Android 12+).
 */
object Updater {
    private const val BASE = "https://raw.githubusercontent.com/Louca90/Island-/main/dist/"
    val state = MutableStateFlow("")
    val auto = MutableStateFlow(true)
    /** Confirmation screen waiting for the app to be on screen (Android won't show it from the background). */
    @Volatile var pendingConfirm: Intent? = null
    @Volatile private var busy = false

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("update", Context.MODE_PRIVATE)

    fun init(ctx: Context) { auto.value = prefs(ctx).getBoolean("auto", true) }

    fun setAuto(ctx: Context, on: Boolean) { auto.value = on; prefs(ctx).edit().putBoolean("auto", on).apply() }

    fun current(ctx: Context): Long = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode

    fun versionName(ctx: Context): String = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    /** [opened]: the app just came on screen — check almost every time (a tiny text file). */
    suspend fun check(ctx: Context, manual: Boolean = false, opened: Boolean = false) = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        if (busy) return@withContext
        if (!manual) {
            if (!prefs(app).getBoolean("auto", true)) return@withContext
            val last = prefs(app).getLong("last", 0)
            val every = if (opened) 60_000L else 20 * 60_000L   // on opening: 1 min; in the background: 20 min
            if (System.currentTimeMillis() - last < every) return@withContext
        }
        busy = true
        try {
            prefs(app).edit().putLong("last", System.currentTimeMillis()).apply()
            if (manual) state.value = "Recherche…"
            val latest = fetch(BASE + "version.txt")?.toString(Charsets.UTF_8)?.trim()?.toLongOrNull()
            if (latest == null) { if (manual) state.value = "Impossible de vérifier (pas de connexion ?)"; return@withContext }
            if (latest <= current(app)) { state.value = "À jour"; return@withContext }
            state.value = "Téléchargement de la mise à jour…"
            val apk = fetch(BASE + "IslandMusic.apk") ?: run { state.value = "Échec du téléchargement"; return@withContext }
            if (apk.size < 500_000) { state.value = "Fichier de mise à jour invalide"; return@withContext }
            val f = File(app.cacheDir, "update.apk").apply { writeBytes(apk) }
            state.value = "Installation…"
            install(app, f)
        } catch (e: Exception) {
            state.value = "Échec : ${e.message ?: e.javaClass.simpleName}"
        } finally { busy = false }
    }

    private fun fetch(url: String): ByteArray? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 60000
        c.setRequestProperty("Cache-Control", "no-cache")
        if (c.responseCode != 200) null else c.inputStream.use { it.readBytes() }
    }.getOrNull()

    private fun install(ctx: Context, f: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("island-music.apk", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val cb = PendingIntent.getBroadcast(ctx, 77, Intent(ctx, UpdateReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(cb.intentSender)
        }
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                Updater.state.value = "Confirme l'installation"
                Updater.pendingConfirm = confirm
                runCatching { ctx.startActivity(confirm); Updater.pendingConfirm = null }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.state.value = "Mise à jour installée"
            else -> Updater.state.value = "Échec : " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "installation refusée")
        }
    }
}
