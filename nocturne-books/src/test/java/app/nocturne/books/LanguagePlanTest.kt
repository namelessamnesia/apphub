package app.nocturne.books

import org.junit.Assert.*
import org.junit.Test

class LanguagePlanTest {
    @Test fun dialogueAccents() {
        assertEquals("её спрос+ила она",ReadingContext.apply("ее спросила она"))
        assertEquals("всё изменилось и все ушли",ReadingContext.apply("все изменилось и все ушли"))
        assertEquals("спросила её",ReadingContext.apply("спросила ее",setOf("спросила")))
        assertEquals("вор+оны и в+ороны",ReadingContext.apply(SpokenRussian.clean("Воро́ны и во́роны")))
        val line="ты бы подожд+ал?"
        val ask=RussianProsody.plan("Ты бы подождал?").single()
        val mask=requireNotNull(RussianProsody.tune(line,ask.controls(line,Delivery())))
        assertEquals("подожд+ал",line.filterIndexed { i,_ -> mask[i+1]==3L })
    }
    @Test fun bookAccents() {
        assertEquals("она начал+а читать с нач+ала",ReadingContext.apply("она начала читать с начала"))
        assertEquals("пшеничная мук+а и душевная м+ука",ReadingContext.apply("пшеничная мука и душевная мука"))
        assertEquals("стены з+амка и скважина замк+а",ReadingContext.apply("стены замка и скважина замка"))
        assertEquals("+атлас мира и шёлковый атл+ас",ReadingContext.apply("атлас мира и шёлковый атлас"))
        assertEquals("звонит зв+онит мука",ReadingContext.apply("звонит зв+онит мука",setOf("звонит")))
        val line="л+ена, ты сл+ышишь шаг+и?"
        val ask=RussianProsody.plan("Лена, ты слышишь шаги?").single()
        val mask=requireNotNull(RussianProsody.tune(line,ask.controls(line,Delivery())))
        assertEquals("сл+ышишь",line.filterIndexed { i,_ -> mask[i+1]==3L })
    }
    @Test fun bufferFollowsTempoAndRecovery() {
        for(n in 2..80) {
            val rate=n/20f
            val start=SpeechWatermarks.startUs(rate,false)
            val recover=SpeechWatermarks.startUs(rate,true)
            assertTrue(start>0 && start<recover && recover<SpeechWatermarks.aheadUs(rate))
        }
    }
    @Test fun noOrphanAfterPreposition() {
        val text="За два часа до рассвета мы с братом успели пройти по узкой тропинке мимо старой мельницы и вернуться к деревянному мосту через реку и остановиться у старого дуба."
        val lines=Phrases.divide(text).toList()
        assertEquals(text,lines.joinToString(" "))
        assertEquals(2,lines.size)
        assertTrue(lines.last().startsWith("и вернуться"))
        assertTrue(lines.all { it.length in 32..148 })
        assertTrue(RussianProsody.plan(lines.first(),continues=true).single().continues)
    }

    @Test fun sharedFullStop() {
        val plan=RussianProsody.plan("Это случилось в 2024 г. Мы прошли 12 км.")
        assertEquals(listOf("это случилось в две тысячи двадцать четвёртом году.","мы прошли двенадцать километров."),plan.map { it.text })
        assertEquals("в две тысячи двадцать четвёртом году мы ушли.",SpokenRussian.clean("В 2024 г. мы ушли."))
        assertEquals("книги и так далее. потом ушёл.",SpokenRussian.clean("Книги и т. д. Потом ушёл."))
    }

    @Test fun carryWithoutForcedPause() {
        val u=RussianProsody.plan("Мы дошли до моста",continues=true).single()
        val voice=Delivery(expression=.10f)
        val c=u.controls(u.text+",",voice)
        val stop=u.copy(continues=false).controls(u.text+".",voice)
        assertEquals(1f,c.pitch[u.text.length],.0001f)
        assertTrue(stop.pitch[u.text.length]<.97f)
        assertArrayEquals(c.rate,stop.rate,.0001f)
        val samples=FloatArray(22050) { .25f }
        fun play(line:Utterance)=NarratorPacing.compose(listOf(line),22050,1,1f) { samples.copyOf() }
        assertArrayEquals(samples,play(u),0f)
        assertTrue(play(u.copy(text=u.text+",")).size>samples.size)
        assertEquals(samples.size+11025,play(u.copy(breakMs=500)).size)
    }

