package com.example.neuplayer

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException

/**
 * Фото артиста (Deezer). Пока грузится, не нашлось или выключено — обложка трека fallback.
 * Размер и форму задаёт modifier (например, clip(CircleShape)).
 */
@Composable
fun ArtistThumb(name: String, fallback: Track?, modifier: Modifier = Modifier, disc: Boolean = false, tape: Shell? = null) {
    val ctx = LocalContext.current
    val on = ArtistWeb.enabled
    val photo by produceState<Bitmap?>(if (on) ArtistWeb.cached(name) else null, name, on) {
        value = if (!on) {
            null
        } else {
            try {
                ArtistWeb.photo(ctx, name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }
    val p = photo
    if (p != null && tape != null) {
        ShellCover(androidx.compose.ui.graphics.painter.BitmapPainter(p.asImageBitmap()), p, tape, null, modifier)
    } else if (p != null && disc) {
        DiscCover(androidx.compose.ui.graphics.painter.BitmapPainter(p.asImageBitmap()), p, false, null, modifier)
    } else if (p != null) {
        Image(
            bitmap = p.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        ArtImage(fallback, modifier, disc = disc, tape = tape)
    }
}

/** Короткая биография из Википедии. Тап — развернуть/свернуть, тап по подписи — открыть статью. Нет статьи — ничего не рисуется. */
@Composable
fun ArtistBioCard(name: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val on = ArtistWeb.enabled
    var open by remember(name) { mutableStateOf(false) }
    val bio by produceState<Bio?>(null, name, on) {
        value = if (!on) {
            null
        } else {
            try {
                ArtistWeb.bio(ctx, name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }
    val b = bio ?: return
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { open = !open }
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Text(
            b.text,
            color = Neu.textDim,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            maxLines = if (open) 14 else 3,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "Википедия" + (if (b.lang == "en") " (англ.)" else "") + " · CC BY-SA · открыть",
            Modifier
                .padding(top = 3.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                    try {
                        uri.openUri(b.url)
                    } catch (_: Exception) {
                    }
                },
            color = Neu.textFaint,
            fontSize = 10.sp
        )
    }
}
