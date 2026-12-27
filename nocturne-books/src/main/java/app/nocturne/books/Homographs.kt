package app.nocturne.books

import android.content.Context
import org.pytorch.IValue
import org.pytorch.LiteModuleLoader
import org.pytorch.Module
import org.pytorch.Tensor

/** One WordPiece sequence per candidate, disambiguated against the whole phrase.
 * Tokens outside the marked word are context, never text to be spoken. */
internal class WordContext(
    private val pieces:Map<String,Int>,
    private val choices:Map<String,Pair<String,String>>
) {
    private val tokens=Regex("""[а-яё+]+|[^\s]""")
    private fun encode(word:String):List<Int> {
        pieces[word]?.let { return listOf(it) }
        val ids=ArrayList<Int>()
        var from=0
        while(from<word.length) {
            var end=word.length
            while(end>from) {
                val piece=word.substring(from,end)
                val id=pieces[if(from==0) piece else "##$piece"]
                if(id!=null) { ids.add(id); break }
                end--
            }
            if(end==from) return listOf(1)
            from=end
        }
        return ids
    }
    data class Input(val ids:LongArray,val start:Long,val end:Long)
    fun apply(text:String,locked:Set<String>,predict:(List<Input>)->FloatArray):String {
        val words=tokens.findAll(text).toList()
        val valid=words.indices.filter { i ->
            val w=words[i].value
            w !in locked && w in choices && '+' !in w && 'ё' !in w
        }
        if(valid.isEmpty())return text
        val lower=words.map { encode(it.value.replace("+","")) }
        val decisions=HashMap<Int,String>()
        // The mobile model accepts a dense, equally sized batch. Re-capitalize the
        // first unmarked token as in the training frontend. No padding tokens.
        val rows=valid.map { at ->
            val ids=ArrayList<Long>(words.size+8)
            ids.add(2L)
            var start=0L
            var end=0L
            for(i in words.indices) {
                if(i==at) { start=ids.size.toLong(); ids.add(83828L) }
                val pieces=if(i==0 && at!=0 && words[0].value.first().isLetter())
                    encode(words[0].value.replace("+","").replaceFirstChar { it.uppercase() })
                else lower[i]
                for(id in pieces)ids.add(id.toLong())
                if(i==at) { end=ids.size.toLong(); ids.add(83829L) }
            }
            ids.add(3L)
            at to Input(ids.toLongArray(),start,end)
        }
        for(group in rows.groupBy { it.second.ids.size }.values) {
            for(batch in group.chunked(6)) {
                val scores=predict(batch.map { it.second })
                check(scores.size==batch.size)
                for((i,pair) in batch.withIndex()) {
                    val w=words[pair.first]
                    val alternatives=choices.getValue(w.value)
                    if(scores[i].isFinite() && kotlin.math.abs(scores[i])>=.35f) {
                        decisions[w.range.first]=if(scores[i]>0) alternatives.second else alternatives.first
                    }
                }
            }
        }
        return tokens.replace(text) { decisions[it.range.first] ?: it.value }
    }
}

internal class Homographs(private val ctx:Context) {
    private val choices=HashMap<String,Pair<String,String>>()
    private var model:Module?=null
    private var disabled=false
    private val word=Regex("[а-яё+]+")
    init {
        ctx.assets.open("silero/alternatives.tsv").bufferedReader().useLines { rows ->
            rows.forEach { line ->
                val cols=line.split('\t')
                choices[cols[0]]=cols[1] to cols[2]
            }
        }
    }
    private val processor by lazy {
        val pieces=HashMap<String,Int>(113000)
        ctx.assets.open("silero/pieces.tsv").bufferedReader().useLines { rows ->
            rows.forEach { line ->
                val k=line.indexOf('\t')
                pieces[line.substring(k+1)]=line.substring(0,k).toInt()
            }
        }
        WordContext(pieces,choices)
    }
    fun mark(text:String,locked:Set<String>):String {
        if(disabled || word.findAll(text).none { it.value in choices && it.value !in locked })return text
        try {
            return processor.apply(text,locked) { rows ->
                val net=model ?: LiteModuleLoader.loadModuleFromAsset(ctx.assets,"silero/homographs.ptl").also { model=it }
                val width=rows.first().ids.size
                val n=rows.size.toLong()
                fun arg(values:LongArray,vararg shape:Long)=IValue.from(Tensor.fromBlob(values,shape))
                val tokens=LongArray(rows.size*width)
                rows.forEachIndexed { i,row -> row.ids.copyInto(tokens,i*width) }
                net.forward(arg(tokens,n,width.toLong()),arg(LongArray(rows.size){rows[it].start},n),
                    arg(LongArray(rows.size){rows[it].end},n)).toTensor().dataAsFloatArray
            }
        } catch (e:RuntimeException) {
            // A missing mobile operator must not stop a book mid-chapter.
            android.util.Log.w("Nocturne","Context model unavailable: "+e.javaClass.simpleName)
            disabled=true
            release()
            return text
        }
    }
    fun release(){ model?.destroy(); model=null }
}
