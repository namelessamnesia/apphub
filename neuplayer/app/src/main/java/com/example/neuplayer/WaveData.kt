package com.example.neuplayer

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Настоящая форма волны трека: громкость по времени, [PER_SEC] отсчётов в секунду, значения 0..1.
 * Трек один раз декодируется системным MediaCodec (звука не слышно), результат кэшируется на диске.
 * Если формат не декодируется (или трек очень длинный) — возвращается null, и плеер рисует запасную форму.
 */
object WaveData {
    const val PER_SEC = 6
    private const val MAX_MS = 3 * 60 * 60 * 1000L
    private val mem = LruCache<Long, FloatArray>(24)

    suspend fun get(ctx: Context, t: Track): FloatArray? {
        mem.get(t.id)?.let { return it }
        if (t.durationMs <= 0 || t.durationMs > MAX_MS) return null
        return withContext(Dispatchers.IO) {
            val dir = File(ctx.filesDir, "waves").apply { mkdirs() }
            val f = File(dir, "${t.id}_${t.durationMs}.bin")
            val arr = readFile(f) ?: decode(ctx, t)?.also { writeFile(f, it) }
            if (arr != null) mem.put(t.id, arr)
            arr
        }
    }

    private fun readFile(f: File): FloatArray? = try {
        if (!f.exists() || f.length() < 16) null else {
            val bb = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            FloatArray(bb.remaining()).also { bb.get(it) }
        }
    } catch (_: Exception) { null }

    private fun writeFile(f: File, a: FloatArray) {
        try {
            val bb = ByteBuffer.allocate(a.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            bb.asFloatBuffer().put(a)
            f.writeBytes(bb.array())
        } catch (_: Exception) { }
    }

    private suspend fun decode(ctx: Context, t: Track): FloatArray? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(ctx, t.uri, null)
            var idx = -1
            var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { idx = i; fmt = f; break }
            }
            if (idx < 0 || fmt == null) return null
            ex.selectTrack(idx)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return null
            val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else t.durationMs * 1000L
            if (durUs <= 0) return null
            val n = ((durUs / 1_000_000.0) * PER_SEC).toInt().coerceIn(60, 9000)
            val sum = DoubleArray(n)
            val cnt = IntArray(n)
            var channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            var floatPcm = false
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var inDone = false
            var outDone = false
            var idle = 0
            while (!outDone) {
                currentCoroutineContext().ensureActive()
                if (!inDone) {
                    val ii = codec.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val buf = codec.getInputBuffer(ii) ?: return null
                        val sz = ex.readSampleData(buf, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            codec.queueInputBuffer(ii, 0, sz, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val oi = codec.dequeueOutputBuffer(info, 5000)
                if (oi >= 0) {
                    idle = 0
                    if (info.size > 0) {
                        val b = codec.getOutputBuffer(oi)
                        if (b != null) {
                            b.position(info.offset)
                            b.limit(info.offset + info.size)
                            b.order(ByteOrder.nativeOrder())
                            val k = ((info.presentationTimeUs.toDouble() / durUs) * n).toInt().coerceIn(0, n - 1)
                            val stride = maxOf(1, channels) * 2
                            var s = 0.0
                            var c = 0
                            if (floatPcm) {
                                val fb = b.asFloatBuffer()
                                var i = 0
                                while (i < fb.limit()) { val v = fb.get(i).toDouble(); s += v * v; c++; i += stride }
                            } else {
                                val sb = b.asShortBuffer()
                                var i = 0
                                while (i < sb.limit()) { val v = sb.get(i) / 32768.0; s += v * v; c++; i += stride }
                            }
                            sum[k] += s
                            cnt[k] += c
                        }
                    }
                    codec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                } else if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = codec.outputFormat
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floatPcm = of.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (oi == MediaCodec.INFO_TRY_AGAIN_LATER && inDone) {
                    if (++idle > 400) break // декодер завис — не ждём вечно
                }
            }
            val raw = FloatArray(n) { if (cnt[it] > 0) sqrt(sum[it] / cnt[it]).toFloat() else 0f }
            for (i in 1 until n) if (raw[i] == 0f) raw[i] = raw[i - 1]
            val sorted = raw.sortedArray()
            val ref = sorted[(n * 0.95f).toInt().coerceIn(0, n - 1)]
            if (ref <= 1e-5f) return null
            val norm = FloatArray(n) { (raw[it] / ref).coerceIn(0f, 1f).pow(0.65f) }
            return FloatArray(n) { i ->
                val a = norm[maxOf(0, i - 1)]; val b = norm[i]; val c = norm[minOf(n - 1, i + 1)]
                (a + 2f * b + c) / 4f
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            try { codec?.release() } catch (_: Exception) { }
            try { ex.release() } catch (_: Exception) { }
        }
    }
}
