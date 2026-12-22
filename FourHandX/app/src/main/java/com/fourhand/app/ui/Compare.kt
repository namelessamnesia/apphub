package com.fourhand.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.fourhand.app.analysis.unpackInk
import java.io.File

@Composable
fun ComparePhotos(first: File, last: File) {
    var show by remember(first,last) { mutableStateOf(false) }
    Spacer(Modifier.height(10.dp))
    SecondaryButton(if (show) "Скрыть наложение" else "Наложить фотографии") { show = !show }
    if (!show) return
    var amount by remember { mutableFloatStateOf(.5f) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(16.dp)).background(C.bg1)
        .pointerInput(first,last) {
            detectTransformGestures { _,pan,zoom,_ ->
                scale = (scale*zoom).coerceIn(.5f,3f)
                val d = offset+pan
                offset = Offset(d.x.coerceIn(-size.width*.8f,size.width*.8f),d.y.coerceIn(-size.height*.8f,size.height*.8f))
            }
        },contentAlignment=Alignment.Center) {
        PhotoImage(first,Modifier.fillMaxSize())
        PhotoImage(last,Modifier.fillMaxSize().graphicsLayer {
            alpha = amount; scaleX = scale; scaleY = scale
            translationX = offset.x; translationY = offset.y
        })
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Txt("Раньше",13)
        Slider(value = amount,onValueChange = { amount = it },modifier=Modifier.weight(1f),
            colors=SliderDefaults.colors(thumbColor=C.accent,activeTrackColor=C.accent))
        Txt("Позже",13)
    }
    Txt("Совместите строки пальцами. Ползунок меняет прозрачность новой работы.",13,C.muted)
    SecondaryButton("Сбросить смещение") { scale=1f; offset=Offset.Zero; amount=.5f }
}

@Composable
fun CompareInk(old: String?, current: String) {
    val a = remember(old) { unpackInk(old.orEmpty()) }
    val b = remember(current) { unpackInk(current) }
    if (b.isEmpty()) return
    val accent = C.accent; val gold = C.gold
    Box(Modifier.fillMaxWidth().padding(vertical=12.dp).clip(RoundedCornerShape(20.dp)).background(C.bg1),
        contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(195.dp)) {
            val unit = size.width / 180
            for ((paths,color) in listOf(a to gold.copy(alpha=.70f),b to accent)) for (path in paths) {
                val line = path.map { Offset(it.x*unit,it.y*unit) }
                if (line.size == 1) drawCircle(color,2*unit,line[0])
                else penStroke(line,"fine",color,unit*1.5f)
            }
        }
    }
    if (a.isNotEmpty()) Txt("Золотой • более ранняя попытка в том же режиме",13,C.muted)
}
