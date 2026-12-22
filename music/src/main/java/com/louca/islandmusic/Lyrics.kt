package com.louca.islandmusic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

/** Synced lines (time ms → text) when available, otherwise the plain text, or "instrumental". */
data class Lyrics(val synced: List<Pair<Long, String>>?, val plain: String?, val instrumental: Boolean = false)

/**
 * LRCLIB lookup that doesn't give up at the first miss. Spotify titles often carry extras
 * ("- Remastered 2011", "(feat. X)", "- From the film…", several artists) that make an exact
 * match fail: try exact, then cleaned, then a search ranked by duration, then a free-text search.
 */
object LyricsFinder {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<Lyrics>>()

    suspend fun find(t: Track): Lyrics? = runCatching { lookupOrThrow(t) }.getOrNull()

    /** The lyrics, null when LRCLIB really has none; throws when it couldn't be asked (that isn't "none"). */
    suspend fun lookupOrThrow(t: Track): Lyrics? {
        val key = t.name.lowercase() + "|" + (t.artists.firstOrNull() ?: "").lowercase() + "|" + t.durationMs / 3000
        cache[key]?.let { return it.orElse(null) }
        val r = withContext(Dispatchers.IO) { lookup(t) }
        if (cache.size > 300) cache.clear()
        cache[key] = java.util.Optional.ofNullable(r)
        return r
    }

    private fun lookup(t: Track): Lyrics? {
        val artist = t.artists.firstOrNull() ?: ""
        val allArtists = t.artists.joinToString(", ")
        val sec = t.durationMs / 1000
        val clean = cleanTitle(t.name)
        // keep looking for lines with timings; plain text only if no source has any
        var plain: Lyrics? = null
        fun ok(l: Lyrics?): Boolean {
            if (l != null && plain == null) plain = l
            return l != null && (l.synced != null || l.instrumental)
        }
        // 1. exact (LRCLIB's own matching, tolerant of ±2 s)
        get(t.name, artist, t.album, sec).let { if (ok(it)) return it }
        // 2. cleaned title, no album (albums differ a lot between releases)
        get(clean, artist, null, sec).let { if (ok(it)) return it }
        if (allArtists != artist) get(t.name, allArtists, t.album, sec).let { if (ok(it)) return it }
        // 3. search by fields, then free text: the same song by the same artist, closest duration
        search("track_name=${Spotify.enc(clean)}&artist_name=${Spotify.enc(artist)}", t, clean).let { if (ok(it)) return it }
        search("q=${Spotify.enc("$clean $artist")}", t, clean).let { if (ok(it)) return it }
        return plain
    }

