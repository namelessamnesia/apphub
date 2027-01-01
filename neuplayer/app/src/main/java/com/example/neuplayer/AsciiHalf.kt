package com.example.neuplayer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp

// Тема «ASCII 2»: каждая кнопка плеера наполовину обычная (левая половина), наполовину из символов (правая).

fun isAsciiHalf() = Look.colors.fx == "asciibird" || Look.colors.fx == ASCII_MOUNT

private val ASCII_ICONS: Map<String, List<String>> = mapOf(
    "PlayArrow" to listOf("@@    ", "@@@@  ", "@@@@@@", "@@@@  ", "@@    "),
    "Pause" to listOf("@@  @@", "@@  @@", "@@  @@", "@@  @@", "@@  @@"),
    "SkipPrevious" to listOf("@   @@", "@ @@@@", "@@@@@@", "@ @@@@", "@   @@"),
    "SkipNext" to listOf("@@   @", "@@@@ @", "@@@@@@", "@@@@ @", "@@   @"),
    "Shuffle" to listOf("@@  /@", "  \\/  ", "   /\\ ", "  /  \\", "@@  \\@"),
    "Repeat" to listOf("@@@@@>", "@    @", "      ", "@    @", "<@@@@@"),
    "RepeatOne" to listOf("@@@@@>", "@    @", "  1   ", "@    @", "<@@@@@")
)

/** true — значок нарисован (левая половина обычная, правая из символов); false — не эта тема или значка нет в наборе. */
@Composable
fun asciiHalfIcon(icon: ImageVector, size: Dp, modifier: Modifier = Modifier, alpha: Float = 1f): Boolean {
    if (!isAsciiHalf()) return false
    val art = ASCII_ICONS[icon.name.substringAfterLast('.')] ?: return false
    val row = with(LocalDensity.current) { (size / art.size).toSp() }
    Box(modifier.size(size)) {
        Icon(
            icon, null, tint = Neu.accent.copy(alpha = alpha),
            modifier = Modifier.fillMaxSize().drawWithContent {
                clipRect(right = this.size.width / 2f) { this@drawWithContent.drawContent() }
            }
        )
        Box(
            Modifier.fillMaxSize().drawWithContent {
                clipRect(left = this.size.width / 2f) { this@drawWithContent.drawContent() }
            },
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                art.joinToString("\n"),
                style = TextStyle(
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    fontSize = row, lineHeight = row, color = Neu.accent.copy(alpha = alpha)
                )
            )
        }
    }
    return true
}
