package com.louca.islandmusic

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** One key of the deck. [type]: app, url, keys, text, media, command, lock, sleep, mute, screenshot. */
data class DeckButton(
    val label: String,
    val color: Int,
    val icon: String = "",
    val type: String = "app",
    val target: String = "",
    /** App keys: pressing again closes the app when it's open. */
    val closeIfOpen: Boolean = true,
    /** App keys: exe name(s) to watch, when the app isn't recognised by itself. */
    val process: String = "",
) {
    fun json(): JSONObject = JSONObject().put("label", label).put("color", String.format("#%06X", color and 0xFFFFFF))
        .put("icon", icon).put("action", JSONObject().put("type", type).put("target", target).apply {
            if (type == "app" || type == "launch") { put("toggle", closeIfOpen); if (process.isNotBlank()) put("process", process) }
        })
    val isAppKey get() = (type == "app" || type == "launch") && closeIfOpen && "://" !in target
}

data class AudioApp(val id: String, val name: String, val volume: Int, val muted: Boolean)
data class ClaudeItem(val role: String, val kind: String, val text: String)
data class PcApp(val name: String, val target: String)
data class ClaudeSession(val id: String, val title: String, val project: String, val mtime: Long, val active: Boolean,
                         val chat: Boolean = false, val preview: String = "")

/** Look of the deck and of the Claude feed — kept on the phone. */
data class PcLook(
    val cols: Int = 3,
    val style: String = "tile",   // tile | solid | outline
    val claudeSize: Int = 14,
    val claudeTools: Boolean = true,
    val claudeSession: String = "", // "" = the most recent one, "new" = a new conversation
    /** For a new conversation: the project folder it starts in ("" = a plain discussion). */
    val claudeProject: String = "",
    /** After "Allumer le PC": switch its screen off as soon as it's back. */
    val darkOnWake: Boolean = true,
    /** …and ignore the PC's own keyboard and mouse meanwhile (Ctrl+Alt+U on the PC gives them back). */
    val lockInput: Boolean = true,
)

/** Talks to Island PC on the computer (same network, or Tailscale). */
object Pc {
    private var prefs: android.content.SharedPreferences? = null
    private var appCtx: Context? = null
    val address = MutableStateFlow("")
    val code = MutableStateFlow("")
    val online = MutableStateFlow<Boolean?>(null)
    /** Connected at least once with this address: a drop then shows "reconnecting", not the setup screen. */
    val wasOnline = MutableStateFlow(false)
    val error = MutableStateFlow("")
    val pcName = MutableStateFlow("")
    val version = MutableStateFlow("")
    val updateState = MutableStateFlow("")
    val buttons = MutableStateFlow<List<DeckButton>>(emptyList())
    val master = MutableStateFlow<AudioApp?>(null)
    val apps = MutableStateFlow<List<AudioApp>>(emptyList())
    val claude = MutableStateFlow<List<ClaudeItem>>(emptyList())
    val claudeActive = MutableStateFlow(false)
    val claudeTitle = MutableStateFlow("")
    val sessions = MutableStateFlow<List<ClaudeSession>>(emptyList())
    val mixerOpen = MutableStateFlow(false)
    val look = MutableStateFlow(PcLook())
    /** On/off of the PC toggles: mic (muted), mute, dark, awake. */
    val states = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    /** key -> Bitmap, or the time a "no icon" answer was seen (asked again after a while: the PC may have it later). */
    private val icons = java.util.concurrent.ConcurrentHashMap<String, Any>()

    fun init(ctx: Context) {
        if (prefs != null) return
        System.setProperty("http.keepAlive", "false")
        prefs = ctx.getSharedPreferences("pc", Context.MODE_PRIVATE)
        val p = prefs!!
        address.value = p.getString("addr", "") ?: ""
        code.value = p.getString("code", "") ?: ""
        pcName.value = p.getString("name", "") ?: ""
        look.value = PcLook(
            p.getInt("cols", 3), p.getString("style", "tile") ?: "tile", p.getInt("csize", 14),
            p.getBoolean("ctools", true), p.getString("csession", "") ?: "", p.getString("cproject", "") ?: "",
            p.getBoolean("darkwake", true), p.getBoolean("lockinput", true),
        )
        Wol.load(ctx)
        appCtx = ctx.applicationContext
    }

