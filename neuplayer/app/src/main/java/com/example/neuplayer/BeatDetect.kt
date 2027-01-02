package com.example.neuplayer

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteOrder
import kotlin.math.abs

/** Темп (80–160 BPM) и смещение первой доли по первым 60 секундам трека; null, если не вышло. */
object BeatDetect {
    fun detect(ctx: Context, t: Track): Pair<Double, Double>? = analyze(ctx,t,null)

    internal fun analyze(ctx: Context, t: Track, tone: Tonality?): Pair<Double, Double>? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(ctx, t.uri, null)
            val idx = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val fmt = ex.getTrackFormat(idx)
            ex.selectTrack(idx)
            val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec = dec
            dec.configure(fmt, null, null, 0)
            dec.start()
            var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val env = ArrayList<Float>(6200) // энергия кусками по 10 мс
            var sum = 0f
            var n = 0
            var inputDone = false
            var idle = 0
            val info = MediaCodec.BufferInfo()
            while (env.size < 6000 && idle < 200) {
                if (!inputDone) {
                    val i = dec.dequeueInputBuffer(5000)
                    if (i >= 0) {
                        val size = ex.readSampleData(dec.getInputBuffer(i)!!, 0)
                        if (size < 0) {
                            dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(i, 0, size, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = dec.dequeueOutputBuffer(info, 5000)
                if (o >= 0) {
                    idle = 0
                    val buf = dec.getOutputBuffer(o)!!
                    buf.position(info.offset)
                    buf.limit(info.offset + info.size)
                    val s = buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val hop = rate / 100 * ch
                    while (s.hasRemaining()) {
                        val pcm = s.get().toInt()
                        tone?.push(pcm,rate,ch)
                        sum += abs(pcm).toFloat()
                        if (++n >= hop) {
                            env.add(sum / n)
                            sum = 0f
                            n = 0
                        }
                    }
                    dec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = dec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    ch = dec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else idle++
            }
            if (env.size < 1000) return null
            val on = FloatArray(env.size)
            for (i in 1 until env.size) on[i] = maxOf(0f, env[i] - env[i - 1])
            // перебор темпа и фазы: где «гребёнка» долей собирает больше всего атак
            var best = 0.0
            var bpm = 0.0
            var off = 0.0
            var b = 80.0
            while (b <= 160.0) {
                val period = 6000.0 / b
                for (p in 0 until period.toInt()) {
                    var x = p.toDouble()
                    var score = 0.0
                    var count = 0
                    while (x < on.size - 1) {
                        val k = x.toInt()
                        score += maxOf(on[k], on[k + 1]).toDouble()
                        count++
                        x += period
                    }
                    score /= count
                    if (score > best) {
                        best = score
                        bpm = b
                        off = p / 100.0
                    }
                }
                b += 0.25
            }
            return if (bpm > 0) bpm to off else null
        } catch (_: Exception) {
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            codec?.release()
            ex.release()
        }
    }
}
