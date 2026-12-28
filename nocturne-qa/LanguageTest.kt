package app.nocturne.books

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class LanguageTest {
    @Test fun readBilingualPassages() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val dir=File(ctx.getExternalFilesDir(null),"qa").apply { mkdirs() }
        FamilyProfiles.load(ctx)
        check(FamilyProfiles.bundled && FamilyProfiles.pack?.names==listOf("Чонишвили","Терновский","Кузнецов"))
        Speech.accept(ctx)
        val ru="Мы вышли из города. На берегу реки послышался шум воды."
        val en="It was a quiet evening. Could you hear the waves?"
        try {
            val pack=requireNotNull(FamilyProfiles.pack)
            val actors=pack.delivery.mapIndexed { i,v -> v.copy(englishActor=listOf(6,9,7)[i]) }
            check(FamilyPack.parse(pack.copy(delivery=actors).encode()).delivery==actors)
            val settings=ctx.getSharedPreferences("nocturne",0)
            for(slot in 0..2) {
            val preset=requireNotNull(RegisterTrial.forSlot(pack,slot))
            val phraseKey=preset.key+".phrasing"
            val prior=settings.getBoolean(phraseKey,false)
            val old=settings.getBoolean(preset.key,false)
            settings.edit().putBoolean(phraseKey,false).apply()
            try {
                val line="За окном медленно гаснет свет. Ты слышишь шорох у двери?"
                fun sample(enabled:Boolean):ByteArray {
                    settings.edit().putBoolean(preset.key,enabled).apply()
                    return Speech.render(ctx,15+slot,line,true,true).also { check(it.size>44100) }
                }
                val normal=sample(false)
                val register=sample(true)
                check(!normal.contentEquals(register))
                settings.edit().putBoolean(phraseKey,true).apply()
                check(!register.contentEquals(sample(true)))
                settings.edit().putBoolean(phraseKey,false).apply()
                val s="за окн+ом, г+аснет св+ет."
                val c=Controls(FloatArray(s.length+2){1f},FloatArray(s.length+2){1f},LongArray(s.length+2))
                PhraseTrial.shape(s,c,slot)
                check(c.rate.any { it<1f } && c.rate.first()==1f && c.rate.last()==1f)
                check(c.pitch.any { it>1f } && c.pitch.any { it<1f })
                val silence=FloatArray(22050)
                PhraseTrial.tail(FloatArray(22050){if(it%2==0).1f else -.1f},silence,slot)
                check(silence.all { it==0f })
                check(normal.contentEquals(sample(false)))
                check(FamilyProfiles.pack===pack)
            } finally { settings.edit().putBoolean(preset.key,old).putBoolean(phraseKey,prior).apply() }
            }
            val resolver=Homographs(ctx)
            try {
                val mark=resolver.mark("за окном виден старинный замок.",emptySet())
                val home=resolver.mark("мы остались дома.",emptySet())
                val houses=resolver.mark("на улице стояли высокие дома.",emptySet())
                val distant=ReadingContext.apply("стоит ли там завтра утром снова ждать?")
                check('+' !in distant)
                val predicted=resolver.mark(distant,emptySet())
                File(dir,"context.txt").writeText(listOf(mark,home,houses,predicted).joinToString("\n"))
                check("з+амок" in mark) { mark }
                check("д+ома" in home && "дом+а" in houses) { "$home / $houses" }
                check(resolver.mark("наш замок.",setOf("замок"))=="наш замок.")
            } finally { resolver.release() }
            // Do not export samples made with personal profiles. Check their PCM in memory.
            val dialogue="Ты слышишь шум моря? Я думала, мы уже дома. Вдалеке показались первые дома."
            for(id in listOf(15,16,17,12)) {
                for(mode in listOf(false,true)) {
                    val wav=Speech.render(ctx,id,dialogue,true,mode)
                    if(id<15) File(dir,"dialogue-$id-$mode.wav").writeBytes(wav)
                    check(wav.size>120000)
                }
            }
            for(id in listOf(15,16,17,11,2)) {
                val text=if(id==11 || id==17) "$ru $en" else if(id==2) en else "На берегу реки послышался шум воды. $en"
                val wav=Speech.render(ctx,id,text)
                val b=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
                val hz=b.getInt(24)
                val frames=(wav.size-44)/2
                if(id<15) File(dir,"bilingual-$id.wav").writeBytes(wav)
                check(hz in 16000..48000 && frames>hz*3)
                for(half in 0..1) {
                    val loud=(half*frames/2 until (half+1)*frames/2).count { kotlin.math.abs(b.getShort(44+it*2).toInt())>300 }
                    check(loud>hz/5) { "Quiet half $half, voice $id" }
                }
                println("Bilingual $id, $hz Hz, ${frames*1000L/hz} ms")
            }
            val quiet="She closed the book. The last words were almost a whisper."
            check(Speech.render(ctx,16,quiet,true,true).size>44100)
            // Fixed factory Silero IDs only. Compare wording with the previous Android build,
            // then change just the focus word while keeping the same voice and text.
            for(id in listOf(11,13)) {
                val sample=Speech.render(ctx,id,Speech.SAMPLE,true,true)
                File(dir,"stock-$id-sample.wav").writeBytes(sample)
                val verb=Speech.render(ctx,id,"Ты *слышишь* шум моря?",true,true)
                val noun=Speech.render(ctx,id,"Ты слышишь шум *моря*?",true,true)
                check(verb.size>32000 && noun.size>32000 && !verb.contentEquals(noun))
                File(dir,"stock-$id-verb.wav").writeBytes(verb)
                File(dir,"stock-$id-noun.wav").writeBytes(noun)
            }
            // Inspect actual Silero inputs after dictionary, context and autostress.
            val cases=listOf(
                "Звонит старый телефон." to "звон+ит",
                "Атлас мира лежит на столе." to "+атлас",
                "Стоит ли там, у окна, ждать до утра?" to "ст+оит",
                "Стоит ли здесь, на вокзале, оставаться до утра?" to "ст+оит",
                "Стоит ли там, возле моста, искать ключи?" to "ст+оит",
                "Стоит ли у двери охранник?" to "сто+ит",
                "Стоит ли он рядом? Пора ждать." to "сто+ит",
                "Стоит ли там завтра утром снова ждать?" to "ст+оит"
            )
            val evidence=File(dir,"context.txt")
            for((line,expected) in cases) {
                val labels=mutableListOf<String>()
                val wav=Speech.render(ctx,11,line,true,true,onInput={ en,s ->
                    check(!en)
                    labels.add(s)
                })
                evidence.appendText("\n"+labels.joinToString(" | "))
                check(wav.size>24000 && labels.first().startsWith("$expected ")) { labels }
                if(line.endsWith("Пора ждать."))check(labels.size==2)
            }
            // Same render entry as BookSources, preserving each period's join flag.
            val bridge="За два часа до рассвета мы с братом успели пройти по узкой тропинке мимо старой мельницы и вернуться к деревянному мосту через реку и остановиться у старого дуба."
            val periods=Phrases.divide(bridge).toList()
            check(periods.size==2 && periods.last().startsWith("и вернуться"))
            for((i,part) in periods.withIndex()) {
                val data=Speech.render(ctx,11,part,true,true,continues=i<periods.lastIndex)
                check(data.size>48000)
                File(dir,"stock-bridge-$i.wav").writeBytes(data)
            }
            listOf(
                "Это случилось в 2024 г. Мы прошли 12 км. За рекой виднелся старинный замок, а на двери висел замок.",
                "Он сказал: «Good morning!» — и тихо закрыл дверь.",
                "Ты слышишь шум моря."
            ).forEachIndexed { i,text ->
                val calls=mutableListOf<Pair<Boolean,String>>()
                val data=Speech.render(ctx,11,text,true,true,onInput={ en,s -> calls.add(en to s) })
                if(i==1) {
                    val plan=RussianProsody.plan(text)
                    evidence.appendText("\n"+calls.joinToString(" | ") { it.second })
                    check(plan.count { it.english }==1)
                    check(calls.map { it.first }==listOf(false,true,false)) { calls }
                    check(calls[1].second==plan.single { it.english }.text)
                    check(Regex("Good morning").findAll(calls[1].second).count()==1)
                }
                check(data.size>24000)
                File(dir,"stock-context-$i.wav").writeBytes(data)
            }
            val probe="Я открыл книгу и вдруг услышал знакомый голос. В конце долгого путешествия мы вернулись домой."
            for(id in listOf(0,6,11,13,15,16,17)) {
                val out=Speech.render(ctx,id,probe,true)
                check(out.size>88200)
                if(id==11 || id==13) File(dir,"stock-$id-ending.wav").writeBytes(out)
                if(id<10) File(dir,"endings-$id.wav").writeBytes(out)
                if(id<10) {
                    val original=Speech.render(ctx,id,probe,false)
                    File(dir,"original-$id.wav").writeBytes(original)
                    check(!original.contentEquals(out))
                }
            }
        } finally { Speech.release() }
        syntheticPairs(ctx,dir)
    }

    // Never read FamilyProfiles.pack for exported pairs. Exercise the same colour()
    // slots with factory anchors in memory, without installing or serializing them.
    private fun syntheticPairs(ctx:android.content.Context, dir:File) {
        val anchors=org.json.JSONArray(ctx.assets.open("speech/diction.txt").bufferedReader().use { it.readText() })
        fun anchor(id:Int)=FloatArray(256) { anchors.getJSONArray(id).getDouble(it).toFloat() }
        val stock=FamilyPack(listOf("A","B","C"),listOf(7,8,6).map { anchor(it) },
            listOf(anchor(11),anchor(13)),listOf(0,1,0))
        val cases=listOf(
            "В конце долгого путешествия мы вернулись домой.",
            "Он поднял лист. В тишине послышался шорох. На стол лёг ключ.",
            "Ты *слышишь* шум моря?",
            "Ты слышишь шум *моря*?",
            "— Стоит ли у двери охранник? — спросила Вера. — Стоит ли открывать дверь?",
            "Когда в узком коридоре наконец погас последний фонарь, мы ещё долго прислушивались к шагам за стеной, пока сквозь равномерный стук дождя не различили едва слышный свист."
        )
        val ru=Silero(ctx)
        try {
            val renderer=FamilyRenderer(ctx)
            try {
                for((n,text) in cases.withIndex()) {
                    val slot=listOf(0,1,0,0,2,1)[n]
                    val name=if(stock.defaults[slot]==0) "aidar" else "eugene"
                    val plan=RussianProsody.plan(text)
                    check(plan.isNotEmpty() && plan.none { it.english })
                    if(n==cases.lastIndex) check(plan.size>1 && plan.first().continues)
                    val base=plan.map { ProfileAudio.resample(ru.generate(name,it,stock.delivery[slot])) }
                    val colour=base.map { renderer.colour(stock,slot,it,false,false) }
                    val restored=colour.mapIndexed { i,x ->
                        x.copyOf().also { ProfileAudio.recoverConsonants(base[i],it) }
                    }
                    for((tag,pcm) in listOf("base" to base,"colour" to colour,"restored" to restored)) {
                        var i=0
                        val joined=NarratorPacing.compose(plan,ProfileAudio.RATE,stock.style,1f) {
                            NarratorPacing.edges(pcm[i++].copyOf(),ProfileAudio.RATE)
                        }
                        check(i==plan.size && joined.all { it.isFinite() } && joined.any { kotlin.math.abs(it)>.001f })
                        File(dir,"stock-ab-${15+slot}-$n-$tag.wav").writeBytes(ProfileAudio.normalize(joined))
                    }
                }
            } finally { renderer.release() }
        } finally { ru.release() }
    }
}
