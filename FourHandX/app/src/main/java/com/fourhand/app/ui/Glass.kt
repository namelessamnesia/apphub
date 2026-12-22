package com.fourhand.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fourhand.app.Screen

object C {
    // тема и фон меняются в настройках; чтение этих полей в Compose подписывает экран на изменения
    var palette by mutableStateOf(Palettes.all[0])
    var bgSrc by mutableStateOf("")
    var bgDim by mutableStateOf(0.55f)
    var scale by mutableStateOf(1f)

    val bg0 get() = palette.bg0
    val bg1 get() = palette.bg1
    val text get() = palette.text
    val muted get() = palette.muted
    val accent get() = palette.accent
    val gold get() = palette.gold
    val good = Color(0xFF7BD389)
    val bad = Color(0xFFFF8585)
    val glass = Color.White.copy(alpha = 0.07f)
}

@Composable
fun FourHandTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.accent, background = C.bg0, surface = C.bg1,
            onSurface = C.text, onBackground = C.text,
        ),
        content = content,
    )
}

/** Тёмный фон с мягкими цветными «орбами» или выбранной картинкой под затемнением. */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val img by rememberBg(C.bgSrc, 1400)
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(C.bg0, C.bg1)))) {
        val bmp = img
        if (bmp != null) {
            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            val d = C.bgDim
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(C.bg0.copy(alpha = d), C.bg1.copy(alpha = minOf(1f, d + 0.2f))))))
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.width * 0.75f
                fun blob(c: Color, at: Offset) = drawCircle(
                    brush = Brush.radialGradient(listOf(c, Color.Transparent), center = at, radius = r),
                    radius = r, center = at,
                )
                blob(C.palette.orb1, Offset(size.width * 0.1f, size.height * 0.05f))
                blob(C.palette.orb2, Offset(size.width * 0.95f, size.height * 0.55f))
                blob(C.palette.orb3, Offset(size.width * 0.2f, size.height * 0.95f))
            }
        }
        content()
    }
}

/** «Стеклянная» карточка: полупрозрачная заливка и светлая кромка. */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    tint: Color = C.glass,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var m = modifier
        .clip(shape)
        .background(Brush.linearGradient(listOf(tint, tint.copy(alpha = tint.alpha * 0.55f))))
        .border(
            1.dp,
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.06f))),
            shape,
        )
    if (onClick != null) m = m.clickable(onClick = onClick)
    Box(m, content = content)
}

@Composable
fun Txt(
    text: String,
    size: Int = 16,
    color: Color = C.text,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
) {
    Text(
        text, modifier, color = color, fontSize = (size * C.scale).sp, fontWeight = weight,
        textAlign = align, lineHeight = (size * C.scale * 1.35f).sp,
    )
}

@Composable
fun Section(title: String) {
    Txt(title.uppercase(), 12, C.muted, FontWeight.Medium, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
}

/** Главная кнопка: белый круг со стрелкой слева, как «Next» на референсе. */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Glass(
        modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f),
        shape = RoundedCornerShape(36.dp),
        tint = C.accent.copy(alpha = 0.55f),
        onClick = if (enabled) onClick else null,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                Txt("→", 20, Color.Black)
            }
            Txt(text, 17, weight = FontWeight.Medium, modifier = Modifier.weight(1f), align = TextAlign.Center)
            Spacer(Modifier.width(48.dp))
        }
    }
}

@Composable
fun ProgressRing(
    progress: Float,
    diameter: Dp,
    stroke: Dp = 8.dp,
    color: Color = C.accent,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val tl = Offset(s / 2, s / 2)
            val sz = Size(size.width - s, size.height - s)
            drawArc(Color.White.copy(alpha = 0.12f), 0f, 360f, false, tl, sz, style = Stroke(s))
            drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, tl, sz,
                style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Шар-«орб» со значением, как круги Stress/Anxiety/Sleep на референсе. */
@Composable
fun Orb(value: String, label: String, tint: Color, modifier: Modifier = Modifier, diameter: Dp = 100.dp) {
    Box(
        modifier.size(diameter).clip(CircleShape)
            .background(Brush.radialGradient(listOf(tint.copy(alpha = 0.95f), tint.copy(alpha = 0.40f), Color(0xFF10151C))))
            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(value, 26, weight = FontWeight.SemiBold)
            Txt(label, 11, C.text.copy(alpha = 0.85f))
        }
    }
}

/** Одна ячейка полосы статистики: число, подпись и тонкая шкала заполнения. */
@Composable
fun StatCell(value: String, label: String, fill: Float, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 18.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(value, 36, weight = FontWeight.Light)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.width(40.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxWidth(fill.coerceIn(0.08f, 1f)).height(3.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.height(8.dp))
        Txt(label, 12, C.muted, align = TextAlign.Center)
    }
}

/** Три числа в одной стеклянной полосе с тонкими разделителями. */
@Composable
fun StatStrip(a: Triple<String, String, Float>, b: Triple<String, String, Float>, c: Triple<String, String, Float>, modifier: Modifier = Modifier) {
    Glass(modifier.fillMaxWidth(), shape = RoundedCornerShape(30.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            StatCell(a.first, a.second, a.third, C.accent, Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight(0.55f).background(Color.White.copy(alpha = 0.14f)))
            StatCell(b.first, b.second, b.third, C.gold, Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight(0.55f).background(Color.White.copy(alpha = 0.14f)))
            StatCell(c.first, c.second, c.third, C.good, Modifier.weight(1f))
        }
    }
}

@Composable
fun BottomNav(current: Screen, onSelect: (Screen) -> Unit) {
    val tabs = listOf(
        Screen.HOME to "Главная", Screen.LEARN to "Уроки", Screen.PRACTICE to "Практика",
        Screen.MYHAND to "Мой почерк", Screen.SETTINGS to "Настройки",
    )
    Glass(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(30.dp), tint = Color.White.copy(alpha = 0.09f),
    ) {
        Row(Modifier.fillMaxWidth().padding(6.dp)) {
            tabs.forEach { (s, label) ->
                val sel = s == current
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                        .background(if (sel) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { onSelect(s) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (sel) C.text else C.muted, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal,
                        textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Ряд переключателей-«таблеток» для настроек. */
@Composable
fun Chips(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            Glass(
                Modifier.weight(1f), shape = RoundedCornerShape(20.dp),
                tint = if (i == selected) C.accent.copy(alpha = 0.45f) else C.glass,
                onClick = { onSelect(i) },
            ) {
                Txt(label, 13, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp),
                    align = TextAlign.Center)
            }
        }
    }
}
