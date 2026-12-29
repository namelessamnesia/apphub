package app.nocturne.books

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ChatterTest {
    @Test fun sixProfiles() {
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        Speech.accept(c)
        FamilyProfiles.load(c)
        require(ChatterVoices.available(c))
        val previous=ChatterVoices.enabled(c)
        val seen=mutableSetOf<Int>()
        try {
            ChatterVoices.switch(c,true)
            val pack=requireNotNull(FamilyProfiles.pack)
            require(pack.names.take(6)==listOf("Чонишвили","Терновский","Кузнецов","breakman russia","kaufman666","Nosferatu"))
            for(slot in listOf(5,3,4,0,1,2)) {
                val before=ChatterVoices.callsForSlot(slot)
                val ed=EdVoices.calls
                val started=android.os.SystemClock.elapsedRealtime()
                val pcm=Speech.render(c,15+slot,"Мой ёж спит.")
                val b=ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
                check(ChatterVoices.callsForSlot(slot)>before && EdVoices.calls==ed)
                check(pcm.size>4000 && String(pcm,0,4,Charsets.US_ASCII)=="RIFF" && b.getInt(24)==22050)
                check(seen.add(pcm.contentHashCode()))
                android.util.Log.i("BookTest","Chatterbox slot $slot voice ${pack.names[slot]} actual WAV ${pcm.size} bytes elapsed ${android.os.SystemClock.elapsedRealtime()-started} ms")
            }
            val count=ChatterVoices.calls
            ChatterVoices.switch(c,false)
            check(Speech.render(c,20,"Мой ёж спит.").contentHashCode() !in seen)
            check(ChatterVoices.calls==count)
        } finally {
            ChatterVoices.switch(c,previous)
            Speech.release()
        }
    }
}
