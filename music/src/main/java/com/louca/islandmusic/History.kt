package com.louca.islandmusic

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/** One listen: when it started, how long it was really heard. [web]: read from Spotify's own short history. */
data class Play(val at: Long, val title: String, val artists: List<String>, val ms: Long, val uri: String, val image: String?, val web: Boolean = false)

/**
 * Keeps track of what's listened to, for the weekly recap. Spotify's API gives neither listening time nor
 * a week of history (only the last 50 songs), so the app notes it itself, on this phone only.
 */
object History {
    private const val KEEP = 60L * 24 * 3600_000
    val version = MutableStateFlow(0)
    private var ctx: Context? = null
    private var plays: ArrayList<Play>? = null
    private fun prefs(c: Context) = c.getSharedPreferences("history", Context.MODE_PRIVATE)
    private fun file(c: Context) = File(c.filesDir, "plays.jsonl")

    // ---- the song being heard

    internal data class Now(val key: String, val title: String, val artists: List<String>, val dur: Long, val start: Long,
                            val heard: Long, val pos: Long, val at: Long, val playing: Boolean, val uri: String, val image: String?)

    /**
     * What [cur] becomes once [n] is seen at [now], and the listen that just ended (null if none did).
     * Time counts only while playing, and never more than what was left of the song: if nobody looked for an hour
     * (phone asleep), one song isn't an hour long.
     */
    internal fun step(cur: Now?, n: Now?, now: Long): Pair<Now?, Now?> {
        val heard = if (cur == null || !cur.playing) 0L
            else (now - cur.at).coerceIn(0, if (cur.dur > 0) (cur.dur - cur.pos).coerceAtLeast(0) else 60_000L)
        val c = cur?.copy(heard = cur.heard + heard)
        if (n == null) return null to c
        if (c == null || c.key != n.key) return n.copy(start = now - n.pos.coerceIn(0, 5000), heard = 0) to c
        // same song from the top after reaching its end: it's on repeat, a new listen
        val again = c.dur > 0 && c.playing && c.pos + (now - c.at) >= c.dur - 3000 && n.pos < c.dur / 2
        if (again) return n.copy(start = now, heard = 0) to c
        return c.copy(pos = n.pos, at = now, playing = n.playing, dur = n.dur, uri = n.uri.ifBlank { c.uri }, image = n.image ?: c.image) to null
    }

    private var cur: Now? = null
    private var restored = false
    private var savedAt = 0L

    @Synchronized fun observe(c: Context, np: NowPlaying?) {
        val app = c.applicationContext; ctx = app
        if (!restored) { restored = true; cur = runCatching { prefs(app).getString("now", null)?.let { fromJson(JSONObject(it)) } }.getOrNull() }
        val now = System.currentTimeMillis()
        val web = Spotify.playback.value?.track?.takeIf { it.name == np?.title }
        val id = np?.coverKey?.removePrefix("local:").orEmpty()
        val ad = id.startsWith("spotify:ad") || np?.title.isNullOrBlank()
        val n = if (np == null || ad) null else Now(np.title + "|" + np.artist.substringBefore(","), np.title,
            web?.artists?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: np.artist.split(", ").filter { it.isNotBlank() },
            np.dur, now, 0, np.position(), now, np.playing, web?.uri ?: id.takeIf { it.startsWith("spotify:track:") }.orEmpty(), web?.image)
        val before = cur
        val (next, done) = step(cur, n, now)
        cur = next
        if (done != null && done.heard >= 10_000)
            add(app, listOf(Play(done.start, done.title, done.artists, done.heard, done.uri, done.image)))
        // the song in progress survives the app being closed by Android
        if (done != null || before?.playing != next?.playing || now - savedAt > 15_000) {
            savedAt = now
            prefs(app).edit().putString("now", next?.let(::toJson)?.toString()).apply()
        }
    }

    private fun toJson(n: Now) = JSONObject().put("k", n.key).put("t", n.title).put("a", org.json.JSONArray(n.artists)).put("d", n.dur).put("s", n.start)
        .put("h", n.heard).put("p", n.pos).put("at", n.at).put("pl", n.playing).put("u", n.uri).put("i", n.image ?: "")
    private fun fromJson(j: JSONObject) = Now(j.getString("k"), j.getString("t"), list(j), j.getLong("d"), j.getLong("s"), j.getLong("h"),
        j.getLong("p"), j.getLong("at"), j.getBoolean("pl"), j.optString("u"), j.optString("i").ifBlank { null })
    private fun list(j: JSONObject) = j.optJSONArray("a")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()

    // ---- the log

    @Synchronized private fun load(c: Context): ArrayList<Play> = plays ?: ArrayList<Play>().also { out ->
        val min = System.currentTimeMillis() - KEEP
        var old = 0
        runCatching {
            if (file(c).exists()) file(c).forEachLine { l ->
                runCatching {
                    val j = JSONObject(l)
                    val p = Play(j.getLong("s"), j.getString("t"), list(j), j.getLong("m"), j.optString("u"), j.optString("i").ifBlank { null }, j.optBoolean("w"))
                    if (p.at >= min) out += p else old++
                }
            }
        }
        plays = out
        if (old > 200) runCatching { file(c).writeText(out.joinToString("") { line(it) }) }
    }

