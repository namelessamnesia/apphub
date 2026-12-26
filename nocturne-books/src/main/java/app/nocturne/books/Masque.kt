package app.nocturne.books

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nocturne.data.*
import app.nocturne.playback.PlaybackManager
import app.nocturne.ui.components.BookCover
import app.nocturne.ui.theme.NTypography

val Ink = Color(0xFF100E14)
val Lilac = Color(0xFFC6AAF9)
val Flame = Color(0xFFFF6140)
val Sun = Color(0xFFFFD36B)
val Cream = Color(0xFFFFF3DD)
val Masque = darkColorScheme(
    background = Ink, surface = Color(0xFF201C26), surfaceVariant = Color(0xFF302936),
    surfaceContainer = Color(0xFF26212C), surfaceContainerLow = Color(0xFF1C1821),
    surfaceContainerHigh = Color(0xFF2C2533), surfaceContainerHighest = Color(0xFF3A3042),
    onBackground = Cream, onSurface = Cream, onSurfaceVariant = Color(0xFFC8BFCD),
    primary = Lilac, onPrimary = Ink, primaryContainer = Color(0xFF483656), onPrimaryContainer = Cream,
    secondary = Sun, onSecondary = Ink, secondaryContainer = Color(0xFF463823), onSecondaryContainer = Sun,
    tertiary = Flame, onTertiary = Ink, outline = Color(0xFF847686), outlineVariant = Color(0xFF463B4B),
)
val Paper = lightColorScheme(
    background = Color(0xFFF6EFDB), surface = Color(0xFFFFFAEF),
    surfaceVariant = Color(0xFFECE1C8), surfaceContainerHigh = Color(0xFFF7EFD9),
    primary = Color(0xFF92391F), onPrimary = Color.White,
    secondary = Color(0xFF674285), onSurface = Color(0xFF302317),
    onBackground = Color(0xFF302317), onSurfaceVariant = Color(0xFF66523E),
)
val TheatreType = NTypography.copy(
    displaySmall = NTypography.displaySmall.copy(fontStyle = FontStyle.Italic, fontSize = 36.sp, letterSpacing = (-1).sp),
    headlineMedium = NTypography.headlineMedium.copy(fontStyle = FontStyle.Italic, fontSize = 29.sp, letterSpacing = (-0.6).sp),
    titleLarge = NTypography.titleLarge.copy(fontStyle = FontStyle.Italic, fontSize = 23.sp),
    headlineSmall = NTypography.headlineSmall.copy(fontStyle = FontStyle.Italic),
)
val theatre: Boolean get() = AppState.themeMode == ThemeMode.Masque

