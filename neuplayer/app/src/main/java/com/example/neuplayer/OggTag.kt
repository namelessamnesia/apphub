package com.example.neuplayer

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

/**
 * Теги и обложка для Ogg (Opus, Vorbis) и перепаковка WebM с Opus в Ogg Opus (звук не перекодируется).
 * Нужно, чтобы скачанные файлы без m4a/mp3 тоже получали название, исполнителя и обложку: Android читает
 * обложку Ogg из `METADATA_BLOCK_PICTURE`, а у WebM в Android нет способа хранить теги.
 * Чистый Kotlin без Android, поэтому проверяется `ffprobe` на настоящих файлах.
 */
object OggTag {
    /** Ogg Opus или Vorbis: заменить теги и обложку. false — это не Ogg, другой кодек или нестандартная раскладка. */
    fun write(src: File, dst: File, title: String, artist: String, jpeg: ByteArray?): Boolean {
        return try {
            DataInputStream(BufferedInputStream(src.inputStream(), 1 shl 16)).use { inp ->
                BufferedOutputStream(dst.outputStream(), 1 shl 16).use { out -> rewrite(inp, out, title, artist, jpeg) }
            }.also { if (!it) dst.delete() }
        } catch (_: Exception) {
            dst.delete()
            false
        }
    }

    /** WebM с дорожкой Opus → Ogg Opus с тегами. false — не WebM, не Opus или файл устроен необычно (с лейсингом, без размеров). */
    fun fromWebm(src: File, dst: File, title: String, artist: String, jpeg: ByteArray?): Boolean {
        return try {
            RandomAccessFile(src, "r").use { raf ->
                BufferedOutputStream(dst.outputStream(), 1 shl 16).use { out -> Webm.toOgg(raf, out, title, artist, jpeg) }
            }.also { if (!it) dst.delete() }
        } catch (_: Exception) {
            dst.delete()
            false
        }
    }

    // ── Ogg: страницы ──

    private class Page(val flags: Int, val granule: Long, val serial: Int, val lacing: IntArray, val payload: ByteArray)

    private fun readPage(inp: DataInputStream): Page? {
        val h = ByteArray(27)
        try {
            inp.readFully(h)
        } catch (_: EOFException) {
            return null
        }
        if (h[0] != 'O'.code.toByte() || h[1] != 'g'.code.toByte() || h[2] != 'g'.code.toByte() || h[3] != 'S'.code.toByte()) {
            throw IllegalStateException("not ogg")
        }
        val bb = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        val flags = h[5].toInt() and 0xFF
        val granule = bb.getLong(6)
        val serial = bb.getInt(14)
        val n = h[26].toInt() and 0xFF
        val lac = ByteArray(n)
        inp.readFully(lac)
        val lacing = IntArray(n) { lac[it].toInt() and 0xFF }
        val payload = ByteArray(lacing.sum())
        inp.readFully(payload)
        return Page(flags, granule, serial, lacing, payload)
    }

    private val crcTable = IntArray(256) { i ->
        var r = i shl 24
        repeat(8) { r = if (r and Int.MIN_VALUE != 0) (r shl 1) xor 0x04C11DB7 else r shl 1 }
        r
    }

    private fun crc(data: ByteArray): Int {
        var c = 0
        for (b in data) c = (c shl 8) xor crcTable[((c ushr 24) xor (b.toInt() and 0xFF)) and 0xFF]
        return c
    }

    /** Запись страниц и сборка пакетов в страницы. Номера страниц идут подряд сами. */
    private class OggOut(private val out: OutputStream, private val serial: Int) {
        private var seq = 0
        private val lace = ArrayList<Int>(255)
        private val buf = ByteArrayOutputStream()
        private var cont = false
        private var bos = true
        private var completed = false
        private var lastGranule = -1L

