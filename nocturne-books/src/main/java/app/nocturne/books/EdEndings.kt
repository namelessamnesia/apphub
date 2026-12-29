package app.nocturne.books

import kotlin.math.*

/** Compare a fricative only with the aligned source. Never synthesize a missing
 * consonant by copying the stock voice. Leave vowels and the sample clock alone. */
internal object EdEndings {
    private const val H=220
    fun restore(x:FloatArray,y:FloatArray) {
        val n=x.size/H
        if(n<8 || x.size!=y.size)return
        val a=DoubleArray(n)
        val b=DoubleArray(n)
        val ah=DoubleArray(n)
        val bh=DoubleArray(n)
        for(k in 0 until n) {
            for(j in k*H until (k+1)*H) {
                val u=x[j].toDouble()
                val v=y[j].toDouble()
                a[k]+=u*u
                b[k]+=v*v
                if(j!=k*H) {
                    val dx=u-x[j-1]
                    val dy=v-y[j-1]
                    ah[k]+=.25*dx*dx
                    bh[k]+=.25*dy*dy
                }
            }
        }
        val sx=a.sum()
        val sy=b.sum()
        if(sx<1e-6 || sy<1e-6)return
        val first=max(0,n-60)
        val gain=DoubleArray(n){1.0}
        for(k in first until n) {
            if(a[k]>.003*sx/n && b[k]>.0005*sy/n && ah[k]>.11*a[k] && bh[k]>.075*b[k])
                gain[k]=sqrt((ah[k]*sy+1e-10)/(bh[k]*sx+1e-10)).coerceIn(.80,1.42)
        }
        val smooth=DoubleArray(n){ .2*gain[max(0,it-1)]+.6*gain[it]+.2*gain[min(n-1,it+1)] }
        for(j in max(0,first-2)*H until y.size) {
            val t=((j-H/2).toDouble()/H).coerceIn(0.0,(n-1).toDouble())
            val k=t.toInt()
            y[j]*=(smooth[k]+(t-k)*(smooth[min(n-1,k+1)]-smooth[k])).toFloat()
        }
        // Reduce only a quiet decoder residue following 60 ms of source silence.
        val threshold=(a.maxOrNull() ?: return)*.000025
        val start=(a.indexOfLast{it>threshold}+7)*H
        if(start+660>=x.size)return
        val peakX=x.maxOf{abs(it)}
        val peakY=y.maxOf{abs(it)}
        for(j in start until x.size)if(abs(x[j])>=peakX*.012f || abs(y[j])>=peakY*.09f)return
        for(j in start until y.size)y[j]*=1f-.85f*min(1f,(j-start)/660f)
    }
}
