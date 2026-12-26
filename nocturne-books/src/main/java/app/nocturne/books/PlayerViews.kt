package app.nocturne.books

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nocturne.data.*
import app.nocturne.ui.components.BookCover

@Composable
fun PlayerModes(book: Book, read: () -> Unit) {
    val m=MaterialTheme.colorScheme
    Row(Modifier.horizontalScroll(rememberScrollState()).clip(CircleShape)
        .background(m.surfaceVariant.copy(alpha=.90f)).padding(4.dp),
        horizontalArrangement=Arrangement.spacedBy(3.dp)) {
        val labels=if(book.isText) listOf("Диск","Обложка","Компакт","Текст") else listOf("Диск","Обложка","Компакт")
        labels.forEachIndexed {i, label->
            val on=book.layout==i
            Text(label,style=MaterialTheme.typography.labelMedium,color=if(on)m.onPrimary else m.onSurface,
                modifier=Modifier.clip(CircleShape).then(if(on) Modifier.background(m.primary) else Modifier)
                    .clickable {
                        if(i==3) read() else {
                            AppState.update(book.copy(layout=i))
                            AppState.persistAll()
                        }
                    }.padding(horizontal=11.dp,vertical=11.dp))
        }
    }
}

@Composable
fun PlayerCover(book:Book) {
    val m=MaterialTheme.colorScheme
    when(book.layout) {
        1 -> BookCover(book,Modifier.widthIn(max=320.dp).fillMaxWidth(if(book.isText).52f else .72f),
            if(book.isText).72f else 1f,20.dp)
        2 -> {
            Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
                BookCover(book,Modifier.size(68.dp),radius=11.dp)
                Spacer(Modifier.width(18.dp))
                Column {
                    Text(fmtClock(book.positionSec),fontSize=31.sp,fontWeight=FontWeight.Light)
                    Text("${book.percent}%   ·   ${book.chapters.size} гл.",color=m.primary,style=MaterialTheme.typography.labelLarge)
                }
            }
        }
        else -> {
            val accent=if(theatre) Flame else m.primary
            Box(Modifier.widthIn(max=245.dp).fillMaxWidth(.68f).aspectRatio(1f),contentAlignment=Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val r=size.minDimension*.5f
                    for(i in 0..119) rotate(i*3f) {
                        val l=if(i%5==0) .093f else .052f
                        drawLine(if (i<book.progress*120) accent else m.onSurface.copy(alpha=.26f),
                            Offset(r,r*l), Offset(r,r*.125f), 1.5.dp.toPx(), StrokeCap.Round)
                    }
                    drawCircle(accent.copy(alpha=.22f),r*.84f)
                }
                BookCover(book,Modifier.fillMaxWidth(.82f),radius=500.dp)
            }
            Text(fmtClock(book.positionSec),fontWeight=FontWeight.Light,fontSize=31.sp,letterSpacing=1.sp)
        }
    }
}
