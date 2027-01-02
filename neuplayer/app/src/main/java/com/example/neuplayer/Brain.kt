package com.example.neuplayer

// СТАТУС: всё подключено: волна, радио, автопродолжение, пропуски, полки главной (`HomeUi.kt`) и «Моя музыка».
// Проверена: компилируется с реальными Smart.kt/Online.kt и даёт ожидаемый подбор на тестовой библиотеке.
// Что умеет: хранить пропуски/время суток/историю, считать вкус, подбирать похожие треки (радио, «Моя волна»,
// автопродолжение), собирать полки главной и сводку для экрана «Моя музыка».

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Random
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/**
 * «Память» плеера. Никакого ИИ и сети: только счётчики на устройстве.
 * skips — сколько раз трек пропускали в первые секунды,
 * buckets — сколько раз его слушали ночью / утром / днём / вечером,
 * history — последние прослушивания (новые первыми).
 */
data class BrainData(
    val skips: Map<Long, Int> = emptyMap(),
    val buckets: Map<Long, List<Int>> = emptyMap(),
    val history: List<Long> = emptyList(),
    val blockedTracks: Set<Long> = emptySet(),
    val blockedArtists: Set<String> = emptySet()
)

/** Где остановились в длинном треке (книга, сет) и с какой скоростью слушали. */
data class Resume(val pos: Long, val speed: Float, val at: Long)

/** Полка на главном экране. */
data class Shelf(val key: String, val title: String, val why: String, val tracks: List<Track>)

/** Вкус: насколько нравятся исполнители, жанры, эпохи и языки (0..1). */
class Taste(
    val artist: Map<String, Float>,
    val genre: Map<String, Float>,
    val decade: Map<Int, Float>,
    val lang: Map<String, Float>
) {
    fun score(i: TrackInfo): Float {
        var s = artist[Brain.artistKey(i)] ?: 0f
        var g = 0f
        for (x in i.genres) {
            val v = genre[x] ?: 0f
            if (v > g) g = v
        }
        s += g * 0.8f
        if (i.year > 0) s += (decade[i.year / 10 * 10] ?: 0f) * 0.4f
        if (i.lang.isNotEmpty()) s += (lang[i.lang] ?: 0f) * 0.2f
        return s
    }

    fun topGenres(n: Int): List<String> =
        genre.entries.sortedByDescending { it.value }.take(n).map { it.key }
}

class BrainSummary(
    val totalPlays: Int,
    val topArtists: List<Pair<String, Int>>,
    val topTracks: List<Pair<Track, Int>>,
    val genres: List<Pair<String, Float>>,
    val buckets: List<Int>,
    val skipsTotal: Int
)

object Brain {
    private const val DAY = 86_400_000L
    const val HISTORY_MAX = 400

    // ── время суток ──

    fun bucketOf(hour: Int): Int = when (hour) {
        in 0..5 -> 0
        in 6..11 -> 1
        in 12..17 -> 2
        else -> 3
    }

    fun bucketNow(): Int = bucketOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    fun bucketLabel(b: Int): String = when (b) {
        0 -> "Ночь"
        1 -> "Утро"
        2 -> "День"
        else -> "Вечер"
    }

    fun decadeShort(d: Int): String = if (d < 2000) "${d % 100}-е" else "$d-е"

    // ── обновление данных ──

    fun played(d: BrainData, id: Long, bucket: Int): BrainData {
        val old = d.buckets[id] ?: listOf(0, 0, 0, 0)
        val nb = old.mapIndexed { i, v -> if (i == bucket) v + 1 else v }
        val h = ArrayList<Long>(min(d.history.size + 1, HISTORY_MAX))
        h.add(id)
        for (x in d.history) {
            if (h.size >= HISTORY_MAX) break
            h.add(x)
        }
        // дослушал — частично прощаем прошлые пропуски
        val sk = d.skips[id]
        val newSkips = when {
            sk == null -> d.skips
            sk <= 1 -> d.skips - id
            else -> d.skips + (id to (sk - 1))
        }
        return d.copy(skips = newSkips, buckets = d.buckets + (id to nb), history = h)
    }

