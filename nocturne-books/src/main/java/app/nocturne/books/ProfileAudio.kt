package app.nocturne.books

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** PCM16 from the private Silero renderer -> OpenVoice V2 magnitude (22050 Hz, NFFT 1024, hop 256).
 * Same window and reflect padding as the desktop studio. No external WAV data is interpreted here. */
internal object ProfileAudio {
    const val RATE = 22050
    private const val N = 1024
    const val STEP = 256
    private val cosTable = DoubleArray(N) { cos(2 * PI * it / N) }
    private val sinTable = DoubleArray(N) { -sin(2 * PI * it / N) }
    private val window = DoubleArray(N) { .5 * (1 - cosTable[it]) }
    private val reverse = IntArray(N) { Integer.reverse(it) ushr 22 }

    fun resample(wav: ByteArray): FloatArray {
        val b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        val rate = b.getInt(24)
        require(rate == 24000 && b.getShort(22).toInt() == 1 && b.getShort(34).toInt() == 16)
        val count = (wav.size - 44) / 2
        require(count in 1024..(90*rate))
        val input = FloatArray(count) { b.getShort(44 + it*2) / 32768f }
        return FloatArray((count.toLong() * RATE / rate).toInt()) { i ->
            val x = i.toDouble() * rate / RATE
            val pos = x.toInt()
            val a = (x-pos).toFloat()
            input[pos] * (1f-a) + input[min(pos+1, count-1)] * a
        }
    }

    fun spectrum(x: FloatArray): FloatArray {
        require(x.size in 512..(32*RATE))
        val frames = x.size/STEP
        val out = FloatArray(513*frames)
        val re = DoubleArray(N)
        val im = DoubleArray(N)
        for (frame in 0 until frames) {
            val start = frame*STEP-384
            im.fill(0.0)
            for (i in 0 until N) {
                val j = start+i
                val k = when { j<0 -> -j; j>=x.size -> 2*x.size-2-j; else -> j }
                re[reverse[i]] = x[k]*window[i]
            }
            var span = 1
            while (span<N) {
                val stride = N/(2*span)
                for (i in 0 until N step (2*span)) {
                    for (j in 0 until span) {
                        val u=i+j
                        val v=u+span
                        val idx=j*stride
                        val r=re[v]*cosTable[idx]-im[v]*sinTable[idx]
                        val s=re[v]*sinTable[idx]+im[v]*cosTable[idx]
                        re[v]=re[u]-r
                        im[v]=im[u]-s
                        re[u]+=r
                        im[u]+=s
                    }
                }
                span*=2
            }
            for (i in 0..512) out[i*frames+frame]=sqrt(re[i]*re[i]+im[i]*im[i]+1e-6).toFloat()
        }
        return out
    }

    fun normalize(x: FloatArray, soft: Boolean=false): ByteArray {
        var peak = 0f
        var sum = 0.0
        for (s in x) {
            require(s.isFinite())
            peak = max(peak,abs(s))
            sum += s*s
        }
        require(peak > 1e-4f)
        val gain = min((if(soft) .75f else .92f)/peak,(if(soft) .084f else .118f)/sqrt(sum/x.size).toFloat()).coerceAtMost(4f)
        for (i in x.indices) x[i]*=gain
        return wave(x,RATE)
    }
}
