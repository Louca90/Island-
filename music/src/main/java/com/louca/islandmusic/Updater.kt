package com.louca.islandmusic

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Island Music updates itself. It looks for a new version when it opens and, thanks to a job Android runs every
 * two hours, even when it's never opened, has no widget and no special access. The APK is downloaded ahead; it's
 * installed while the app isn't on screen, silently. The one thing needed is the « install unknown apps »
 * permission, granted once: while it's missing the app says so in a banner instead of failing quietly.
 */
object Updater {
    private const val BASE = "https://raw.githubusercontent.com/Louca90/Island-/main/dist/"
    val state = MutableStateFlow("")
    val auto = MutableStateFlow(true)
    /** A newer version is downloaded and waits. */
    val ready = MutableStateFlow(false)
    /** Confirmation screen waiting for the app to be on screen (Android won't show it from the background). */
    @Volatile var pendingConfirm: Intent? = null
    /** The app is on screen: don't replace it under the user's fingers. */
    @Volatile var visible = false
    private val lock = kotlinx.coroutines.sync.Mutex()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("update", Context.MODE_PRIVATE)

    fun init(ctx: Context) { auto.value = prefs(ctx).getBoolean("auto", true); schedule(ctx) }

    fun setAuto(ctx: Context, on: Boolean) { auto.value = on; prefs(ctx).edit().putBoolean("auto", on).apply() }

    fun current(ctx: Context): Long = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode

    fun versionName(ctx: Context): String = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun askPermission(ctx: Context) = ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        android.net.Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    /** The « allow once » banner, put away for three days. */
    fun snoozed(ctx: Context) = System.currentTimeMillis() < prefs(ctx).getLong("snooze", 0)
    fun snooze(ctx: Context) = prefs(ctx).edit().putLong("snooze", System.currentTimeMillis() + 3 * 24 * 3600_000L).apply()

    /** Android wakes the app every two hours or so, on any network, also after a restart of the phone. */
    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(android.app.job.JobScheduler::class.java)
        if (js.getPendingJob(JOB) != null) return
        runCatching {
            js.schedule(android.app.job.JobInfo.Builder(JOB, android.content.ComponentName(ctx, UpdateJob::class.java))
                .setPeriodic(2 * 3600_000L).setRequiredNetworkType(android.app.job.JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
        }
    }
    private const val JOB = 4201

    private fun apk(ctx: Context) = File(ctx.filesDir, "update.apk")

    /** The version of the downloaded file, if it's really a newer Island Music (GitHub can serve the old file for a few minutes). */
    private fun downloaded(ctx: Context): Long = apk(ctx).takeIf { it.exists() }?.let { f ->
        runCatching { ctx.packageManager.getPackageArchiveInfo(f.path, 0) }.getOrNull()?.takeIf { it.packageName == ctx.packageName }?.longVersionCode
    } ?: 0L

    /** [opened]: the app just came on screen — check almost every time (a tiny text file). [now]: install even if on screen. */
    suspend fun check(ctx: Context, manual: Boolean = false, opened: Boolean = false, now: Boolean = manual) = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        if (!lock.tryLock()) return@withContext
        try {
            val p = prefs(app)
            if (!manual && !now && !p.getBoolean("auto", true)) return@withContext
            val mine = current(app)
            var have = downloaded(app)
            if (have in 1..mine) { apk(app).delete(); have = 0 }
            val every = if (opened) 60_000L else 20 * 60_000L   // on opening: 1 min; in the background: 20 min
            if (manual || System.currentTimeMillis() - p.getLong("last", 0) >= every) {
                if (manual) state.value = "Recherche…"
                val latest = fetch(BASE + "version.txt")?.toString(Charsets.UTF_8)?.trim()?.toLongOrNull()
                if (latest != null) p.edit().putLong("last", System.currentTimeMillis()).apply()
                if (latest == null) { if (have == 0L) { if (manual) state.value = "Impossible de vérifier (pas de connexion ?)"; return@withContext } }
                else if (latest <= mine) { state.value = "À jour"; ready.value = false; return@withContext }
                else if (have < latest) {
                    state.value = "Téléchargement de la mise à jour…"
                    val tmp = File(app.filesDir, "update.part")
                    // the query makes GitHub's cache give the new file, not yesterday's
                    if (!download(BASE + "IslandMusic.apk?v=$latest", tmp)) { state.value = "Échec du téléchargement, nouvel essai plus tard"; p.edit().remove("last").apply(); return@withContext }
                    tmp.renameTo(apk(app))
                    have = downloaded(app)
                    if (have <= mine) { apk(app).delete(); state.value = "Nouvelle version bientôt disponible"; return@withContext }
                }
            }
            if (have <= mine) return@withContext
            ready.value = true
            if (!canInstall(app)) { state.value = "Mise à jour prête : autorise l'installation"; return@withContext }
            if (visible && !now) { state.value = "Mise à jour prête"; return@withContext }  // the banner, or when the app is left
            state.value = "Installation…"
            install(app, apk(app))
        } catch (e: Exception) {
            state.value = "Échec : ${e.message ?: e.javaClass.simpleName}"
        } finally { lock.unlock() }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8000; readTimeout = 60000; setRequestProperty("Cache-Control", "no-cache")
    }

    private fun fetch(url: String): ByteArray? = runCatching {
        val c = open(url); if (c.responseCode != 200) null else c.inputStream.use { it.readBytes() }
    }.getOrNull()

    private fun download(url: String, to: File): Boolean = runCatching {
        val c = open(url)
        if (c.responseCode != 200) return false
        c.inputStream.use { i -> to.outputStream().use { i.copyTo(it) } }
        c.contentLengthLong.let { it <= 0 || it == to.length() }
    }.getOrDefault(false)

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
                // from the background Android silently ignores it: keep it for the next time the app is on screen
                Updater.pendingConfirm = confirm
                if (Updater.visible) runCatching { ctx.startActivity(confirm); Updater.pendingConfirm = null }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.state.value = "Mise à jour installée"
            else -> Updater.state.value = "Échec : " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "installation refusée")
        }
    }
}

/** Every couple of hours, app closed or not: a new version? And the last songs heard, for the recap. */
class UpdateJob : android.app.job.JobService() {
    private var work: kotlinx.coroutines.Job? = null
    override fun onStartJob(params: android.app.job.JobParameters): Boolean {
        Spotify.init(applicationContext)
        work = Spotify.scope.launch {
            runCatching { History.importRecent(applicationContext) }
            // last: installing closes the app
            runCatching { Updater.check(applicationContext) }
            jobFinished(params, false)
        }
        return true
    }
    override fun onStopJob(params: android.app.job.JobParameters): Boolean { work?.cancel(); return true }
}

/** After an update or a restart of the phone: the widget comes back at once and the checks go on. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED && intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Spotify.init(ctx)
        Updater.schedule(ctx)
        MediaWatcher.rebind(ctx)
        MusicWidget.updateAll(ctx)
    }
}
