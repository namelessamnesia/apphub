package app.nocturne.books

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nocturne.playback.PlaybackManager
import app.nocturne.R
import app.nocturne.data.Book
import app.nocturne.data.AppState
import org.json.JSONArray

internal data class PageTone(val label:String,val bg:Color,val fg:Color,val accent:Color,
    val font:Int, val paper:Float = 0f, val header:Int = 4, val illustrated:Boolean=false)
internal val tones = listOf(
    PageTone("Маскарад",Ink,Cream,Lilac,0,0f,4),
    PageTone("Роман",Color(0xFFF4E8CE),Color(0xFF332516),Color(0xFF92371D),1,.86f,4),
    PageTone("Газета",Color(0xFFECEAE1),Color(0xFF222123),Color(0xFF302A27),2,.42f,6,true),
    PageTone("Нуар",Color(0xFF09090B),Color(0xFFEDE6DC),Color(0xFFFF7469),2,.065f,5,true),
    PageTone("Афиша",Color(0xFFFFF8EE),Color(0xFF301C20),Color(0xFFA8171E),3,.26f,5),
    PageTone("Хвоя",Color(0xFF082E29),Color(0xFFF5F2DC),Color(0xFFE7CD80),0,.06f,1),
    PageTone("Дневник",Color(0xFFF5E9D4),Color(0xFF273957),Color(0xFF785049),7,.52f,7),
    PageTone("Готика",Color(0xFF1B1919),Color(0xFFE7DFCB),Color(0xFFFF8762),1,.07f,6,true),
    PageTone("Пудра",Color(0xFFFBE3E4),Color(0xFF462437),Color(0xFF982C53),3,.28f,4),
    PageTone("Снег",Color(0xFFFEFEFE),Color(0xFF1E2022),Color(0xFF3C4E73),3,0f,0),
    PageTone("OLED",Color.Black,Color(0xFFDADADA),Color(0xFF9BCCBF),2,0f,1),
    PageTone("Гравюра",Color(0xFFF0EADD),Color(0xFF342C21),Color(0xFF483522),8,.38f,8,true),
    PageTone("Каслон",Color(0xFFFCF1E8),Color(0xFF241B19),Color(0xFF4B2A21),12,.12f,12),
    PageTone("Спенсер",Color(0xFFF1F1E9),Color(0xFF262320),Color(0xFFB33F2D),9,.22f,10),
    PageTone("Баскервиль",Color(0xFFFFFDFB),Color(0xFF181414),Color(0xFFAC0729),13,.035f,11),
    PageTone("Понент",Color(0xFFFFEED1),Color(0xFF302517),Color(0xFF223C70),9,.48f,9,true),
    PageTone("Турин",Color(0xFFF1F1F7),Color(0xFF183775),Color(0xFF164DAD),14,.145f,11,true),
)
internal val fontNames = listOf("Literata","Lora","PT Serif","PT Sans","Playfair","Oswald","Ruslan","Bad Script",
    "EB Garamond","Old Standard","Forum","Prata","Cormorant","Libre Bask.","Alegreya")
private fun pair(upright:Int,italic:Int)=FontFamily(Font(upright),Font(italic,style=FontStyle.Italic))
internal val families = listOf(R.font.literata,R.font.lora,R.font.ptserif,R.font.ptsans,R.font.playfairdisplay,
    R.font.oswald,R.font.ruslandisplay,R.font.badscript).map { FontFamily(Font(it)) } + listOf(
    pair(R.font.ebgaramond,R.font.ebgaramond_italic),pair(R.font.oldstandardtt,R.font.oldstandardtt_italic),
    FontFamily(Font(R.font.forum)),FontFamily(Font(R.font.prata)),
    pair(R.font.cormorantgaramond,R.font.cormorantgaramond_italic),
    pair(R.font.librebaskerville,R.font.librebaskerville_italic),pair(R.font.alegreya,R.font.alegreya_italic))