    fun setLook(l: PcLook) {
        look.value = l
        prefs?.edit()?.putInt("cols", l.cols)?.putString("style", l.style)?.putInt("csize", l.claudeSize)
            ?.putBoolean("ctools", l.claudeTools)?.putString("csession", l.claudeSession)?.putString("cproject", l.claudeProject)?.putBoolean("darkwake", l.darkOnWake)?.putBoolean("lockinput", l.lockInput)?.apply()
    }

    val configured get() = address.value.isNotBlank() && code.value.isNotBlank()

    fun save(addr: String, c: String) {
        android.util.Log.w("IslandPc", "save($addr) from ${Throwable().stackTrace.drop(1).take(4).joinToString(" < ") { it.methodName }}")
        val a = addr.trim().removePrefix("http://").trimEnd('/').let { if (it.isBlank() || ':' in it) it else "$it:8765" }
        address.value = a; code.value = c.trim()
        prefs?.edit()?.putString("addr", a)?.putString("code", c.trim())?.apply()
        online.value = null; fails = 0; wasOnline.value = false; error.value = ""
    }

    fun forget() { save("", ""); buttons.value = emptyList(); claude.value = emptyList() }

    @Volatile private var fails = 0

    /** Any request. Only a wrong code changes the connection state here; [heartbeat] decides online/offline. */
    private suspend fun req(method: String, path: String, body: Any? = null, timeout: Int = 8000): JSONObject? = withContext(Dispatchers.IO) {
        if (!configured) return@withContext null
        runCatching {
            val c = URL("http://${address.value}$path").openConnection() as HttpURLConnection
            c.requestMethod = method; c.connectTimeout = 3000; c.readTimeout = timeout
            c.setRequestProperty("X-Code", code.value)
            c.setRequestProperty("Connection", "close")
            if (body != null) {
                c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val st = c.responseCode
            val txt = (if (st >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
            c.disconnect()
            android.util.Log.i("IslandPc", "$method $path -> $st")
            if (st == 401) {
                error.value = "Code incorrect : regarde celui affiché dans la fenêtre Island PC."
                wasOnline.value = false; online.value = false
                null
            } else if (st >= 400) null else JSONObject(txt)
        }.onFailure { e ->
            android.util.Log.w("IslandPc", "$method $path failed: $e")
            error.value = when (e) {
                is java.net.SocketTimeoutException, is java.net.ConnectException, is java.net.NoRouteToHostException ->
                    "Le PC ne répond pas : vérifie qu'Island PC tourne, le pare-feu (réseaux privés) et le même réseau."
                else -> "Connexion impossible : ${e.javaClass.simpleName} ${e.message ?: ""}".trim()
            }
        }.getOrNull()
    }

    /** Quick /hello on one address, without touching any state. */
    private suspend fun probe(addr: String): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("http://$addr/hello").openConnection() as HttpURLConnection
            c.connectTimeout = 1500; c.readTimeout = 2500
            c.setRequestProperty("X-Code", code.value); c.setRequestProperty("Connection", "close")
            val st = c.responseCode
            val txt = c.inputStream.bufferedReader().use { it.readText() }
            c.disconnect()
            if (st == 200) JSONObject(txt) else null
        }.getOrNull()
    }

    /**
     * The PC can have several addresses (Ethernet + Wi-Fi, and the box may hand out new ones).
     * Ask the network again and keep the first address of this PC that really answers.
     */
    /** Every address this PC ever answered on (home network, Tailscale…): tried when the current one fails. */
    fun knownAddrs(): Set<String> = prefs?.getStringSet("addrs", emptySet()).orEmpty()
    fun addKnown(a: String) {
        val v = a.trim().removePrefix("http://").trimEnd('/').let { if (it.isBlank() || ':' in it) it else "$it:8765" }
        if (v.isNotBlank()) prefs?.edit()?.putStringSet("addrs", knownAddrs() + v)?.apply()
    }

    private suspend fun relocate(): Boolean {
        val name = pcName.value
        // the other known addresses first (e.g. Tailscale at the internat), then whatever answers on this network
        for (a in knownAddrs().filter { it != address.value }) if (probe(a) != null) {
            android.util.Log.w("IslandPc", "PC moved: ${address.value} -> $a")
            address.value = a; prefs?.edit()?.putString("addr", a)?.apply()
            return true
        }
        val cands = discover().filter { name.isBlank() || it.name == name }.map { it.addr }.filter { it != address.value }
        for (a in cands) if (probe(a) != null) {
            android.util.Log.w("IslandPc", "PC moved: ${address.value} -> $a")
            address.value = a; prefs?.edit()?.putString("addr", a)?.apply()
            return true
        }
        return false
    }

    @Volatile private var lastRelocate = 0L

    /**
     * Called every ~3 s while the PC page is open (also on the setup screen, so it comes back by itself).
     * A miss → look for the PC's other addresses; 3 misses in a row → offline.
     */
    suspend fun heartbeat() {
        if (!configured) return
        var r = req("GET", "/hello", timeout = 5000)
        if (r == null && System.currentTimeMillis() - lastRelocate > 6000) {
            lastRelocate = System.currentTimeMillis()
            if (relocate()) r = req("GET", "/hello", timeout = 5000)
        }
        if (r != null) {
            if (fails > 0 || address.value !in knownAddrs()) addKnown(address.value)
            fails = 0; error.value = ""; online.value = true; wasOnline.value = true
            pcName.value = r.optString("name"); prefs?.edit()?.putString("name", pcName.value)?.apply()
            version.value = r.optString("version"); updateState.value = r.optString("update")
            if (r.has("claude")) claudeRunning.value = r.optBoolean("claude")
            locked.value = r.optBoolean("locked")
            // every address of the PC (home network, Tailscale 100.x…): tried by themselves when the current one fails
            r.optJSONArray("ips")?.let { ips -> val port = r.optInt("port", 8765); for (i in 0 until ips.length()) addKnown("${ips.getString(i)}:$port") }
            // just woken from the phone: dark screen (and local keyboard/mouse off) right away
            if (System.currentTimeMillis() - wokeAt < 10 * 60_000L) {
                wokeAt = 0
                if (look.value.darkOnWake) req("POST", "/remote/start", JSONObject().put("lock", look.value.lockInput))
            }
            r.optJSONArray("macs")?.optString(0)?.takeIf { it.isNotBlank() }?.let { m -> appCtx?.let { if (Wol.mac(it) != m) Wol.saveMac(it, m) } }
            r.optJSONObject("states")?.let { j ->
                if (System.currentTimeMillis() - lastToggle > 2500) {
                    val m = HashMap<String, Boolean>()
                    j.keys().forEach { k ->
                        val v = j.get(k)
                        if (v is Boolean) m[k] = v
                        else if (v is JSONObject) v.keys().forEach { i -> m["app:$i"] = v.optBoolean(i) }  // open apps, per key
                    }
                    states.value = m
                }
            }
            // buttons changed on the PC (editor) → reload them
            val rev = r.optLong("rev")
            if (rev != 0L && rev != buttonsRev) { buttonsRev = rev; icons.clear(); refreshButtons() }
            return
        }
        fails++
        if (fails >= 3) online.value = false
        android.util.Log.w("IslandPc", "heartbeat miss $fails online=${online.value} was=${wasOnline.value}")
    }

    suspend fun hello() = heartbeat()

    data class Found(val name: String, val addr: String)

    /** Shouts on the network; every Island PC answers with its name. ~1.6 s. */
    suspend fun discover(): List<Found> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, Found>()
        runCatching {
            java.net.DatagramSocket().use { s ->
                s.broadcast = true; s.soTimeout = 400
                val msg = "ISLAND?".toByteArray()
                val end = System.currentTimeMillis() + 1600
                var sent = 0L
                while (System.currentTimeMillis() < end) {
                    if (System.currentTimeMillis() - sent > 500) {
                        runCatching { s.send(java.net.DatagramPacket(msg, msg.size, java.net.InetAddress.getByName("255.255.255.255"), 8766)) }
                        sent = System.currentTimeMillis()
                    }
                    val buf = ByteArray(512); val p = java.net.DatagramPacket(buf, buf.size)
                    try {
                        s.receive(p)
                        val j = JSONObject(String(buf, 0, p.length))
                        if (j.optInt("island") == 1) {
                            val a = "${p.address.hostAddress}:${j.optInt("port", 8765)}"
                            out[a] = Found(j.optString("name", "PC"), a)
                        }
                    } catch (_: java.net.SocketTimeoutException) {}
                }
            }
        }
        out.values.toList()
    }