    fun skipped(d: BrainData, id: Long): BrainData =
        d.copy(skips = d.skips + (id to ((d.skips[id] ?: 0) + 1)))

    // ── хранение ──

    private fun file(ctx: Context) = File(ctx.filesDir, "brain.json")

    fun load(ctx: Context): BrainData = try {
        val f = file(ctx)
        if (!f.exists()) {
            BrainData()
        } else {
            val o = JSONObject(f.readText())
            val sk = HashMap<Long, Int>()
            o.optJSONObject("sk")?.let { s -> for (k in s.keys()) sk[k.toLong()] = s.getInt(k) }
            val bk = HashMap<Long, List<Int>>()
            o.optJSONObject("bk")?.let { b ->
                for (k in b.keys()) {
                    val a = b.getJSONArray(k)
                    val l = (0 until a.length()).map { a.getInt(it) }
                    bk[k.toLong()] = if (l.size == 4) l else listOf(0, 0, 0, 0)
                }
            }
            val h = o.optJSONArray("h")?.let { a -> (0 until a.length()).map { a.getLong(it) } } ?: emptyList()
            val bt = o.optJSONArray("bt")?.let { a -> (0 until a.length()).map { a.getLong(it) }.toSet() } ?: emptySet()
            val ba = o.optJSONArray("ba")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
            BrainData(sk, bk, h, bt, ba)
        }
    } catch (e: Exception) {
        BrainData()
    }

    fun save(ctx: Context, d: BrainData) {
        try {
            val sk = JSONObject()
            d.skips.forEach { (k, v) -> sk.put(k.toString(), v) }
            val bk = JSONObject()
            d.buckets.forEach { (k, v) -> bk.put(k.toString(), JSONArray(v)) }
            val o = JSONObject()
            o.put("sk", sk)
            o.put("bk", bk)
            o.put("h", JSONArray(d.history))
            o.put("bt", JSONArray(d.blockedTracks.toList()))
            o.put("ba", JSONArray(d.blockedArtists.toList()))
            file(ctx).writeText(o.toString())
        } catch (_: Exception) {
        }
    }

    // ── вкус ──

    class Ctx(
        val infos: List<TrackInfo>,
        val stats: Map<Long, PlayStat>,
        val favs: Set<Long>,
        val brain: BrainData,
        val now: Long
    )

    fun artistKey(i: TrackInfo): String = artistOf(i.t).lowercase()

    private fun <K> norm(m: Map<K, Float>): Map<K, Float> {
        val mx = m.values.maxOrNull() ?: return emptyMap()
        if (mx <= 0f) return emptyMap()
        val out = HashMap<K, Float>(m.size)
        for ((k, v) in m) if (v > 0f) out[k] = v / mx
        return out
    }

    fun taste(ctx: Ctx): Taste {
        val a = HashMap<String, Float>()
        val g = HashMap<String, Float>()
        val dc = HashMap<Int, Float>()
        val l = HashMap<String, Float>()
        for (i in ctx.infos) {
            val id = i.t.id
            val st = ctx.stats[id]
            val cnt = st?.count ?: 0
            val fav = id in ctx.favs
            val sk = ctx.brain.skips[id] ?: 0
            if (cnt == 0 && !fav && sk == 0) continue
            val days = if (st != null && st.last > 0) (ctx.now - st.last) / DAY.toDouble() else 365.0
            val rec = 0.5 + 0.5 * exp(-days / 90.0)
            val w = (ln(1.0 + cnt) * rec + (if (fav) 1.5 else 0.0) - 0.6 * min(sk, 4)).toFloat()
            if (w == 0f) continue
            val k = artistKey(i)
            if (k.isNotEmpty()) a[k] = (a[k] ?: 0f) + w
            for (x in i.genres) g[x] = (g[x] ?: 0f) + w
            if (i.year > 0) {
                val d = i.year / 10 * 10
                dc[d] = (dc[d] ?: 0f) + w
            }
            if (i.lang.isNotEmpty()) l[i.lang] = (l[i.lang] ?: 0f) + w
        }
        return Taste(norm(a), norm(g), norm(dc), norm(l))
    }