// Use a matched Cyrillic serif when a Latin font lacks Russian glyphs.
internal fun face(i:Int, sample:String) = families[if(i==13 && sample.any { it in 'Ѐ'..'ӿ' }) 9 else i]

@Composable
private fun ClassicHeading(t:PageTone,b:Book,index:Int,art:Boolean) {
    val title=b.chapters[index].title
    val number=(index+1).toString().padStart(2,'0')
    val spenser=t.label=="Спенсер"
    val white=t.label=="Баскервиль"
    val turin=t.label=="Турин"
    val fish=t.label=="Понент"
    val baroque=t.label=="Гравюра"
    val feather=t.label=="Каслон"
    Column(modifier=Modifier.fillMaxWidth().padding(horizontal=6.dp,vertical=14.dp),
        horizontalAlignment=if(feather)Alignment.Start else Alignment.CenterHorizontally) {
        if(art && (baroque||turin)) {
            Image(painterResource(if(turin)R.drawable.torino else R.drawable.ornament),null,
                Modifier.fillMaxWidth().heightIn(max=if(turin)155.dp else 96.dp)
                    .aspectRatio(if(turin)2f else 3f),contentScale=ContentScale.Fit)
            Spacer(Modifier.height(14.dp))
        }
        if(white || feather) Text(b.author.ifBlank {b.title}.uppercase(),fontFamily=families[9],
            letterSpacing=2.8.sp,fontSize=12.sp,lineHeight=18.sp,color=t.fg,textAlign=TextAlign.Center,
            modifier=Modifier.padding(bottom=14.dp))
        val displaySize=when {spenser->39;feather->34;turin->29;else->26}
        Text(if(feather)title else title.uppercase(),fontFamily=face(t.header,title),color=if(white||turin)t.accent else t.fg,
            fontSize=displaySize.sp, lineHeight=(displaySize+5).sp,letterSpacing=when {
                spenser->(-.6).sp;feather->0.sp;else->1.9.sp},
            textAlign=if(feather)TextAlign.Start else TextAlign.Center,fontWeight=if(spenser) FontWeight.Bold else FontWeight.Normal)
        if(art && fish) Image(painterResource(R.drawable.fishes),null,Modifier.size(121.dp).padding(top=13.dp))
        if(white||baroque||feather) {
            Text(if(baroque) b.author.ifBlank {b.title} else b.title, fontFamily=families[if(baroque)8 else 12],
                fontSize=21.sp,lineHeight=25.sp,fontStyle=FontStyle.Italic,textAlign=TextAlign.Center,
                color=if(white)t.accent else t.fg,modifier=Modifier.padding(top=10.dp))
        }
        if(baroque) Text("❦",fontSize=26.sp,color=t.fg,modifier=Modifier.padding(top=10.dp))
        else Text("ГЛАВА  $number",fontSize=if(spenser)20.sp else 13.sp,letterSpacing=if(turin)4.sp else 2.sp,
            fontFamily=families[t.header],color=t.accent,modifier=Modifier.padding(top=12.dp))
        if(feather) HorizontalDivider(color=t.accent,modifier=Modifier.width(50.dp).padding(top=15.dp))
    }
}

@Composable
internal fun PageBackground(t:PageTone) {
    if(t.paper>0) Image(painterResource(R.drawable.ivory), null, modifier=Modifier.fillMaxSize(),
        alpha=t.paper,contentScale=ContentScale.Crop,
        colorFilter=if(t.bg.luminance()<.3f)ColorFilter.tint(t.bg,BlendMode.Multiply) else if(t.label!="Роман")
            ColorFilter.tint(t.bg,BlendMode.Multiply) else null)
}

