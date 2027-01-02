package com.example.neuplayer

import org.json.*
import org.junit.Assert.*
import org.junit.Test

class TransferTest {
    private val t = Track(27,"Title","Author","","",2,123000,"new|song.mp3")
    private fun document() = JSONObject().put("format","neuplayer-1")
        .put("files",JSONArray().put(JSONObject().put("id",1).put("t","Title").put("a","Author")
            .put("p","sd|old/song.mp3").put("d",123000).put("fav",true).put("count",3).put("last",50)
            .put("pos",22000).put("at",34).put("speed",1.25)))
        .put("web",JSONArray()).put("extras",JSONObject())
        .put("history",JSONArray(listOf(1,77))).put("lists",JSONArray().put(JSONObject()
            .put("id",9).put("name","Test").put("ids",JSONArray(listOf(77,1)))))

    @Test fun remapAcrossStorageVolumes() {
        val b = readBackup(listOf(t),document()) { emptyList() }
        assertEquals(setOf(t.id),b.favorites)
        assertEquals(listOf(t.id),b.playlists.single().trackIds)
        assertEquals(listOf(t.id),b.brain.history)
        assertEquals(3,b.stats[t.id]?.count)
        assertEquals(22000L,b.positions[t.id]?.pos)
        assertEquals(t.pathKey,b.paths["sd|old/song.mp3"])
    }
    @Test fun ambiguousNeedsManualChoice() {
        val input = listOf(t,t.copy(id=6,pathKey="copy|song.mp3"))
        val preview = readBackup(input,document()) { emptyList() }
        assertEquals(1,preview.conflicts.size)
        assertTrue(preview.favorites.isEmpty())
        val restored = readBackup(input,document(),mapOf(1L to 6L)) { emptyList() }
        assertEquals(setOf(6L),restored.favorites)
        assertTrue(restored.conflicts.isEmpty())
    }
    @Test fun newerPositionSurvivesOlderBackup() {
        var encoded = ""
        val store = LongStore({encoded},{encoded = it})
        store.merge(mapOf(27L to LongState(70000,123000,99,1f)))
        store.merge(mapOf(27L to LongState(20000,123000,35,1f)))
        assertEquals(70000L,LongStore({encoded},{}).get(27L)?.pos)
    }
    @Test(expected=IllegalArgumentException::class) fun rejectUnsupportedFormat() {
        readBackup(listOf(t),document().put("format","invalid")) { emptyList() }
    }
    @Test fun webTrackReviewRoundTrip() {
        val w = WebTrack("https://example.net/music","Live","Example","",125000,
            sourceLabel="Example — Live",sourceMs=126000,matchPercent=84)
        assertEquals(w,WebTrack.fromJson(w.toJson()))
        assertEquals("Live",VariantTarget.fromTrack(3,w).want.title)
        assertEquals(126000,VariantTarget.fromTrack(3,w).want.durationMs)
    }
}
