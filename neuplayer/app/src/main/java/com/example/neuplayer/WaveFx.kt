package com.example.neuplayer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

// ───────────────────────── стили волны-перемотки ─────────────────────────

/** Сколько отсчётов громкости по ширине в новых стилях (в «Эхо» срезов 34 — это отдельная вещь). */
const val WAVE_FINE = 96

/**
 * Как рисуется волна-перемотка на экране плеера. Высота везде — настоящая громкость трека,
 * тап и перетаскивание перематывают одинаково; меняется только фактура.
 */
enum class WaveStyle(val key: String, val label: String, val note: String) {
    ECHO("echo", "Эхо", "Размытые полукруглые срезы, как было"),
    ZRING("zring", "Колесо Z", "Круг из звёзд с Z катится по треку, тяни его для перемотки; изредка серебряный блик"),
    DREXCIYA("drexciya", "Фигурка", "Волны не видно: синяя фигурка — ползунок, едет по ходу трека, тяни её для перемотки"),
    PIXEL3D("pixel3d", "Смайлик", "Волны не видно: смайлик из кубиков — ползунок, прыгает в такт, за ним короткая волна из кубиков; тяни его для перемотки"),
    GESAMT("gesamt", "Серп и молот", "Волны не видно: серп и молот — ползунок, едет по ходу трека, тяни его для перемотки"),
    BRAVA("brava", "Брава", "Красная светящаяся линия с обложки Brodinski — Brava: свечение толще на громких местах, у позиции горячее ядро и дымок"),
    BEAM("beam", "Луч", "Синяя линия света — волна: ореол толще на громких местах. Звезда-колышек перетекает в линию, как один свет, и тянет хвост, когда играет или когда её тянут"),
    MIST("mist", "Дымка", "То же, что «Луч», но свет в стальных голубых тонах. Звезда перетекает в линию, текстуры позади нет"),
    SHEEN("sheen", "Блик", "То же, что «Луч», но свет в шалфейно-серых тонах. Звезда перетекает в линию, текстуры позади нет"),
    SPECTRO("spectro", "Спектрограмма", "Пиксельные блоки разной ширины, разрезы строк, редкие вспышки"),
    FILM("film", "Плёнка", "Зернистое свечение: точки густеют к оси и рассыпаются к краям"),
    RAYS("rays", "Лучи", "Остроконечные лепестки и звезда на месте воспроизведения"),
    SCOPE("scope", "Осциллограф", "Тонкая светящаяся линия без заливки"),
    PEARL("pearl", "Перламутр", "Потёки и капли, радужная лента по центру"),
    NEON("neon", "Неон", "Стеклянная трубка с синим свечением"),
    MOIRE("moire", "Муар", "Волна залита текстурой муара"),
    FLAME("flame", "Спектр", "Синее пламя с огненной кромкой"),
    NOISE("noise", "Помехи", "Красно-синее зерно"),
    AURORA("aurora", "Аврора", "Фиолетовый глитч с радугой"),
    OPART("opart", "Оп-арт", "Белые волнистые штрихи переменной толщины"),
    WIRE("wire", "Проволока", "Колючая проволока: шипы растут с громкостью, узел ведёт по треку"),
    TONGUES("tongues", "Языки", "Пламя в два цвета, звезда на месте воспроизведения"),
    SCALES("scales", "Чешуя", "Рыбья чешуя: ряды дуг растут с громкостью, розовая искра ведёт по треку"),
    GAZE("gaze", "Взгляд", "Растр из точек, непрослушанное — «+», на месте воспроизведения белый глаз"),
    GARLAND("garland", "Гирлянда", "Черепа на нити растут с громкостью, трезубец ведёт по треку"),
    WINGS("wings", "Крылья", "Перья растут с громкостью, меч в сиянии ведёт по треку"),
    EMPYREAN("empyrean", "Эмпирей", "Круги вокруг сияния, длина штрихов — громкость"),
    HATCH("hatch", "Штриховка", "Гравёрные штрихи в силуэте громкости, на громких местах — перекрёстные"),
    IVY("ivy", "Плющ", "Две вьющиеся линии: петли растут вместе с громкостью"),
    PRINT("print", "Растр", "Печатная сетка точек: ядро крупное и яркое, к краям точки мельчают"),
    MELT("melt", "Оплав", "Шипы вверх, подтёки с каплями вниз, искра ✦ ведёт по треку"),
    XEROX("xerox", "Ксерокс", "Растр под 45°: точки крупнеют к оси, на месте воспроизведения метка совмещения"),
    SIGNAL("signal", "Сигнал", "Готовая волна с логотипа Mayhem (алая или серая), звезда-колышек делит сыгранное и несыгранное"),
    GUNFIRE2("gunfire2", "Пламя стрелка 2", "Живое пламя из точек, высота — громкость"),
    GUNFIRE("gunfire", "Пламя стрелка", "Неоновые языки огня, высота — громкость"),
    LANTERN("lantern", "Свет отшельника", "Звезда освещает пройденное, впереди темнота"),
    KNIGHT("knight", "Рыцарь", "Перемотка по лежащему рыцарю, штрихи под ним показывают громкость"),
    CHROME("chrome", "Хром", "Радужная хромовая плёнка: жёлтый, зелёный, голубой, фиолетовый"),
    GRUNGE("grunge", "Гранж", "Красно-белая потёртая краска на чёрном"),
    OIL("oil", "Нефть", "Неоновые разводы жидкой краски"),
    TONER("toner", "Тонер", "Красно-чёрная краска ксерокса с зерном"),
    LED("led", "Светодиоды", "Сетка точек: сыгранная часть горит, остальная тлеет"),
    PORTAL("portal", "Распад", "Сыгранное гладкое, впереди точечный растр"),
    PIXEL_PHOTO("pixel_photo", "Пиксель", "Ступенчатый силуэт: сыгранное залито «фото» темы, впереди ровный цвет"),
    DITHER("dither", "Дизеринг", "Синие и коралловые пиксели"),
    GLITCH("glitch", "Сбой", "Вертикальные полосы розового и оранжевого"),
    LEAF("leaf", "Листья", "Мятные клетки с мальвовой сердцевиной"),
    KAIJU("kaiju", "Аксолотль", "Гигантский аксолотль идёт по городу и крушит дома"),
    TRAM("tram", "Трамвай", "Трамвай едет по дорожке, по крыше бежит человечек"),
    ELEMENT("element", "Стихии", "Полоса стихии растёт с громкостью, на месте воспроизведения рука; тянешь — сжимает кулак"),
    COL_PURPLE("col_purple", "Пурпур", "Фиолетовый туман-водопад из коллажа"),
    COL_MOON("col_moon", "Луна и плато", "Красная луна над плато, синее небо"),
    COL_RIDGE("col_ridge", "Хребет", "Тёмный хребет в жёлтой дымке"),
    COL_RAINBOW("col_rainbow", "Радуга", "Розовое небо и радуга"),
    BW_1("bw_1", "Проявка I", "Чёрно-белая плёнка с проявочными пятнами"),
    BW_2("bw_2", "Проявка II", "Плёнка с перфорацией и засвеченными кадрами"),
    BW_3("bw_3", "Проявка III", "Плёнка с тёмными подтёками"),
    RED_1("red_1", "Красный негатив I", "Негатив Kodak: красная основа, кадры с лошадью"),
    RED_2("red_2", "Красный негатив II", "Негатив Kodak: дома и вывески"),
    RED_3("red_3", "Красный негатив III", "Негатив Kodak: пагода и тёмные кадры"),
    SLIDE_1("slide_1", "Слайды I", "Слайды сада: круглый кадр, пруд, окно"),
    SLIDE_2("slide_2", "Слайды II", "Слайды сада: двор, жёлтый цветок"),
    SLIDE_3("slide_3", "Слайды III", "Слайды сада: синий кадр, зелёный лист"),
    NIGHT_1("night_1", "Ночная плёнка I", "Тёплая цветная плёнка: вечер, еда, друзья"),
    NIGHT_2("night_2", "Ночная плёнка II", "Тёплая цветная плёнка: столики, смех"),
    NIGHT_3("night_3", "Ночная плёнка III", "Тёплая цветная плёнка: тарелка, граффити, коктейль"),
    CINE_1("cine_1", "Cinestill I", "Cinestill 4000: жёлтые залы, кадры 24–30"),
    CINE_2("cine_2", "Cinestill II", "Cinestill 4000: кегельбан и комнаты, кадры 18–24"),
    CINE_3("cine_3", "Cinestill III", "Cinestill 4000: лестница и фигуры в накидках"),
    K400_1("k400_1", "K400 I", "Чёрно-белый контакт K400: цветок и дворы"),
    K400_2("k400_2", "K400 II", "Чёрно-белый контакт K400: машина и салон"),
    K400_3("k400_3", "K400 III", "Чёрно-белый контакт K400: салон и улица"),
    ENTITY("entity", "Сущность", "Крылья летучей мыши по громкости, на позиции голова в капюшоне с красными глазами"),
    VHS("vhs", "Развёртка", "Крылья из строк видеокассеты со сбоями и цветовым разносом, красные глаза ведут по треку"),
    FEAR("fear", "Страх", "Буквы «Fear is a Liar» растут с громкостью, внизу отражение, три точки ведут по треку"),
    WOODS("woods", "Чаща", "Стволы в тумане растут с громкостью, на месте воспроизведения светятся глаза"),
    LANCET("lancet", "Витраж", "Стрельчатые окна растут с громкостью, отражаются вниз, звезда ведёт по треку"),
    HEXES("hexes", "Соты", "Шестиугольники от жёлтого к красному растут с громкостью, шестиугольный цветок ведёт по треку"),
    WILD_BLOOM("wild_bloom", "Цветение", "Вырезка плаката «Bloom»: цветок из крестиков и плюсов на зелёном"),
    WILD_BUTTERFLY("wild_butterfly", "Бабочка", "Вырезка плаката с бабочкой: белые квадраты на золотом размытом поле"),
    WILD_SWALLOW("wild_swallow", "Ласточка", "Вырезка плаката с ласточкой: бирюзовое крыло в ASCII-растре"),
    WILD_LION("wild_lion", "Лев", "Вырезка плаката со львом: красные глаза и нос в синей ночи"),
    WILD_LEOPARD("wild_leopard", "Леопард", "Вырезка плаката с леопардом: пятнистая шкура и клыки на синем небе"),
    WILD_HORSE_PAINT("wild_horse_paint", "Скакун", "Вырезка картины с прыгающим конём: бронзовая шкура на кремовом фоне"),
    WILD_HORSE_BLUR("wild_horse_blur", "Вороной", "Вырезка снимка с размытым бегущим конём: рыжая шкура на чёрном"),
    MERCURY_BEADS("mercury_beads", "Ртуть", "Живая капля катится по треку и вбирает мелкие"),
    SHARDS("shards", "Осколки", "Гранёное чёрное стекло"),
    RELIEF("relief", "Рельеф", "Красные линии высот и жёлтая метка приводки"),
    TYPEWRITER("typewriter", "Машинопись", "Столбцы знаков и инверсная колонка"),
    FLOCK("flock", "Стая", "Синие птицы, крылья по громкости"),
    PIXEL_MOTH("pixel_moth", "Пиксельный мотылёк", "Клетки с точками и летящий мотылёк"),
    HAZE("haze", "Дымка крыла", "Сиреневый растр и светящаяся пыльца"),
    HERBARIUM("herbarium", "Гербарий", "Пиксельные ростки с цветами-крестиками"),
    ORB("orb", "Глючный шар", "Крутится пальцем: оборот — 30 секунд"),
    // темы по постерам «Bible Natural History», «Silver Haze», «Force of nature», «Sleep in the night», «Voice of soul»: полосы вырезаны из самих постеров
    BIBLE_1("bible_1", "Ботаника I", "Полоса из плиток «Bible Natural History»: растения из пикселей и значков"),
    BIBLE_2("bible_2", "Ботаника II", "Другая полоса плиток: кислотные цвета и крестики вместо зерна"),
    HL_WING("hl_wing", "Крыло", "Растровое крыло мотылька, сиреневое на чёрном («Silver Haze»)"),
    HL_MOTH("hl_moth", "Мотылёк", "Крупный растр крыла: белые точки и лиловые пятна"),
    FRC_MOSAIC("frc_mosaic", "Мозаика", "Чёрные клетки с точками, как пиксельный мотылёк на постере «Force of nature»"),
    FRC_PIXELS("frc_pixels", "Клетки-точки", "Чёрные пиксели-клетки на светлой бумаге"),
    NR_GRID("nr_grid", "Ночная сетка", "Сетка букв и жёлтые метки с красной «Sleep in the night»"),
    NR_LINES("nr_lines", "Ночные линии", "Красные линии рельефа на чёрном"),
    NB_GRID("nb_grid", "Ночная сетка ч/б", "Та же сетка букв в серых тонах"),
    NB_LINES("nb_lines", "Ночные линии ч/б", "Линии рельефа в серых тонах"),
    IND_DENSE("ind_dense", "Индиго", "Плотный синий растр из точек, как на постере «Voice of soul»"),
    IND_WINGS("ind_wings", "Индиго: крылья", "Синие точки крыльев и птиц на белом"),
    CIRCUIT("circuit", "Плата", "Волна из дорожек платы; на месте воспроизведения алеф со схемой — он и есть ползунок"),
    CIRCUIT_RAY("circuit_ray", "Плата с лучом", "Та же волна, ползунок — луч света с алефом: подсвечивает дорожки, лёгкий дым и редкие звёзды")
}