    @Test fun insertedLocationInQuestion() {
        for(line in listOf("стоит ли там, у окна, ждать до утра?",
            "стоит ли здесь, на вокзале, оставаться до утра?",
            "стоит ли там, возле моста, искать ключи?")) {
            assertEquals(line.replaceFirst("стоит","ст+оит"),ReadingContext.apply(line))
            assertEquals(line,ReadingContext.apply(line,setOf("стоит")))
        }
        for(stop in listOf(".","!","?","…",";",":")) {
            val line="стоит ли он рядом"+stop+" пора ждать."
            assertEquals(line.replaceFirst("стоит","сто+ит"),ReadingContext.apply(line))
        }
        val ambiguous="стоит ли там, у окна, мать?"
        assertEquals(ambiguous,ReadingContext.apply(ambiguous))
        val later="стоит ли там, у окна, долго раздумывать?"
        assertEquals(later,ReadingContext.apply(later))
        assertEquals("сто+ит ли там, у окна, охранник?",ReadingContext.apply("стоит ли там, у окна, охранник?"))
    }

    @Test fun priceOrPosition() {
        fun mark(raw:String)=ReadingContext.apply(RussianProsody.plan(raw).single().text)
        assertEquals("сто+ит ли у двери охранник?",mark("— Стоит ли у двери охранник?"))
        assertEquals("ст+оит ли открывать дверь?",mark("Стоит ли открывать дверь?"))
        assertEquals("ст+оит ли у двери охранник?",mark("Ст+оит ли у двери охранник?"))
        assertEquals("стоит ли у двери",ReadingContext.apply("стоит ли у двери",setOf("стоит")))
        assertEquals("сто+ит ли он рядом?",mark("Стоит ли он рядом?"))
        assertEquals("ст+оит ли он денег?",mark("Стоит ли он денег?"))
        // Keep the entire clause available to Homographs when an infinitive follows.
        assertEquals("стоит ли у двери ждать?",mark("Стоит ли у двери ждать?"))
        assertEquals("стоит ли там завтра утром снова ждать?",mark("Стоит ли там завтра утром снова ждать?"))
        assertEquals("сто+ит ли он рядом? пора ждать.",ReadingContext.apply("стоит ли он рядом? пора ждать."))
    }

    @Test fun longSpeechKeepsWordsAndJoin() {
        val text="Когда в узком коридоре наконец погас последний фонарь, мы ещё долго прислушивались к шагам за стеной, пока сквозь равномерный стук дождя не различили едва слышный свист."
        val plan=RussianProsody.plan(text)
        assertTrue(plan.size>1 && plan.first().continues && !plan.last().continues)
        assertEquals(SpokenRussian.clean(text),plan.joinToString(" ") { it.text })
        assertTrue(plan.all { it.spans.size==it.text.length })
    }

