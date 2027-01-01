package com.example.neuplayer

import androidx.compose.ui.res.painterResource
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale

/** Картинка по ссылке (логотип станции, фото артиста, обложка с Deezer). Пока грузится или если не вышло — иконка. */
@Composable
fun RemoteImage(
    url: String?,
    modifier: Modifier = Modifier,
    placeholder: ImageVector = Icons.Rounded.MusicNote,
    fallback: Int? = null,
    spin: Boolean = false,
    disc: Boolean = Look.disc,
    /** Крупная обложка (экран плеера): картинка не урезается до 400 px, адрес подбирается покрупнее. */
    hq: Boolean = false
) {
    val bmp by produceState<Bitmap?>(initialValue = null, url, hq) {
        value = if (url.isNullOrBlank() || !url.startsWith("http")) null
        else if (hq) Online.imageHq(url) else Online.image(url)
    }
    val cur = bmp
    if (disc && (cur != null || fallback != null)) {
        val painter = if (cur != null) androidx.compose.ui.graphics.painter.BitmapPainter(cur.asImageBitmap())
            else androidx.compose.ui.res.painterResource(fallback!!)
        DiscCover(painter, cur ?: resBitmap(fallback!!), spin, null, modifier)
        return
    }
    Box(
        modifier.background(Brush.linearGradient(listOf(Neu.artTop, Neu.artBottom))),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (fallback != null) {
            Image(painterResource(fallback), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(placeholder, null, tint = Neu.textFaint, modifier = Modifier.fillMaxSize(0.45f))
        }
    }
}