// Each mark has its own cut-paper silhouette and an ink stroke on a 24-unit grid.
private data class Print(val fill: String, val stroke: String = "", val colour: Color = Lilac)
private val marks = mapOf(
    "Home" to Print("M1 11L13 1 23 10 20 11 21 21 14 22 14 15 10 15 9 22 3 21 4 11Z","M8 9Q10 12 12 9M14 9L17 8",Flame),
    "LocalLibrary" to Print("M1 5Q7 3 12 8Q17 3 23 4L22 20Q16 18 12 22Q8 19 2 20Z","M12 8L12 20M5 10L9 12M15 12L20 9",Sun),
    "CollectionsBookmark" to Print("M2 5L8 4 10 21 4 22ZM10 3L16 2 16 21 11 21ZM17 8L21 7 24 20 19 21Z","M5 8L7 8M12 15L15 15M12 18L15 18"),
    "BarChart" to Print("M2 13L7 11 8 21 2 22ZM9 7L14 6 15 21 9 21ZM16 3L22 1 21 20 16 21Z","M4 17L6 16M11 11L13 10M18 6L20 5",Flame),
    "Settings" to Print("M10 1L15 1 16 5 20 4 23 9 20 12 23 16 19 20 15 19 13 23 8 22 8 18 3 19 1 14 4 11 1 7 6 4 9 6Z","M6 12Q12 5 18 12Q13 19 6 12ZM12 11L12 13",Sun),
    "Add" to Print("M10 2L15 1 14 10 23 9 22 14 14 14 14 22 9 23 10 14 1 15 2 10 10 10Z","",Flame),
    "BookmarkBorder" to Print("M4 2L20 1 19 23 12 17 5 22Z","M7 6L16 5M8 9Q12 13 16 9",Sun),
    "Bookmarks" to Print("M6 4L7 1 22 2 21 19 17 16 17 5ZM2 5L16 6 15 23 9 18 3 22Z","M6 10L13 9M6 13L10 12"),
    "Bedtime" to Print("M16 1C-5 3 0 27 16 22L23 16Q7 19 16 1ZM19 3L20 7 23 8 20 9 18 13 17 9 14 8 17 7Z","M6 11Q8 14 10 11M9 17L12 16",Sun),
    "SmartDisplay" to Print("M1 4L22 3 23 19 2 21Z","M9 8L16 12 9 16Z",Flame),
    "DeleteOutline" to Print("M2 4L8 4 9 2 15 1 16 4 22 4 22 7 2 8ZM5 9L20 8 18 22 7 23Z","M10 12L11 19M15 12L14 19",Lilac),
    "PlayArrow" to Print("M4 1L23 12 5 23Z","M8 7L15 11",Flame),
    "Pause" to Print("M4 3L10 2 9 22 3 21ZM14 2L21 3 20 22 14 21Z","",Flame),
    "SkipPrevious" to Print("M2 4H6V21H2ZM21 2L7 12 21 22Z","",Sun),
    "SkipNext" to Print("M19 4H23V21H19ZM3 2L17 12 3 22Z","",Sun),
    "Search" to Print("M2 9Q3 0 12 2C23 3 18 15 16 15L23 20 20 23 13 17Q1 20 2 9Z","M6 10Q9 5 15 9Q10 14 6 10ZM10 9L10 10",Sun),
    "Speed" to Print("M2 19C-3 -1 27 -2 22 19Z","M7 15L9 12M12 16L18 7M6 10L5 9M11 8L11 6",Flame),
    "Delete" to Print("M3 5L9 4 10 1 15 2 16 4 22 4 21 7 3 8ZM5 9L20 8 18 22 7 22Z","M9 12L10 19M15 11L14 19",Flame),
    "Edit" to Print("M1 23L4 15 17 1 23 6 9 20Z","M6 15L10 18M14 5L19 10M9 14L16 7",Sun),
    "ArrowBack" to Print("M1 12L12 2 15 5 8 10 23 9 22 14 8 14 15 20 11 22Z","",Lilac),
    "KeyboardArrowUp" to Print("M1 15L12 5 23 15 20 19 12 12 4 19Z"),
    "KeyboardArrowDown" to Print("M1 9L4 5 12 12 20 5 23 9 12 19Z"),
    "Star" to Print("M12 1L15 8 23 8 17 14 19 23 12 18 4 22 6 14 0 9 9 8Z","M9 12Q12 15 15 11",Sun),
    "StarBorder" to Print("M12 1L15 8 23 8 17 14 19 23 12 18 4 22 6 14 0 9 9 8Z","M12 7L14 11 18 10 15 14 16 17 12 15 8 17 9 13 6 11 11 10Z"),
    "MoreVert" to Print("M12 1L15 5 12 8 8 5ZM12 9L16 12 12 15 9 12ZM12 16L15 20 11 23 8 19Z","",Sun),
    "Headphones" to Print("M2 12C0 -1 24 -3 22 12L23 19 16 22 15 11 19 10C18 2 5 3 5 11L9 11 8 22 1 19Z","M4 14L5 18M19 13L19 17",Lilac),
    "Movie" to Print("M2 5L21 1 22 6 4 9 22 9 22 21 2 22Z","M6 5L9 7M12 4L15 6M10 12L15 15 10 18Z",Flame),
    "FilterList" to Print("M1 4L23 3 15 13 14 20 10 22 9 13Z","M7 7L18 6",Flame),
    "Sort" to Print("M1 4L22 3 23 7 2 8ZM3 11L18 10 17 14 3 15ZM3 18L12 17 11 21 3 22Z","",Sun),
    "GridView" to Print("M2 3L10 2 11 10 2 11ZM13 2L22 3 21 10 13 11ZM2 13L11 13 10 21 3 22ZM13 14L22 13 21 22 13 21Z"),
    "Checklist" to Print("M1 5L3 3 5 6 9 1 11 3 5 10ZM12 6L23 5 22 9 12 9ZM1 16L3 14 5 17 9 12 11 14 5 21ZM12 17L22 16 22 20 12 20Z","",Flame),
    "DragHandle" to Print("M2 7L22 6 21 10 3 11ZM3 14L22 13 21 17 3 18Z"),
    "FormatListBulleted" to Print("M1 4L5 3 6 7 1 8ZM8 4L23 3 22 7 9 7ZM1 11L6 10 5 14 2 15ZM8 11L23 10 22 14 9 14ZM1 18L5 17 6 21 1 22ZM8 18L23 17 22 21 9 21Z","",Sun),
    "Replay" to Print("M2 5L6 7C14 -6 31 10 20 20L17 17C24 9 14 1 9 9L12 11 2 13Z","",Lilac),
    "Refresh" to Print("M22 5L18 7C10 -6 -7 10 4 20L7 17C0 9 10 1 15 9L12 11 22 13Z","",Lilac),
    "Close" to Print("M2 6L5 2 12 9 19 2 22 5 15 12 22 19 19 22 12 15 4 22 2 18 9 12Z","",Flame),
)