    /** Насколько два трека похожи (0 — ничего общего, ~8 — тот же исполнитель, альбом и жанр). */
    fun similarity(a: TrackInfo, b: TrackInfo): Float {
        var s = 0f
        val aa = artistKey(a)
        if (aa.isNotEmpty() && aa == artistKey(b)) {
            s += 3f
        } else if (a.t.albumArtist != "Неизвестный исполнитель" &&
            primaryArtist(a.t.albumArtist).equals(primaryArtist(b.t.albumArtist), ignoreCase = true)
        ) {
            s += 1f
        }
        if (a.t.album != "Неизвестный альбом" && a.t.album == b.t.album && a.t.albumArtist == b.t.albumArtist) s += 1f
        if (a.genres.isNotEmpty() && b.genres.isNotEmpty()) {
            val shared = a.genres.count { it in b.genres }
            s += min(shared, 2) * 2f
        }
        if (a.year > 0 && b.year > 0) {
            val d = abs(a.year / 10 - b.year / 10)
            s += if (d == 0) 1f else if (d == 1) 0.5f else 0f
        }
        if (a.lang.isNotEmpty() && a.lang == b.lang) s += 0.8f
        if (a.country.isNotEmpty() && a.country == b.country) s += 0.5f
        if (a.vocal.isNotEmpty() && a.vocal == b.vocal) s += 0.4f
        if (a.lenBucket == b.lenBucket) s += 0.3f
        return s
    }

    private fun timeAffinity(b: List<Int>?, bucket: Int): Float {
        if (b == null) return 0f
        val total = b.sum()
        return if (total < 2) 0f else b[bucket].toFloat() / total
    }

    /**
     * Подбирает count треков. seeds — на что опираться (последние 1–3 трека, самый свежий первым),
     * exclude — что уже в очереди, mood=true — «Моя волна» (больше вкуса и времени суток, меньше похожести).
     */
    fun pick(ctx: Ctx, seeds: List<TrackInfo>, exclude: Set<Long>, count: Int, mood: Boolean,
        tuning: WaveTuning = WaveTuning(), reasons: MutableMap<Long,String>? = null): List<TrackInfo> {
        if (ctx.infos.isEmpty() || count <= 0) return emptyList()
        val taste = taste(ctx)
        val bucket = bucketNow()
        val rnd = tuning.seed?.let { Random(it) } ?: Random()
        val recentN = min(120, ctx.infos.size / 4)
        val recent = ctx.brain.history.take(recentN).toHashSet()
        val used = seeds.take(3)
        val seedW = floatArrayOf(1f, 0.6f, 0.4f)
        var wsum = 0f
        for (k in used.indices) wsum += seedW[k]
        val simW = if (mood) 0.6f else 1.0f
        val tasteW = if (mood) 1.4f else 0.9f
        val timeW = if (mood) 1.2f else 0.5f

        val scored = ArrayList<Pair<TrackInfo, Float>>()
        for (i in ctx.infos) {
            val id = i.t.id
            if (id in exclude || id in recent || id in tuning.skip) continue
            if (id in ctx.brain.blockedTracks) continue
            if (ctx.brain.blockedArtists.isNotEmpty() && artistKey(i) in ctx.brain.blockedArtists) continue
            if (i.t.durationMs < 45_000L || i.t.durationMs > 15 * 60_000L) continue
            var sim = 0f
            if (used.isNotEmpty()) {
                for (k in used.indices) sim += similarity(used[k], i) * seedW[k]
                sim = (sim / wsum / 8f).coerceAtMost(1.5f)
            }
            val st = ctx.stats[id]
            val freshPen = if (st != null && ctx.now - st.last < 3 * DAY) 1.0f else 0f
            val skipPen = min(ctx.brain.skips[id] ?: 0, 4) * 0.7f
            val favBonus = if (id in ctx.favs) 0.5f else 0f
            val bpm = tuning.bpm[id] ?: 0
            val energetic = when {
                bpm == 0 || tuning.energy == 0 -> 0f
                tuning.energy > 0 -> ((bpm - 110) / 25f).coerceIn(-1f, 1f)
                else -> ((115 - bpm) / 25f).coerceIn(-1f, 1f)
            }
            val discovery = if (st == null) tuning.discovery * 2.5f else -tuning.discovery * 1.5f
            val score = discovery + energetic + sim * simW +
                taste.score(i) * tasteW +
                timeAffinity(ctx.brain.buckets[id], bucket) * timeW +
                favBonus - skipPen - freshPen + rnd.nextFloat() * 0.8f
            scored.add(i to score)
        }
        scored.sortByDescending { it.second }

        // не больше N треков одного исполнителя подряд в одной порции
        val maxPer = if (tuning.diverse) 1 else if (used.size == 1 && !mood) 4 else 2
        val perArtist = HashMap<String, Int>()
        val out = ArrayList<TrackInfo>(count)
        for ((i, _) in scored) {
            if (out.size >= count) break
            val ak = artistKey(i)
            val n = perArtist[ak] ?: 0
            if (n >= maxPer) continue
            perArtist[ak] = n + 1
            if (reasons != null) {
                val id = i.t.id
                val why = mutableListOf<String>()
                if (id in ctx.favs) why.add("в избранном")
                if (id !in ctx.stats) why.add("ещё не звучал")
                if (used.any { similarity(it,i) > 2 }) why.add("похож на недавние треки")
                if (timeAffinity(ctx.brain.buckets[id],bucket) > 0.3f) why.add("часто звучит в это время")
                if (taste.score(i) > 0.5f) why.add("близок к твоим предпочтениям")
                if (tuning.energy != 0) tuning.bpm[id]?.let { why.add("$it BPM") }
                reasons[id] = why.joinToString(" · ").ifBlank { "разнообразие подборки" }
            }
            out.add(i)
        }
        return out
    }

