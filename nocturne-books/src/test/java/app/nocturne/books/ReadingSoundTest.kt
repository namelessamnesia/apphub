package app.nocturne.books

import app.nocturne.ambience.SoundGen
import app.nocturne.ambience.SynthKinds
import org.junit.Test
import kotlin.math.*

class ReadingSoundTest {
    @Test fun backgrounds() {
        val sr=44100
        val buf=FloatArray(sr*2)
        for(id in listOf("room","window","leaves","ocean","white","pink","brown","bin_alpha")) {
            check(id in SynthKinds.ids)
            val gen=SoundGen(id,sr)
            val sums=DoubleArray(4)
            var power=0.0
            val start=FloatArray(buf.size)
            repeat(21) { second ->
                gen.fill(buf,sr)
                if(second==0)buf.copyInto(start)
                if(second==8 || second==9 || second==16)check(!buf.contentEquals(start))
                for(x in buf) {
                    check(x.isFinite() && abs(x)<1)
                    power+=x*x
                }
                if(id=="bin_alpha")for(i in 0 until sr)for(ch in 0..1) {
                    val angle=2*PI*i*(170+10*ch)/sr
                    sums[ch]+=buf[2*i+ch]*sin(angle)
                    sums[ch+2]+=buf[2*i+1-ch]*sin(angle)
                }
            }
            val rms=sqrt(power/(buf.size*21))
            println("$id rms=$rms")
            check(rms in .009.. .155)
            if(id=="bin_alpha")for(i in 0..1)check(sums[i]>10*abs(sums[i+2]) && sums[i]>10000)
        }
    }
}