@Composable
internal fun ChapterHeading(t:PageTone,b:Book,index:Int,art:Boolean) {
    if(tones.indexOf(t)>=11) {ClassicHeading(t,b,index,art);return}
    val press=t.label=="Газета"
    val centre=press || t.label=="Роман" || t.label=="Готика"
    val wide=t.label=="Нуар" || t.label=="Афиша"
    Column(Modifier.fillMaxWidth().padding(start=6.dp,end=6.dp,bottom=15.dp),
        horizontalAlignment=if(centre)Alignment.CenterHorizontally else Alignment.Start) {
        if(t.label=="Маскарад" && art) MaskPair(Modifier.width(88.dp).height(58.dp))
        if(press) {
            HorizontalDivider(color=t.fg,thickness=2.dp)
            Text(b.title,fontFamily=families[6],fontSize=29.sp,lineHeight=34.sp,textAlign=TextAlign.Center,color=t.fg)
            HorizontalDivider(color=t.fg)
        }
        if(wide) Box(Modifier.padding(bottom=10.dp).height(5.dp).width(54.dp).background(t.accent))
        Text("ГЛАВА ${index+1}   /   ${b.chapters.size}",letterSpacing=1.4.sp,
            color=if(t.label=="Маскарад")Sun else t.accent,style=MaterialTheme.typography.labelSmall,
            modifier=Modifier.padding(vertical=8.dp))
        if(press) HorizontalDivider(color=t.fg,thickness=1.dp)
        if(t.label=="Роман") Text("❦",color=t.accent,fontSize=24.sp)
        val heading=b.chapters[index].title
        Text(if(wide) heading.uppercase() else heading, color=t.accent,
            fontFamily=families[t.header],fontWeight=if(wide || press) FontWeight.Bold else FontWeight.Medium,
            fontSize=if(wide)36.sp else 29.sp,lineHeight=if(wide)40.sp else 34.sp,
            fontStyle=if(t.label=="Маскарад")FontStyle.Italic else FontStyle.Normal,
            textAlign=if(centre) TextAlign.Center else TextAlign.Start,
            modifier=Modifier.padding(vertical=6.dp))
        if(t.illustrated && art) {
            val filter=if(press)ColorFilter.colorMatrix(ColorMatrix().apply {setToSaturation(0f)}) else null
            Image(painterResource(R.drawable.harbour),null,Modifier.fillMaxWidth().aspectRatio(2.85f),contentScale=ContentScale.Crop,colorFilter=filter)
            if(press) {
                Text(b.author.ifBlank {b.format},fontFamily=families[5],color=t.fg,fontSize=13.sp,modifier=Modifier.padding(vertical=4.dp))
                HorizontalDivider(color=t.fg)
            }
        }
    }
}

