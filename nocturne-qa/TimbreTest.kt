package app.nocturne.books

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class TimbreTest {
    @Test fun sixProfiles() {
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        c.getSharedPreferences("speech-terms",0).edit().putBoolean("speech-14",true).apply()
        FamilyProfiles.load(c)
        check(EdVoices.embedded())
        val old=EdVoices.distinct(c)
        val seen=mutableSetOf<Int>()
        try {
            EdVoices.setDistinct(c,true)
            for(id in listOf(20,18,19,15,16,17)) {
                val before=EdVoices.calls
                val wave=Speech.render(c,id,"Вечер тих.")
                check(EdVoices.calls>before && wave.size>4000 && seen.add(wave.contentHashCode()))
                android.util.Log.i("BookTest","ED voice $id rendered")
            }
            EdVoices.setDistinct(c,false)
            val before=EdVoices.calls
            check(Speech.render(c,17,"Вечер тих.").contentHashCode() !in seen)
            check(EdVoices.calls>before)
        } finally { EdVoices.setDistinct(c,old) }
    }
}
