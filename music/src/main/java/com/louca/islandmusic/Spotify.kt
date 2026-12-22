package com.louca.islandmusic

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

// ------------------------------------------------------------------ models

data class Track(
    val id: String,
    val uri: String,
    val name: String,
    val artists: List<String>,
    val album: String,
    val image: String?,        // large cover
    val thumb: String?,        // small cover (queue)
    val durationMs: Long,
)

data class Device(
    val id: String,
    val name: String,
    val type: String,          // Computer, Smartphone, Speaker, TV…
    val active: Boolean,
    val volume: Int?,          // 0..100, null when unknown
    val supportsVolume: Boolean,
)

data class Playback(
    val track: Track?,
    val playing: Boolean,
    val progressMs: Long,
    val at: Long,              // local time the progress was read
    val shuffle: Boolean,
    val repeat: Int,           // 0 off, 1 context, 2 track
    val device: Device?,
) {
    fun position(now: Long = System.currentTimeMillis()): Long {
        val d = track?.durationMs ?: 0
        val p = if (playing) progressMs + (now - at) else progressMs
        return if (d > 0) p.coerceIn(0, d) else p
    }
}

/** Why the player can't be shown right now. */
enum class Problem { NONE, NO_DEVICE, PREMIUM, NETWORK, AUTH }

// ------------------------------------------------------------------ store

object Spotify {
    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val clientId = MutableStateFlow("")
    val signedIn = MutableStateFlow(false)
    val playback = MutableStateFlow<Playback?>(null)
    val problem = MutableStateFlow(Problem.NONE)
    val queue = MutableStateFlow<List<Track>>(emptyList())
    val devices = MutableStateFlow<List<Device>>(emptyList())
    val liked = MutableStateFlow<Boolean?>(null)
    val authError = MutableStateFlow<String?>(null)
    /** The login predates the library permissions: reconnect once to see every playlist. */
    val needsReconnect = MutableStateFlow(false)
    /** Older logins can't read the last songs played on other devices (weekly recap). */
    val needsHistory = MutableStateFlow(false)
    private fun historyMissing(granted: String) = "user-read-recently-played" !in granted.split(' ')
    private fun hasScopes(granted: String) = "playlist-read-private" in granted.split(' ')
    /** Lyrics: in the player and in the widget (can be turned off in the settings). */
    val lyricsOn = MutableStateFlow(true)
    fun setLyrics(on: Boolean) { lyricsOn.value = on; prefs.edit().putBoolean("lyrics", on).apply(); MusicWidget.updateAll(app) }
    /** Lyrics earlier (+) or later (−), in ms: some speakers and earbuds play the sound late. */
    val lyricsShift = MutableStateFlow(0)
    fun setLyricsShift(ms: Int) { lyricsShift.value = ms.coerceIn(-2000, 2000); prefs.edit().putInt("lyricsShift", lyricsShift.value).apply(); MusicWidget.updateAll(app) }
    /** Background reacts to the bass (needs the microphone permission). */
    val bassOn = MutableStateFlow(true)
    fun setBass(on: Boolean) { bassOn.value = on; prefs.edit().putBoolean("bass", on).apply() }

