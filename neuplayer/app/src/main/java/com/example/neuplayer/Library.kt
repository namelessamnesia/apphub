package com.example.neuplayer

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import java.text.Normalizer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val trackNo: Int,
    val durationMs: Long,
    val pathKey: String = "",
    val genre: String = "",
    val year: Int = 0,
    val addedSec: Long = 0,
    val ext: String = "",
    val folder: String = "",
    val bitrate: Int = 0,
    /** Исполнитель и название определены по имени файла (в тегах их не было). */
    val guessed: Boolean = false,
    val recording: Recording = Recording(),
    val relativeFile: String = ""
) {
    val isBook: Boolean
        get() {
            val f = folder.lowercase()
            return recording.voice == "speech" || "audiobook" in f || "auidobook" in f || "аудиокниг" in f
        }

    /** Книга или запись от 15 минут: для неё запоминаются место и скорость (см. LongPlay.kt). */
    val isLong: Boolean get() = isBook || durationMs >= LONG_MIN_MS

    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

    fun toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setAlbumArtist(albumArtist)
                .setArtworkUri(Uri.parse("content://media/external/audio/media/$id/albumart"))
                .setExtras(Bundle().apply { putBoolean("long", isLong) })
                .build()
        )
        .build()
}

data class Playlist(val id: Long, val name: String, val trackIds: List<Long>)

object Library {
    fun scan(ctx: Context): List<Track> {
        val catalog = try {
            ctx.assets.open("track_filters.json").bufferedReader().use {
                TrackCatalog(org.json.JSONObject(it.readText()))
            }
        } catch (e: Exception) {
            android.util.Log.w("NeuPlayer", "Track catalog unavailable", e)
            null
        }
        val out = ArrayList<Track>()
        val cols = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK
        )
        if (Build.VERSION.SDK_INT >= 30) cols.add("album_artist")
        if (Build.VERSION.SDK_INT >= 29) {
            cols.add("relative_path")
            cols.add("volume_name")
        } else cols.add("_data")
        cols.add(MediaStore.Audio.Media.DISPLAY_NAME)
        cols.add("year")
        cols.add("date_added")
        if (Build.VERSION.SDK_INT >= 30) {
            cols.add("genre")
            cols.add("bitrate")
        }
        val sel = "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND " +
            "${MediaStore.Audio.Media.IS_ALARM} = 0 AND " +
            "${MediaStore.Audio.Media.DURATION} > 0"
        val sort = "${MediaStore.Audio.Media.ARTIST} COLLATE NOCASE ASC, " +
            "${MediaStore.Audio.Media.ALBUM} COLLATE NOCASE ASC, " +
            "${MediaStore.Audio.Media.TRACK} ASC, " +
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        val cursor = ctx.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols.toTypedArray(), sel, null, sort
        ) ?: return emptyList()
        cursor.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iTrack = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val iAA = c.getColumnIndex("album_artist")
            val iRel = c.getColumnIndex("relative_path")
            val iData = c.getColumnIndex("_data")
            val iVol = c.getColumnIndex("volume_name")
            val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val iYear = c.getColumnIndex("year")
            val iAdded = c.getColumnIndex("date_added")
            val iGenre = c.getColumnIndex("genre")
            val iBitrate = c.getColumnIndex("bitrate")
            while (c.moveToNext()) {
                // реклама сайтов («(www.lightaudio.ru)», «скачать бесплатно» и т. п.) в видимых названиях вырезается
                val rawArtist = c.getString(iArtist)?.let { TitleClean.clean(it) }
                val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") "Неизвестный исполнитель" else rawArtist
                val rawAlbum = c.getString(iAlbum)?.let { TitleClean.clean(it) }
                val album = if (rawAlbum.isNullOrBlank() || rawAlbum == "<unknown>") "Неизвестный альбом" else rawAlbum
                val rawAA = if (iAA >= 0) c.getString(iAA)?.let { TitleClean.clean(it) } else null
                val albumArtist = if (rawAA.isNullOrBlank() || rawAA == "<unknown>") artist else rawAA
                val vol = (if (iVol >= 0) c.getString(iVol) else null) ?: ""
                val legacy = if (iData >= 0) c.getString(iData).orEmpty() else ""
                val rel = if (iRel >= 0) c.getString(iRel).orEmpty() else {
                    val relative = legacy.replaceFirst(Regex("""^/(?:storage/(?:emulated/\d+|[^/]+)|sdcard)/"""), "")
                    relative.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                }
                val fileName = c.getString(iName) ?: ""
                val volKey = if (vol.isEmpty() || vol == "external_primary") "primary" else vol.lowercase()
                val pathKey = Normalizer.normalize("$volKey|$rel$fileName", Normalizer.Form.NFC).lowercase()
                val recording = catalog?.lookup(pathKey)
                if (c.getLong(iDur) < 10_000 && recording == null) continue
                out.add(
                    Track(
                        id = c.getLong(iId),
                        title = c.getString(iTitle)?.let { TitleClean.clean(it) } ?: "—",
                        artist = artist,
                        album = album,
                        albumArtist = albumArtist,
                        trackNo = c.getInt(iTrack),
                        durationMs = c.getLong(iDur),
                        pathKey = pathKey,
                        relativeFile = rel + fileName,
                        recording = recording ?: Recording(),
                        genre = (if (iGenre >= 0) c.getString(iGenre) else null) ?: "",
                        year = if (iYear >= 0) c.getInt(iYear) else 0,
                        addedSec = if (iAdded >= 0) c.getLong(iAdded) else 0L,
                        ext = fileName.substringAfterLast('.', "").lowercase(),
                        folder = rel,
                        bitrate = if (iBitrate >= 0) c.getInt(iBitrate) else 0
                    )
                )
            }
        }
        return out
    }
}