/** Образец формы для меню «Оформление». */
val demoWave: FloatArray by lazy {
    FloatArray(WAVE_FINE) { i ->
        val t = i / WAVE_FINE.toFloat()
        (0.18f + 0.82f * abs(sin(t * 7.3f + 0.6f) * (0.55f + 0.45f * sin(t * 19f)))).coerceIn(0.1f, 1f)
    }
}

/** Устойчивый «шум» 0..1 по двум числам: одинаковый на каждом кадре, поэтому текстура не мерцает. */
private fun hh(a: Int, b: Int): Float {
    var x = a * 374761393 + b * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

private const val FILM_N = 4200

/** Зерно «Плёнки»: положение по ширине, смещение от оси (−1..1, гуще у оси), колонка и полоса цвета. */
private object FilmDots {
    val x = FloatArray(FILM_N)
    val s = FloatArray(FILM_N)
    val col = IntArray(FILM_N)
    val band = IntArray(FILM_N)

    init {
        val r = java.util.Random(23)
        for (j in 0 until FILM_N) {
            x[j] = r.nextFloat()
            s[j] = (r.nextGaussian() * 0.42).toFloat().coerceIn(-1f, 1f)
            col[j] = (x[j] * WAVE_FINE).toInt().coerceIn(0, WAVE_FINE - 1)
            val d = abs(s[j])
            band[j] = if (d < 0.2f) 0 else if (d < 0.45f) 1 else if (d < 0.7f) 2 else 3
        }
    }
}

/** Общие буферы: рисование идёт по одному кадру за раз, поэтому выделять память на каждый кадр не нужно. */
private object Buf {
    val a = FloatArray(WAVE_FINE)
    val pts = Array(8) { FloatArray(2 * FILM_N) }
    val n = IntArray(8)
    val paint = android.graphics.Paint().apply { isAntiAlias = true; strokeCap = android.graphics.Paint.Cap.ROUND }
    val path = Path()
}

private fun Colorway.e(i: Int): Color = echo[i.coerceIn(0, echo.size - 1)]

/** Громкость по колонкам с пульсом возле текущей позиции — так же, как у «Эха». */
private fun fillAmps(fine: FloatArray, est: Float, live: Float, t: Float, moving: Boolean) {
    val cur = est * WAVE_FINE
    for (i in 0 until WAVE_FINE) {
        val d = (i + 0.5f - cur) / 7f
        val near = exp(-d * d)
        val pulse = if (moving) 1f + near * (0.55f * (live - 0.35f) + 0.07f * sin(t * 6f + i * 0.25f)) else 1f
        Buf.a[i] = (fine[i] * pulse).coerceIn(0.05f, 1.1f)
    }
}

/**
 * Рисует волну выбранного стиля. `fine` — громкость в [WAVE_FINE] колонках, `est` — позиция 0..1,
 * `live` — громкость в этой точке, `t` — время в секундах. Для [WaveStyle.ECHO] ничего не рисует:
 * его рисует сам `WaveSeek`. Одна функция на экран плеера и на образцы в меню.
 */
fun DrawScope.drawWaveFx(style: WaveStyle, fine: FloatArray, est: Float, live: Float, t: Float, moving: Boolean, grab: Boolean = false) {
    if (style == WaveStyle.ECHO) return
    fillAmps(fine, est, live, t, moving)
    val c = Look.colors
    when (style) {
        WaveStyle.PIXEL_PHOTO -> pixelWave(Buf.a, est)
        WaveStyle.KAIJU -> kaijuWave(Buf.a, est, t, moving)
        WaveStyle.TRAM -> tramWave(Buf.a, est, t, moving)
        WaveStyle.PORTAL -> portalWave(Buf.a, est)
        WaveStyle.SPECTRO -> spectro(c, est)
        WaveStyle.FILM -> film(c, est)
        WaveStyle.RAYS -> rays(c, est, live)
        WaveStyle.SCOPE -> scope(c, est)
        WaveStyle.PEARL -> pearl(est)
        WaveStyle.WIRE -> wire(Buf.a, est, live)
        WaveStyle.TONGUES -> tongues(Buf.a, est, live, t)
        WaveStyle.SCALES -> scales(Buf.a, est, live, t)
        WaveStyle.GAZE -> gaze(Buf.a, est, live)
        WaveStyle.GARLAND -> garland(Buf.a, est, live)
        WaveStyle.WINGS -> wings(Buf.a, est, live)
        WaveStyle.EMPYREAN -> empyrean(Buf.a, est, live)
        WaveStyle.HATCH -> hatch(Buf.a, est)
        WaveStyle.IVY -> ivy(Buf.a, est, live)
        WaveStyle.PRINT -> printDots(Buf.a, est)
        WaveStyle.MELT -> melt(Buf.a, est, live)
        WaveStyle.XEROX -> screen45(Buf.a, est, live)
        WaveStyle.SIGNAL -> signal(Buf.a, est, live)
        WaveStyle.KNIGHT -> knightWave(Buf.a, est)
        WaveStyle.MERCURY_BEADS -> mercuryBeads(Buf.a, est, t)
        WaveStyle.SHARDS -> obsidianShards(Buf.a, est)
        WaveStyle.ORB -> drawOrb((t * 12).toInt(), 0f, 0f)
        WaveStyle.RELIEF -> nightRelief(Buf.a, est, t)
        WaveStyle.TYPEWRITER -> nightType(Buf.a, est)
        WaveStyle.FLOCK -> birdFlock(Buf.a, est, t)
        WaveStyle.PIXEL_MOTH -> pixelMoth(Buf.a, est, t)
        WaveStyle.HAZE -> wingHaze(Buf.a, est, t)
        WaveStyle.HERBARIUM -> herbarium(Buf.a, est)
        WaveStyle.LANTERN -> lanternWave(Buf.a, est, live)
        WaveStyle.GUNFIRE -> gunfire(Buf.a, est)
        WaveStyle.GUNFIRE2 -> gunfire2(Buf.a, est)
        WaveStyle.FEAR -> fearLetters(Buf.a, est, live)
        WaveStyle.WOODS -> woodsWave(Buf.a, est, live, t)
        WaveStyle.LANCET -> lancetWave(Buf.a, est, live, t)
        WaveStyle.HEXES -> hexWave(Buf.a, est, live, t)
        WaveStyle.NEON -> neon(est)
        WaveStyle.ELEMENT -> elementWave(Look.element, Buf.a, est, t, moving, grab)
        WaveStyle.ENTITY -> entityWave(Buf.a, est, live)
        WaveStyle.VHS -> vhsWave(Buf.a, est, live, t, moving)
        WaveStyle.MOIRE, WaveStyle.FLAME, WaveStyle.NOISE, WaveStyle.AURORA,
        WaveStyle.CHROME, WaveStyle.GRUNGE, WaveStyle.OIL, WaveStyle.TONER,
        WaveStyle.DITHER, WaveStyle.GLITCH, WaveStyle.LEAF,
        WaveStyle.COL_PURPLE, WaveStyle.COL_MOON, WaveStyle.COL_RIDGE, WaveStyle.COL_RAINBOW,
        WaveStyle.BW_1, WaveStyle.BW_2, WaveStyle.BW_3, WaveStyle.RED_1,
        WaveStyle.RED_2, WaveStyle.RED_3, WaveStyle.SLIDE_1, WaveStyle.SLIDE_2,
        WaveStyle.SLIDE_3, WaveStyle.NIGHT_1, WaveStyle.NIGHT_2, WaveStyle.NIGHT_3,
        WaveStyle.CINE_1, WaveStyle.CINE_2, WaveStyle.CINE_3, WaveStyle.K400_1,
        WaveStyle.K400_2, WaveStyle.K400_3,
        WaveStyle.WILD_BLOOM, WaveStyle.WILD_BUTTERFLY, WaveStyle.WILD_SWALLOW, WaveStyle.WILD_LION,
        WaveStyle.WILD_LEOPARD, WaveStyle.WILD_HORSE_PAINT, WaveStyle.WILD_HORSE_BLUR,
        WaveStyle.BIBLE_1, WaveStyle.BIBLE_2, WaveStyle.HL_WING, WaveStyle.HL_MOTH, WaveStyle.FRC_MOSAIC, WaveStyle.FRC_PIXELS,
        WaveStyle.NR_GRID, WaveStyle.NR_LINES, WaveStyle.NB_GRID, WaveStyle.NB_LINES,
        WaveStyle.IND_DENSE, WaveStyle.IND_WINGS -> drawContext.canvas.nativeCanvas.let {
            WaveTex.draw(it, style.key, Buf.a, size.width, size.height, est)
        }
        WaveStyle.LED -> {
            // сетка светодиодов: высота столбика — громкость, сыгранная часть цветом иконок, остальная тлеет
            val cols = 48
            val rows = 11
            val cw = size.width / cols
            val rh = size.height / rows
            val rad = minOf(cw, rh) * 0.38f
            val mid = rows / 2
            val head = (est * cols).toInt().coerceIn(0, cols - 1)
            for (i in 0 until cols) {
                val a = Buf.a[i * 2].coerceAtMost(1f)
                val lit = (a * mid + 1f).toInt().coerceIn(1, mid + 1)
                val played = i < head
                for (r in 0 until rows) {
                    val on = abs(r - mid) < lit
                    val col = when {
                        !on -> c.ink.copy(alpha = 0.07f)
                        i == head -> c.ink
                        played -> c.accent
                        else -> c.accent2.copy(alpha = 0.8f)
                    }
                    drawCircle(col, if (on) rad else rad * 0.55f, Offset((i + 0.5f) * cw, (r + 0.5f) * rh))
                }
            }
        }
        WaveStyle.OPART -> {
            val half = size.height / 2f
            val step = size.width / 48
            for (i in 0 until 48) {
                val a = Buf.a[i * 2].coerceAtMost(1f)
                val x = (i + 0.5f) * step
                val alpha = if (i < est * 48) 1f else 0.3f
                var y = half - half * a
                while (y < half + half * a) {
                    val k = y / density
                    drawCircle(c.ink, step * (0.2f + 0.16f * sin(k * 0.45f + i * 0.5f)),
                        Offset(x + sin(k * 0.22f + i * 0.35f) * step * 0.35f, y), alpha = alpha)
                    y += density * 1.2f
                }
            }
        }
        WaveStyle.ZRING -> zRing(est, moving || grab)
        WaveStyle.GESAMT -> gesamtSlider(est)
        WaveStyle.DREXCIYA -> drexciyaSlider(est)
        WaveStyle.PIXEL3D -> pixelSlider(est, live, t, moving, grab)
        WaveStyle.BRAVA -> bravaWave(Buf.a, est, live, t, moving)
        WaveStyle.CIRCUIT -> circuitWave(Buf.a, est, live)
        WaveStyle.CIRCUIT_RAY -> circuitRayWave(Buf.a, est, live, t, moving)
        WaveStyle.BEAM -> beamWave(Buf.a, est, live, t, moving, grab)
        WaveStyle.MIST -> beamWave(Buf.a, est, live, t, moving, grab, BeamLook.STEEL)
        WaveStyle.SHEEN -> beamWave(Buf.a, est, live, t, moving, grab, BeamLook.SAGE)
        WaveStyle.ECHO -> Unit
    }
}

/** Образец «Эха» для меню: те же размытые срезы, без пульса. */
fun DrawScope.drawEchoPreview(fine: FloatArray) {
    val c = Look.colors
    val n = 12
    val step = size.width / n
    val cy = size.height / 2f
    val half = size.height / 2f - 3f * density
    val stops = (c.echo + c.echoFade)
    val brush = Brush.radialGradient(
        0f to stops[0], 0.3f to stops[1], 0.58f to stops[2], 0.84f to stops[3], 1f to stops[4],
        center = Offset.Zero, radius = 1f
    )
    for (i in n - 1 downTo 0) {
        val a = fine[(i * WAVE_FINE / n + 4).coerceAtMost(WAVE_FINE - 1)]
        withTransform({
            translate(i * step, cy)
            scale(step * (1.25f + 1.4f * a), half * (0.14f + 0.86f * a), Offset.Zero)
            clipRect(0f, -1f, 1f, 1f)
        }) { drawCircle(brush, 1f, Offset.Zero, alpha = if (i < 7) 1f else 0.37f) }
    }
}

// ── Спектрограмма: блоки с разрезами строк, как на скрине «звук в пикселях» ──

private fun DrawScope.spectro(c: Colorway, est: Float) {
    val dp = density
    val w = size.width
    val h = size.height
    val rows = 17
    val ch = (h - 6f * dp) / rows
    val top = (h - ch * rows) / 2f
    val x = w * est
    val colW = w / WAVE_FINE
    var i = 0
    while (i < WAVE_FINE) {
        val end = minOf(WAVE_FINE, i + 1 + (hh(i, 7) * 3f).toInt()) // блоки шириной 1–3 колонки
        var a = 0f
        for (k in i until end) a = maxOf(a, Buf.a[k])
        val x0 = i * colW
        val bw = (end - i) * colW - 0.6f * dp
        val dim = if (x0 + bw / 2f <= x) 1f else 0.34f
        val ghost = hh(i, 99) > 0.9f // редкая тусклая колонка во всю высоту
        for (r in 0 until rows) {
            val yn = abs((r + 0.5f) / rows * 2f - 1f)
            val b = (a * 1.15f - yn).coerceIn(0f, 1f) * (0.55f + 0.45f * hh(i, r))
            val y = top + r * ch
            if (b > 0.07f) {
                if (b > 0.45f && hh(i, r + 40) > 0.94f) {
                    drawRect(c.accent.copy(alpha = dim), Offset(x0, y + ch * 0.3f), Size(bw, ch * 0.4f))
                } else {
                    drawRect(c.ink.copy(alpha = (b * dim).coerceIn(0f, 1f)), Offset(x0, y), Size(bw, ch))
                }
            } else if (ghost) {
                drawRect(c.ink.copy(alpha = 0.09f * dim), Offset(x0, y), Size(bw, ch))
            }
        }
        i = end
    }
    // разрезы между строками
    for (r in 1 until rows) {
        val y = top + r * ch
        drawLine(c.bg.copy(alpha = 0.9f), Offset(0f, y), Offset(w, y), 1f * dp)
    }
}

// ── Плёнка: зерно, густое у оси; цвет по расстоянию от оси, как у размытых лучей на постере ──

private fun DrawScope.film(c: Colorway, est: Float) {
    val dp = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = h / 2f - 4f * dp
    val x = w * est
    // лёгкая дымка под зерном — пройденная часть светится
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, c.e(0).copy(alpha = 0.10f), Color.Transparent)),
        Offset.Zero, Size(x, h)
    )
    val n = Buf.n
    n.fill(0)
    for (j in 0 until FILM_N) {
        val px = FilmDots.x[j] * w
        val py = cy + FilmDots.s[j] * Buf.a[FilmDots.col[j]] * half
        val b = FilmDots.band[j] * 2 + (if (px <= x) 0 else 1)
        val p = Buf.pts[b]
        val k = n[b]
        p[k] = px
        p[k + 1] = py
        n[b] = k + 2
    }
    val cv = drawContext.canvas.nativeCanvas
    val pt = Buf.paint
    pt.strokeWidth = 1.5f * dp
    for (b in 0 until 8) {
        if (n[b] == 0) continue
        pt.color = c.e(b / 2).copy(alpha = if (b % 2 == 0) 0.95f else 0.28f).toArgb()
        cv.drawPoints(Buf.pts[b], 0, n[b], pt)
    }
}