    // ---- deck

    suspend fun refreshButtons() {
        val a = req("GET", "/buttons")?.optJSONArray("buttons") ?: return
        buttons.value = (0 until a.length()).map { a.getJSONObject(it) }.map {
            val act = it.optJSONObject("action") ?: JSONObject()
            DeckButton(
                it.optString("label"),
                runCatching { android.graphics.Color.parseColor(it.optString("color")) }.getOrDefault(0xFF333333.toInt()),
                it.optString("icon"), act.optString("type", "app"), act.optString("target"),
                act.optBoolean("toggle", true), act.optString("process"),
            )
        }
    }

    suspend fun saveButtons(list: List<DeckButton>): Boolean {
        buttons.value = list
        return req("POST", "/buttons", JSONObject().put("buttons", JSONArray(list.map { it.json() }))) != null
    }

    suspend fun press(index: Int) { req("POST", "/press", JSONObject().put("id", index)) }

    /** Runs an action without saving it (the "Tester" button of the editor). */
    suspend fun run(b: DeckButton) { req("POST", "/run", JSONObject().put("action", b.json().getJSONObject("action"))) }

    suspend fun installedApps(): List<PcApp> {
        val a = req("GET", "/apps", timeout = 25000)?.optJSONArray("apps") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map { PcApp(it.optString("name"), it.optString("target")) }
    }