    /** Короткое описание «настроения» набора: «Техно · 90-е» или имя исполнителя. */
    fun vibeOf(list: List<TrackInfo>): String {
        if (list.isEmpty()) return ""
        val parts = ArrayList<String>()
        val g = list.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        if (g.isNotEmpty() && g[0].value * 3 >= list.size) parts.add(g[0].key)
        val dec = list.map { it.year }.filter { it > 0 }.map { it / 10 * 10 }
            .groupingBy { it }.eachCount().entries.maxByOrNull { it.value }
        if (dec != null && dec.value * 2 >= list.size) parts.add(decadeShort(dec.key))
        if (parts.isEmpty()) {
            val ar = list.map { artistOf(it.t) }.filter { it.isNotEmpty() }
                .groupingBy { it }.eachCount().entries.maxByOrNull { it.value }
            if (ar != null && ar.value * 3 >= list.size) parts.add(ar.key)
        }
        return parts.joinToString(" · ")
    }

    /** Подпись для кнопки «Моя волна»: время суток и любимые жанры. */
    fun waveVibe(ctx: Ctx): String {
        val t = taste(ctx)
        val g = t.topGenres(2)
        val label = bucketLabel(bucketNow())
        return if (g.isEmpty()) "$label · из всей библиотеки" else label + " · " + g.joinToString(", ")
    }

    // ── полки главного экрана ──