// ── Лучи: лепестки с тёплой сердцевиной и холодными кончиками + звезда у позиции ──

private fun lens(p: Path, cx: Float, cy: Float, rx: Float, ry: Float) {
    p.reset()
    p.moveTo(cx, cy - ry)
    p.quadraticTo(cx + rx * 2f, cy, cx, cy + ry)
    p.quadraticTo(cx - rx * 2f, cy, cx, cy - ry)
    p.close()
}

private fun DrawScope.rays(c: Colorway, est: Float, live: Float) {
    val dp = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = h / 2f - 4f * dp
    val n = 34
    val step = w / n
    val x = w * est
    val p = Buf.path
    for (i in n - 1 downTo 0) {
        var a = 0f
        for (k in (i * WAVE_FINE / n) until ((i + 1) * WAVE_FINE / n)) a = maxOf(a, Buf.a[k])
        val cx = (i + 0.5f) * step
        val ry = half * (0.14f + 0.86f * a.coerceAtMost(1f))
        val rx = step * (0.5f + 0.6f * a)
        val dim = if (cx <= x) 1f else 0.34f
        val brush = Brush.verticalGradient(
            listOf(c.e(3), c.e(1), c.e(0), c.e(1), c.e(3)),
            startY = cy - ry, endY = cy + ry
        )
        lens(p, cx, cy, rx * 2.3f, ry * 1.12f); drawPath(p, brush, alpha = 0.14f * dim)
        lens(p, cx, cy, rx * 1.5f, ry * 1.04f); drawPath(p, brush, alpha = 0.34f * dim)
        lens(p, cx, cy, rx, ry); drawPath(p, brush, alpha = dim)
    }
    // звезда: свечение и шесть лучей через центр, длина дышит с громкостью
    val o = Offset(x, cy)
    val glow = (10f + 10f * live.coerceIn(0f, 1f)) * dp
    drawCircle(
        Brush.radialGradient(
            listOf(c.e(0).copy(alpha = 0.9f), c.e(1).copy(alpha = 0.35f), Color.Transparent),
            center = o, radius = glow * 2.2f
        ), glow * 2.2f, o
    )
    val len = half * (0.7f + 0.3f * live.coerceIn(0f, 1f))
    for (k in 0 until 6) {
        val ang = k * PI.toFloat() / 3f
        val tip = Offset(x + cos(ang) * len, cy + sin(ang) * len)
        drawLine(
            Brush.linearGradient(listOf(c.e(0).copy(alpha = 0.9f), Color.Transparent), start = o, end = tip),
            o, tip, 1.2f * dp, StrokeCap.Round
        )
    }
}

