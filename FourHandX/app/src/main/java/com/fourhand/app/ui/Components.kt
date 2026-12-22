package com.fourhand.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Шапка экрана со стрелкой «назад». */
@Composable
fun BackHeader(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Glass(Modifier.size(48.dp), shape = CircleShape, onClick = onBack) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Txt("←", 20) }
        }
        Spacer(Modifier.width(12.dp))
        Txt(title, 20, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun Tag(text: String, color: Color = C.accent) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.10f)).padding(horizontal = 8.dp, vertical = 3.dp),
    ) { Txt(text, 12, color) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Glass(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        onClick = if (enabled) onClick else null,
    ) {
        Box(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Txt(text, 15, if (enabled) C.text else C.muted, FontWeight.Medium)
        }
    }
}

/** Строка настройки с переключателем. */
@Composable
fun ToggleRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked,role=Role.Switch,onValueChange=onChange).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(title, 15)
            if (sub != null) Txt(sub, 12, C.muted)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked, null,
            colors = SwitchDefaults.colors(checkedTrackColor = C.accent, checkedThumbColor = C.onAccent),
        )
    }
}

/** Строка настройки с выбором из нескольких вариантов. */
@Composable
fun ChoiceRow(title: String, sub: String? = null, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Txt(title, 15)
        if (sub != null) Txt(sub, 12, C.muted)
        Spacer(Modifier.height(8.dp))
        Chips(options, selected, onSelect)
    }
}

/** Полоса метрики: значение 0–100 или честное «не определено» с причиной. */
@Composable
fun MetricBar(label: String, score: Int?, note: String?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(label, 14, modifier = Modifier.weight(1f))
            Txt(if (score == null) "нет оценки" else "$score", 14, if (score == null) C.muted else scoreColor(score), FontWeight.Medium)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.text.copy(alpha = 0.1f))) {
            if (score != null) Box(Modifier.fillMaxWidth(score.coerceIn(0, 100) / 100f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(scoreColor(score)))
        }
        if (!note.isNullOrBlank()) Txt(note, 12, C.muted, modifier = Modifier.padding(top = 3.dp))
    }
}

fun scoreColor(s: Int): Color = when {
    s >= 75 -> C.good
    s >= 45 -> C.gold
    else -> C.bad
}

@Composable
fun Confirm(title: String, text: String, ok: String = "Да", cancel: String = "Отмена", onOk: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onOk) { Text(ok) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(cancel) } },
    )
}

/** Список строк-пунктов с точкой. */
@Composable
fun Bullets(items: List<String>, size: Int = 14, color: Color = C.text) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (s in items) Row {
            Txt("•", size, C.accent, modifier = Modifier.padding(end = 8.dp))
            Txt(s, size, color, modifier = Modifier.weight(1f))
        }
    }
}

/** Кликабельная строка-карточка: заголовок, подпись, статус справа. */
@Composable
fun ListCard(title: String, sub: String? = null, right: String? = null, rightColor: Color = C.muted, onClick: () -> Unit) {
    Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(22.dp), onClick = onClick) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(title, 16, weight = FontWeight.Medium)
                if (sub != null) Txt(sub, 13, C.muted)
            }
            if (right != null) Txt(right, 14, rightColor, FontWeight.Medium)
        }
    }
}
