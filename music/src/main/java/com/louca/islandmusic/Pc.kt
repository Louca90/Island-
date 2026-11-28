package com.louca.islandmusic

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class DeckButton(val id: Int, val label: String, val color: Int)
data class AudioApp(val id: String, val name: String, val volume: Int, val muted: Boolean)
data class ClaudeItem(val role: String, val kind: String, val text: String)

/** Talks to island_pc.py on the computer (same Wi-Fi, or Tailscale). */
object Pc {
    private var prefs: android.content.SharedPreferences? = null
    val address = MutableStateFlow("")
    val code = MutableStateFlow("")
    val online = MutableStateFlow<Boolean?>(null)
    val pcName = MutableStateFlow("")
    val buttons = MutableStateFlow<List<DeckButton>>(emptyList())
    val master = MutableStateFlow<AudioApp?>(null)
    val apps = MutableStateFlow<List<AudioApp>>(emptyList())
    val claude = MutableStateFlow<List<ClaudeItem>>(emptyList())
    val claudeActive = MutableStateFlow(false)
    val claudeTitle = MutableStateFlow("")
    val mixerOpen = MutableStateFlow(false)

    fun init(ctx: Context) {
        if (prefs != null) return
        prefs = ctx.getSharedPreferences("pc", Context.MODE_PRIVATE)
        address.value = prefs!!.getString("addr", "") ?: ""
        code.value = prefs!!.getString("code", "") ?: ""
    }

    val configured get() = address.value.isNotBlank() && code.value.isNotBlank()

    fun save(addr: String, c: String) {
        val a = addr.trim().removePrefix("http://").trimEnd('/').let { if (':' in it) it else "$it:8765" }
        address.value = a; code.value = c.trim()
        prefs?.edit()?.putString("addr", a)?.putString("code", c.trim())?.apply()
        online.value = null; fails = 0; wasOnline.value = false
    }

    fun forget() { save("", ""); address.value = ""; code.value = "" }

    /** Consecutive failed requests: one hiccup (a slow answer, Wi-Fi blip) must not throw you back to setup. */
    @Volatile private var fails = 0
    /** Connected at least once since the address was saved: then a drop shows "reconnecting", not the setup screen. */
    val wasOnline = MutableStateFlow(false)

    private suspend fun req(method: String, path: String, body: JSONObject? = null): JSONObject? = withContext(Dispatchers.IO) {
        if (!configured) return@withContext null
        var unauthorized = false
        val res = runCatching {
            val c = URL("http://${address.value}$path").openConnection() as HttpURLConnection
            c.requestMethod = method; c.connectTimeout = 3000; c.readTimeout = 8000
            c.setRequestProperty("X-Code", code.value)
            if (body != null) {
                c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val ok = c.responseCode
            val txt = (if (ok >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
            if (ok == 401) { unauthorized = true; null } else JSONObject(txt)
        }.onFailure { e ->
            error.value = when (e) {
                is java.net.SocketTimeoutException, is java.net.ConnectException -> "Le PC ne répond pas : autorise Island PC dans le pare-feu Windows (réseaux privés) et vérifie le même réseau."
                else -> "Connexion impossible : ${e.javaClass.simpleName} ${e.message ?: ""}".trim()
            }
        }.getOrNull()
        when {
            unauthorized -> { error.value = "Code incorrect : regarde celui affiché dans la fenêtre Island PC."; wasOnline.value = false; online.value = false }
            res != null -> { fails = 0; error.value = ""; online.value = true; wasOnline.value = true }
            else -> if (++fails >= 4) online.value = false
        }
        res
    }

    val error = MutableStateFlow("")

    data class Found(val name: String, val addr: String)

    /** Shouts on the Wi-Fi; every Island PC answers with its name. ~1.5 s. */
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

    suspend fun hello() {
        val r = req("GET", "/hello") ?: return
        pcName.value = r.optString("name")
    }

    suspend fun refreshButtons() {
        val a = req("GET", "/buttons")?.optJSONArray("buttons") ?: return
        buttons.value = (0 until a.length()).map { a.getJSONObject(it) }.map {
            DeckButton(it.getInt("id"), it.getString("label"), runCatching { android.graphics.Color.parseColor(it.optString("color")) }.getOrDefault(0xFF333333.toInt()))
        }
    }

    suspend fun press(b: DeckButton) { req("POST", "/press", JSONObject().put("id", b.id)) }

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

    suspend fun refreshClaude() {
        val r = req("GET", "/claude?since=0") ?: return
        claudeActive.value = r.optBoolean("active")
        claudeTitle.value = r.optString("title")
        val a = r.optJSONArray("items") ?: return
        claude.value = (0 until a.length()).map { a.getJSONObject(it) }.map {
            ClaudeItem(it.optString("role"), it.optString("kind"), it.optString("text"))
        }
    }
}