    suspend fun update() { req("POST", "/update", JSONObject()) }

    @Volatile private var lastToggle = 0L
    @Volatile private var buttonsRev = 0L

    /** An app key was pressed: show it open/closed at once (the PC confirms on the next heartbeat). */
    fun flipApp(index: Int) {
        lastToggle = System.currentTimeMillis()
        states.value = states.value + ("app:$index" to !(states.value["app:$index"] ?: false))
    }

    /** Flips a toggle at once on screen, then asks the PC. */
    suspend fun toggle(name: String) {
        lastToggle = System.currentTimeMillis()
        states.value = states.value + (name to !(states.value[name] ?: false))
        val r = req("POST", "/toggle", JSONObject().put("name", name))
        if (r != null && r.has("on")) states.value = states.value + (name to r.getBoolean("on"))
    }

    /** (HTTP status, body); status 0 = no answer at all. */
    private suspend fun bytes(path: String): Pair<Int, ByteArray?> = withContext(Dispatchers.IO) {
        if (!configured) return@withContext 0 to null
        runCatching {
            val c = URL("http://${address.value}$path").openConnection() as HttpURLConnection
            c.connectTimeout = 3000; c.readTimeout = 30000   // the PC may need a moment for a new icon
            c.setRequestProperty("X-Code", code.value); c.setRequestProperty("Connection", "close")
            val st = c.responseCode
            val b = if (st == 200) c.inputStream.use { it.readBytes() } else null
            c.disconnect(); st to b
        }.getOrElse { 0 to null }
    }

