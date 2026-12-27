package app.nocturne.books

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import java.util.Random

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
        return resample(input)
    }

    // Polyphase low-pass sinc. 22050/24000 = 147/160. No intermediate clipping or PCM16 quantization.
    private const val taps=24
    private val kernel=Array(147) { phase ->
        val h=DoubleArray(taps) { k ->
            val x=k-11-phase/147.0
            val sinc=if(abs(x)<1e-8) .90 else sin(PI*.90*x)/(PI*x)
            sinc*(.5+.5*cos(PI*x/12))
        }
        val sum=h.sum()
        FloatArray(taps) { (h[it]/sum).toFloat() }
    }
    fun resample(input:FloatArray):FloatArray {
        require(input.isNotEmpty() && input.size<=90*24000)
        return FloatArray(input.size*147/160) { i ->
            val pos=i*160/147-11
            val h=kernel[i*160%147]
            var sum=0f
            for(k in h.indices)sum+=input[(pos+k).coerceIn(0,input.lastIndex)]*h[k]
            sum
        }
    }

    /** Band-limit before reducing the sample rate. Use one rate across a bilingual period. */
    fun atRate(input:FloatArray,from:Int,to:Int):FloatArray {
        if(from==to)return input
        require(from in 8000..96000 && to in 8000..96000 && input.size in 1..90*from)
        val cutoff=.93*min(1.0,to.toDouble()/from)
        val bank=Array(256) { phase ->
            val row=DoubleArray(32) { k ->
                val x=k-15-phase/256.0
                val sinc=if(x==0.0) cutoff else sin(PI*cutoff*x)/(PI*x)
                sinc*(.5+.5*cos(PI*x/16))
            }
            val sum=row.sum()
            FloatArray(row.size) { (row[it]/sum).toFloat() }
        }
        return FloatArray((input.size.toLong()*to/from).toInt()) { i ->
            val t=i.toLong()*from
            val row=bank[((t%to)*256/to).toInt()]
            val start=(t/to).toInt()-15
            var sum=0f
            for(k in row.indices)sum+=input[(start+k).coerceIn(0,input.lastIndex)]*row[k]
            sum
        }
    }

    /**
     * OpenVoice can make an unvoiced sound several dB quieter relative to nearby
     * vowels. Compare aligned 10 ms frames, allowing for the overall level change.
     * First differences separate frication from pitched speech. The original PCM
     * is a detector only. Never blend in the original narrator or fill a silence.
     */
    fun recoverConsonants(source:FloatArray, output:FloatArray) {
        val step=RATE/100
        if(source.size<step*6 || output.size-source.size !in 0 until STEP)return
        val count=source.size/step
        val amount=FloatArray(count)
        val before=FloatArray(count)
        val after=FloatArray(count)
        var xTotal=0.0
        var yTotal=0.0
        var prev=source.first()
        for(k in 0 until count) {
            var x=0f
            var y=0f
            var sharp=0f
            for(i in k*step until (k+1)*step) {
                val v=source[i]
                val d=v-prev
                x+=v*v
                y+=output[i]*output[i]
                sharp+=d*d
                prev=v
            }
            before[k]=x
            after[k]=y
            xTotal+=x
            yTotal+=y
            // The first-difference energy is at most four times the signal energy.
            amount[k]=((.25f*sharp/max(x,1e-9f)-.088f)/.19f).coerceIn(0f,1f)
        }
        if(xTotal<source.size*1e-7 || yTotal<source.size*1e-7)return
        val scale=(yTotal/xTotal).toFloat()
        for(k in amount.indices) {
            if(before[k]<xTotal*.0025/count || after[k]<yTotal*.0008/count) {
                amount[k]=0f
                continue
            }
            val ratio=sqrt(before[k]*scale/after[k])
            amount[k]*=(.9f*ratio-1f).coerceIn(0f,.72f)
        }
        // Interpolate at the frame centres. Limit the lift to 4.7 dB. The final
        // peak limiter/normalizer still runs on the complete spoken passage.
        var last=0f
        var start=0
        for(k in 0..count) {
            val end=if(k<count) k*step+step/2 else source.size
            val next=if(k<count) .6f*amount[k]+.2f*((if(k>0) amount[k-1] else 0f)+
                (if(k+1<count) amount[k+1] else 0f)) else 0f
            if(last>0f || next>0f) {
                val slope=(next-last)/(end-start)
                for(i in start until end) output[i]*=1f+last+slope*(i-start)
            }
            last=next
            start=end
        }
    }

    fun balance(x:FloatArray,db:Float) {
        if(db==0f)return
        val delta=10.0.pow(db.coerceIn(-4f,4f)/20.0).toFloat()-1f
        // Complementary first order shelving filter, crossover around 2.5 kHz.
        val g=tan(PI*2500/RATE).toFloat()
        val k=g/(1+g)
        var state=0f
        for(i in x.indices) {
            val low=(x[i]-state)*k+state
            state=2*low-state
            x[i]+=(x[i]-low)*delta
        }
    }
    private fun ambience(x:FloatArray,rms:Float) {
        val random=Random(4348L+x.size)
        val bed=FloatArray(x.size)
        var low=0f
        var dc=0f
        var power=0.0
        for(i in bed.indices) {
            low+=.21f*(random.nextFloat()*2-1-low)
            dc+=.035f*(low-dc)
            val edge=min(i,bed.lastIndex-i)
            bed[i]=(low-dc)*min(1f,edge/(RATE*.035f))
            power+=bed[i]*bed[i]
        }
        val gain=(rms*10.0.pow(-35.0/20)/sqrt(power.coerceAtLeast(.0001)/x.size)).toFloat()
        for(i in bed.indices)x[i]=(x[i]+bed[i]*gain).coerceIn(-.99f,.99f)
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

    fun normalize(x: FloatArray, soft: Boolean=false, room:Boolean=false): ByteArray {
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
        if(room)ambience(x,sqrt(sum/x.size).toFloat()*gain)
        return wave(x,RATE)
    }
}
