package com.louca.islandmusic

import org.junit.Assert.*
import org.junit.Test

class HistoryTest {
    private fun n(t: String, pos: Long, playing: Boolean = true, dur: Long = 200_000) = History.Now(t, t, listOf("A"), dur, 0, 0, pos, 0, playing, "", null)
    private fun seen(x: History.Now, now: Long) = x.copy(at = now)

    @Test fun countsRealTime() {
        var (c, d) = History.step(null, seen(n("a", 0), 1000), 1000); assertNull(d)
        History.step(c, seen(n("a", 60_000), 61_000), 61_000).let { c = it.first; assertNull(it.second) }
        assertEquals(60_000, c!!.heard)
        History.step(c, seen(n("a", 60_000, false), 61_000), 61_000).let { c = it.first }       // paused
        History.step(c, seen(n("a", 60_000), 500_000), 500_000).let { c = it.first }             // resumed much later
        assertEquals("a pause doesn't count", 60_000, c!!.heard)
        History.step(c, seen(n("b", 0), 9_000_000), 9_000_000).let { c = it.first; d = it.second } // nobody looked for hours
        assertEquals("never more than the song", 200_000, d!!.heard); assertEquals("b", c!!.title)
    }

    @Test fun repeatIsANewListen() {
        val a = seen(n("a", 199_000), 199_000)
        val (c, d) = History.step(a, seen(n("a", 500), 200_500), 200_500)
        assertNotNull(d); assertEquals(0, c!!.heard)
        // going back to the start in the middle isn't
        assertNull(History.step(seen(n("a", 50_000), 50_000), seen(n("a", 0), 51_000), 51_000).second)
    }

    @Test fun recap() {
        val now = java.util.Calendar.getInstance().apply { set(2026, 11, 22, 15, 0, 0) }.timeInMillis
        val day = 24 * 3600_000L
        val l = listOf(
            Play(now - 1000_000, "X", listOf("A", "B"), 180_000, "", null), Play(now - day, "X", listOf("A", "B"), 180_000, "u", "i"),
            Play(now - 2 * day, "Y", listOf("C"), 200_000, "", null), Play(now - 2 * day, "Z", listOf("C"), 12_000, "", null),
            Play(now - 8 * day, "Old", listOf("O"), 60_000, "", null),
            Play(now - day + 185_000, "X", listOf("A", "B"), 180_000, "u", "i", web = true),   // same listen, seen by Spotify
            Play(now - 3 * day, "Pc", listOf("A"), 100_000, "p", null, web = true),
        )
        val r = recapOf(History.merge(l), 0, now)
        assertEquals(180_000L * 2 + 200_000 + 12_000 + 100_000, r.total); assertEquals(60_000, r.before)
        assertEquals("X", r.tracks[0].name); assertEquals(2, r.tracks[0].plays); assertEquals("u", r.tracks[0].uri)
        assertEquals("A", r.artists[0].name); assertEquals(460_000, r.artists[0].ms)
        assertEquals(180_000, r.days[6]); assertEquals("M", r.dayNames[6]); assertEquals(4, r.plays); assertEquals(3, r.distinct)
        assertEquals(1, recapOf(l, 1, now).plays)
    }
}