        fun rawPage(flags: Int, granule: Long, lacing: IntArray, payload: ByteArray) {
            val n = lacing.size
            val page = ByteArray(27 + n + payload.size)
            val bb = ByteBuffer.wrap(page).order(ByteOrder.LITTLE_ENDIAN)
            page[0] = 'O'.code.toByte(); page[1] = 'g'.code.toByte(); page[2] = 'g'.code.toByte(); page[3] = 'S'.code.toByte()
            page[5] = flags.toByte()
            bb.putLong(6, granule)
            bb.putInt(14, serial)
            bb.putInt(18, seq++)
            page[26] = n.toByte()
            for (i in 0 until n) page[27 + i] = lacing[i].toByte()
            System.arraycopy(payload, 0, page, 27 + n, payload.size)
            bb.putInt(22, crc(page))
            out.write(page)
        }

        /** Первую страницу потока нужно пометить как начало (BOS); для переписанных потоков её отдают сюда как есть. */
        fun markStarted() { bos = false }

        fun flushPage(eos: Boolean = false) {
            if (lace.isEmpty()) return
            val flags = (if (cont) 1 else 0) or (if (bos) 2 else 0) or (if (eos) 4 else 0)
            rawPage(flags, if (completed) lastGranule else -1L, lace.toIntArray(), buf.toByteArray())
            lace.clear()
            buf.reset()
            bos = false
            cont = false
            completed = false
        }

        /** Пакет целиком; granule — позиция в потоке после него (для заголовков 0). */
        fun packet(data: ByteArray, granule: Long) {
            var off = 0
            var left = data.size
            while (true) {
                val room = 255 - lace.size
                if (room == 0) { flushPage(); continue }
                if (left / 255 + 1 <= room) {
                    var l = left
                    while (l >= 255) { lace.add(255); l -= 255 }
                    lace.add(l)
                    buf.write(data, off, left)
                    completed = true
                    lastGranule = granule
                    return
                }
                // пакет не помещается: часть на эту страницу, остаток продолжится на следующей
                repeat(room) { lace.add(255) }
                buf.write(data, off, room * 255)
                off += room * 255
                left -= room * 255
                flushPage()
                cont = true
            }
        }

        fun finish() = flushPage(eos = true)
    }

    // ── Ogg: теги ──