    fun shelves(ctx: Ctx, seed: Long): List<Shelf> {
        val out = ArrayList<Shelf>()
        if (ctx.infos.isEmpty()) return out
        val rnd = Random(seed)
        val byId = HashMap<Long, TrackInfo>(ctx.infos.size * 2)
        for (i in ctx.infos) byId[i.t.id] = i
        val blocked = ctx.brain.blockedTracks
        val bArt = ctx.brain.blockedArtists
        fun ok(i: TrackInfo): Boolean = i.t.id !in blocked && artistKey(i) !in bArt

        // недавно играли
        val seen = LinkedHashSet<Long>()
        for (id in ctx.brain.history) {
            if (byId.containsKey(id)) seen.add(id)
            if (seen.size >= 15) break
        }
        if (seen.size >= 3) out.add(Shelf("recent", "Недавно играли", "", seen.mapNotNull { byId[it]?.t }))

        // подходит по времени суток
        val b = bucketNow()
        val nowList = ArrayList<Pair<TrackInfo, Int>>()
        for (i in ctx.infos) {
            if (!ok(i)) continue
            val bk = ctx.brain.buckets[i.t.id] ?: continue
            val total = bk.sum()
            if (total > 0 && bk[b] >= 2 && bk[b].toFloat() / total >= 0.4f) nowList.add(i to bk[b])
        }
        if (nowList.size >= 3) {
            nowList.sortByDescending { it.second }
            out.add(
                Shelf(
                    "now", "Сейчас подходит",
                    bucketLabel(b).lowercase() + ": ты часто слушаешь это в это время суток",
                    nowList.take(15).map { it.first.t }
                )
            )
        }

        // часто слушаешь
        val often = ctx.stats.entries.filter { it.value.count >= 3 }
            .sortedByDescending { it.value.count }
            .mapNotNull { byId[it.key]?.t }
            .take(15)
        if (often.size >= 3) out.add(Shelf("often", "Часто слушаешь", "", often))

        // давно не слушал
        val staleLimit = ctx.now - 60 * DAY
        val forgotten = ctx.infos.filter { i ->
            val st = ctx.stats[i.t.id]
            ok(i) && st != null && st.last in 1L until staleLimit && (st.count >= 3 || i.t.id in ctx.favs)
        }.shuffled(rnd).take(15).map { it.t }
        if (forgotten.size >= 3) {
            out.add(Shelf("forgotten", "Давно не слушал", "любимое, к чему давно не возвращался", forgotten))
        }

        // новое в библиотеке
        val freshLimit = ctx.now - 30 * DAY
        val fresh = ctx.infos.filter { ok(it) && it.t.addedSec * 1000 >= freshLimit }
            .sortedWith(compareByDescending<TrackInfo> { it.t.addedSec }.thenBy { it.t.album }.thenBy { it.t.trackNo })
            .take(20).map { it.t }
        if (fresh.size >= 3) out.add(Shelf("fresh", "Новое в библиотеке", "добавлено за последние 30 дней", fresh))

        // ещё не слушал
        val unplayed = ctx.infos.filter { ok(it) && (ctx.stats[it.t.id]?.count ?: 0) == 0 }
            .shuffled(rnd).take(15).map { it.t }
        if (unplayed.size >= 3) out.add(Shelf("unplayed", "Ещё не слушал", "то, до чего пока не дошли руки", unplayed))

        return out
    }

    // ── сводка для экрана «Моя музыка» ──

    fun summary(ctx: Ctx): BrainSummary {
        val byArtist = HashMap<String, Int>()
        val shownName = HashMap<String, String>()
        val genreCount = HashMap<String, Float>()
        val tracks = ArrayList<Pair<Track, Int>>()
        var total = 0
        for (i in ctx.infos) {
            val c = ctx.stats[i.t.id]?.count ?: 0
            if (c <= 0) continue
            total += c
            tracks.add(i.t to c)
            val k = artistKey(i)
            if (k.isNotEmpty()) {
                byArtist[k] = (byArtist[k] ?: 0) + c
                if (!shownName.containsKey(k)) shownName[k] = artistOf(i.t)
            }
            for (g in i.genres) genreCount[g] = (genreCount[g] ?: 0f) + c.toFloat() / i.genres.size
        }
        val gs = genreCount.values.sum()
        val genres = genreCount.entries.sortedByDescending { it.value }.take(6)
            .map { it.key to if (gs > 0f) it.value / gs else 0f }
        val b = IntArray(4)
        for (v in ctx.brain.buckets.values) for (k in 0 until 4) b[k] += v[k]
        return BrainSummary(
            totalPlays = total,
            topArtists = byArtist.entries.sortedByDescending { it.value }.take(8).map { (shownName[it.key] ?: it.key) to it.value },
            topTracks = tracks.sortedByDescending { it.second }.take(8),
            genres = genres,
            buckets = b.toList(),
            skipsTotal = ctx.brain.skips.values.sum()
        )
    }
}

fun durText(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0)
    return if (m >= 60) "${m / 60} ч ${m % 60} мин" else "$m мин"
}