    private fun line(p: Play) = JSONObject().put("s", p.at).put("t", p.title).put("a", org.json.JSONArray(p.artists)).put("m", p.ms).put("u", p.uri)
        .put("i", p.image ?: "").put("w", p.web).toString() + "\n"

    private fun add(c: Context, l: List<Play>) {
        if (l.isEmpty()) return
        Spotify.scope.launch(Dispatchers.IO) {
            synchronized(this@History) { load(c).addAll(l); runCatching { file(c).appendText(l.joinToString("") { line(it) }) } }
            version.value++
        }
    }

    /** Spotify's last 50 songs, on every device: fills in what this phone couldn't see (music on the PC, app closed). */
    suspend fun importRecent(c: Context) = withContext(Dispatchers.IO) {
        val r = runCatching { Spotify.recentPlays() }.getOrNull() ?: return@withContext
        val sorted = r.sortedBy { it.first }
        val have = synchronized(this@History) { load(c).filter { it.web }.map { it.at }.toHashSet() }
        add(c, sorted.mapIndexedNotNull { i, (at, t) ->
            if (at in have) return@mapIndexedNotNull null
            // Spotify doesn't say how long it was heard: the whole song, unless another one was started sooner
            val gap = sorted.getOrNull(i - 1)?.let { at - it.first } ?: t.durationMs
            Play(at, t.name, t.artists, minOf(t.durationMs, gap.coerceAtLeast(30_000)), t.uri, t.thumb ?: t.image, web = true)
        })
    }

    /** Everything known, listens seen by both this phone and Spotify counted once, plus the song in progress. */
    @Synchronized fun all(c: Context): List<Play> {
        val l = merge(load(c.applicationContext))
        val n = cur?.takeIf { it.heard >= 10_000 } ?: return l
        return l + Play(n.start, n.title, n.artists, n.heard, n.uri, n.image)
    }

    internal fun merge(l: List<Play>): List<Play> {
        val local = l.filter { !it.web }.groupBy { it.title.lowercase() }
        // Spotify stamps a song around its end: the same title heard here at about that time is the same listen
        return (l.filter { !it.web } + l.filter { w -> w.web && local[w.title.lowercase()].orEmpty().none { it.at in (w.at - w.ms - 600_000)..(w.at + 60_000) } })
            .sortedBy { it.at }
    }
}

// ---- the recap itself

data class TopItem(val name: String, val sub: String, val plays: Int, val ms: Long, val uri: String, val image: String?)
data class Recap(val total: Long, val before: Long, val days: List<Long>, val dayNames: List<String>, val tracks: List<TopItem>, val artists: List<TopItem>,
                 val plays: Int, val distinct: Int, val peakHour: Int, val since: Long)

/** The seven days ending [back] weeks ago (0: today included). */
fun recapOf(all: List<Play>, back: Int, now: Long = System.currentTimeMillis()): Recap {
    fun day(off: Int): Long = Calendar.getInstance().apply {
        timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.DAY_OF_YEAR, off)
    }.timeInMillis
    val first = -6 - 7 * back
    val edges = (0..7).map { day(first + it) }
    val l = all.filter { it.at >= edges[0] && it.at < edges[7] }
    val prevStart = day(first - 7)
    val names = arrayOf("D", "L", "M", "M", "J", "V", "S")
    val tracks = l.groupBy { it.title.lowercase() + "|" + it.artists.firstOrNull().orEmpty().lowercase() }.values.map { g ->
        TopItem(g[0].title, g[0].artists.joinToString(", "), g.count { it.ms >= 30_000 }, g.sumOf { it.ms },
            g.firstOrNull { it.uri.isNotBlank() }?.uri.orEmpty(), g.firstNotNullOfOrNull { it.image })
    }.filter { it.plays > 0 }.sortedWith(compareByDescending<TopItem> { it.plays }.thenByDescending { it.ms })
    val artists = l.flatMap { p -> p.artists.map { it to p } }.groupBy({ it.first }, { it.second }).map { (a, g) ->
        val best = g.groupBy { it.title }.values.maxBy { x -> x.sumOf { it.ms } }
        TopItem(a, "", g.count { it.ms >= 30_000 }, g.sumOf { it.ms }, best.firstOrNull { it.uri.isNotBlank() }?.uri.orEmpty(),
            best.firstNotNullOfOrNull { it.image } ?: g.firstNotNullOfOrNull { it.image })
    }.filter { it.plays > 0 }.sortedByDescending { it.ms }
    val hours = LongArray(24)
    l.forEach { hours[Calendar.getInstance().apply { timeInMillis = it.at }.get(Calendar.HOUR_OF_DAY)] += it.ms }
    return Recap(
        l.sumOf { it.ms }, all.filter { it.at >= prevStart && it.at < edges[0] }.sumOf { it.ms },
        (0 until 7).map { i -> l.filter { it.at >= edges[i] && it.at < edges[i + 1] }.sumOf { it.ms } },
        (0 until 7).map { i -> names[Calendar.getInstance().apply { timeInMillis = edges[i] }.get(Calendar.DAY_OF_WEEK) - 1] },
        tracks.take(5), artists.take(6), l.count { it.ms >= 30_000 }, tracks.size,
        if (l.isEmpty()) -1 else hours.indices.maxBy { hours[it] }, all.minOfOrNull { it.at } ?: 0L,
    )
}
