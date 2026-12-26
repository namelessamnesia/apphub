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
)
internal val fontNames = listOf("Literata","Lora","PT Serif","PT Sans","Playfair","Oswald","Ruslan","Bad Script")
internal val families = listOf(R.font.literata,R.font.lora,R.font.ptserif,R.font.ptsans,R.font.playfairdisplay,
    R.font.oswald,R.font.ruslandisplay,R.font.badscript).map { FontFamily(Font(it)) }

@Composable
internal fun PageBackground(t:PageTone) {
    if(t.paper>0) Image(painterResource(R.drawable.ivory), null, modifier=Modifier.fillMaxSize(),
        alpha=t.paper,contentScale=ContentScale.Crop,
        colorFilter=if(t.bg.luminance()<.3f)ColorFilter.tint(t.bg,BlendMode.Multiply) else if(t.label!="Роман")
            ColorFilter.tint(t.bg,BlendMode.Multiply) else null)
}

@Composable
internal fun ChapterHeading(t:PageTone,b:Book,index:Int,art:Boolean) {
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
internal fun EditionPicker(tone:Int,font:Int,setTone:(Int)->Unit,setFont:(Int)->Unit) {
    Text("Издание",style=MaterialTheme.typography.titleMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        tones.forEachIndexed {i,t->
            Column(Modifier.width(85.dp).clip(RoundedCornerShape(12.dp)).background(t.bg)
                .border(if(tone==i) 2.dp else 1.dp,if(tone==i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,RoundedCornerShape(12.dp))
                .clickable {setTone(i)}.padding(vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text("Аб",fontFamily=families[t.header],fontSize=27.sp,lineHeight=34.sp,color=t.accent)
                Text(t.label,fontSize=12.sp,color=t.fg)
            }
        }
    }
    Text("Шрифт",style=MaterialTheme.typography.titleMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        fontNames.forEachIndexed {i,label->
            Column(Modifier.width(78.dp).clip(RoundedCornerShape(12.dp))
                .background(if(font==i)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                .clickable {setFont(i)}.padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text("Дд",fontFamily=families[i],fontSize=24.sp,lineHeight=32.sp)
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
        fontWeight=FontWeight.Bold,color=t.accent),first,first+1)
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
