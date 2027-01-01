package com.example.neuplayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

/** Фон-материал тем «Хром» и «Обсидиан»; у остальных тем ничего не рисует. */
@Composable
fun materialBackdrop(fx: String): Modifier {
    val res = when (fx) {
        "mercury" -> R.drawable.mat_mercury
        "obsidian" -> R.drawable.mat_obsidian
        else -> return Modifier
    }
    return Modifier.paint(painterResource(res), contentScale = ContentScale.Crop)
}
