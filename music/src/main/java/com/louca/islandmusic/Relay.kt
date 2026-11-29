package com.louca.islandmusic

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL

/**
 * Wake-on-LAN without touching the box: a phone left at home on the Wi-Fi ("relay") listens on the
 * network (reachable from anywhere through Tailscale) and, when asked, shouts the "magic packet"
 * that switches the PC on.
 */
object Wol {
    const val PORT = 8767

    /** The magic packet: 6×FF then the MAC 16 times, broadcast on the local network. */
    fun send(mac: String, ctx: Context? = null) {
        val m = mac.split(':', '-').map { it.toInt(16).toByte() }
        require(m.size == 6) { "adresse MAC invalide" }
        val data = ByteArray(6) { 0xFF.toByte() } + (1..16).flatMap { m }.toByteArray()
        val targets = mutableListOf(InetAddress.getByName("255.255.255.255"))
        subnetBroadcast(ctx)?.let { targets += it }
        DatagramSocket().use { s ->
            s.broadcast = true
            repeat(3) { for (t in targets) for (port in intArrayOf(9, 7)) s.send(DatagramPacket(data, data.size, t, port)) }
        }
    }

    private fun subnetBroadcast(ctx: Context?): InetAddress? = runCatching {
        val cm = ctx?.getSystemService(android.net.ConnectivityManager::class.java) ?: return null
        val lp = cm.getLinkProperties(cm.activeNetwork) ?: return null
        val la = lp.linkAddresses.firstOrNull { it.address is java.net.Inet4Address } ?: return null
        val ip = la.address.address
        val mask = if (la.prefixLength == 0) 0 else (-1 shl (32 - la.prefixLength))
        val n = ((ip[0].toInt() and 255) shl 24) or ((ip[1].toInt() and 255) shl 16) or ((ip[2].toInt() and 255) shl 8) or (ip[3].toInt() and 255)
        val b = n or mask.inv()
        InetAddress.getByAddress(byteArrayOf((b ushr 24).toByte(), (b ushr 16).toByte(), (b ushr 8).toByte(), b.toByte()))
    }.getOrNull()

    // ---- the phone at the internat asks the relay

    val relayAddr = MutableStateFlow("")
    val relayCode = MutableStateFlow("")
    val state = MutableStateFlow("")

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("wol", Context.MODE_PRIVATE)
        relayAddr.value = p.getString("relay", "") ?: ""
        relayCode.value = p.getString("rcode", "") ?: ""
    }

    fun saveRelay(ctx: Context, addr: String, code: String) {
        relayAddr.value = addr.trim(); relayCode.value = code.trim()
        ctx.getSharedPreferences("wol", Context.MODE_PRIVATE).edit().putString("relay", relayAddr.value).putString("rcode", relayCode.value).apply()
    }

    fun mac(ctx: Context) = ctx.getSharedPreferences("wol", Context.MODE_PRIVATE).getString("mac", "") ?: ""
    fun saveMac(ctx: Context, mac: String) { ctx.getSharedPreferences("wol", Context.MODE_PRIVATE).edit().putString("mac", mac).apply() }

    /** Asks the relay to wake the PC (or sends the packet directly when we're on the home Wi-Fi). */
    suspend fun wake(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        val mac = mac(ctx)
        if (mac.isBlank()) { state.value = "Adresse du PC inconnue : connecte-toi une fois au PC allumé"; return@withContext false }
        runCatching { send(mac, ctx) }   // works by itself when this phone is on the home network
        if (relayAddr.value.isBlank()) { Pc.wokeAt = System.currentTimeMillis(); state.value = "Signal envoyé sur ce réseau"; return@withContext true }
        state.value = "Demande au relais…"
        val addr = relayAddr.value.let { if (':' in it) it else "$it:$PORT" }
        val status = runCatching {
            val c = URL("http://$addr/wake").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.connectTimeout = 5000; c.readTimeout = 8000; c.doOutput = true
            c.setRequestProperty("X-Code", relayCode.value)
            c.outputStream.use { it.write(JSONObject().put("mac", mac).toString().toByteArray()) }
            c.responseCode
        }.getOrDefault(0)
        val ok = status == 200
        if (status == 401) { state.value = "Code du relais incorrect : regarde celui affiché sur le tel relais"; return@withContext false }
        if (ok) Pc.wokeAt = System.currentTimeMillis()
        state.value = if (ok) "Le PC démarre… (environ 30 s à 1 min)" else "Le relais ne répond pas : vérifie qu'il est allumé, sur le Wi-Fi et dans Tailscale"
        ok
    }
}