    private fun le32(v: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
    private fun be32(v: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(v).array()

    /** Размер JPEG по маркеру SOF; (0, 0), если не разобрать. */
    private fun jpegSize(j: ByteArray): Pair<Int, Int> {
        var i = 2
        while (i + 9 < j.size) {
            if (j[i] != 0xFF.toByte()) { i++; continue }
            val m = j[i + 1].toInt() and 0xFF
            if (m == 0xD8 || m == 0x01 || m in 0xD0..0xD7) { i += 2; continue }
            val len = ((j[i + 2].toInt() and 0xFF) shl 8) or (j[i + 3].toInt() and 0xFF)
            if (m in 0xC0..0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC) {
                val h = ((j[i + 5].toInt() and 0xFF) shl 8) or (j[i + 6].toInt() and 0xFF)
                val w = ((j[i + 7].toInt() and 0xFF) shl 8) or (j[i + 8].toInt() and 0xFF)
                return w to h
            }
            i += 2 + len
        }
        return 0 to 0
    }

    /** Блок «картинка» в формате FLAC (так его кладут в METADATA_BLOCK_PICTURE), тип 3 — обложка. */
    private fun pictureBlock(jpeg: ByteArray): ByteArray {
        val (w, h) = jpegSize(jpeg)
        val mime = "image/jpeg".toByteArray()
        return ByteArrayOutputStream().also { o ->
            o.write(be32(3)); o.write(be32(mime.size)); o.write(mime); o.write(be32(0))
            o.write(be32(w)); o.write(be32(h)); o.write(be32(24)); o.write(be32(0))
            o.write(be32(jpeg.size)); o.write(jpeg)
        }.toByteArray()
    }

    /** Пакет с тегами: прежние теги (кроме названия, исполнителя и обложки) сохраняются. */
    private fun commentPacket(prefix: ByteArray, framing: Boolean, old: ByteArray?, title: String, artist: String, jpeg: ByteArray?): ByteArray {
        var vendor = "NeuPlayer".toByteArray()
        val keep = ArrayList<ByteArray>()
        if (old != null && old.size >= prefix.size + 8) {
            try {
                val bb = ByteBuffer.wrap(old).order(ByteOrder.LITTLE_ENDIAN)
                var p = prefix.size
                val vl = bb.getInt(p); p += 4
                if (vl in 0..old.size) {
                    vendor = old.copyOfRange(p, p + vl); p += vl
                    val n = bb.getInt(p); p += 4
                    repeat(n) {
                        val l = bb.getInt(p); p += 4
                        val c = old.copyOfRange(p, p + l); p += l
                        val key = String(c, Charsets.UTF_8).substringBefore('=').uppercase()
                        if (key != "TITLE" && key != "ARTIST" && key != "METADATA_BLOCK_PICTURE" && key != "COVERART" && key != "COVERARTMIME") keep.add(c)
                    }
                }
            } catch (_: Exception) {
                keep.clear()
            }
        }
        val all = ArrayList<ByteArray>(keep)
        if (title.isNotBlank()) all.add("TITLE=$title".toByteArray(Charsets.UTF_8))
        if (artist.isNotBlank()) all.add("ARTIST=$artist".toByteArray(Charsets.UTF_8))
        if (jpeg != null) all.add(("METADATA_BLOCK_PICTURE=" + Base64.getEncoder().encodeToString(pictureBlock(jpeg))).toByteArray(Charsets.UTF_8))
        val o = ByteArrayOutputStream()
        o.write(prefix)
        o.write(le32(vendor.size)); o.write(vendor)
        o.write(le32(all.size))
        for (c in all) { o.write(le32(c.size)); o.write(c) }
        if (framing) o.write(1)
        return o.toByteArray()
    }

    private val opusTags = "OpusTags".toByteArray()
    private val vorbisComment = byteArrayOf(3, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte())

    private fun rewrite(inp: DataInputStream, out: OutputStream, title: String, artist: String, jpeg: ByteArray?): Boolean {
        val first = readPage(inp) ?: return false
        if (first.flags and 2 == 0) return false
        val p = first.payload
        val opus = p.size >= 8 && String(p, 0, 8, Charsets.ISO_8859_1) == "OpusHead"
        val vorbis = p.size >= 7 && p[0] == 1.toByte() && String(p, 1, 6, Charsets.ISO_8859_1) == "vorbis"
        if (!opus && !vorbis) return false
        // первая страница — только заголовок кодека
        if (first.lacing.isEmpty() || first.lacing.last() == 255 || first.lacing.size != 1) return false
        val need = if (opus) 1 else 2 // ещё пакетов заголовка после первого: Opus — теги, Vorbis — теги и «setup»
        val packets = ArrayList<ByteArray>()
        var cur = ByteArrayOutputStream()
        while (packets.size < need) {
            val pg = readPage(inp) ?: return false
            if (pg.serial != first.serial) return false
            var off = 0
            for ((i, l) in pg.lacing.withIndex()) {
                cur.write(pg.payload, off, l); off += l
                if (l < 255) {
                    packets.add(cur.toByteArray()); cur = ByteArrayOutputStream()
                    // после последнего пакета заголовка на странице не должно быть звука
                    if (packets.size == need && i != pg.lacing.lastIndex) return false
                }
            }
            if (packets.size == need && cur.size() != 0) return false
        }
        val w = OggOut(out, first.serial)
        // первая страница как есть, затем теги и остальные заголовки, дальше звук с прежними страницами
        w.rawPage(first.flags, first.granule, first.lacing, first.payload)
        w.markStarted()
        w.packet(
            if (opus) commentPacket(opusTags, false, packets[0], title, artist, jpeg)
            else commentPacket(vorbisComment, true, packets[0], title, artist, jpeg),
            0L
        )
        if (vorbis) w.packet(packets[1], 0L)
        w.flushPage()
        while (true) {
            val pg = readPage(inp) ?: break
            if (pg.serial != first.serial) return false
            w.rawPage(pg.flags and 1 or (pg.flags and 4), pg.granule, pg.lacing, pg.payload)
        }
        out.flush()
        return true
    }

    // ── WebM → Ogg Opus ──

    private object Webm {
        private const val SEGMENT = 0x18538067L
        private const val CLUSTER = 0x1F43B675L
        private const val TRACKS = 0x1654AE6BL
        private const val TRACK_ENTRY = 0xAEL
        private const val TRACK_NUMBER = 0xD7L
        private const val CODEC_ID = 0x86L
        private const val CODEC_PRIVATE = 0x63A2L
        private const val SIMPLE_BLOCK = 0xA3L
        private const val BLOCK_GROUP = 0xA0L
        private const val BLOCK = 0xA1L
        private val level1 = setOf(CLUSTER, TRACKS, 0x114D9B74L, 0x1549A966L, 0x1C53BB6BL, 0x1254C367L, 0x1043A770L, 0x1941A469L)

        private class El(val id: Long, val start: Long, val dataStart: Long, val end: Long, val unknown: Boolean)

        private fun readVint(raf: RandomAccessFile, keepMarker: Boolean): Long {
            val b = raf.read()
            if (b < 0) return -2
            var len = 1
            var mask = 0x80
            while (len <= 8 && b and mask == 0) { len++; mask = mask shr 1 }
            if (len > 8) throw IllegalStateException("bad vint")
            var v = (if (keepMarker) b else b and (mask - 1)).toLong()
            var allOnes = (b and (mask - 1)) == mask - 1
            repeat(len - 1) {
                val x = raf.read()
                if (x < 0) throw EOFException()
                if (x != 0xFF) allOnes = false
                v = (v shl 8) or x.toLong()
            }
            return if (!keepMarker && allOnes) -1 else v // все единицы — «размер неизвестен»
        }

        private fun readEl(raf: RandomAccessFile, parentEnd: Long): El? {
            val start = raf.filePointer
            if (start >= parentEnd) return null
            val id = readVint(raf, true)
            if (id == -2L) return null
            val size = readVint(raf, false)
            val ds = raf.filePointer
            return if (size < 0) El(id, start, ds, parentEnd, true) else El(id, start, ds, minOf(ds + size, parentEnd), false)
        }

        private fun readBytes(raf: RandomAccessFile, from: Long, to: Long): ByteArray {
            val b = ByteArray((to - from).toInt())
            raf.seek(from)
            raf.readFully(b)
            return b
        }

        /** Сэмплов (48 кГц) в пакете Opus по его первому байту (TOC). 0 — не разобрать. */
        private fun opusSamples(p: ByteArray): Int {
            if (p.isEmpty()) return 0
            val toc = p[0].toInt() and 0xFF
            val config = toc shr 3
            val frame = when {
                config < 12 -> intArrayOf(480, 960, 1920, 2880)[config % 4]
                config < 16 -> intArrayOf(480, 960)[config % 2]
                else -> intArrayOf(120, 240, 480, 960)[config % 4]
            }
            val count = when (toc and 3) {
                0 -> 1
                1, 2 -> 2
                else -> if (p.size > 1) p[1].toInt() and 0x3F else 0
            }
            return frame * count
        }

        fun toOgg(raf: RandomAccessFile, out: OutputStream, title: String, artist: String, jpeg: ByteArray?): Boolean {
            raf.seek(0)
            val len = raf.length()
            val head = readEl(raf, len) ?: return false
            if (head.id != 0x1A45DFA3L) return false
            raf.seek(head.end)
            var seg: El? = null
            while (true) {
                val e = readEl(raf, len) ?: break
                if (e.id == SEGMENT) { seg = e; break }
                if (e.unknown) return false
                raf.seek(e.end)
            }
            seg ?: return false

            var trackNo = -1L
            var opusHead: ByteArray? = null
            var w: OggOut? = null
            var granule = 0L
            var sinceFlush = 0
            var packets = 0

            fun frame(data: ByteArray): Boolean {
                val ogg = w ?: return false
                val s = opusSamples(data)
                if (s <= 0) return false
                if (sinceFlush >= 24000) { ogg.flushPage(); sinceFlush = 0 }
                granule += s
                sinceFlush += s
                packets++
                ogg.packet(data, granule)
                return true
            }

            fun block(el: El): Boolean {
                raf.seek(el.dataStart)
                val no = readVint(raf, false)
                if (no < 0) return false
                raf.skipBytes(2)
                val flags = raf.read()
                if (flags < 0 || (flags shr 1) and 3 != 0) return false // лейсинг не поддерживается
                val from = raf.filePointer
                if (no != trackNo) return true
                return frame(readBytes(raf, from, el.end))
            }

            raf.seek(seg.dataStart)
            var pos = seg.dataStart
            while (true) {
                raf.seek(pos)
                val e = readEl(raf, seg.end) ?: break
                when (e.id) {
                    TRACKS -> {
                        var p = e.dataStart
                        while (true) {
                            raf.seek(p)
                            val t = readEl(raf, e.end) ?: break
                            if (t.id == TRACK_ENTRY) {
                                var q = t.dataStart
                                var no = -1L
                                var codec = ""
                                var priv: ByteArray? = null
                                while (true) {
                                    raf.seek(q)
                                    val f = readEl(raf, t.end) ?: break
                                    when (f.id) {
                                        TRACK_NUMBER -> no = readBytes(raf, f.dataStart, f.end).fold(0L) { a, b -> (a shl 8) or (b.toLong() and 0xFF) }
                                        CODEC_ID -> codec = String(readBytes(raf, f.dataStart, f.end), Charsets.ISO_8859_1).trim('\u0000')
                                        CODEC_PRIVATE -> priv = readBytes(raf, f.dataStart, f.end)
                                    }
                                    q = f.end
                                }
                                if (codec == "A_OPUS" && trackNo < 0) {
                                    trackNo = no
                                    opusHead = priv
                                }
                            }
                            p = t.end
                        }
                        val h = opusHead
                        if (trackNo < 0 || h == null || h.size < 19 || String(h, 0, 8, Charsets.ISO_8859_1) != "OpusHead") return false
                        val ogg = OggOut(out, java.util.Random().nextInt())
                        ogg.packet(h, 0L)
                        ogg.flushPage()
                        ogg.packet(commentPacket(opusTags, false, null, title, artist, jpeg), 0L)
                        ogg.flushPage()
                        w = ogg
                    }
                    CLUSTER -> {
                        if (w == null) return false
                        var p = e.dataStart
                        var stop = e.end
                        while (true) {
                            raf.seek(p)
                            val c = readEl(raf, e.end) ?: break
                            // кластер без размера заканчивается там, где начинается следующий элемент верхнего уровня
                            if (e.unknown && c.id in level1) { stop = c.start; break }
                            when (c.id) {
                                SIMPLE_BLOCK -> if (!block(c)) return false
                                BLOCK_GROUP -> {
                                    var q = c.dataStart
                                    while (true) {
                                        raf.seek(q)
                                        val b = readEl(raf, c.end) ?: break
                                        if (b.id == BLOCK && !block(b)) return false
                                        q = b.end
                                    }
                                }
                            }
                            p = c.end
                            stop = p
                        }
                        pos = if (e.unknown) stop else e.end
                        continue
                    }
                }
                pos = e.end
            }
            val ogg = w ?: return false
            if (packets == 0) return false
            ogg.finish()
            out.flush()
            return true
        }
    }
}
