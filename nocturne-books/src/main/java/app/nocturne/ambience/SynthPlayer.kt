package app.nocturne.ambience

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import app.nocturne.data.AppLog
import kotlin.math.pow

/**
 * Проигрывает синтезированный звук (SoundGen) отдельной дорожкой AudioTrack.
 * Аудиофокус НЕ запрашивается, поэтому книга не прерывается: звуки просто смешиваются.
 * Включение и выключение плавные (около секунды), без щелчков.
 */
class SynthPlayer {
    private val lock = Object()
    @Volatile private var wantKind: String? = null
    @Volatile private var targetGain = 0f
    @Volatile private var quit = false
    private var thread: Thread? = null

    /** volume 0..1 (ползунок), audible — идёт ли сейчас книга. */
    fun update(kind: String?, volume: Float, audible: Boolean) {
        wantKind = kind
        targetGain = if (kind != null && audible) volume.coerceIn(0f, 1f).pow(1.5f) else 0f
        synchronized(lock) {
            if (kind != null && audible && (thread?.isAlive != true)) {
                quit = false
                thread = Thread({ run() }, "nocturne-synth").apply { isDaemon = true; start() }
            }
            lock.notifyAll()
        }
    }

    fun release() {
        quit = true
        synchronized(lock) { lock.notifyAll() }
    }

    private fun run() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
        val sr = 44100
        val frames = 2048
        val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuf, frames * 4 * 3))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            AppLog.add("E", "ambience", "Не удалось открыть звуковую дорожку для фоновых звуков", e)
            return
        }
        val fbuf = FloatArray(frames * 2)
        val sbuf = ShortArray(frames * 2)
        val fade = 1f / (1.2f * sr)
        var gen: SoundGen? = null
        var genKind: String? = null
        var gain = 0f
        var running = false
        try {
            while (!quit) {
                val kind = wantKind
                val switching = kind != genKind && gen != null && gain > .0001f
                val target = if (switching || kind == null) 0f else targetGain
                if (target == 0f && gain <= .0001f) {
                    if (running) { track.pause(); track.flush(); running = false }
                    gain = 0f
                    synchronized(lock) { if (!quit) lock.wait(400) }
                    continue
                }
                if (!running) { track.play(); running = true }
                if (!switching && kind != null && (kind != genKind || gen == null)) {
                    gen = SoundGen(kind, sr); genKind = kind; gain = 0f
                }
                val source = gen ?: continue
                source.fill(fbuf, frames)
                for (i in 0 until frames) {
                    gain += (target - gain) * fade * (if (switching) 34f else 6f)
                    val g = gain * 32000f
                    sbuf[2 * i] = (fbuf[2 * i] * g).toInt().coerceIn(-32768, 32767).toShort()
                    sbuf[2 * i + 1] = (fbuf[2 * i + 1] * g).toInt().coerceIn(-32768, 32767).toShort()
                }
                var offset=0
                while (!quit && offset<sbuf.size) {
                    val n=track.write(sbuf,offset,sbuf.size-offset)
                    if(n<=0)break
                    offset+=n
                }
            }
        } catch (e: Exception) {
            AppLog.add("E", "ambience", "Сбой фонового звука", e)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
            synchronized(lock) { thread = null }
        }
    }
}