// ── Осциллограф: одна тонкая линия с мягким ореолом ──

private fun DrawScope.scope(c: Colorway, est: Float) {
    val dp = density
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val half = h / 2f - 4f * dp
    val x = w * est
    val p = Buf.path
    p.reset()
    for (i in 0 until WAVE_FINE) {
        val px = (i + 0.5f) * w / WAVE_FINE
        val wob = 0.62f * sin(i * 2.3f) + 0.38f * sin(i * 5.1f + 1.3f)
        val py = cy - Buf.a[i] * half * wob
        if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
    }
    clipRect(0f, 0f, x, h) {
        drawPath(p, c.e(2).copy(alpha = 0.12f), style = Stroke(8f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, c.e(1).copy(alpha = 0.30f), style = Stroke(3.5f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, c.e(0), style = Stroke(1.3f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    clipRect(x, 0f, w, h) {
        drawPath(p, c.ink.copy(alpha = 0.3f), style = Stroke(1.2f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// ── Перламутр: потёки краски, капли и радужная лента ──

private fun DrawScope.pearl(est: Float) {
    val cy = size.height / 2f
    val half = size.height / 2f - 2f * density
    val step = size.width / WAVE_FINE
    val tints = listOf(Color(0xFF5FE0B0), Color(0xFF7FD8D0), Color(0xFFF2B8D8), Color(0xFFB9A8FF))
    for (i in 0 until WAVE_FINE) {
        val alpha = if (i < est * WAVE_FINE) 1f else 0.38f
        val x = (i + 0.5f) * step
        // три тонких потёка разной длины в каждой колонке
        for (k in 0 until 3) {
            val up = half * Buf.a[i].coerceAtMost(1f) * (0.45f + 0.55f * hh(i, k))
            val down = half * Buf.a[i].coerceAtMost(1f) * (0.35f + 0.65f * hh(i, k + 7))
            val dx = x + (k - 1) * step * 0.4f
            drawLine(tints[(i / 9 + k) % 4], Offset(dx, cy - up), Offset(dx, cy + down),
                strokeWidth = step * 0.45f, cap = StrokeCap.Round, alpha = alpha * 0.55f)
        }
        drawCircle(Color(0xFFFFF0B0), (0.5f + hh(i, 11)) * density,
            Offset(x, cy + (hh(i, 12) - 0.5f) * 2f * half * Buf.a[i].coerceAtMost(1f)), alpha = alpha)
        // лента по центру слегка «плывёт»
        val y = cy + sin(i * 0.23f) * half * 0.14f
        drawLine(Color(0xFFF6C0DC), Offset(x - step, y), Offset(x + step, y),
            strokeWidth = half * 0.22f, cap = StrokeCap.Round, alpha = alpha * 0.6f)
    }
}

// ── Неон: стеклянная трубка из острых петель ──

private fun DrawScope.neon(est: Float) {
    val cy = size.height / 2f
    val half = size.height / 2f - 3f * density
    val n = 32
    val step = size.width / n
    val path = Path().apply {
        moveTo(0f, cy)
        for (i in 0 until n) {
            val a = Buf.a[i * WAVE_FINE / n].coerceAtMost(1f)
            val peak = cy + (if (i % 2 == 0) -half else half) * a
            cubicTo((i + 0.4f) * step, cy, (i + 0.25f) * step, peak, (i + 0.5f) * step, peak)
            cubicTo((i + 0.75f) * step, peak, (i + 0.6f) * step, cy, (i + 1f) * step, cy)
        }
    }
    fun tube(alpha: Float) {
        listOf(9f to Color(0x332060FF), 4.5f to Color(0xAA2F7BFF), 2.2f to Color(0xFF7FD0FF), 0.8f to Color.White)
            .forEach { (w, col) ->
                drawPath(path, col, alpha = alpha, style = Stroke(w * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
    }
    clipRect(right = size.width * est) { tube(1f) }
    clipRect(left = size.width * est) { tube(0.35f) }
}
