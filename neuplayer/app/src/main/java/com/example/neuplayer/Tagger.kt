package com.example.neuplayer

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * Запись названия, исполнителя и обложки (JPEG): MP3 (ID3v2.3), MP4/M4A (ilst), Ogg Opus/Vorbis (`OggTag`).
 * WebM с Opus перепаковывается в Ogg Opus без перекодирования (тогда файл надо назвать .ogg: см. [becomesOgg]). Прочие форматы не трогает.
 */
object Tagger {
    fun write(src: File, dst: File, title: String, artist: String, jpeg: ByteArray?): Boolean {
        val head = ByteArray(12)
        RandomAccessFile(src, "r").use { if (it.length() < 12) return false; it.readFully(head) }
        return when {
            String(head, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> mp4(src, dst, title, artist, jpeg)
            String(head, 0, 3, Charsets.ISO_8859_1) == "ID3" ||
                (head[0] == 0xFF.toByte() && head[1].toInt() and 0xE0 == 0xE0 && head[1].toInt() and 0x06 == 0x02) ->
                mp3(src, dst, title, artist, jpeg)
            String(head, 0, 4, Charsets.ISO_8859_1) == "OggS" -> OggTag.write(src, dst, title, artist, jpeg)
            isWebm(head) -> OggTag.fromWebm(src, dst, title, artist, jpeg)
            else -> false
        }
    }

    private fun isWebm(head: ByteArray) =
        head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() && head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte()

    /** Записанный файл — уже не WebM, а Ogg (удалось перепаковать): имя и тип надо поменять. */
    fun becomesOgg(srcExt: String, written: Boolean) = written && srcExt.equals("webm", true)

    private fun bytes(vararg parts: ByteArray) = ByteArrayOutputStream().also { o -> parts.forEach { o.write(it) } }.toByteArray()
    private fun int(v: Int) = ByteBuffer.allocate(4).putInt(v).array()
    private fun ascii(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    private fun mp3(src: File, dst: File, title: String, artist: String, jpeg: ByteArray?): Boolean {
        fun frame(id: String, body: ByteArray) = bytes(ascii(id), int(body.size), byteArrayOf(0, 0), body)
        fun text(id: String, s: String) = frame(id, bytes(byteArrayOf(1), s.toByteArray(Charsets.UTF_16)))
        val pic = jpeg?.let { frame("APIC", bytes(byteArrayOf(0), ascii("image/jpeg"), byteArrayOf(0, 3, 0), it)) }
        val frames = bytes(text("TIT2", title), text("TPE1", artist), pic ?: ByteArray(0))
        val n = frames.size
        val size = byteArrayOf((n shr 21 and 127).toByte(), (n shr 14 and 127).toByte(), (n shr 7 and 127).toByte(), (n and 127).toByte())
        RandomAccessFile(src, "r").use { f ->
            // старый ID3 в начале пропускаем
            val h = ByteArray(10)
            f.readFully(h)
            var skip = 0L
            if (String(h, 0, 3, Charsets.ISO_8859_1) == "ID3") {
                skip = 10L + (6..9).fold(0) { a, i -> (a shl 7) or (h[i].toInt() and 127) }
            }
            f.seek(skip)
            dst.outputStream().use { out ->
                out.write(bytes(ascii("ID3"), byteArrayOf(3, 0, 0), size, frames))
                copy(f, out, f.length() - skip)
            }
        }
        return true
    }

    private fun copy(f: RandomAccessFile, out: java.io.OutputStream, count: Long) {
        val buf = ByteArray(64 * 1024)
        var left = count
        while (left > 0) {
            val n = f.read(buf, 0, minOf(left, buf.size.toLong()).toInt())
            if (n < 0) break
            out.write(buf, 0, n)
            left -= n
        }
    }

    private fun box(type: String, vararg body: ByteArray): ByteArray {
        val b = bytes(*body)
        return bytes(int(b.size + 8), ascii(type), b)
    }

    /** Вложенные коробки внутри [from, to): (начало, длина, тип). */
    private fun children(b: ByteBuffer, from: Int, to: Int): List<Triple<Int, Int, String>> {
        val out = ArrayList<Triple<Int, Int, String>>()
        var p = from
        while (p + 8 <= to) {
            val len = b.getInt(p)
            if (len < 8 || len > to - p) break
            out.add(Triple(p, len, String(b.array(), p + 4, 4, Charsets.ISO_8859_1)))
            p += len
        }
        return out
    }

    private fun mp4(src: File, dst: File, title: String, artist: String, jpeg: ByteArray?): Boolean {
        RandomAccessFile(src, "r").use { f ->
            var p = 0L
            var moovAt = -1L
            var moovLen = 0
            while (p + 8 <= f.length()) {
                f.seek(p)
                var len = f.readInt().toLong() and 0xffffffffL
                val type = ByteArray(4).also { f.readFully(it) }
                if (len == 1L) len = f.readLong()
                if (len == 0L) len = f.length() - p
                if (len < 8) return false
                if (String(type, Charsets.ISO_8859_1) == "moov") { moovAt = p; moovLen = len.toInt() }
                p += len
            }
            if (moovAt < 0 || moovLen > 32 * 1024 * 1024) return false
            val moov = ByteArray(moovLen)
            f.seek(moovAt)
            f.readFully(moov)
            val b = ByteBuffer.wrap(moov)

            fun item(name: String, kind: Int, data: ByteArray) = box(name, box("data", int(kind), int(0), data))
            val ilst = box(
                "ilst",
                item("\u00a9nam", 1, title.toByteArray()),
                item("\u00a9ART", 1, artist.toByteArray()),
                jpeg?.let { item("covr", 13, it) } ?: ByteArray(0)
            )
            val hdlr = box("hdlr", int(0), int(0), ascii("mdirappl"), ByteArray(9))
            val udta = box("udta", box("meta", int(0), hdlr, ilst))
            val kept = children(b, 8, moovLen).filter { it.third != "udta" }.map { moov.copyOfRange(it.first, it.first + it.second) }
            val fresh = box("moov", *kept.toTypedArray(), udta)

            // данные, лежащие после moov, сдвинулись: правим таблицы смещений
            val delta = fresh.size - moovLen
            val nb = ByteBuffer.wrap(fresh)
            fun fix(from: Int, to: Int) {
                for ((at, len, type) in children(nb, from, to)) when (type) {
                    "trak", "mdia", "minf", "stbl" -> fix(at + 8, at + len)
                    "stco" -> repeat(nb.getInt(at + 12)) { i ->
                        val q = at + 16 + i * 4
                        val v = nb.getInt(q).toLong() and 0xffffffffL
                        if (v > moovAt) nb.putInt(q, (v + delta).toInt())
                    }
                    "co64" -> repeat(nb.getInt(at + 12)) { i ->
                        val q = at + 16 + i * 8
                        val v = nb.getLong(q)
                        if (v > moovAt) nb.putLong(q, v + delta)
                    }
                }
            }
            fix(8, fresh.size)

            dst.outputStream().use { out ->
                f.seek(0)
                copy(f, out, moovAt)
                out.write(fresh)
                f.seek(moovAt + moovLen)
                copy(f, out, f.length() - moovAt - moovLen)
            }
        }
        return true
    }
}
