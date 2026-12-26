package app.nocturne.books

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nocturne.data.AppState
import app.nocturne.data.fmtClock
import app.nocturne.ui.components.BookCover
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object ReadingDiary {
    private fun store(c: Context)=c.getSharedPreferences("nocturne",0)
    private var date=""
    private var seconds=0
    private var lastId=0L
    fun add(c: Context, id: Long, listening: Boolean) {
        if(AppState.demoData) return
        val day=LocalDate.now().toString()
        if(day!=date) {
            flush(c)
            date=day
            seconds=store(c).getInt("reading-$day",0)
            lastId=0
        }
        if(!listening) seconds++
        if(lastId!=id || (!listening && seconds%10==0)) {
            lastId=id
            flush(c)
        }
    }
    fun flush(c:Context) {
        if(date.isNotBlank()) store(c).edit().putInt("reading-$date",seconds).putLong("book-$date",lastId).apply()
    }
    fun reset() {date="";lastId=0;seconds=0}
    fun read(d: LocalDate)=if(date==d.toString()) seconds else store(AppState.appCtx).getInt("reading-$d",0)
    fun book(d:LocalDate)=AppState.book(store(AppState.appCtx).getLong("book-$d",0))
}

@Composable
fun ReadingCalendar() {
    val now=LocalDate.now()
    var month by remember {mutableStateOf(YearMonth.from(now))}
    var pick by remember {mutableStateOf(now)}
    val first=month.atDay(1)
    val pad=first.dayOfWeek.value-1
    val m=MaterialTheme.colorScheme
    val dates=List(month.lengthOfMonth()) {month.atDay(it+1)}
    val readTotal=dates.sumOf {ReadingDiary.read(it)}
    val heard=dates.sumOf {AppState.daily[it.toString()] ?: 0}
    Surface(shape=RoundedCornerShape(22.dp),modifier=Modifier.fillMaxWidth(),color=m.surface) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar {it.uppercase()},
                    style=MaterialTheme.typography.titleLarge,color=m.primary,modifier=Modifier.weight(1f))
                IconButton({month=month.minusMonths(1);pick=month.atDay(1)}){Text("‹",style=MaterialTheme.typography.headlineMedium)}
                IconButton({month=month.plusMonths(1);pick=month.atDay(1)},enabled=month<YearMonth.from(now)) {
                    Text("›",style=MaterialTheme.typography.headlineMedium)
                }
            }
            Text("Чтение  ${readTotal/60} мин    ·    Аудио  ${heard/60} мин",style=MaterialTheme.typography.bodyMedium)
            Row {listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach {
                Box(Modifier.weight(1f),contentAlignment=Alignment.Center) { Text(it,style=MaterialTheme.typography.labelSmall,color=m.onSurfaceVariant) }
            }}
            repeat((pad+dates.size+6)/7) { row ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    repeat(7) { col ->
                        val d=dates.getOrNull(row*7+col-pad)
                        if(d==null) Spacer(Modifier.weight(1f)) else {
                            val b=ReadingDiary.book(d)
                            val used=ReadingDiary.read(d)+(AppState.daily[d.toString()]?:0)>0
                            val shape=RoundedCornerShape(9.dp)
                            val background=if(used) m.primary.copy(alpha=.22f) else m.surfaceVariant
                            Column(Modifier.weight(1f).height(53.dp).clip(shape).background(background)
                                .then(if(d==pick) Modifier.border(1.5.dp,m.primary,shape) else Modifier)
                                .clickable {pick=d}.padding(vertical=3.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(d.dayOfMonth.toString(),style=MaterialTheme.typography.labelSmall,color=if(d==now) m.primary else m.onSurface)
                                if(b!=null) BookCover(b,Modifier.width(19.dp),.69f,3.dp)
                                else if(used) Text("✦",color=m.primary)
                            }
                        }
                    }
                }
            }
            val title=ReadingDiary.book(pick)?.title
            Text("${pick.dayOfMonth}  ·  ${title ?: "Время с книгой"}",maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
            Text("Чтение  ${fmtClock(ReadingDiary.read(pick))}    Аудио  ${fmtClock(AppState.daily[pick.toString()]?:0)}",
                style=MaterialTheme.typography.labelMedium,color=m.onSurfaceVariant)
        }
    }
}