    @Test fun questionFocusAndTiming() {
        val ask=RussianProsody.plan("Ты слышишь шум моря?").single()
        val line="ты сл+ышишь шум м+оря?"
        val c=ask.controls(line,Delivery())
        val mask=requireNotNull(RussianProsody.tune(line,c))
        assertEquals("сл+ышишь",line.filterIndexed { i,_ -> mask[i+1]==3L })
        assertTrue(c.rate[line.lastIndex]<.95f)
        val other=RussianProsody.plan("Ты слышишь шум *моря*?").single()
        val focus=requireNotNull(RussianProsody.tune(line,other.controls(line,Delivery())))
        assertEquals("м+оря",line.filterIndexed { i,_ -> focus[i+1]==3L })
        val wh=RussianProsody.plan("Почему ты здесь?").single()
        assertNull(RussianProsody.tune(wh.text,wh.controls(wh.text,Delivery())))
    }
    @Test fun breaksAndContinuations() {
        val p=RussianProsody.plan("""Она оставила письмо. Из дальней комнаты послышались шаги.<break time="460ms"/>Он сказал Hello!""")
        assertEquals(4,p.size)
        assertNull(p[0].breakMs)
        assertEquals(460,p[1].breakMs)
        assertTrue(p[2].continues)
        assertTrue(p[3].english)
        assertTrue(p.all { it.text.length==it.spans.size })
        assertTrue(RussianProsody.plan("они побежали через",continues=true).single().continues)
    }
    @Test fun contextChangesByOccurrence() {
        val w=WordContext(mapOf("дома" to 15,"и" to 20),mapOf("дома" to ("д+ома" to "дом+а")))
        assertEquals("д+ома и дом+а",w.apply("дома и дома",emptySet()) { rows ->
            FloatArray(rows.size){ if(rows[it].start==1L) -1f else 1f }
        })
        assertEquals("дома д+ома",w.apply("дома д+ома",setOf("дома")){error("manual")})
        assertEquals("дома",w.apply("дома",emptySet()){floatArrayOf(.03f)})
    }
    @Test fun bookTitlesAndForeignAbbreviations() {
        assertEquals("глава четвёртая.",SpeechPlan.make("Глава IV.").single().text)
        assertEquals("книга двадцать третья",SpeechPlan.make("Книга 23").single().text)
        assertEquals("том второй",SpeechPlan.make("Том II").single().text)
        assertEquals("I am here.",SpeechPlan.make("I am here.").single().text)
        val en=RussianProsody.plan("I waited for Mr. Scott. Could you hear the waves?")
        assertEquals(listOf("I waited for Mr. Scott.","Could you hear the waves?"),en.map { it.text })
        assertTrue(en.all { it.english && it.text.length==it.spans.size })
    }
    @Test fun keepsEnglish() {
        val p=SpeechPlan.make("""Он ответил: Don't go, Alice!<break time="500ms"/>Я здесь.""")
        assertEquals(listOf(false,true,false),p.map { it.english })
        assertEquals("Don't go, Alice!",p[1].text)
        assertEquals(500,p[1].breakMs)
        assertEquals("я здесь.",p.last().text)
        assertEquals("I can't go.",SpeechPlan.make("I can’t go.").single().text)
        assertEquals("джим здесь",SpeechPlan.make("James здесь",mapOf("james" to "джим")).single().text)
        assertTrue(SpeechPlan.make("This is <emphasis>important</emphasis>!").single().english)
    }
    @Test fun initialPronoun() {
        val line=SpeechPlan.make("Я открыл книгу. Я здесь. Яблоко.").single()
        val marked=ReadingContext.apply(line.text)
        assertEquals("+я открыл книгу. +я здесь. яблоко.",marked)
        assertEquals(.7f,line.controls(marked,Delivery()).rate[2],.001f)
        assertEquals("ты и я",ReadingContext.apply("ты и я"))
    }
    @Test fun distinctContexts() {
        assertEquals("из г+орода видны другие город+а",ReadingContext.apply("из города видны другие города"))
        assertEquals("на берегу рек+и слышен шум вод+ы",ReadingContext.apply("на берегу реки слышен шум воды"))
        assertEquals("пл+ачу от смеха и плач+у за чай",ReadingContext.apply("плачу от смеха и плачу за чай"))
        assertEquals("старинный зам+ок",ReadingContext.apply("старинный зам+ок"))
        assertEquals("дверной замок",ReadingContext.apply("дверной замок",setOf("замок")))
    }
    @Test fun grammaticalEndings() {
        assertEquals("в две тысячи двадцать третьем году.",SpokenRussian.clean("В 2023 году."))
        assertEquals("с две тысячи четвёртого года",SpokenRussian.clean("С 2004 года"))
        assertEquals("один процент, два процента, одиннадцать процентов",SpokenRussian.clean("1%, 2%, 11%"))
        assertEquals("двадцать один километр",SpokenRussian.clean("21 км"))
    }
    @Test fun englishBoundariesFollowSourceNotDecoderHiss() {
        val rate=22050
        val source=FloatArray(rate*2)
        for(i in 9000..30600)if(i !in 14500..19400)source[i]=.15f
        for(i in 7200..8650)source[i]=.002f
        for(i in 30900..32600)source[i]=.0015f
        val noisy=FloatArray(ceilHops(source.size)) { source.getOrElse(it){0f}+.003f }
        val trimmed=NarratorPacing.englishEdges(source,noisy,rate)
        assertTrue(trimmed.size in 27000..34800)
        assertEquals(0f,trimmed.first(),.000001f)
        assertEquals(0f,trimmed.last(),.000001f)
        val offset=9000-trimmed.indexOfFirst { it>.10f }
        assertArrayEquals(noisy.copyOfRange(7200,32601),
            trimmed.copyOfRange(7200-offset,32601-offset),0f)
        val short=FloatArray(2400){.01f}
        assertSame(short,NarratorPacing.englishEdges(short,short,rate))
        assertTrue(NarratorPacing.englishEdges(FloatArray(rate),noisy,rate).isNotEmpty())
    }
    private fun ceilHops(size:Int)=((size+255)/256)*256

