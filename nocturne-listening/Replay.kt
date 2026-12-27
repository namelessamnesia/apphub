package app.nocturne.books

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Only the 22.05 kHz mono PCM16 SciPy lab fixtures with a 44-byte header.
fun main(args:Array<String>) {
    fun read(f:File):FloatArray {
        val b=ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        require(b.getInt(24)==22050 && b.getShort(22).toInt()==1 && b.getShort(34).toInt()==16 && b.getInt(40)==b.capacity()-44)
        return FloatArray((b.capacity()-44)/2) { b.getShort(44+2*it)/32768f }
    }
    val out=File(args[1]).apply { mkdirs() }
    for(f in File(args[0]).listFiles()!!.filter { it.name.endsWith("-base.wav") }) {
        val target=if("-0-" in f.name) "7" else "8"
        val input=read(f)
        val y=read(File(f.parentFile,f.name.replace("-base.wav","-$target.wav")))
        require(input.size==y.size)
        ProfileAudio.recoverConsonants(input,y)
        File(out,f.name.replace("-base.wav","-recovered.wav")).writeBytes(wave(y,22050))
    }
}