/** Runs on the phone that stays at home: answers "wake" requests, keeps running in the background. */
class RelayService : Service() {
    @Volatile private var running = true
    private var server: ServerSocket? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("relay", "Relais de réveil du PC", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "relay").setSmallIcon(android.R.drawable.ic_lock_power_off)
            .setContentTitle("Relais Island actif").setContentText("Peut allumer le PC à distance · code ${code(this)}").setOngoing(true).build()
        if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(7, n)
        if (server == null) Thread(::serve, "relay").start()
        return START_STICKY
    }

    private fun serve() {
        val lock = (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager)
            .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "island:relay").apply { acquire() }
        try {
            ServerSocket(Wol.PORT).use { ss ->
                server = ss
                while (running) {
                    val sock = runCatching { ss.accept() }.getOrNull() ?: continue
                    Thread {
                        sock.use { s ->
                            runCatching {
                                s.soTimeout = 8000
                                val inp = s.getInputStream().bufferedReader()
                                val first = inp.readLine() ?: return@runCatching
                                var len = 0; var key = ""
                                while (true) {
                                    val h = inp.readLine() ?: break
                                    if (h.isEmpty()) break
                                    val (k, v) = h.split(":", limit = 2).let { it[0].trim().lowercase() to it.getOrElse(1) { "" }.trim() }
                                    if (k == "content-length") len = v.toIntOrNull() ?: 0
                                    if (k == "x-code") key = v
                                }
                                val body = CharArray(len).also { var r = 0; while (r < len) { val n = inp.read(it, r, len - r); if (n < 0) break; r += n } }
                                val (code, msg) = when {
                                    key != code(this) -> 401 to "{\"error\":\"code\"}"
                                    first.startsWith("POST /wake") -> runCatching {
                                        Wol.send(JSONObject(String(body)).getString("mac"), this); 200 to "{\"ok\":true}"
                                    }.getOrElse { 400 to "{\"error\":\"${it.message}\"}" }
                                    first.startsWith("GET /ping") -> 200 to "{\"ok\":true}"
                                    else -> 404 to "{}"
                                }
                                val out = s.getOutputStream()
                                out.write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${msg.toByteArray().size}\r\nConnection: close\r\n\r\n$msg".toByteArray())
                                out.flush()
                            }
                        }
                    }.start()
                }
            }
        } finally { if (lock.isHeld) lock.release() }
    }

    override fun onDestroy() { running = false; runCatching { server?.close() }; super.onDestroy() }

    companion object {
        fun code(ctx: Context): String {
            val p = ctx.getSharedPreferences("wol", Context.MODE_PRIVATE)
            return p.getString("relaycode", null) ?: (100000 + java.security.SecureRandom().nextInt(900000)).toString().also { p.edit().putString("relaycode", it).apply() }
        }
        fun enabled(ctx: Context) = ctx.getSharedPreferences("wol", Context.MODE_PRIVATE).getBoolean("relayOn", false)
        fun set(ctx: Context, on: Boolean) {
            ctx.getSharedPreferences("wol", Context.MODE_PRIVATE).edit().putBoolean("relayOn", on).apply()
            val i = Intent(ctx, RelayService::class.java)
            if (on) ctx.startForegroundService(i) else ctx.stopService(i)
        }
    }
}

/** Starts the relay again after the phone reboots. */
class RelayBoot : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (RelayService.enabled(ctx)) runCatching { ctx.startForegroundService(Intent(ctx, RelayService::class.java)) }
    }
}