    private val iconLock = kotlinx.coroutines.sync.Semaphore(2)

    private suspend fun icon(key: String, path: String): android.graphics.Bitmap? {
        when (val c = icons[key]) {
            is android.graphics.Bitmap -> return c
            is Long -> if (System.currentTimeMillis() - c < 10 * 60_000L) return null   // "none" — ask again in 10 min
        }
        val (st, b) = iconLock.withPermit { bytes(path) }
        val bmp = b?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
        when {
            bmp != null -> icons[key] = bmp
            st == 404 -> icons[key] = System.currentTimeMillis()   // only a real "no icon" is remembered; a failure is retried
        }
        return bmp
    }

    suspend fun openEditor() = req("POST", "/openeditor", JSONObject()) != null

    /** The real icon of a key's app, as Windows shows it (null if there is none). */
    suspend fun buttonIcon(index: Int, b: DeckButton) =
        icon("b|${address.value}|$index|${b.label}|${b.type}|${b.target}", "/buttonicon?id=$index")

    suspend fun appIcon(target: String) = icon("a|$target", "/appicon?t=" + java.net.URLEncoder.encode(target, "UTF-8"))

    // ---- per-app volume

    suspend fun refreshAudio() {
        val r = req("GET", "/audio") ?: return
        master.value = AudioApp("master", "Général", r.optInt("master"), r.optBoolean("muted"))
        val a = r.optJSONArray("apps") ?: return
        apps.value = (0 until a.length()).map { a.getJSONObject(it) }.map {
            AudioApp(it.getString("id"), it.getString("name"), it.getInt("volume"), it.getBoolean("muted"))
        }
    }

    suspend fun setVolume(app: String, v: Int) {
        if (app == "master") master.value = master.value?.copy(volume = v)
        else apps.value = apps.value.map { if (it.id == app) it.copy(volume = v) else it }
        req("POST", "/volume", JSONObject().put("app", app).put("volume", v))
    }

    suspend fun setMuted(app: String, m: Boolean) {
        if (app == "master") master.value = master.value?.copy(muted = m)
        else apps.value = apps.value.map { if (it.id == app) it.copy(muted = m) else it }
        req("POST", "/volume", JSONObject().put("app", app).put("muted", m))
    }

    // ---- Claude Code

    suspend fun refreshClaude() {
        if (look.value.claudeSession == "new") { claude.value = emptyList(); return }
        val sid = java.net.URLEncoder.encode(look.value.claudeSession, "UTF-8")
        val r = req("GET", "/claude?session=$sid") ?: return
        claudeActive.value = r.optBoolean("active")
        claudeTitle.value = r.optString("title")
        val a = r.optJSONArray("items") ?: return
        claude.value = (0 until a.length()).map { a.getJSONObject(it) }.map {
            ClaudeItem(it.optString("role"), it.optString("kind"), it.optString("text"))
        }
        val pp = pendingPrompt.value
        if (pp.isNotBlank() && claude.value.any { it.role == "user" && it.text.trim().startsWith(pp.trim().take(40)) }) pendingPrompt.value = ""
    }

    suspend fun refreshSessions() {
        val a = req("GET", "/claude/sessions")?.optJSONArray("sessions") ?: return
        sessions.value = (0 until a.length()).map { a.getJSONObject(it) }.map {
            ClaudeSession(it.optString("id"), it.optString("title"), it.optString("project"), it.optLong("mtime"), it.optBoolean("active"),
                it.optBoolean("chat"), it.optString("preview"))
        }
    }

    // ---- live stats

    data class Stats(val cpu: Float, val ram: Float, val ramUsed: Float, val ramTotal: Float,
                     val gpu: Float?, val cpuTemp: Float?, val gpuTemp: Float?, val sensors: Boolean)
    val stats = MutableStateFlow<Stats?>(null)