    @Test fun keepQuietConsonantsAndHeadroom() {
        val x=FloatArray(24000) { if(it in 6000..13000) .06f else 0f }
        x[13800]=.001f
        val y=NarratorPacing.edges(x,24000)
        assertTrue(y.size<19000)
        assertEquals(7001,y.count { it>.01f })
        assertTrue(y.any { it==.001f })
        assertTrue(NarratorPacing.matchLevel(y).maxOrNull()!!>.08f)
        val loud=FloatArray(24000) { .2f }.apply { this[12000]=1.3f }
        assertTrue(NarratorPacing.matchLevel(loud).maxOrNull()!!<.92f)
    }
    @Test fun rateConversion() {
        val signal=FloatArray(44100) { .2f }
        val out=ProfileAudio.atRate(signal,44100,22050)
        assertEquals(22050,out.size)
        assertTrue(out.all { kotlin.math.abs(it-.2f)<.0001f })
    }

    @Test fun questionPitchFollowsTheMarkedVowel() {
        val s="ты сл+ышишь шум м+оря?"
        fun control(text:String,expression:Float):Controls {
            val c=RussianProsody.plan(text).single().controls(s,Delivery(expression=expression))
            assertNotNull(RussianProsody.tune(s,c,expression))
            return c
        }
        val verb=control("Ты *слышишь* шум моря?",.04f)
        val noun=control("Ты слышишь шум *моря*?",.04f)
        val a=s.indexOf('ы',4)+1
        val b=s.indexOf('о')+1
        assertTrue(verb.pitch[a]>1.08f && verb.pitch[b]<1f)
        assertTrue(noun.pitch[b]>1.08f && noun.pitch[a]<1.01f)
        assertTrue(control("Ты слышишь шум моря?",0f).pitch.all { it==1f })
        for(q in listOf("В котором часу?", "О чём ты думаешь?", "На какую полку?", "С кем ты говоришь?")) {
            assertEquals(q,"wh_q",SpokenRussian.type(q))
        }
        assertEquals("alternative_q",SpokenRussian.type("Сегодня или завтра?"))
        assertEquals("tag_q",SpokenRussian.type("Ты здесь, да?"))
        for((text,expected) in listOf("а ты уже сл+ышишь?" to "сл+ышишь","ви́дишь ли ты?" to "в+идишь",
            "х+очешь чаю?" to "х+очешь","неужели уже п+оздно?" to "п+оздно")) {
            val line=RussianProsody.plan(text).single()
            val c=line.controls(line.text,Delivery())
            val mask=requireNotNull(RussianProsody.tune(line.text,c))
            assertEquals(expected,line.text.filterIndexed { i,_ -> mask[i+1]==3L })
        }
    }

    @Test fun articulationChangesOnlyTheRelevantSounds() {
        val s="в конц+е д+олгого путеш+ествия мы верн+улись дом+ой."
        val c=RussianProsody.plan(s).single().controls(s,Delivery())
        assertNull(RussianProsody.tune(s,c))
        assertTrue(c.rate[1]<.666f)
        val end=s.indexOf("ия ")+1
        assertTrue(c.rate[end]<.8f && c.rate[end+1]<.8f)
        assertEquals(.95f,c.rate[s.indexOf("ш+")+1],.00001f)
        assertEquals(.95f,c.rate[s.indexOf("мы")+1],.00001f)
        assertEquals(1f,c.rate[s.length],.00001f)
        val slow="в окн+е гор+ит св+ет."
        val d=RussianProsody.plan(slow).single().controls(slow,Delivery())
        RussianProsody.tune(slow,d)
        assertEquals(.95f,d.rate[1],.00001f)
    }

    @Test fun restoreWeakFricationOnlyInConvertedVoicedPassage() {
        val x=FloatArray(22050)
        for(i in 2200 until 6600)x[i]=(.2*kotlin.math.sin(2*Math.PI*155*i/22050)).toFloat()
        for(i in 8800 until 11000)x[i]=if(i%2==0).06f else -.06f
        val copy=x.copyOf()
        val y=x.copyOf()
        for(i in 8800 until 11000)y[i]*=.4f
        val before=y.copyOf()
        ProfileAudio.recoverConsonants(x,y)
        assertArrayEquals(copy,x,0f)
        assertEquals(before[3010],y[3010],.000001f)
        assertTrue(y[9900]>before[9900]*1.5f)
        assertTrue(y.indices.all { kotlin.math.abs(y[it])<=kotlin.math.abs(before[it])*1.721f })
        assertTrue(y.drop(11000).all { it==0f })
        val same=x.copyOf()
        ProfileAudio.recoverConsonants(x,same)
        assertArrayEquals(x,same,0f)
        val silence=FloatArray(x.size)
        ProfileAudio.recoverConsonants(x,silence)
        assertTrue(silence.all { it==0f })
        val tooShort=y.copyOf(100)
        ProfileAudio.recoverConsonants(x,tooShort)
        assertArrayEquals(y.copyOf(100),tooShort,0f)
    }
}
