package com.example.neuplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Цвета «эха» с волны-перемотки из текущей темы. Используются как фирменная линия. */
object Echo {
    val brush: Brush get() = Brush.horizontalGradient(Look.colors.stripe)
}

/**
 * Меню-шторка в теме плеера: тёмная поверхность, тонкая рамка, разделы с мелкими подписями.
 * Заменяет серый системный выпадающий список.
 */
@Composable
fun NeuSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val none = remember { MutableInteractionSource() }
        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = none, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .heightIn(max = 600.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Neu.surface)
                    .border(1.dp, Neu.line, RoundedCornerShape(24.dp))
                    .clickable(interactionSource = none, indication = null) { }
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.width(36.dp).height(3.dp).clip(CircleShape).background(Echo.brush))
                if (title != null) {
                    Text(
                        title.uppercase(),
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
                        color = Neu.textDim,
                        fontFamily = Look.display,
                        fontSize = Look.size(11f, 10f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                content()
            }
        }
    }
}

@Composable
fun SheetSection(label: String) {
    Text(
        label.uppercase(),
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 2.dp),
        color = Neu.textFaint,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp
    )
}

@Composable
fun SheetItem(icon: ImageVector, label: String, sub: String? = null, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (danger) Icon(icon, null, tint = Neu.danger, modifier = Modifier.size(20.dp)) else DuoIcon(icon, 20.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = if (danger) Neu.danger else Neu.text, fontSize = 15.sp)
            if (sub != null) Text(sub, color = Neu.textDim, fontSize = 12.sp)
        }
    }
}

@Composable
fun SheetToggle(label: String, sub: String? = null, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Neu.text, fontSize = 15.sp)
            if (sub != null) Text(sub, color = Neu.textDim, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        NeuSwitch(checked)
    }
}

/** Переключатель: бирюзовый контур, коралловая «кнопка» когда включено. */
@Composable
fun NeuSwitch(checked: Boolean) {
    Box(
        Modifier
            .width(42.dp).height(24.dp)
            .clip(CircleShape)
            .border(1.dp, if (checked) Neu.accent.copy(alpha = 0.7f) else Neu.textFaint, CircleShape)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(if (checked) Neu.accent else Neu.textFaint))
    }
}

/** Небольшая кнопка-«таблетка» с бирюзовым контуром (как овал у Play). */
@Composable
fun NeuChip(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, Neu.lineStrong, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
    ) {
        DuoIcon(icon, 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, color = Neu.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Главное действие: овал с бирюзовым контуром и коралловым текстом (как Play в плеере). */
@Composable
fun NeuPrimaryButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, Neu.accent2.copy(alpha = 0.75f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Neu.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Лайк: включён — коралловое сердце, выключен — спокойный серый контур. */
@Composable
fun HeartIcon(fav: Boolean, size: Dp) {
    if (fav) DuoIcon(Icons.Rounded.Favorite, size)
    else DuoIcon(Icons.Rounded.FavoriteBorder, size, alpha = 0.62f)
}

/** Угловые скобки за содержимым (для выбранной строки). */
fun Modifier.neuBrackets(length: Dp = 8.dp, color: Color = Neu.accent, inset: Dp = 3.dp): Modifier = this.drawBehind {
    val l = length.toPx()
    val sw = 1.2.dp.toPx()
    val i = inset.toPx()
    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
        drawLine(color, Offset(x, y), Offset(x + dx * l, y), sw)
        drawLine(color, Offset(x, y), Offset(x, y + dy * l), sw)
    }
    corner(i, i, 1f, 1f)
    corner(size.width - i, i, -1f, 1f)
    corner(i, size.height - i, 1f, -1f)
    corner(size.width - i, size.height - i, -1f, -1f)
}
