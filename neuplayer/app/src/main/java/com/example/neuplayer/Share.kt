package com.example.neuplayer

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast

/** «Поделиться»: отдаёт сам аудиофайл трека через системное меню (Telegram, WhatsApp и другие приложения). */
fun shareTrack(ctx: Context, t: Track) {
    try {
        val uri = t.uri
        val send = Intent(Intent.ACTION_SEND).apply {
            type = ctx.contentResolver.getType(uri) ?: "audio/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(t.title, uri) // чтобы доступ к файлу получило выбранное приложение
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Поделиться треком"))
    } catch (_: Exception) {
        Toast.makeText(ctx, "Не удалось отправить файл", Toast.LENGTH_SHORT).show()
    }
}
