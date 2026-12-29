package app.nocturne.books

import android.content.Context
import org.json.JSONObject
import org.pytorch.IValue
import org.pytorch.LiteModuleLoader
import org.pytorch.LitePyTorchAndroid
import org.pytorch.Module
import org.pytorch.Tensor
import java.io.InterruptedIOException
import kotlin.math.abs

/** All calls, including release, are serialized by Speech. One model serves the five speakers. */
internal class Silero(private val ctx:Context) {
    private val data=ctx.assets.open("silero/ru.json").bufferedReader().use {JSONObject(it.readText())}
    private val chars=data.getJSONObject("chars")
    private val types=data.getJSONObject("types")
    private val exceptions=data.getJSONObject("stress")
    private val context=Homographs(ctx)
    private var tts:Module?=null
    private var accent:Module?=null
    private val stressCache=android.util.LruCache<String,String>(4096)

    init { LitePyTorchAndroid.setNumThreads(3) }

    private fun stressed(text:String):String {
        val words=SpokenRussian.words(text)
        val dict=ctx.getSharedPreferences("pronunciation",0)
        val unknown=words.filter { stressCache.get(it)==null && !exceptions.has(it) && 'ё' !in it }
        if(unknown.isNotEmpty()) {
            val mod=accent ?: LiteModuleLoader.loadModuleFromAsset(ctx.assets,"silero/accent.ptl").also {accent=it}
            val scores=mod.forward(IValue.listFrom(*unknown.map {IValue.from(it)}.toTypedArray())).toTuple()
            val stress=scores[0].toTensor().dataAsFloatArray
            val yo=scores[1].toTensor().dataAsFloatArray
            for((i,word) in unknown.withIndex()) {
                val vowels=SpokenRussian.vocals(word)
                val stride=stress.size/unknown.size
                val vowel=vowels.indices.take(stride).maxByOrNull {stress[i*stride+it]}?:continue
                val at=vowels[vowel]
                val strideYo=yo.size/unknown.size
                val useYo=word[at]=='е' && vowel<strideYo && yo[i*strideYo+vowel]>3f
                val replacement=when {
                    useYo -> word.replaceRange(at,at+1,"ё")
                    stress[i*stride+vowel] > 0f -> word.take(at)+"+"+word.drop(at)
                    else -> word
                }
                stressCache.put(word,replacement)
            }
        }
        val map=words.associateWith { word ->
            if(dict.contains(word))dict.getString(word,word) ?: word
            else if('ё' in word) word
            else exceptions.optString(word,"").takeIf {it.isNotBlank()} ?: stressCache.get(word) ?: word
        }
        val locked=dict.all.keys
        val fixed=ReadingContext.apply(text,locked)
        return SpokenRussian.stressed(context.mark(fixed,locked),map)
    }

    private fun samples(speaker:Int,piece:Utterance,voice:Delivery,onInput:((Boolean,String)->Unit)?):FloatArray {
        val t0=android.os.SystemClock.elapsedRealtime()
        val mod=tts ?: LiteModuleLoader.loadModuleFromAsset(ctx.assets,"silero/ru.ptl").also {tts=it; android.util.Log.i("FamilyStage","silero model open ms="+(android.os.SystemClock.elapsedRealtime()-t0))}
        val beforeStress=android.os.SystemClock.elapsedRealtime()
        val s=stressed(piece.text).let { if(it.last().isLetter()) it + (if(piece.continues) "," else ".") else it }
        android.util.Log.i("FamilyStage","silero stress chars="+s.length+" ms="+(android.os.SystemClock.elapsedRealtime()-beforeStress))
        val controls=piece.controls(s,voice)
        val focus=if(piece.expressive) RussianProsody.tune(s,controls,voice.expression) else null
        val ids=LongArray(s.length+2)
        val labels=LongArray(ids.size)
        ids[0]=chars.getLong("|")
        ids[ids.lastIndex]=chars.getLong("~")
        var start=0
        for((i,c) in s.withIndex()) {
            ids[i+1]=chars.getLong(c.toString())
            if(c in ".!?…" || i==s.lastIndex) {
                val code=types.getLong(SpokenRussian.type(s.substring(start,i+1)))
                labels.fill(code,start+1,i+2)
                start=i+1
            }
        }
        val shape=longArrayOf(1L,ids.size.toLong())
        if(piece.expressive) PhraseTrial.shape(s,controls,voice.phraseSlot)
        val rate=IValue.from(Tensor.fromBlob(controls.rate,shape))
        val pitch=IValue.from(Tensor.fromBlob(controls.pitch,shape))
        val none=IValue.optionalNull()
        val emphasis=if(controls.emphasis.any { it>0L })
            IValue.from(Tensor.fromBlob(controls.emphasis,shape)) else none
        val accentWord=focus?.let { IValue.from(Tensor.fromBlob(it,shape)) } ?: none
        onInput?.invoke(false,s)
        val beforeForward=android.os.SystemClock.elapsedRealtime()
        val output=mod.forward(
            IValue.from(Tensor.fromBlob(ids,shape)),
            IValue.from(Tensor.fromBlob(longArrayOf(speaker.toLong()),longArrayOf(1L))),
            IValue.from(24000L),none,rate,pitch,none,none,IValue.from("cpu"),IValue.from(-1L),
            IValue.from(false),IValue.from(Tensor.fromBlob(labels,shape)),accentWord,emphasis)
        val pcm=output.toTuple()[0].toTensor().dataAsFloatArray
        android.util.Log.i("FamilyStage","silero forward samples="+pcm.size+" ms="+(android.os.SystemClock.elapsedRealtime()-beforeForward))
        return pcm
    }
    fun generate(speaker:String,piece:Utterance,voice:Delivery,onInput:((Boolean,String)->Unit)?=null):FloatArray {
        check(!piece.english)
        val id=data.getJSONObject("speakers").getInt(speaker)
        val pcm=samples(id,piece,voice,onInput)
        require(pcm.size in 1..90*24000 && pcm.all {it.isFinite()} && pcm.any {abs(it)>.0005f})
        return pcm
    }
    fun release() {
        tts?.destroy()
        accent?.destroy()
        context.release()
        tts=null
        accent=null
        stressCache.evictAll()
    }
}
