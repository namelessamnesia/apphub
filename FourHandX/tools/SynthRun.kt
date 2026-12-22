import com.fourhand.app.analysis.*
import java.io.File
import javax.imageio.ImageIO

fun load(p: String): Gray {
    val im = ImageIO.read(File(p))
    val a = IntArray(im.width * im.height)
    im.getRGB(0, 0, im.width, im.height, a, 0, im.width)
    return Gray.fromArgb(im.width, im.height, a)
}

fun show(name: String, kind: Kind, dir: String, paper: Paper = Paper.BLANK, spec: Spec? = null) {
    val t0 = System.nanoTime()
    val r = Analyzer.analyze(load("$dir/$name.png"), spec ?: Spec(kind, paper))
    val ms = (System.nanoTime() - t0) / 1_000_000
    val sb = StringBuilder(String.format("%-10s %4dms ", name, ms))
    if (r.issues.isNotEmpty()) sb.append(" [" + r.issues.joinToString("; ") { "L${it.level}:${it.text.take(28)}" } + "]")
    for (m in r.metrics) sb.append(" ${m.metric.name.take(7)}=${m.score ?: "-"}" + (if (System.getProperty("fh.raw") != null) "{" + m.value.take(22) + "}" else ""))
    println(sb)
}

fun main(args: Array<String>) {
    val d = args[0]
    val which = args.getOrElse(1) { "all" }
    if (which == "sharp") {
        for (n in args.drop(2)) { val g = load("$d/$n.png"); val r = PhotoQuality.assess(g, 0.02f); println(n + " sharp=" + r.sharpness) }
        return
    }
    if (which == "glyph") {
        val gl = Glyphs.parse(File("app/src/main/assets/glyphs/ru.txt").readText())
        val letters = "аонтпихшсе"
        println("шаблон:  " + letters.toList().joinToString("   "))
        for ((i, ch) in letters.withIndex()) {
            val sb = StringBuilder("снимок $ch: ")
            val img = load("$d/g$i.png")
            var best = 0; var bs = -1
            run { val r0 = Analyzer.analyze(img, Spec(Kind.GLYPH, Paper.BLANK, null, null, gl["ru.lower.а"]!!.polylines(2f))); if (i == 0) println("dbg issues=" + r0.issues.map { it.text } + " metrics=" + r0.metrics.map { it.metric.name + ":" + it.score + ":" + it.comment } + " notes=" + r0.notes) }
            for ((j, t) in letters.withIndex()) {
                val r = Analyzer.analyze(img, Spec(Kind.GLYPH, Paper.BLANK, null, null, gl["ru.lower.$t"]!!.polylines(2f)))
                val sc = r.metrics.firstOrNull { it.metric == Metric.FORM_MATCH }?.score ?: -1
                sb.append(String.format("%4d", sc)); if (sc > bs) { bs = sc; best = j }
            }
            println(sb.toString() + "   лучший: " + letters[best])
        }
        return
    }
    if (which == "all" || which == "defects") {
        println("--- высота (h0..h3) ---");   for (i in 0..3) show("h$i", Kind.WORDS, d)
        println("--- базовая линия (b0..b3) ---"); for (i in 0..3) show("b$i", Kind.WORDS, d)
        println("--- наклон (s0..s3), разброс 0/3/7/14 ---"); for (i in 0..3) show("s$i", Kind.WORDS, d)
        println("--- пробелы (w0..w3) ---"); for (i in 0..3) show("w$i", Kind.SENTENCES, d)
        println("--- известный наклон slant0..30 (средний наклон в value) ---")
        for (a in intArrayOf(0, 10, 20, 30)) {
            val r = Analyzer.analyze(load("$d/slant$a.png"), Spec(Kind.SLANT, Paper.BLANK, 20f))
            println("slant$a: " + r.metrics.firstOrNull { it.metric == Metric.SLANT_STAB }?.value)
        }
    }
    if (which == "all" || which == "photo") {
        println("--- искажения съёмки (одна и та же строка) ---")
        for (n in listOf("clean", "p_light", "p_rot", "p_persp", "p_blur2", "p_blur6", "p_dark", "p_blank")) show(n, Kind.WORDS, d)
        show("p_ruled", Kind.WORDS, d, Paper.RULED)
    }
    if (which == "all" || which == "elems") {
        println("--- линии (lines0..3) ---"); for (i in 0..3) show("lines$i", Kind.LINES_PARALLEL, d)
        println("--- окружности ---"); for (i in 0..3) show("circles$i", Kind.CIRCLES, d, spec = Spec(Kind.CIRCLES, Paper.BLANK, null, 1f))
        println("--- буквы ряд ---"); for (i in 0..3) show("letters$i", Kind.LETTER_ROW, d)
        println("--- волны ---"); for (i in 0..2) show("wave$i", Kind.WAVES, d)
    }
    if (which == "all" || which == "page") {
        val g = load("$d/page_persp.png")
        val c = Imaging.detectPage(g)
        println("detectPage: " + c?.joinToString { "(${it.x.toInt()},${it.y.toInt()})" })
        if (c != null) {
            val w = Imaging.warp(g, c)
            println("warp: ${w?.w}x${w?.h}")
            if (w != null) {
                val im = java.awt.image.BufferedImage(w.w, w.h, java.awt.image.BufferedImage.TYPE_BYTE_GRAY)
                for (y in 0 until w.h) for (x in 0 until w.w) im.raster.setSample(x, y, 0, w[x, y].toInt().coerceIn(0, 255))
                ImageIO.write(im, "png", File("$d/../warped.png"))
                val r = Analyzer.analyze(w, Spec(Kind.WORDS))
                println("после выравнивания: " + r.metrics.joinToString { "${it.metric.name.take(7)}=${it.score ?: "-"}" })
            }
        }
    }
}
