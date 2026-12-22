package com.fourhand.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.Icon
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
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
    val good get() = if (palette.light) Color(0xFF176743) else Color(0xFF8AE49F)
    val bad get() = if (palette.light) Color(0xFFAE342F) else Color(0xFFFF9999)
    val glass get() = if (palette.light) Color.White.copy(alpha = .87f) else Color.White.copy(alpha = .065f)
    val onAccent get() = if (accent.luminance() > .18f) Color(0xFF091412) else Color.White
}

@Composable
fun FourHandTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (C.palette.light) lightColorScheme(
            primary = C.accent, background = C.bg0, surface = C.bg1,
            onSurface = C.text, onBackground = C.text,
        ) else darkColorScheme(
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
            val d = if (C.palette.light) maxOf(.80f, C.bgDim) else maxOf(.61f, C.bgDim)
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
    shape: Shape = RoundedCornerShape(22.dp),
    tint: Color = C.glass,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var m = modifier
        .clip(shape)
        .background(if (tint == C.glass) tint else tint.copy(alpha = tint.alpha.coerceAtMost(.15f)))
        .border(1.dp, C.text.copy(alpha = .095f), shape)
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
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

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(18.dp))
        .background(if (enabled) C.accent else C.text.copy(alpha = .08f))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        val fg = if (enabled) C.onAccent else C.muted
        Txt(text, 16, fg, FontWeight.SemiBold, Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(24.dp), tint = fg)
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
            drawArc(C.text.copy(alpha = 0.12f), 0f, 360f, false, tl, sz, style = Stroke(s))
            drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, tl, sz,
                style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Одна ячейка полосы статистики: число, подпись и тонкая шкала заполнения. */
@Composable
fun StatCell(value: String, label: String, fill: Float, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 18.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(value, 24, weight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.width(40.dp).height(3.dp).clip(CircleShape).background(C.text.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxWidth(fill.coerceIn(0f, 1f)).height(3.dp).clip(CircleShape).background(color))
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
            Box(Modifier.width(1.dp).fillMaxHeight(0.55f).background(C.text.copy(alpha = 0.14f)))
            StatCell(b.first, b.second, b.third, C.gold, Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight(0.55f).background(C.text.copy(alpha = 0.14f)))
            StatCell(c.first, c.second, c.third, C.good, Modifier.weight(1f))
        }
    }
}

@Composable
fun BottomNav(current: Screen, onSelect: (Screen) -> Unit) {
    val tabs = listOf(
        Triple(Screen.HOME, "Сегодня", Icons.Outlined.Home),
        Triple(Screen.LEARN, "Уроки", Icons.AutoMirrored.Outlined.List),
        Triple(Screen.PRACTICE, "Письмо", Icons.Outlined.Edit),
        Triple(Screen.MYHAND, "Журнал", Icons.Outlined.DateRange),
        Triple(Screen.SETTINGS, "Ещё", Icons.Outlined.Settings),
    )
    Row(Modifier.fillMaxWidth().background(C.bg0).navigationBarsPadding().padding(vertical = 6.dp)) {
        tabs.forEach { (s, label, icon) ->
            val sel = s == current
            Column(Modifier.weight(1f).selectable(sel, role = Role.Tab) { onSelect(s) }
                .padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.background(if (sel) C.accent.copy(alpha = .14f) else Color.Transparent, CircleShape)
                    .padding(horizontal = 15.dp, vertical = 5.dp)) {
                    Icon(icon, null, Modifier.size(22.dp), tint = if (sel) C.accent else C.muted)
                }
                Text(label, color = if (sel) C.accent else C.muted, fontSize = 11.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Ряд переключателей-«таблеток» для настроек. */
@Composable
fun Chips(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(C.text.copy(alpha = .055f), RoundedCornerShape(17.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { i, label ->
            val active = i == selected
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp))
                .background(if (active) C.accent else Color.Transparent)
                .selectable(active, role = Role.RadioButton) { onSelect(i) }
                .padding(vertical = 9.dp, horizontal = 2.dp), contentAlignment = Alignment.Center) {
                Txt(label, 13, if (active) C.onAccent else C.text, FontWeight.Medium, align = TextAlign.Center)
            }
        }
    }
}