    private var access = ""
    private var expires = 0L
    private val tokenLock = Mutex()

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        app = ctx.applicationContext
        prefs = app.getSharedPreferences("spotify", Context.MODE_PRIVATE)
        clientId.value = prefs.getString("client", "") ?: ""
        access = prefs.getString("access", "") ?: ""
        expires = prefs.getLong("expires", 0)
        signedIn.value = !prefs.getString("refresh", null).isNullOrBlank()
        bassOn.value = prefs.getBoolean("bass", true)
        lyricsOn.value = prefs.getBoolean("lyrics", true)
        lyricsShift.value = prefs.getInt("lyricsShift", 0)
        loadLibrary()
        needsReconnect.value = signedIn.value && !hasScopes(prefs.getString("granted", "") ?: "")
        needsHistory.value = signedIn.value && historyMissing(prefs.getString("granted", "") ?: "")
        AudioStateHolder.am = app.getSystemService(android.media.AudioManager::class.java)
    }

    fun setClientId(id: String) {
        clientId.value = id.trim()
        prefs.edit().putString("client", id.trim()).apply()
    }

    fun signOut() {
        prefs.edit().remove("refresh").remove("access").remove("expires").apply()
        access = ""; expires = 0
        signedIn.value = false
        playback.value = null
    }

    // ---------------------------------------------------------------- sign-in (PKCE + loopback)

    /** Fixed: Spotify's dashboard refuses a loopback redirect without a port. */
    const val PORT = 8888
    const val REDIRECT = "http://127.0.0.1:$PORT/callback"

    private const val SCOPES = "user-read-playback-state user-modify-playback-state user-read-currently-playing " +
        "user-library-read user-library-modify playlist-read-private playlist-read-collaborative user-read-recently-played"

    /**
     * Opens the Spotify sign-in page. Spotify only accepts https or a loopback IP as redirect, so the app
     * listens on 127.0.0.1 (random port — allowed for loopback) for the browser coming back with the code.
     */
    /** The sign-in page is open in the browser: the app must stay alive to receive its answer. */
    @Volatile var signingIn = false
        private set

    fun signIn(ctx: Context) {
        val id = clientId.value
        if (id.isBlank()) { authError.value = "Colle d'abord ton Client ID."; return }
        authError.value = null
        signingIn = true
        val verifier = randomString(64)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
        val state = randomString(16)
        scope.launch(Dispatchers.IO) {
            val server = runCatching { ServerSocket(PORT, 1, InetAddress.getByName("127.0.0.1")).apply { reuseAddress = true } }.getOrElse {
                signingIn = false; authError.value = "Le port $PORT est déjà utilisé, ferme l'app et réessaie."; return@launch
            }
            val redirect = REDIRECT
            val url = "https://accounts.spotify.com/authorize?response_type=code" +
                "&client_id=${enc(id)}&scope=${enc(SCOPES)}&redirect_uri=${enc(redirect)}" +
                "&code_challenge_method=S256&code_challenge=$challenge&state=$state"
            withContext(Dispatchers.Main) {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            try {
                server.soTimeout = 5 * 60_000
                server.accept().use { sock ->
                    val line = sock.getInputStream().bufferedReader().readLine() ?: ""
                    val q = Uri.parse("http://x" + line.substringAfter(' ').substringBefore(' '))
                    val code = q.getQueryParameter("code")
                    val ok = code != null && q.getQueryParameter("state") == state
                    val html = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                        <style>body{background:#0e0f12;color:#fff;font-family:sans-serif;display:flex;flex-direction:column;align-items:center;
                        justify-content:center;height:90vh;text-align:center}a{color:#000;background:#1ed760;padding:14px 26px;border-radius:30px;
                        text-decoration:none;font-weight:bold;margin-top:18px}</style></head><body>
                        <h2>${if (ok) "Connecté à Spotify" else "Connexion refusée"}</h2>
                        <p>${if (ok) "Tu peux revenir dans Island Music." else "Réessaie depuis l'app."}</p>
                        <a href="islandmusic://auth">Revenir dans l'app</a>
                        <script>setTimeout(function(){location.href='islandmusic://auth'},400)</script></body></html>"""
                    val bytes = html.toByteArray()
                    sock.getOutputStream().apply {
                        write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n" +
                            "Connection: close\r\n\r\n").toByteArray())
                        write(bytes); flush()
                    }
                    if (!ok) { authError.value = q.getQueryParameter("error")?.let { "Spotify a refusé : $it" } ?: "Connexion annulée."; return@launch }
                    exchange(id, code!!, redirect, verifier)
                }
            } catch (e: Exception) {
                authError.value = "Connexion pas terminée (délai dépassé)."
            } finally {
                runCatching { server.close() }
                signingIn = false
            }
        }
    }

    private fun exchange(id: String, code: String, redirect: String, verifier: String) {
        val r = form(
            "https://accounts.spotify.com/api/token",
            "grant_type=authorization_code&code=${enc(code)}&redirect_uri=${enc(redirect)}&client_id=${enc(id)}&code_verifier=${enc(verifier)}",
        )
        if (r == null || !r.has("access_token")) {
            authError.value = "Échec de la connexion : " + (r?.optString("error_description")?.ifBlank { null } ?: "réseau")
            return
        }
        saveTokens(r)
        signedIn.value = true
        authError.value = null
    }

    private fun saveTokens(r: JSONObject) {
        access = r.getString("access_token")
        // what this login is allowed to do: older logins can't read private playlists (that's why only « Titres likés » showed)
        r.optString("scope").takeIf { it.isNotBlank() }?.let { prefs.edit().putString("granted", it).apply(); needsReconnect.value = !hasScopes(it); needsHistory.value = historyMissing(it) }
        expires = System.currentTimeMillis() + r.optLong("expires_in", 3600) * 1000 - 60_000
        val e = prefs.edit().putString("access", access).putLong("expires", expires)
        r.optString("refresh_token").takeIf { it.isNotBlank() }?.let { e.putString("refresh", it) }
        e.apply()
    }

    private suspend fun token(force: Boolean = false): String? = tokenLock.withLock {
        if (!force && access.isNotBlank() && System.currentTimeMillis() < expires) return access
        val refresh = prefs.getString("refresh", null) ?: return null
        val r = withContext(Dispatchers.IO) {
            form("https://accounts.spotify.com/api/token",
                "grant_type=refresh_token&refresh_token=${enc(refresh)}&client_id=${enc(clientId.value)}")
        }
        if (r == null) { problem.value = Problem.NETWORK; return null }
        if (!r.has("access_token")) { signOut(); problem.value = Problem.AUTH; return null }
        saveTokens(r)
        access
    }

    // ---------------------------------------------------------------- Web API

    private class Res(val code: Int, val body: String)

    private suspend fun call(method: String, path: String, body: String? = null, retry: Boolean = true): Res? {
        val t = token() ?: return null
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL("https://api.spotify.com/v1$path").openConnection() as HttpURLConnection
                c.requestMethod = method
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.setRequestProperty("Authorization", "Bearer $t")
                if (method != "GET") {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write((body ?: "").toByteArray()) }
                }
                val code = c.responseCode
                val txt = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() } ?: ""
                if (code == 429) delay((c.getHeaderField("Retry-After")?.toLongOrNull() ?: 2) * 1000)
                Res(code, txt)
            }.getOrNull()
        }
        if (res == null) { problem.value = Problem.NETWORK; return null }
        if (res.code == 401 && retry) { token(force = true); return call(method, path, body, false) }
        if (res.code == 403 && res.body.contains("PREMIUM", true)) problem.value = Problem.PREMIUM
        return res
    }

    /** Reads the player. 204 = nothing playing anywhere (Spotify closed or killed on every device). */
    suspend fun refresh() {
        val asked = System.currentTimeMillis()
        val r = call("GET", "/me/player?additional_types=episode") ?: return
        // Spotify read the position about halfway between our question and its answer
        val readAt = System.currentTimeMillis().let { it - ((it - asked) / 2).coerceIn(0, 400) }
        when (r.code) {
            204 -> { playback.value = null; problem.value = Problem.NO_DEVICE }
            200 -> {
                val j = JSONObject(r.body)
                val pb0 = Playback(
                    track = j.optJSONObject("item")?.let(::parseTrack),
                    playing = j.optBoolean("is_playing"),
                    progressMs = j.optLong("progress_ms"),
                    at = readAt,
                    shuffle = j.optBoolean("shuffle_state"),
                    repeat = when (j.optString("repeat_state")) { "context" -> 1; "track" -> 2; else -> 0 },
                    device = j.optJSONObject("device")?.let(::parseDevice),
                )
                val old = playback.value
                val pb = keepOptimistic(pb0, old)
                if (!holdingVolume() || pb.device?.volume == old?.device?.volume) playback.value = pb
                else playback.value = pb.copy(device = pb.device?.copy(volume = old?.device?.volume))
                problem.value = Problem.NONE
                if (old?.device != null && pb.device != null && old.device.id != pb.device.id) announceDevice(pb.device)
                if (old?.track?.id != pb.track?.id || old?.playing != pb.playing || old?.device?.id != pb.device?.id) MusicWidget.updateAll(app)
                runCatching { History.observe(app, NowSource.current()) }
                if (old?.track?.id != pb.track?.id) { wantSeek = null; refreshQueue(); refreshLiked() }
            }
        }
    }

    suspend fun refreshQueue() {
        val r = call("GET", "/me/player/queue") ?: return
        if (r.code != 200) return
        val a = JSONObject(r.body).optJSONArray("queue") ?: JSONArray()
        queue.value = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::parseTrack) }
    }

    suspend fun refreshDevices() {
        val r = call("GET", "/me/player/devices") ?: return
        if (r.code != 200) return
        val a = JSONObject(r.body).optJSONArray("devices") ?: JSONArray()
        devices.value = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::parseDevice) }
    }

    private suspend fun refreshLiked() {
        val uri = playback.value?.track?.uri ?: return
        val r = call("GET", "/me/library/contains?uris=${enc(uri)}") ?: return
        if (r.code == 200) liked.value = runCatching { JSONArray(r.body).getBoolean(0) }.getOrNull()
    }

    // ---------------------------------------------------------------- commands (optimistic, then re-read)

    private fun after(ms: Long = 350) = scope.launch { delay(ms); refresh() }

    // ---- what we just asked for wins over a poll that was read before Spotify applied it
    //      (pause → poll still says "playing" → icon flips back → then pause: no more flicker)
    private var wantPlaying: Boolean? = null; private var wantPlayingUntil = 0L
    private var wantShuffle: Boolean? = null; private var wantShuffleUntil = 0L
    private var wantRepeat: Int? = null; private var wantRepeatUntil = 0L
    private var wantSeek: Long? = null; private var wantSeekUntil = 0L

    private fun keepOptimistic(n: Playback, old: Playback?): Playback {
        val now = System.currentTimeMillis()
        var r = n
        // same song still playing and only network jitter apart: settle in between instead of jumping
        if (old != null && old.playing && n.playing && old.track?.id == n.track?.id) {
            val d = n.position(now) - old.position(now)
            if (kotlin.math.abs(d) < 600) r = r.copy(progressMs = n.progressMs - d * 2 / 3)
        }
        wantPlaying?.let { w -> if (now < wantPlayingUntil && n.playing != w) r = r.copy(playing = w, progressMs = old?.position(now) ?: n.progressMs, at = now) else wantPlaying = null }
        wantShuffle?.let { w -> if (now < wantShuffleUntil && n.shuffle != w) r = r.copy(shuffle = w) else wantShuffle = null }
        wantRepeat?.let { w -> if (now < wantRepeatUntil && n.repeat != w) r = r.copy(repeat = w) else wantRepeat = null }
        wantSeek?.let { w ->
            if (now < wantSeekUntil && kotlin.math.abs(n.position(now) - (old?.position(now) ?: w)) > 2500) r = r.copy(progressMs = old?.position(now) ?: w, at = now)
            else wantSeek = null
        }
        return r
    }

    /** Explicit play or pause (the widget says which); same holding against stale polls. */
    fun setPlaying(on: Boolean) {
        val pb = playback.value
        wantPlaying = on; wantPlayingUntil = System.currentTimeMillis() + 4000
        if (pb != null) playback.value = pb.copy(playing = on, progressMs = pb.position(), at = System.currentTimeMillis())
        scope.launch { call("PUT", if (on) "/me/player/play" else "/me/player/pause"); after(600) }
    }

    fun playPause() {
        val pb = playback.value ?: return
        wantPlaying = !pb.playing; wantPlayingUntil = System.currentTimeMillis() + 4000
        playback.value = pb.copy(playing = !pb.playing, progressMs = pb.position(), at = System.currentTimeMillis())
        scope.launch { call("PUT", if (pb.playing) "/me/player/pause" else "/me/player/play"); after() }
    }

    // ---------------------------------------------------------------- library

    data class Playlist(val uri: String, val name: String, val owner: String, val image: String?, val count: Int)

    val playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val likedTracks = MutableStateFlow<List<Track>>(emptyList())

    data class Album(val uri: String, val name: String, val artist: String, val image: String?)

    val albums = MutableStateFlow<List<Album>>(emptyList())
    val likedCount = MutableStateFlow(0)
    private var meId = ""

    /** Reads the library; [progress] runs each time a part of it arrives (the widget shows it at once). */
    suspend fun refreshLibrary(progress: () -> Unit = {}) {
        if (meId.isBlank()) call("GET", "/me")?.takeIf { it.code == 200 }?.let { meId = JSONObject(it.body).optString("id") }
        // every page of playlists: the ones you made, follow, or that are shared with you
        val out = ArrayList<Playlist>()
        var path: String? = "/me/playlists?limit=50"
        while (path != null && out.size < 400) {
            val r = call("GET", path)?.takeIf { it.code == 200 } ?: break
            val j = JSONObject(r.body)
            val a = j.optJSONArray("items") ?: JSONArray()
            for (i in 0 until a.length()) {
                val p = a.optJSONObject(i) ?: continue
                val imgs = p.optJSONArray("images")
                out.add(Playlist(
                    p.optString("uri"), p.optString("name"), p.optJSONObject("owner")?.optString("display_name") ?: "",
                    imgs?.optJSONObject(0)?.optString("url"),
                    p.optJSONObject("tracks")?.optInt("total") ?: p.optJSONObject("items")?.optInt("total") ?: 0,
                ))
            }
            path = j.optString("next").takeIf { it.startsWith("https://api.spotify.com/v1") }?.removePrefix("https://api.spotify.com/v1")
            if (out.size > playlists.value.size || path == null) { playlists.value = out.toList(); progress() }
        }
        if (out.isNotEmpty() || playlists.value.isEmpty()) playlists.value = out
        saveLibrary()
        call("GET", "/me/albums?limit=50")?.takeIf { it.code == 200 }?.let { r ->
            val a = JSONObject(r.body).optJSONArray("items") ?: JSONArray()
            albums.value = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("album") }.map { al ->
                Album(al.optString("uri"), al.optString("name"),
                    (al.optJSONArray("artists")?.optJSONObject(0)?.optString("name")) ?: "", al.optJSONArray("images")?.optJSONObject(0)?.optString("url"))
            }
        }
        call("GET", "/me/tracks?limit=50")?.takeIf { it.code == 200 }?.let { r ->
            val j = JSONObject(r.body)
            likedCount.value = j.optInt("total")
            val a = j.optJSONArray("items") ?: JSONArray()
            likedTracks.value = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("track")?.let(::parseTrack) }
        }
        saveLibrary(); progress()
    }

    /** The library is kept between launches, so it shows instantly next time while it refreshes. */
    private fun saveLibrary() {
        val pl = JSONArray(); playlists.value.forEach { pl.put(JSONObject().put("u", it.uri).put("n", it.name).put("o", it.owner).put("i", it.image ?: "").put("c", it.count)) }
        val al = JSONArray(); albums.value.forEach { al.put(JSONObject().put("u", it.uri).put("n", it.name).put("a", it.artist).put("i", it.image ?: "")) }
        prefs.edit().putString("lib", JSONObject().put("p", pl).put("a", al).put("liked", likedCount.value).toString()).apply()
    }

    private fun loadLibrary() = runCatching {
        val j = JSONObject(prefs.getString("lib", null) ?: return@runCatching)
        val pl = j.optJSONArray("p") ?: JSONArray(); val al = j.optJSONArray("a") ?: JSONArray()
        playlists.value = (0 until pl.length()).map { pl.getJSONObject(it) }.map { Playlist(it.optString("u"), it.optString("n"), it.optString("o"), it.optString("i").ifBlank { null }, it.optInt("c")) }
        albums.value = (0 until al.length()).map { al.getJSONObject(it) }.map { Album(it.optString("u"), it.optString("n"), it.optString("a"), it.optString("i").ifBlank { null }) }
        likedCount.value = j.optInt("liked")
    }

    /** Plays a playlist (or album) on the device that's playing, or the first one available. */
    /** Is this Spotify device this phone? (Spotify names it after the phone's model or its name.) */
    fun isMe(d: Device?): Boolean = d != null && listOf(android.os.Build.MODEL, android.provider.Settings.Global.getString(app.contentResolver, "device_name") ?: "")
        .any { it.isNotBlank() && d.name.equals(it, ignoreCase = true) }

    /** The music plays on another device (a PC, a speaker…), not through this phone. */
    fun playingElsewhere(): Boolean {
        val local = MediaWatcher.spotify
        if (local?.playbackInfo?.playbackType == android.media.session.MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL &&
            local.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING) return false
        val pb = playback.value ?: return false
        return pb.playing && pb.device != null && !isMe(pb.device)
    }

    /** The music now plays on [d]: the widget shows which (this phone, another phone, a PC, a speaker). */
    private fun announceDevice(d: Device) {
        val me = isMe(d)
        if (me) MusicWidget.announce(app, "phone", "Retour sur", "Ce téléphone")
        else MusicWidget.announce(app, DeviceKind.ofSpotify(d.type), "Lecture sur", d.name)
    }

    fun playContext(uri: String) = scope.launch {
        call("PUT", "/me/player/play" + deviceParam(), JSONObject().put("context_uri", uri).toString()); after(600)
    }

    fun playTracks(uris: List<String>) = scope.launch {
        call("PUT", "/me/player/play" + deviceParam(), JSONObject().put("uris", JSONArray(uris)).toString()); after(600)
    }

    /** The last 50 songs played on this account, any device, with the time of each. */
    suspend fun recentPlays(): List<Pair<Long, Track>>? {
        if (!signedIn.value || needsHistory.value) return null
        val r = call("GET", "/me/player/recently-played?limit=50") ?: return null
        if (r.code != 200) return null
        val a = JSONObject(r.body).optJSONArray("items") ?: return null
        return (0 until a.length()).mapNotNull { i ->
            val j = a.optJSONObject(i) ?: return@mapNotNull null
            val at = runCatching { java.time.Instant.parse(j.getString("played_at")).toEpochMilli() }.getOrNull() ?: return@mapNotNull null
            j.optJSONObject("track")?.let { at to parseTrack(it) }
        }
    }

    /** The cover of a song noted without one. */
    suspend fun coverOf(uri: String): String? {
        val id = uri.takeIf { it.startsWith("spotify:track:") }?.substringAfterLast(':') ?: return null
        prefs.getString("cov_$id", null)?.let { return it }
        val r = call("GET", "/tracks/$id") ?: return null
        if (r.code != 200) return null
        return parseTrack(JSONObject(r.body)).let { it.thumb ?: it.image }?.also { prefs.edit().putString("cov_$id", it).apply() }
    }

    /** Liked songs: played as a list, starting at [start]. */
    fun playLiked(start: Int = 0) = scope.launch {
        // the real « Titres likés » collection (all of them, like Spotify), else the first 50 as a list
        if (meId.isNotBlank() && start == 0) {
            val r = call("PUT", "/me/player/play" + deviceParam(), JSONObject().put("context_uri", "spotify:user:$meId:collection").toString())
            if (r != null && r.code in 200..299) { after(600); return@launch }
        }
        val uris = JSONArray(); likedTracks.value.forEach { uris.put(it.uri) }
        if (uris.length() == 0) return@launch
        call("PUT", "/me/player/play" + deviceParam(), JSONObject().put("uris", uris).put("offset", JSONObject().put("position", start)).toString())
        after(600)
    }

    private suspend fun deviceParam(): String {
        if (playback.value?.device != null) return ""
        refreshDevices()
        return devices.value.firstOrNull()?.let { "?device_id=${enc(it.id)}" } ?: ""
    }

    fun next() = scope.launch { call("POST", "/me/player/next"); after(450) }
    fun prev() = scope.launch {
        // like Spotify: past 3 s, "previous" restarts the song
        val pb = playback.value
        if (pb != null && pb.position() > 3000) seek(0) else { call("POST", "/me/player/previous"); after(450) }
    }

    fun seek(ms: Long) {
        val pb = playback.value ?: return
        wantSeek = ms; wantSeekUntil = System.currentTimeMillis() + 3000
        playback.value = pb.copy(progressMs = ms, at = System.currentTimeMillis())
        scope.launch { call("PUT", "/me/player/seek?position_ms=$ms"); after(600) }
    }

    fun toggleShuffle() {
        val pb = playback.value ?: return
        wantShuffle = !pb.shuffle; wantShuffleUntil = System.currentTimeMillis() + 3000
        playback.value = pb.copy(shuffle = !pb.shuffle)
        scope.launch { call("PUT", "/me/player/shuffle?state=${!pb.shuffle}"); refreshQueue() }
    }

    fun cycleRepeat() {
        val pb = playback.value ?: return
        val n = (pb.repeat + 1) % 3
        wantRepeat = n; wantRepeatUntil = System.currentTimeMillis() + 3000
        playback.value = pb.copy(repeat = n)
        scope.launch { call("PUT", "/me/player/repeat?state=" + when (n) { 1 -> "context"; 2 -> "track"; else -> "off" }) }
    }

    fun toggleLike() {
        val uri = playback.value?.track?.uri ?: return
        val now = liked.value ?: false
        liked.value = !now
        scope.launch {
            val r = call(if (now) "DELETE" else "PUT", "/me/library?uris=${enc(uri)}")
            if (r == null || r.code >= 300) liked.value = now
        }
    }

    /** Jumps to the [index]-th song of the queue (the Web API can only skip, so it skips index + 1 times). */
    fun playFromQueue(index: Int) = scope.launch {
        repeat(index + 1) { call("POST", "/me/player/next"); delay(120) }
        after(500)
    }

    fun transfer(d: Device, play: Boolean = true) = scope.launch {
        call("PUT", "/me/player", JSONObject().put("device_ids", JSONArray().put(d.id)).put("play", play).toString())
        delay(800); refresh(); refreshDevices()
    }

    // ---- volume of the device that is actually playing (PC, speaker, TV…), throttled while dragging
    private var volHoldUntil = 0L
    private var volJob: kotlinx.coroutines.Job? = null
    private fun holdingVolume() = System.currentTimeMillis() < volHoldUntil

    fun setVolume(percent: Int) {
        val pb = playback.value ?: return
        val dev = pb.device ?: return
        val v = percent.coerceIn(0, 100)
        playback.value = pb.copy(device = dev.copy(volume = v))
        volHoldUntil = System.currentTimeMillis() + 1500
        if (volJob?.isActive == true) return
        volJob = scope.launch {
            var sent = -1
            while (true) {
                val want = playback.value?.device?.volume ?: break
                if (want == sent) break
                call("PUT", "/me/player/volume?volume_percent=$want")
                sent = want
                delay(160)
            }
        }
    }

    // ---------------------------------------------------------------- parsing & helpers

    private fun parseTrack(j: JSONObject): Track {
        val imgs = j.optJSONObject("album")?.optJSONArray("images") ?: j.optJSONArray("images") ?: JSONArray()
        val list = (0 until imgs.length()).mapNotNull { imgs.optJSONObject(it) }.sortedBy { it.optInt("width") }
        val artists = j.optJSONArray("artists")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).optString("name") } }
            ?: listOfNotNull(j.optJSONObject("show")?.optString("name"))
        return Track(
            id = j.optString("id"), uri = j.optString("uri"), name = j.optString("name"),
            artists = artists,
            album = j.optJSONObject("album")?.optString("name") ?: "",
            image = list.lastOrNull()?.optString("url"),
            thumb = (list.firstOrNull { it.optInt("width") >= 100 } ?: list.lastOrNull())?.optString("url"),
            durationMs = j.optLong("duration_ms"),
        )
    }

    private fun parseDevice(j: JSONObject) = Device(
        id = j.optString("id"), name = j.optString("name"), type = j.optString("type"),
        active = j.optBoolean("is_active"),
        volume = if (j.isNull("volume_percent")) null else j.optInt("volume_percent"),
        supportsVolume = j.optBoolean("supports_volume", true),
    )

    private fun form(url: String, body: String): JSONObject? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.outputStream.use { it.write(body.toByteArray()) }
        val txt = (if (c.responseCode >= 400) c.errorStream else c.inputStream).bufferedReader().use { it.readText() }
        JSONObject(txt)
    }.getOrNull()

    private fun randomString(n: Int): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val r = SecureRandom()
        return (1..n).map { chars[r.nextInt(chars.length)] }.joinToString("")
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

// ------------------------------------------------------------------ covers

object Covers {
    private val cache = LruCache<String, Bitmap>(60)
    private val lock = Mutex()

    internal fun put(url: String, b: Bitmap) { cache.put(url, b) }
    fun cached(url: String?): Bitmap? = url?.let { cache.get(it) }

    suspend fun load(url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.inputStream.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()?.also { lock.withLock { cache.put(url, it) } }
        }
    }

    /** A lively colour from the cover for the background (most saturated of a 12×12 thumbnail). */
    fun accent(b: Bitmap?): Int {
        if (b == null) return 0xFF1ED760.toInt()
        val s = Bitmap.createScaledBitmap(b, 12, 12, true)
        var best = 0xFF808080.toInt(); var score = -1f
        val hsv = FloatArray(3)
        for (x in 0 until 12) for (y in 0 until 12) {
            val p = s.getPixel(x, y)
            android.graphics.Color.colorToHSV(p, hsv)
            val sc = hsv[1] * (if (hsv[2] < .25f) .2f else hsv[2])
            if (sc > score) { score = sc; best = p }
        }
        return best
    }
}