    fun cleanTitle(s: String): String {
        var t = s
        // " - Remastered 2011", " - Radio Edit", " - From \"Film\"", " - Live at…"
        t = t.replace(Regex("""\s+-\s+.*(remaster|version|edit|mix|live|mono|stereo|from|bonus|acoustic|demo|session|instrumental|sped|slowed).*$""", RegexOption.IGNORE_CASE), "")
        // (feat. X) [with Y] (Remastered) …
        t = t.replace(Regex("""\s*[(\[][^)\]]*(feat|ft\.|with|remaster|version|edit|mix|live|from|bonus|prod)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
        t = t.replace(Regex("""\s+(feat\.|ft\.)\s+.*$""", RegexOption.IGNORE_CASE), "")
        return t.trim().ifBlank { s }
    }

    private fun get(title: String, artist: String, album: String?, sec: Long): Lyrics? {
        val q = "track_name=${Spotify.enc(title)}&artist_name=${Spotify.enc(artist)}" +
            (album?.takeIf { it.isNotBlank() }?.let { "&album_name=${Spotify.enc(it)}" } ?: "") +
            (if (sec > 0) "&duration=$sec" else "")
        val txt = http("https://lrclib.net/api/get?$q") ?: return null
        return parse(JSONObject(txt))
    }

    /** Letters and digits only, no accents: « Où es-tu ? » and "ou es tu" are the same title. */
    internal fun norm(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("""\p{M}+"""), "").replace(Regex("""[^\p{L}\p{N}]+"""), "")

    /** Is [title] by [artist] really this song? A search also returns covers and songs that only sound alike. */
    internal fun same(t: Track, clean: String, title: String, artist: String): Boolean {
        val a = norm(cleanTitle(title)); val b = norm(clean)
        if (a.isEmpty() || b.isEmpty() || a != b) return false
        val who = norm(artist)
        return t.artists.isEmpty() || t.artists.any { x -> norm(x).let { it.isNotEmpty() && (it in who || (who.length > 2 && who in it)) } }
    }

    private fun search(q: String, t: Track, clean: String): Lyrics? {
        val txt = http("https://lrclib.net/api/search?$q") ?: return null
        val a = JSONArray(txt)
        val sec = t.durationMs / 1000.0
        fun off(j: JSONObject) = if (sec <= 0) 0.0 else abs(j.optDouble("duration", 0.0) - sec)
        val items = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .filter { same(t, clean, it.optString("trackName"), it.optString("artistName")) && off(it) <= 5.0 }
            .sortedBy { off(it) }
        // another cut of the song (more than 2.5 s apart) has other timings: its words are right, its sync isn't
        items.firstNotNullOfOrNull { j -> if (off(j) <= 2.5) parse(j)?.takeIf { it.synced != null || it.instrumental } else null }?.let { return it }
        return items.firstNotNullOfOrNull { parse(it) }?.let { l -> l.plain?.let { Lyrics(null, it) } }
    }

    private fun parse(j: JSONObject): Lyrics? {
        if (j.optBoolean("instrumental")) return Lyrics(null, null, instrumental = true)
        val synced = j.optString("syncedLyrics").takeIf { !j.isNull("syncedLyrics") && it.isNotBlank() }?.let(::parseLrc)
            ?.takeIf { usable(it, (j.optDouble("duration", 0.0) * 1000).toLong()) }
        val plain = j.optString("plainLyrics").takeIf { !j.isNull("plainLyrics") && it.isNotBlank() }
        if (synced == null && plain == null) return null
        return Lyrics(synced, plain)
    }

    /** Some "synced" lyrics aren't: every line at 0:00, two lines for a whole song, times past its end. */
    internal fun usable(l: List<Pair<Long, String>>, durMs: Long): Boolean {
        val words = l.filter { it.second.isNotBlank() }
        val times = words.map { it.first }.distinct()
        if (words.size < 4 || times.size < words.size * .6) return false
        if (durMs > 0 && times.last() > durMs + 5000) return false
        return times.last() - times.first() > 10_000
    }

    /** "[01:02.34][01:40.00] text" → one entry per timestamp, sorted. */
    fun parseLrc(lrc: String): List<Pair<Long, String>> {
        val tag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
        val out = ArrayList<Pair<Long, String>>()
        // [offset:+250]: every line that many ms earlier; <01:02.34>: per-word times, not shown
        val offset = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE).find(lrc)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val word = Regex("""<\d{1,2}:\d{2}(?:[.:]\d{1,3})?>""")
        lrc.lineSequence().forEach { line ->
            val tags = tag.findAll(line).toList()
            if (tags.isEmpty()) return@forEach
            val text = line.substring(tags.last().range.last + 1).replace(word, "").replace(Regex("""\s+"""), " ").trim()
            tags.forEach { m ->
                val frac = m.groupValues[3]
                val ms = when (frac.length) { 0 -> 0; 1 -> frac.toInt() * 100; 2 -> frac.toInt() * 10; else -> frac.take(3).toInt() }
                out += (m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toLong() * 1000 + ms - offset).coerceAtLeast(0) to text
            }
        }
        return out.sortedBy { it.first }
    }

    /** null = LRCLIB answered "not found"; any other failure throws. */
    private fun http(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "IslandMusic/1.0 (https://github.com/Louca90/Island-)")
        return when (val code = c.responseCode) {
            200 -> c.inputStream.bufferedReader().use { it.readText() }
            400, 404 -> null
            else -> throw java.io.IOException("lrclib $code")
        }
    }
}
