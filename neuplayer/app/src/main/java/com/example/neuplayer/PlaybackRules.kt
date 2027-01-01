package com.example.neuplayer

/** Accumulates only active listening time. Media position and seeks are deliberately irrelevant. */
internal class ListenClock {
    private var last: Long? = null
    var heard = 0L
        private set
    private var reported = false

    fun reset() {
        last = null
        heard = 0
        reported = false
    }

    fun update(now: Long, running: Boolean, duration: Long, online: Boolean): Boolean {
        last?.let { heard += (now - it).coerceAtLeast(0L) }
        last = if (running) now else null
        val threshold = if (online) 20_000L else 30_000L
        val target = if (duration > 0) minOf(threshold, (duration + 1) / 2) else threshold
        if (reported || heard < target) return false
        reported = true
        return true
    }
}

internal fun restoreIndex(available: List<Int>, saved: Int): Int {
    require(available.isNotEmpty())
    return available.indexOfFirst { it >= saved }.takeIf { it >= 0 } ?: available.lastIndex
}

internal val smartArtistOrder = compareBy<TrackInfo>(
    { it.t.artist.lowercase() }, { it.t.album.lowercase() }, { it.t.trackNo }, { it.t.title.lowercase() }
)

internal fun newAimpIds(current: List<Long>, previouslySeen: Set<Long>, incoming: List<Long>): List<Long> =
    (current + incoming.filterNot { it in previouslySeen }).distinct()