@Composable
private fun EditionSample(i:Int,selected:Boolean,modifier:Modifier,choose:(Int)->Unit) {
    val t=tones[i]
    val shape=RoundedCornerShape(11.dp)
    val border=if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(modifier.clip(shape).background(t.bg).border(if(selected) 2.dp else 1.dp,border,shape)
        .clickable {choose(i)}.padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        val art=when(i){11->R.drawable.ornament;15->R.drawable.fishes;16->R.drawable.torino;else->0}
        if(art!=0) Image(painterResource(art),null,Modifier.width(70.dp).height(34.dp))
        else Text("Аб",fontFamily=families[t.header],fontSize=25.sp,lineHeight=34.sp,color=t.accent)
        Text(t.label,fontSize=if(i==14)11.sp else 12.sp,color=t.fg,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
internal fun EditionPicker(tone:Int,font:Int,setTone:(Int)->Unit,setFont:(Int)->Unit) {
    Text("Классические издания",style=MaterialTheme.typography.titleMedium)
    for (row in (11..16).chunked(3)) {
        Row(Modifier.fillMaxWidth().padding(top=7.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            for(i in row) EditionSample(i,i==tone,Modifier.weight(1f),setTone)
        }
    }
    Text("Другие издания",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(top=8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical=7.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        for(i in 0..10) EditionSample(i,i==tone,Modifier.width(82.dp),setTone)
    }
    Text("Шрифт  ·  "+fontNames[font],style=MaterialTheme.typography.titleMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        fontNames.forEachIndexed {i,label->
            Column(Modifier.width(93.dp).clip(RoundedCornerShape(12.dp))
                .background(if(font==i)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                .clickable {setFont(i)}.padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(if(i==13)"Aa" else "Дд",fontFamily=families[i],fontSize=24.sp,lineHeight=32.sp)
                Text(label,style=MaterialTheme.typography.labelSmall)
            }
        }
    }
}

internal data class Annotation(val from:Int,val to:Int,val colour:Int,val bookmark:Long) {
    fun encode()=JSONArray().put(from).put(to).put(colour).put(bookmark).toString()
}
internal fun annotation(prefs: SharedPreferences,key:String):Annotation?=runCatching {
    val data=JSONArray(prefs.getString(key,null) ?: return null)
    Annotation(data.getInt(0),data.getInt(1),data.getInt(2),data.getLong(3))
}.getOrNull()?.takeIf {a -> AppState.bookmarks.any { it.id==a.bookmark } }

internal fun printText(display:String,mark:Annotation?,t:PageTone,cap:Boolean,size:Int):AnnotatedString=buildAnnotatedString {
    append(display)
    val first=display.indexOfFirst {it.isLetter()}
    if(cap && first in 0..3) addStyle(SpanStyle(fontFamily=families[t.header],fontSize=(size*1.85f).sp,
        fontWeight=FontWeight.Bold,color=if(t.label=="Турин")t.bg else t.accent,
        background=if(t.label=="Турин")t.accent else Color.Unspecified),first,first+1)
    if(mark!=null && mark.from>=0 && mark.to<=display.length && mark.to>mark.from) {
        val style=when(mark.colour) {
            0->SpanStyle(textDecoration=TextDecoration.Underline,color=t.accent)
            1->SpanStyle(background=Sun.copy(alpha=.40f))
            2->SpanStyle(background=Flame.copy(alpha=.28f))
            else->SpanStyle(background=Lilac.copy(alpha=.40f))
        }
        addStyle(style,mark.from,mark.to)
    }
}

@Composable
internal fun MarkDialog(prefs: SharedPreferences,key:String,book:Book,second:Int,text:String,done:()->Unit) {
    val old=remember { annotation(prefs,key) }
    var selection by remember { mutableStateOf(TextFieldValue(text,TextRange(old?.from?:0,old?.to?:text.length))) }
    var colour by remember { mutableIntStateOf(old?.colour?:0) }
    val m=MaterialTheme.colorScheme
    fun clear() {
        old?.let { AppState.deleteBookmark(it.bookmark) }
        prefs.edit().remove(key).apply()
    }
    AlertDialog(onDismissRequest=done,title={Text("Пометка на полях")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Удерживайте слово и двигайте границы выделения. Можно отметить весь фрагмент.",style=MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            BasicTextField(selection,{selection=it},readOnly=true,textStyle=TextStyle(fontFamily=families[1],
                fontSize=18.sp,lineHeight=27.sp,color=m.onSurface),modifier=Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp)).background(m.surface).padding(12.dp))
            Row(Modifier.fillMaxWidth().padding(top=12.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                listOf(m.surface,Sun,Flame,Lilac).forEachIndexed {i,c->
                    Box(Modifier.size(46.dp).clip(CircleShape).background(c)
                        .border(if(colour==i)3.dp else 1.dp,if(colour==i)m.primary else m.outline,CircleShape)
                        .clickable {colour=i},contentAlignment=Alignment.Center) {
                        if(i==0) Text("А",textDecoration=TextDecoration.Underline,color=m.onSurface)
                        else if(colour==i) Text("✓",color=Ink)
                    }
                }
            }
            if(prefs.getBoolean("roles",false)) {
                val chapter=book.chapterIndexAt(second)
                val c=book.chapters[chapter]
                val idx=ReadingClock.read(c.uri).part(second-book.chapterStart(chapter))
                val manual=RoleEdits.assigned(c.uri,idx)
                val auto=android.net.Uri.parse(c.uri).getQueryParameter("r")?.getOrNull(idx)
                val voice=Speech.casting(AppState.appCtx).voice(RoleEdits.effective(c.uri,idx,auto),book.voice)
                HorizontalDivider(modifier=Modifier.padding(vertical=12.dp))
                var menu by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick={menu=true}) {
                        Text("Голос фрагмента · "+Voices.get(voice).name+" ▾",style=MaterialTheme.typography.titleMedium)
                    }
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false},modifier=Modifier.heightIn(max=310.dp)) {
                        for(v in Voices.all) DropdownMenuItem(text={Text(v.name+"  ·  "+v.profile)},onClick={
                            menu=false
                            val fresh=AppState.book(book.id) ?: return@DropdownMenuItem
                            val chapters=fresh.chapters.toMutableList()
                            chapters[chapter]=c.copy(uri=RoleEdits.set(c.uri,idx,RoleEdits.direct[v.id]))
                            PlaybackManager.invalidate(book.id)
                            AppState.update(fresh.copy(chapters=chapters,positionSec=second))
                            AppState.persistAll()
                            done()
                        })
                    }
                }
                val person=RoleEdits.person(c.uri,idx)
                if(person.isNotBlank()) {
                    var actors by remember { mutableStateOf(false) }
                    val code=RoleEdits.actor(c.uri,idx) ?: '-'
                    val chosen=RoleEdits.direct.indexOf(code)
                    fun assign(code:Char) {
                        actors=false
                        val latest=AppState.book(book.id) ?: return
                        val chapters=latest.chapters.map { row ->
                            row.copy(uri=RoleEdits.setActor(row.uri,person,code))
                        }
                        PlaybackManager.invalidate(book.id)
                        AppState.update(latest.copy(chapters=chapters,positionSec=second))
                        AppState.persistAll()
                        done()
                    }
                    Box {
                        OutlinedButton(onClick={actors=true}) {
                            Text(person+" · "+(if(chosen<0)"Для всей книги" else Voices.get(chosen).name)+" ▾")
                        }
                        DropdownMenu(expanded=actors,onDismissRequest={actors=false},modifier=Modifier.heightIn(max=310.dp)) {
                            DropdownMenuItem(text={Text("По общей роли")},onClick={assign('-')})
                            for(v in Voices.all) DropdownMenuItem(text={Text(v.name+"  ·  "+v.profile)},
                                onClick={assign(RoleEdits.direct[v.id])})
                        }
                    }
                    Text("Только реплики с этим именем. Ручные правки отдельных фрагментов сохранятся.",
                        style=MaterialTheme.typography.bodySmall)
                }
                Text("«Авто» вернёт автоматический выбор для фрагмента.",
                    style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(vertical=4.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    for((keyCode,label) in listOf('-' to "Авто",'n' to "Автор",'f' to "Она",'m' to "Он")) {
                        Text(label,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center,
                            color=if(manual==keyCode)m.onPrimary else m.onSurface,
                            modifier=Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if(manual==keyCode)m.primary else m.surface)
                                .clickable {
                                    val fresh=AppState.book(book.id) ?: return@clickable
                                    val chapters=fresh.chapters.toMutableList()
                                    chapters[chapter]=c.copy(uri=RoleEdits.set(c.uri,idx,keyCode))
                                    PlaybackManager.invalidate(book.id)
                                    AppState.update(fresh.copy(chapters=chapters,positionSec=second))
                                    AppState.persistAll()
                                    done()
                                }.padding(vertical=13.dp))
                    }
                }
            }
            if(old!=null) TextButton(onClick={clear();done()}){Text("Убрать выделение")}
        }
    },confirmButton={Button(onClick={
        val s=selection.selection
        val from=if(s.collapsed)0 else s.min
        val to=if(s.collapsed) text.length else s.max
        clear()
        AppState.addBookmark(book.copy(positionSec=second),if(colour==0)"Подчёркивание" else "Выделение",text.substring(from,to))
        val mark=Annotation(from,to,colour,AppState.bookmarks.first().id)
        prefs.edit().putString(key,mark.encode()).apply()
        done()
    }) {Text("Сохранить")}},dismissButton={TextButton(onClick=done){Text("Отмена")}})
}