    suspend fun refreshStats() {
        val r = req("GET", "/stats") ?: return
        fun opt(k: String) = if (r.has(k) && !r.isNull(k)) r.optDouble(k).toFloat() else null
        stats.value = Stats(r.optDouble("cpu").toFloat(), r.optDouble("ram").toFloat(), r.optDouble("ram_used").toFloat(),
            r.optDouble("ram_total").toFloat(), opt("gpu_load"), opt("cpu_temp"), opt("gpu_temp"), r.optBoolean("sensors"))
    }

    suspend fun screenOff() = req("POST", "/screen/off", JSONObject().put("lock", look.value.lockInput)) != null
    suspend fun giveBack() { req("POST", "/remote/stop", JSONObject()); locked.value = false }
    /** The PC's own keyboard and mouse are being ignored. */
    val locked = MutableStateFlow(false)
    /** Set when "Allumer le PC" asked for the PC to start. */
    @Volatile var wokeAt = 0L

    // ---- projects (folders in Louca on the PC)

    data class Project(val name: String, val last: Long)
    val projects = MutableStateFlow<List<Project>>(emptyList())
    val projectsRoot = MutableStateFlow("")

    suspend fun refreshProjects() {
        val r = req("GET", "/projects") ?: return
        projectsRoot.value = r.optString("root")
        val a = r.optJSONArray("projects") ?: return
        projects.value = (0 until a.length()).map { a.getJSONObject(it) }.map { Project(it.optString("name"), maxOf(it.optLong("used"), it.optLong("mtime"))) }
    }

    /** Creates the folder and returns its (cleaned) name, or null + [claudeError]. */
    suspend fun createProject(name: String): String? {
        val r = req("POST", "/projects", JSONObject().put("name", name)) ?: return null
        if (!r.optBoolean("ok")) { claudeError.value = r.optString("error"); return null }
        refreshProjects()
        return r.optString("name")
    }

    suspend fun openProject(name: String) = req("POST", "/projects/open", JSONObject().put("name", name)) != null

    // ---- talking to Claude (Claude Code on the PC answers; the feed shows it live)

    val claudeRunning = MutableStateFlow(false)
    val claudeError = MutableStateFlow("")
    /** What you just sent, shown at once until it appears in the session file. */
    val pendingPrompt = MutableStateFlow("")

    /** [session] "" = new discussion. [mode]: "chat" (talks, changes nothing) or "code" (may edit files). */
    suspend fun sendClaude(text: String, session: String, mode: String): Boolean {
        claudeError.value = ""
        pendingPrompt.value = text
        val proj = if (session.isBlank()) look.value.claudeProject else ""
        val r = req("POST", "/claude/send", JSONObject().put("text", text).put("session", session).put("mode", mode).put("project", proj), timeout = 15000)
        if (r == null || !r.optBoolean("ok", true)) {
            claudeError.value = r?.optString("error")?.ifBlank { null } ?: "Le PC n'a pas pu lancer Claude"
            pendingPrompt.value = ""
            return false
        }
        claudeRunning.value = true
        if (session.isBlank()) {   // follow the new discussion as soon as it has a file
            repeat(40) {
                kotlinx.coroutines.delay(500)
                val st = req("GET", "/claude/status")
                val id = st?.optString("session").orEmpty()
                if (id.isNotBlank()) { setLook(look.value.copy(claudeSession = id)); return true }
            }
        } else if (look.value.claudeSession != session) setLook(look.value.copy(claudeSession = session))
        return true
    }

    suspend fun pollClaude() {
        val st = req("GET", "/claude/status") ?: return
        claudeRunning.value = st.optBoolean("running")
        val e = st.optString("error")
        if (!claudeRunning.value && e.isNotBlank()) claudeError.value = e
    }

    suspend fun stopClaude() { req("POST", "/claude/stop", JSONObject()); claudeRunning.value = false }
}