@Composable
fun InkIcon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier,
            tint: Color = LocalContentColor.current) {
    val key = imageVector.name.substringAfterLast('.')
    val mark = marks[if (key == "ViewList") "FormatListBulleted" else key]
    if (!theatre || mark == null) {
        Icon(imageVector, contentDescription, modifier, tint)
        return
    }
    val outer = remember(mark) { PathParser().parsePathString(mark.fill).toPath() }
    val line = remember(mark) { mark.stroke.takeIf { it.isNotBlank() }?.let { PathParser().parsePathString(it).toPath() } }
    val dark = tint == Ink || tint == MaterialTheme.colorScheme.onPrimary || tint == Color.Black
    val colour = if (dark) Ink else mark.colour
    Canvas(modifier.semantics { if (contentDescription != null) this.contentDescription = contentDescription }.size(24.dp)) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            drawPath(outer, colour)
            line?.let { drawPath(it, if (dark) Lilac else Ink, style = Stroke(1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    }
}

@Composable
fun MaskPair(modifier: Modifier, index: Int = 0) {
    val face = remember { PathParser().parsePathString("M2 22L12 3 23 9 34 2 45 8 54 5 51 61 28 73 6 54Z").toPath() }
    val sketch = remember { PathParser().parsePathString("M9 26Q17 18 24 24M30 23L42 17M30 26L24 43 31 42M19 54Q26 49 35 53M13 29Q18 26 22 28").toPath() }
    val calm = remember { PathParser().parsePathString("M11 26Q18 32 24 25M31 23Q38 28 44 19M27 24L21 41 28 41M20 51Q29 57 36 47M11 19L19 17").toPath() }
    val paints = listOf(Flame, Lilac, Sun, Color(0xFF8BCEBF))
    Canvas(modifier) {
        val s = minOf(size.width / 112, size.height / 82)
        translate((size.width - 112*s)/2, (size.height - 82*s)/2) {
            scale(s, s, Offset.Zero) {
                fun mask(x: Float, y: Float, angle: Float, n: Int, features: Path) {
                    translate(x,y) {
                        rotate(angle, Offset(28f,36f)) {
                            drawPath(face, Brush.verticalGradient(listOf(paints[Math.floorMod(n,4)], paints[Math.floorMod(n,4)], Ink),0f,79f))
                            drawPath(features, Ink, style = Stroke(2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
                mask(4f,6f,-10f,index,sketch)
                mask(52f,0f,8f,index+1,calm)
            }
        }
    }
}

@Composable
fun TheatreCover(book: Book, width: Float) {
    val index = Math.floorMod(book.title.hashCode(), 4)
    val base = listOf(Color(0xFF211A29),Color(0xFF192229), Color(0xFF2C1719), Color(0xFF241F14))[index]
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(base,Ink)))
        .border(1.dp, Cream.copy(alpha=.15f), RoundedCornerShape(9.dp))) {
        MaskPair(Modifier.fillMaxWidth().fillMaxHeight(.54f).padding(top = (width*.04f).dp), index)
        Column(Modifier.align(Alignment.BottomStart).padding((width * .08f).dp)) {
            Text(book.title, color = Lilac, fontFamily = FontFamily.Serif, fontStyle=FontStyle.Italic,
                fontSize=(width*.135f).sp, lineHeight=(width*.14f).sp, maxLines=2, overflow=TextOverflow.Ellipsis)
            if (width > 88f) Text(book.author.ifBlank { book.format }, color=Cream, fontSize=(width*.067f).sp,
                lineHeight=(width*.10f).sp, maxLines=1, overflow=TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ContinueBook(book: Book, read: () -> Unit, player: () -> Unit) {
    val m = MaterialTheme.colorScheme
    val index = book.chapterIndexAt(book.positionSec)
    val active = AppState.playing || AppState.speechBusy
    Column(Modifier.fillMaxWidth().padding(horizontal=18.dp).clip(RoundedCornerShape(26.dp))
        .background(if (theatre) Sun else m.surfaceVariant).padding(17.dp)) {
        val ink = if (theatre) Ink else m.onSurface
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end=15.dp)) {
                Text(if (book.positionSec>0) "ПРОДОЛЖИТЬ" else "НА ПОЛКЕ", style=MaterialTheme.typography.labelSmall,
                    letterSpacing=1.2.sp, color=ink)
                Spacer(Modifier.height(7.dp))
                Text(book.title, style=MaterialTheme.typography.headlineMedium, maxLines=3,
                    overflow=TextOverflow.Ellipsis, color=ink)
                if (book.author.isNotBlank()) Text(book.author, color=ink.copy(alpha=.78f), maxLines=2,
                    style=MaterialTheme.typography.bodyMedium, overflow=TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
                Text("${book.percent}%   ·   Глава ${index+1} из ${book.chapters.size}", style=MaterialTheme.typography.labelMedium,color=ink)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress={book.progress}, modifier=Modifier.fillMaxWidth().height(5.dp)
                    .clip(CircleShape), color=ink, trackColor=ink.copy(alpha=.17f))
            }
            BookCover(book,Modifier.width(104.dp).rotate(4f).clickable(onClick=player),.72f,9.dp)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Button(onClick=read,modifier=Modifier.weight(1f).heightIn(min=48.dp),
                colors=ButtonDefaults.buttonColors(containerColor=if(theatre) Ink else m.primary,
                    contentColor=if(theatre) Cream else m.onPrimary),contentPadding=PaddingValues(6.dp)) {
                Text("Читать",maxLines=1)
            }
            Button(onClick={PlaybackManager.toggle()},modifier=Modifier.weight(1.1f).heightIn(min=48.dp),
                colors=ButtonDefaults.buttonColors(containerColor=if(theatre) Lilac else m.surface, contentColor=ink),
                contentPadding=PaddingValues(6.dp)) {
                InkIcon(if(active) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,null,Modifier.size(20.dp),ink)
                Spacer(Modifier.width(6.dp))
                Text(if(active) "Пауза" else "Слушать",maxLines=1)
            }
        }
    }
}
