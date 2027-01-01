package com.example.neuplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Окно «Скачать по ссылке»: вставь ссылку (или поделись ею из YouTube / SoundCloud) — трек скачается в Music/NeuPlayer. */
@Composable
fun LinkDownloadDialog(c: PlayerController, initial: String, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) {
        if (initial.isNotBlank() && !c.dlBusy) c.startLinkDownload(initial)
    }
    NeuDialog(onDismiss) {
        Text("Скачать по ссылке", color = Neu.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text("YouTube, SoundCloud: трек или плейлист. Скачивай то, что тебе можно.", color = Neu.textDim, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().height(48.dp).neuInset(24.dp).padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (text.isEmpty()) Text("Ссылка", color = Neu.textFaint, fontSize = 14.sp)
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                enabled = !c.dlBusy,
                textStyle = TextStyle(color = Neu.text, fontSize = 14.sp, fontFamily = Look.body),
                cursorBrush = SolidColor(Neu.text),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Вставить из буфера",
            color = Neu.accent,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = !c.dlBusy) { clipboard.getText()?.text?.let { text = it } }
                .padding(horizontal = 6.dp, vertical = 6.dp)
        )
        if (c.dlStatus.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(c.dlStatus, color = Neu.text, fontSize = 13.sp)
        }
        if (c.dlBusy) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Neu.surface)) {
                Box(Modifier.fillMaxWidth(c.dlProgress.coerceIn(0f, 1f)).fillMaxHeight().background(Echo.brush))
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (c.dlBusy) "Отменить" else "Закрыть",
                color = Neu.textDim, fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { if (c.dlBusy) c.cancelLinkDownload() else onDismiss() }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
            if (!c.dlBusy) {
                Spacer(Modifier.width(10.dp))
                NeuPrimaryButton("Скачать") { if (text.isNotBlank()) c.startLinkDownload(text) }
            }
        }
    }
}
