package com.example.neuplayer

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

// ───────────────────────── цветовые темы ─────────────────────────

/** Набор цветов одной темы. Меняются только цвета: разметка у всех тем общая. */
data class Colorway(
    val key: String,
    val label: String,
    val light: Boolean = false,
    val bg: Color,
    val surface: Color,
    val text: Color,
    val textDim: Color,
    val textFaint: Color,
    val accent: Color,     // иконки
    val accent2: Color,    // тень иконок и контуры
    val danger: Color = accent,
    val line: Color,       // тонкая рамка
    val lineSoft: Color,
    val lineStrong: Color,
    val inset: Color,      // углубления (поиск, поля)
    val knob: Color,       // кружок ползунка
    val track: Color,      // дорожка ползунка
    val tile: Color,       // плитка вместо логотипа станции
    val ink: Color,        // яркие штрихи: позиция на волне, шкала громкости
    val echo: List<Color>, // волна-перемотка от сердцевины к краю, 4 цвета
    val echoFade: Color,
    val stripe: List<Color>,
    val grainTop: Color,
    val grainBottom: Color,
    val artTop: Color,
    val artBottom: Color,
    val trActive: Color,   // перевод текста песни
    val trIdle: Color,
    val textEcho: Color,   // второй оттенок текста: смещённая тень/контур в режимах «Дуо» и «Контур»
    /** Какое плакатное оформление подключено (рамка, печать обложек, картинки). У встроенных — их ключ, у своих — от основы, пусто — без него. */
    val fx: String = key,
    /** Своя тема (создана в «Оформление»): её можно менять, встроенные — нельзя. */
    val custom: Boolean = false,
    /** У своей темы: ключ встроенной темы, от которой она пошла (пусто — с чистого листа). */
    val baseKey: String = ""
)

object Colorways {
    /** Прежняя тема, цвета не менялись. */
    val classic = Colorway(
        key = "classic", label = "Классика",
        bg = Color(0xFF110E0D), surface = Color(0xFF1B1615),
        text = Color(0xFFF2EEEC), textDim = Color(0xFF8D8685), textFaint = Color(0xFF5E5857),
        accent = Color(0xFFF2503F), accent2 = Color(0xFF1F8C99),
        line = Color(0x1FFFFFFF), lineSoft = Color(0x14FFFFFF), lineStrong = Color(0x2EFFFFFF),
        inset = Color(0xFF0B0908), knob = Color(0xFF2C2C2C), track = Color(0xFF3A3A3A), tile = Color(0xFF2A2322),
        ink = Color.White,
        echo = listOf(Color(0xFFF4CE8F), Color(0xFFE9B97E), Color(0xFF3FBBC4), Color(0xFF7A3FD0)),
        echoFade = Color(0x00263A82),
        stripe = listOf(Color(0xFFF4CE8F), Color(0xFF3FBBC4), Color(0xFF7A3FD0)),
        grainTop = Color(0xFFDCC48C), grainBottom = Color(0xFF2F3FA0),
        artTop = Color(0xFF3A362F), artBottom = Color(0xFF1A1816),
        trActive = Color(0xFF9A9486), trIdle = Color(0xFF55514A),
        textEcho = Color(0xFF3FBBC4)
    )

    /** Тепловой снимок: светло-серый, голубой, лазурь, фиолетовый. */
    val thermo = Colorway(
        key = "thermo", label = "Термо", light = true,
        bg = Color(0xFFDDDDDD), surface = Color(0xFFE8E9EB),
        text = Color(0xFF1D1670), textDim = Color(0xFF454C9E), textFaint = Color(0xFF6B74AA),
        accent = Color(0xFF4A3BF5), accent2 = Color(0xFF1C7BFD),
        line = Color(0x261D1670), lineSoft = Color(0x1A1D1670), lineStrong = Color(0x3D1D1670),
        inset = Color(0xFFCFD6E0), knob = Color(0xFF96C1E9), track = Color(0xFFB4CBE6), tile = Color(0xFFC6D4E1),
        ink = Color(0xFF2A1AA8),
        echo = listOf(Color(0xFF96C1E9), Color(0xFF42A3F6), Color(0xFF1C7BFD), Color(0xFF5A2EF8)),
        echoFade = Color(0x005A2EF8),
        stripe = listOf(Color(0xFF96C1E9), Color(0xFF1C7BFD), Color(0xFF5A2EF8)),
        grainTop = Color(0xFF1C7BFD), grainBottom = Color(0xFF5A2EF8),
        artTop = Color(0xFFC6D4E1), artBottom = Color(0xFF96C1E9),
        trActive = Color(0xFF1B5FC4), trIdle = Color(0xFF7385B5),
        textEcho = Color(0xFF6FA8FF)
    )

    /** Плакат Motion Blur: графит, голубой, янтарь, тёплое белое свечение. */
    val motion = Colorway(
        key = "motion", label = "Скорость",
        bg = Color(0xFF39383A), surface = Color(0xFF454547),
        text = Color(0xFFFFF6E2), textDim = Color(0xFFADC0C8), textFaint = Color(0xFF849AA4),
        accent = Color(0xFFF4BC4A), accent2 = Color(0xFF45ADD4),
        line = Color(0x26FFF6E2), lineSoft = Color(0x1AFFF6E2), lineStrong = Color(0x38FFF6E2),
        inset = Color(0xFF2C2C2E), knob = Color(0xFF505356), track = Color(0xFF63686C), tile = Color(0xFF53646E),
        ink = Color(0xFFFFF6E2),
        echo = listOf(Color(0xFFFFF6E2), Color(0xFFF4BC4A), Color(0xFF58B0D2), Color(0xFF3B86A8)),
        echoFade = Color(0x003B86A8),
        stripe = listOf(Color(0xFFF4BC4A), Color(0xFFFFF6E2), Color(0xFF58B0D2)),
        grainTop = Color(0xFFF4BC4A), grainBottom = Color(0xFF45ADD4),
        artTop = Color(0xFF5288A1), artBottom = Color(0xFF39383A),
        trActive = Color(0xFF77C2DC), trIdle = Color(0xFF6A8996),
        textEcho = Color(0xFF45ADD4)
    )

    /** Плакат Runblock: чёрная слива, сирень, пурпур, красно-оранжевый отсвет. */
    val dusk = Colorway(
        key = "dusk", label = "Сумерки",
        bg = Color(0xFF13010B), surface = Color(0xFF260819),
        text = Color(0xFFDFE0FF), textDim = Color(0xFFA378AF), textFaint = Color(0xFF7C5686),
        accent = Color(0xFFD8DBFF), accent2 = Color(0xFF9E4596), danger = Color(0xFFE0503A),
        line = Color(0x26D8DBFF), lineSoft = Color(0x1AD8DBFF), lineStrong = Color(0x38D8DBFF),
        inset = Color(0xFF0A0006), knob = Color(0xFF320921), track = Color(0xFF4A1A38), tile = Color(0xFF320921),
        ink = Color(0xFFDFE0FF),
        echo = listOf(Color(0xFFE0503A), Color(0xFFB2446A), Color(0xFF8A4285), Color(0xFFA378AF)),
        echoFade = Color(0x00320921),
        stripe = listOf(Color(0xFFE0503A), Color(0xFF8A4285), Color(0xFFA378AF)),
        grainTop = Color(0xFFB799C7), grainBottom = Color(0xFFE0503A),
        artTop = Color(0xFF8A4285), artBottom = Color(0xFF320921),
        trActive = Color(0xFFB799C7), trIdle = Color(0xFF6B4474),
        textEcho = Color(0xFFE0503A)
    )

    /** Логотип Esfeer: почти чёрный фон, кремовая надпись, тепловая шкала красный → жёлтый → зелёный → голубой → синий. */
    val esfeer = Colorway(
        key = "esfeer", label = "Esfeer",
        bg = Color(0xFF0D0D0B), surface = Color(0xFF171614),
        text = Color(0xFFECD3AC), textDim = Color(0xFF9E9279), textFaint = Color(0xFF625B4C),
        accent = Color(0xFFFB851C), accent2 = Color(0xFF14B4C8), danger = Color(0xFFF23A1E),
        line = Color(0x1FECD3AC), lineSoft = Color(0x14ECD3AC), lineStrong = Color(0x2EECD3AC),
        inset = Color(0xFF070706), knob = Color(0xFF2B2926), track = Color(0xFF3B3833), tile = Color(0xFF1F1D1A),
        ink = Color(0xFFF6E6C4),
        // от playhead к краю: красный → жёлтый → голубой → синий (между ними сами выходят оранжевый и зелёный)
        echo = listOf(Color(0xFFF23A1E), Color(0xFFF7D13B), Color(0xFF0CCAD4), Color(0xFF1B6BF0)),
        echoFade = Color(0x001B6BF0),
        stripe = listOf(Color(0xFF1B6BF0), Color(0xFF0CCAD4), Color(0xFFF7D13B), Color(0xFFF23A1E)),
        grainTop = Color(0xFFFB9A1E), grainBottom = Color(0xFF14A9E8),
        artTop = Color(0xFF9C3418), artBottom = Color(0xFF0E2F70),
        trActive = Color(0xFF3FD0DC), trIdle = Color(0xFF3E6670),
        textEcho = Color(0xFFF23A1E)
    )

    /** Чёрно-белая геометрия: песок Хладни и оп-арт. */
    val chladni = Colorway(
        key = "chladni", label = "Хладни",
        bg = Color(0xFF000000), surface = Color(0xFF0E0E0E),
        text = Color(0xFFF2F2F2), textDim = Color(0xFF9A9A9A), textFaint = Color(0xFF5E5E5E),
        accent = Color(0xFFFFFFFF), accent2 = Color(0xFF6E6E6E), danger = Color(0xFFFFFFFF),
        line = Color(0x33FFFFFF), lineSoft = Color(0x1FFFFFFF), lineStrong = Color(0x66FFFFFF),
        inset = Color(0xFF000000), knob = Color(0xFF222222), track = Color(0xFF333333), tile = Color(0xFF161616),
        ink = Color(0xFFFFFFFF),
        echo = listOf(Color(0xFFFFFFFF), Color(0xFFCFCFCF), Color(0xFF8F8F8F), Color(0xFF4F4F4F)),
        echoFade = Color(0x00000000),
        stripe = listOf(Color(0xFFFFFFFF), Color(0xFFAAAAAA), Color(0xFF555555)),
        grainTop = Color(0xFFFFFFFF), grainBottom = Color(0xFF777777),
        artTop = Color(0xFF444444), artBottom = Color(0xFF000000),
        trActive = Color(0xFFFFFFFF), trIdle = Color(0xFF666666),
        textEcho = Color(0xFF6E6E6E)
    )

    /** Чашки Петри: светящиеся пятна на чёрном. */
    val petri = Colorway(
        key = "petri", label = "Петри",
        bg = Color(0xFF030407), surface = Color(0xFF0D1118),
        text = Color(0xFFE6F4FA), textDim = Color(0xFF8399B0), textFaint = Color(0xFF55657A),
        accent = Color(0xFF22D3EE), accent2 = Color(0xFFF0489C), danger = Color(0xFFFF5A24),
        line = Color(0x2622D3EE), lineSoft = Color(0x1A22D3EE), lineStrong = Color(0x4022D3EE),
        inset = Color(0xFF000000), knob = Color(0xFF16202C), track = Color(0xFF233044), tile = Color(0xFF111824),
        ink = Color(0xFF8FFBE6),
        echo = listOf(Color(0xFFFF5A24), Color(0xFFF0489C), Color(0xFF2447E8), Color(0xFF22D3EE)),
        echoFade = Color(0x0022D3EE),
        stripe = listOf(Color(0xFF2447E8), Color(0xFF22D3EE), Color(0xFFF0489C), Color(0xFFFF5A24)),
        grainTop = Color(0xFF8FFBE6), grainBottom = Color(0xFF2447E8),
        artTop = Color(0xFF2447E8), artBottom = Color(0xFF05102E),
        trActive = Color(0xFF8FFBE6), trIdle = Color(0xFF3E6B78),
        textEcho = Color(0xFFF0489C)
    )

    /** Плакат-гравюра: пыльная чернота и киноварь. */
    val gravure = Colorway(
        key = "gravure", label = "Гравюра",
        bg = Color(0xFF1B1A1A), surface = Color(0xFF242121),
        text = Color(0xFFFF3A18), textDim = Color(0xFFD0391F), textFaint = Color(0xFF8A2E20),
        accent = Color(0xFFFF2A08), accent2 = Color(0xFF6A1608),
        line = Color(0x33FF2A08), lineSoft = Color(0x1FFF2A08), lineStrong = Color(0x66FF2A08),
        inset = Color(0xFF121111), knob = Color(0xFF2A2424), track = Color(0xFF3E221E), tile = Color(0xFF2B1A17),
        ink = Color(0xFFFF2A08),
        echo = listOf(Color(0xFFFF2A08), Color(0xFFFF5A14), Color(0xFFB81C06), Color(0xFF5A1408)),
        echoFade = Color(0x005A1408),
        stripe = listOf(Color(0xFFFF2A08), Color(0xFFF4E7D3), Color(0xFF7A1C0C)),
        grainTop = Color(0xFFFF2A08), grainBottom = Color(0xFFF6B21A),
        artTop = Color(0xFFFF2A08), artBottom = Color(0xFF1B1A1A),
        trActive = Color(0xFFF2E6D8), trIdle = Color(0xFF7A5048),
        textEcho = Color(0xFF7A1C0C)
    )

    val magic = Colorway(
        key = "magic", label = "Магия", light = true,
        bg = Color(0xFFEDE6C6), surface = Color(0xFFF6F1DA), text = Color(0xFF2E2830), textDim = Color(0xFF5B3CB0), textFaint = Color(0xFF8D7FB0),
        accent = Color(0xFF7C4DE8), accent2 = Color(0xFF2E2830), danger = Color(0xFFC9271C),
        line = Color(0x332E2830), lineSoft = Color(0x1F2E2830), lineStrong = Color(0x772E2830),
        inset = Color(0xFFE2DAB6), knob = Color(0xFFCFC4E8), track = Color(0xFFC9BDD9), tile = Color(0xFFDDD3EE), ink = Color(0xFF2E2830),
        echo = listOf(Color(0xFF2E2830), Color(0xFF7C4DE8), Color(0xFFA78BFA), Color(0xFFC4B0F5)), echoFade = Color(0x00C4B0F5),
        stripe = listOf(Color(0xFF7C4DE8), Color(0xFF2E2830), Color(0xFFC4B0F5)),
        grainTop = Color(0xFF7C4DE8), grainBottom = Color(0xFF2E2830), artTop = Color(0xFF8B5CF6), artBottom = Color(0xFF2E2830),
        trActive = Color(0xFF5B3CB0), trIdle = Color(0xFF8D7FB0), textEcho = Color(0xFF7C4DE8)
    )

    val cutout = Colorway(
        key = "cutout", label = "Вырезки", light = true,
        bg = Color(0xFFF2EFEA), surface = Color(0xFFFAF8F5), text = Color(0xFF17141A), textDim = Color(0xFF8A3A33), textFaint = Color(0xFFA7807C),
        accent = Color(0xFFE5372B), accent2 = Color(0xFF17141A), danger = Color(0xFFC9271C),
        line = Color(0x33E5372B), lineSoft = Color(0x1FE5372B), lineStrong = Color(0x77E5372B),
        inset = Color(0xFFE9E4DD), knob = Color(0xFFF3C9C4), track = Color(0xFFE3CFCB), tile = Color(0xFFF0DDDA), ink = Color(0xFF17141A),
        echo = listOf(Color(0xFF17141A), Color(0xFFE5372B), Color(0xFFF07A6E), Color(0xFFF6C3BD)), echoFade = Color(0x00F6C3BD),
        stripe = listOf(Color(0xFFE5372B), Color(0xFF17141A), Color(0xFFF6C3BD)),
        grainTop = Color(0xFFE5372B), grainBottom = Color(0xFF17141A), artTop = Color(0xFFE5372B), artBottom = Color(0xFF17141A),
        trActive = Color(0xFF8A3A33), trIdle = Color(0xFFA7807C), textEcho = Color(0xFFE5372B)
    )

    /** Плакат «Рыбы» (Нептун, морская волна): графит с зерном, бирюза, фиолет и розовые искры. */
    val pisces = Colorway(
        key = "pisces", label = "Рыбы",
        bg = Color(0xFF1C1B21), surface = Color(0xFF26242E),
        text = Color(0xFF86DCD0), textDim = Color(0xFF9279D0), textFaint = Color(0xFF5C4F86),
        accent = Color(0xFF7FE0D2), accent2 = Color(0xFF7A56D0), danger = Color(0xFFE88AC8),
        line = Color(0x337FE0D2), lineSoft = Color(0x1F7FE0D2), lineStrong = Color(0x667FE0D2),
        inset = Color(0xFF131217), knob = Color(0xFF332E44), track = Color(0xFF473F66), tile = Color(0xFF2A2638),
        ink = Color(0xFFC4F6EC),
        echo = listOf(Color(0xFFBDF4EA), Color(0xFF6ED8C9), Color(0xFF7B58D4), Color(0xFF4A2F96)), echoFade = Color(0x004A2F96),
        stripe = listOf(Color(0xFF6ED8C9), Color(0xFF7B58D4), Color(0xFFE88AC8)),
        grainTop = Color(0xFF8DE6D8), grainBottom = Color(0xFF6A48C0),
        artTop = Color(0xFF7A56D0), artBottom = Color(0xFF1C1B21),
        trActive = Color(0xFF9CE8DB), trIdle = Color(0xFF5F5780),
        textEcho = Color(0xFF7A56D0)
    )

    /** Плакат «Медуза»: чёрная зелень, яркий зелёный, светло-серая бумага плашки. */
    val medusa = Colorway(
        key = "medusa", label = "Медуза",
        bg = Color(0xFF0A120A), surface = Color(0xFF121D10),
        text = Color(0xFFDAD7CE), textDim = Color(0xFF8DB36A), textFaint = Color(0xFF4F6B3A),
        accent = Color(0xFF6DB82E), accent2 = Color(0xFF3F8A1C), danger = Color(0xFFDAD7CE),
        line = Color(0x336DB82E), lineSoft = Color(0x1F6DB82E), lineStrong = Color(0x666DB82E),
        inset = Color(0xFF050A05), knob = Color(0xFF1E3016), track = Color(0xFF2E4A21), tile = Color(0xFF16240F),
        ink = Color(0xFFE6E3D8),
        echo = listOf(Color(0xFFDDE8C0), Color(0xFF8CC24A), Color(0xFF3F7D1C), Color(0xFF1B3910)), echoFade = Color(0x001B3910),
        stripe = listOf(Color(0xFF6DB82E), Color(0xFFDAD7CE), Color(0xFF3F7D1C)),
        grainTop = Color(0xFFA3D464), grainBottom = Color(0xFF1F4010),
        artTop = Color(0xFF3F7D1C), artBottom = Color(0xFF0A120A),
        trActive = Color(0xFFB9DC8C), trIdle = Color(0xFF4F6B3A),
        textEcho = Color(0xFF3F7D1C)
    )

    /** Плакат «Кали»: индиго, костяной белый, чернильная тень. */
    val kali = Colorway(
        key = "kali", label = "Кали",
        bg = Color(0xFF22405D), surface = Color(0xFF1A3048),
        text = Color(0xFFE4E3DD), textDim = Color(0xFF9FB4C2), textFaint = Color(0xFF6C879B),
        accent = Color(0xFFE4E3DD), accent2 = Color(0xFF0F1826), danger = Color(0xFFF4F1E8),
        line = Color(0x33E4E3DD), lineSoft = Color(0x1FE4E3DD), lineStrong = Color(0x66E4E3DD),
        inset = Color(0xFF14263A), knob = Color(0xFF2F5274), track = Color(0xFF3F6484), tile = Color(0xFF1C344E),
        ink = Color(0xFFF1F0EA),
        echo = listOf(Color(0xFFE9E8E2), Color(0xFF9FB4C2), Color(0xFF6C8BA3), Color(0xFF111824)), echoFade = Color(0x00111824),
        stripe = listOf(Color(0xFFE4E3DD), Color(0xFF9FB4C2), Color(0xFF5D7F99)),
        grainTop = Color(0xFFF1F0EA), grainBottom = Color(0xFF7D939E),
        artTop = Color(0xFF5F737E), artBottom = Color(0xFF11141C),
        trActive = Color(0xFFBFD0DA), trIdle = Color(0xFF6C879B),
        textEcho = Color(0xFF0F1826)
    )

    /** Плакат «Михаил»: уголь, синяя гравюра и светло-жёлтые буквы. */
    val michael = Colorway(
        key = "michael", label = "Михаил",
        bg = Color(0xFF1C1A1D), surface = Color(0xFF232630),
        text = Color(0xFFF1DE9C), textDim = Color(0xFF7FA3C8), textFaint = Color(0xFF4C6785),
        accent = Color(0xFFF1DE9C), accent2 = Color(0xFF4F7CAC), danger = Color(0xFFF0A56A),
        line = Color(0x33F1DE9C), lineSoft = Color(0x1FF1DE9C), lineStrong = Color(0x66F1DE9C),
        inset = Color(0xFF131214), knob = Color(0xFF303C4E), track = Color(0xFF3C4C64), tile = Color(0xFF252C38),
        ink = Color(0xFFF8E6A6),
        echo = listOf(Color(0xFFBFD8F0), Color(0xFF6F98C4), Color(0xFF4F7CAC), Color(0xFF243A56)), echoFade = Color(0x00243A56),
        stripe = listOf(Color(0xFFF1DE9C), Color(0xFF7FA3C8), Color(0xFF4F7CAC)),
        grainTop = Color(0xFFF1DE9C), grainBottom = Color(0xFF4F7CAC),
        artTop = Color(0xFF4F7CAC), artBottom = Color(0xFF1C1A1D),
        trActive = Color(0xFFA9CBE8), trIdle = Color(0xFF4C6785),
        textEcho = Color(0xFF4F7CAC)
    )

    /** Гравюры Гюстава Доре: угольная бумага и серебристый штрих. */
    val dore = Colorway(
        key = "dore", label = "Доре",
        bg = Color(0xFF141413), surface = Color(0xFF201F1D),
        text = Color(0xFFDEDBD2), textDim = Color(0xFF99958C), textFaint = Color(0xFF5E5B55),
        accent = Color(0xFFE9E6DD), accent2 = Color(0xFF6B675F), danger = Color(0xFFF4F1E8),
        line = Color(0x33DEDBD2), lineSoft = Color(0x1FDEDBD2), lineStrong = Color(0x66DEDBD2),
        inset = Color(0xFF0A0A09), knob = Color(0xFF2C2B28), track = Color(0xFF45423E), tile = Color(0xFF242320),
        ink = Color(0xFFF2EFE6),
        echo = listOf(Color(0xFFF2EFE6), Color(0xFFBDB9B0), Color(0xFF7C786F), Color(0xFF3A3834)), echoFade = Color(0x003A3834),
        stripe = listOf(Color(0xFF6B675F), Color(0xFFF2EFE6), Color(0xFF6B675F)),
        grainTop = Color(0xFFF2EFE6), grainBottom = Color(0xFF6B675F),
        artTop = Color(0xFF55524C), artBottom = Color(0xFF0A0A09),
        trActive = Color(0xFFBDB9B0), trIdle = Color(0xFF5E5B55),
        textEcho = Color(0xFF6B675F)
    )

    /** Замок: угольный фон, киноварь и олива, как на архивных гравюрах руин. */
    val castle = Colorway(
        key = "castle", label = "Замок",
        bg = Color(0xFF181816), surface = Color(0xFF22211E),
        text = Color(0xFFECE4D6), textDim = Color(0xFFA39A88), textFaint = Color(0xFF625C4E),
        accent = Color(0xFFE5533A), accent2 = Color(0xFF7F8260),
        line = Color(0x2EECE4D6), lineSoft = Color(0x1AECE4D6), lineStrong = Color(0x52ECE4D6),
        inset = Color(0xFF101010), knob = Color(0xFF2B2925), track = Color(0xFF3C382F), tile = Color(0xFF26231F),
        ink = Color(0xFFE3EBB8),
        echo = listOf(Color(0xFFF06A45), Color(0xFFD0563E), Color(0xFF8A5A3E), Color(0xFF4A4A38)),
        echoFade = Color(0x004A4A38),
        stripe = listOf(Color(0xFFB8452E), Color(0xFFE5533A), Color(0xFFE3EBB8)),
        grainTop = Color(0xFFE5533A), grainBottom = Color(0xFF6F7352),
        artTop = Color(0xFFC2452F), artBottom = Color(0xFF1C1C18),
        trActive = Color(0xFFD8C9A0), trIdle = Color(0xFF6F6A58),
        textEcho = Color(0xFF7B7D5A)
    )

    /** Руины: чёрно-зелёная ночь, розовый и фиолетовый, как на плакатах «сад руин». */
    val ruins = Colorway(
        key = "ruins", label = "Руины",
        bg = Color(0xFF0A110D), surface = Color(0xFF121B15),
        text = Color(0xFFF0D9EA), textDim = Color(0xFFA98CA4), textFaint = Color(0xFF6B5868),
        accent = Color(0xFFF2A0D2), accent2 = Color(0xFF7A5CE0), danger = Color(0xFFFF5A6E),
        line = Color(0x33F2A0D2), lineSoft = Color(0x1FF2A0D2), lineStrong = Color(0x66F2A0D2),
        inset = Color(0xFF060A07), knob = Color(0xFF1D2A22), track = Color(0xFF2D3B31), tile = Color(0xFF16221A),
        ink = Color(0xFFFAD2EE),
        echo = listOf(Color(0xFFF2A0D2), Color(0xFFC06AE0), Color(0xFF6746AD), Color(0xFF2E3262)),
        echoFade = Color(0x002E3262),
        stripe = listOf(Color(0xFF6746AD), Color(0xFFC06AE0), Color(0xFFF2A0D2)),
        grainTop = Color(0xFFF2A0D2), grainBottom = Color(0xFF6746AD),
        artTop = Color(0xFF6746AD), artBottom = Color(0xFF0A110D),
        trActive = Color(0xFFB5D99C), trIdle = Color(0xFF5E7A5A),
        textEcho = Color(0xFF7A5CE0)
    )

    /** Зелёный рыцарь: чёрный, кислотно-зелёный растр и коралловый, как на афишах-гравюрах. */
    val greenknight = Colorway(
        key = "greenknight", label = "Зелёный рыцарь",
        bg = Color(0xFF111210), surface = Color(0xFF1B1D18),
        text = Color(0xFFD9E2B8), textDim = Color(0xFF8D9A66), textFaint = Color(0xFF566040),
        accent = Color(0xFF9FD233), accent2 = Color(0xFFE0614A), danger = Color(0xFFE0614A),
        line = Color(0x339FD233), lineSoft = Color(0x1F9FD233), lineStrong = Color(0x669FD233),
        inset = Color(0xFF0A0B09), knob = Color(0xFF262A1E), track = Color(0xFF363D28), tile = Color(0xFF1D2117),
        ink = Color(0xFFC5E86C),
        echo = listOf(Color(0xFFE8785C), Color(0xFFB8DC4A), Color(0xFF6E9A2E), Color(0xFF2B4A22)),
        echoFade = Color(0x002B4A22),
        stripe = listOf(Color(0xFF2B4A22), Color(0xFF9FD233), Color(0xFFE8785C)),
        grainTop = Color(0xFFB8DC4A), grainBottom = Color(0xFFE0614A),
        artTop = Color(0xFF3E5A22), artBottom = Color(0xFF0F100E),
        trActive = Color(0xFFE8785C), trIdle = Color(0xFF6F4A3F),
        textEcho = Color(0xFFC9553E)
    )

    /**
     * Mayhem, оранжевая: оранжевый с листа букв (#F94B2A) на чёрной бумаге. Зерно бумаги добавляет MayhemPaper.kt
     * (в среднем +9 к фону), поэтому сам фон взят почти чёрным, а получается ≈ #111010.
     */
    val mayhemRed = Colorway(
        key = "mayhem_red", label = "Mayhem · Оранж",
        bg = Color(0xFF080707), surface = Color(0xFF1A1514),
        text = Color(0xFFF94B2A), textDim = Color(0xFFC23C22), textFaint = Color(0xFF7A2716),
        accent = Color(0xFFF94B2A), accent2 = Color(0xFF8C2A17), danger = Color(0xFFF1E4D3),
        line = Color(0x33F94B2A), lineSoft = Color(0x1FF94B2A), lineStrong = Color(0x66F94B2A),
        inset = Color(0xFF040303), knob = Color(0xFF261B18), track = Color(0xFF3B2019), tile = Color(0xFF1F1614),
        ink = Color(0xFFFF6A44),
        echo = listOf(Color(0xFFFF6A44), Color(0xFFF94B2A), Color(0xFFA3321C), Color(0xFF5A2117)),
        echoFade = Color(0x005A2117),
        stripe = listOf(Color(0xFFF94B2A), Color(0xFFF1E4D3), Color(0xFF8C2A17)),
        grainTop = Color(0xFFFF6A44), grainBottom = Color(0xFF8E2F1B),
        artTop = Color(0xFFF94B2A), artBottom = Color(0xFF080707),
        trActive = Color(0xFFF1E4D3), trIdle = Color(0xFF7A2716),
        textEcho = Color(0xFF8C2D19)
    )

    /**
     * Mayhem, серая: серые с обложек (светлые #D5D5D5–#E4E6E6, бумага #C4C6C7, тёмные #5F6160 и #353735) на тёмно-сером.
     * Зерно добавляет MayhemPaper.kt (+11 к фону), поэтому сам фон #212121, а получается ≈ #2C2C2C, как тёмное на лицевой стороне.
     */
    val mayhemBw = Colorway(
        key = "mayhem_bw", label = "Mayhem · Серая",
        bg = Color(0xFF212121), surface = Color(0xFF333433),
        text = Color(0xFFD5D5D5), textDim = Color(0xFF9B9C9C), textFaint = Color(0xFF5F6160),
        accent = Color(0xFFE4E6E6), accent2 = Color(0xFF6E706F), danger = Color(0xFFFFFFFF),
        line = Color(0x33E4E6E6), lineSoft = Color(0x1FE4E6E6), lineStrong = Color(0x73E4E6E6),
        inset = Color(0xFF161616), knob = Color(0xFF3C3D3C), track = Color(0xFF4A4C4B), tile = Color(0xFF2B2C2B),
        ink = Color(0xFFF0F0F0),
        echo = listOf(Color(0xFFE4E6E6), Color(0xFFC4C6C7), Color(0xFF8E9090), Color(0xFF5F6160)),
        echoFade = Color(0x005F6160),
        stripe = listOf(Color(0xFFE4E6E6), Color(0xFF9B9C9C), Color(0xFF5F6160)),
        grainTop = Color(0xFFE4E6E6), grainBottom = Color(0xFF6E706F),
        artTop = Color(0xFF5F6160), artBottom = Color(0xFF212121),
        trActive = Color(0xFFFFFFFF), trIdle = Color(0xFF6A6C6B),
        textEcho = Color(0xFF6A6C6B)
    )

    /** Однобитный плакат: чёрное, белое и дизеринг. */
    val knight = Colorway(
        key = "knight", label = "Рыцарь",
        bg = Color(0xFF000000), surface = Color(0xFF0E0E0E),
        text = Color(0xFFF2F2F2), textDim = Color(0xFFA8A8A8), textFaint = Color(0xFF6A6A6A),
        accent = Color(0xFFFFFFFF), accent2 = Color(0xFF7A7A7A), danger = Color(0xFFFFFFFF),
        line = Color(0x40FFFFFF), lineSoft = Color(0x26FFFFFF), lineStrong = Color(0x80FFFFFF),
        inset = Color(0xFF000000), knob = Color(0xFF222222), track = Color(0xFF444444), tile = Color(0xFF151515),
        ink = Color(0xFFFFFFFF),
        echo = listOf(Color(0xFFFFFFFF), Color(0xFFBBBBBB), Color(0xFF777777), Color(0xFF333333)), echoFade = Color(0x00333333),
        stripe = listOf(Color(0xFFFFFFFF), Color(0xFF888888), Color(0xFFFFFFFF)),
        grainTop = Color(0xFFFFFFFF), grainBottom = Color(0xFF888888),
        artTop = Color(0xFF555555), artBottom = Color(0xFF000000),
        trActive = Color(0xFFBBBBBB), trIdle = Color(0xFF555555),
        textEcho = Color(0xFF666666)
    )

    // ───── темы по картинкам (набор «Прямо с постеров»): у каждой свой цвет, волна, громкость, текст, шрифт и обложки ─────

    /** Радужные хромированные формы на чёрном: жёлтый, зелёный, голубой, фиолетовый. */
    val prism = Colorway(
        key = "prism", label = "Призма",
        bg = Color(0xFF020504), surface = Color(0xFF0B1210),
        text = Color(0xFFE9F5EC), textDim = Color(0xFF7FA095), textFaint = Color(0xFF486157),
        accent = Color(0xFFF2D84A), accent2 = Color(0xFF1AB4E8), danger = Color(0xFFF2751E),
        line = Color(0x2661F2C0), lineSoft = Color(0x1A61F2C0), lineStrong = Color(0x4061F2C0),
        inset = Color(0xFF000000), knob = Color(0xFF14201D), track = Color(0xFF223632), tile = Color(0xFF0F1A17),
        ink = Color(0xFFEFFFEA),
        echo = listOf(Color(0xFFF6E35C), Color(0xFF5BE06A), Color(0xFF1AB4E8), Color(0xFF6A3BE8)),
        echoFade = Color(0x006A3BE8),
        stripe = listOf(Color(0xFF6A3BE8), Color(0xFF1AB4E8), Color(0xFF5BE06A), Color(0xFFF2D84A), Color(0xFFF2751E)),
        grainTop = Color(0xFFC4F56A), grainBottom = Color(0xFF3B4BE8),
        artTop = Color(0xFF1B6A5E), artBottom = Color(0xFF060A12),
        trActive = Color(0xFF7EE8A8), trIdle = Color(0xFF3F6A5E),
        textEcho = Color(0xFF1AB4E8)
    )

    /** Гранж-текстуры: красный, кость, медь и грязная бирюза на чёрном. */
    val grunge = Colorway(
        key = "grunge", label = "Гранж",
        bg = Color(0xFF0B0908), surface = Color(0xFF161211),
        text = Color(0xFFEFE8E0), textDim = Color(0xFF9C9088), textFaint = Color(0xFF615851),
        accent = Color(0xFFF2502C), accent2 = Color(0xFF8FB9BC), danger = Color(0xFFFF2E1F),
        line = Color(0x26EFE8E0), lineSoft = Color(0x1AEFE8E0), lineStrong = Color(0x40EFE8E0),
        inset = Color(0xFF060504), knob = Color(0xFF2A2321), track = Color(0xFF3B322F), tile = Color(0xFF211B19),
        ink = Color(0xFFF3EDE4),
        echo = listOf(Color(0xFFF3EDE4), Color(0xFFF2502C), Color(0xFFB5361E), Color(0xFF3C1E1C)),
        echoFade = Color(0x003C1E1C),
        stripe = listOf(Color(0xFF3C1E1C), Color(0xFFB5361E), Color(0xFFF2502C), Color(0xFFF3EDE4)),
        grainTop = Color(0xFFE8E0D4), grainBottom = Color(0xFFA8321C),
        artTop = Color(0xFF7A2E20), artBottom = Color(0xFF0B0908),
        trActive = Color(0xFFE8B8A0), trIdle = Color(0xFF6A524A),
        textEcho = Color(0xFF8FB9BC)
    )

    /** Жидкая нефтяная плёнка: неоновые разводы на чёрном. */
    val oil = Colorway(
        key = "oil", label = "Нефть",
        bg = Color(0xFF05050A), surface = Color(0xFF0F0F1A),
        text = Color(0xFFF4F1FF), textDim = Color(0xFF9A94C8), textFaint = Color(0xFF5A557E),
        accent = Color(0xFFFF54B0), accent2 = Color(0xFF35E6D0), danger = Color(0xFFFF7A1A),
        line = Color(0x2635E6D0), lineSoft = Color(0x1A35E6D0), lineStrong = Color(0x4035E6D0),
        inset = Color(0xFF020206), knob = Color(0xFF1A1A2C), track = Color(0xFF2B2B46), tile = Color(0xFF13132A),
        ink = Color(0xFFFFFFFF),
        echo = listOf(Color(0xFFFFD23F), Color(0xFFFF4FA8), Color(0xFF7B3CFF), Color(0xFF19C8FF)),
        echoFade = Color(0x0019C8FF),
        stripe = listOf(Color(0xFF19C8FF), Color(0xFF7B3CFF), Color(0xFFFF4FA8), Color(0xFFFFD23F), Color(0xFF35E6D0)),
        grainTop = Color(0xFF3DF2C0), grainBottom = Color(0xFF7B3CFF),
        artTop = Color(0xFF7B3CFF), artBottom = Color(0xFF0A0814),
        trActive = Color(0xFF66F0D2), trIdle = Color(0xFF4A4676),
        textEcho = Color(0xFF35E6D0)
    )

    /** Тонер: красная бумага и чёрная краска ксерокса. Светлая тема, как отпечаток. */
    val toner = Colorway(
        key = "toner", label = "Тонер", light = true,
        bg = Color(0xFFF04040), surface = Color(0xFFE23636),
        text = Color(0xFF150F0F), textDim = Color(0xFF4A1614), textFaint = Color(0xFF7A2A28),
        accent = Color(0xFF150F0F), accent2 = Color(0xFFFFD0C8), danger = Color(0xFF150F0F),
        line = Color(0x40150F0F), lineSoft = Color(0x26150F0F), lineStrong = Color(0x66150F0F),
        inset = Color(0xFFD02E2E), knob = Color(0xFF150F0F), track = Color(0xFFA52424), tile = Color(0xFFD43434),
        ink = Color(0xFF150F0F),
        echo = listOf(Color(0xFF150F0F), Color(0xFF4A1210), Color(0xFFB52A28), Color(0xFFF04040)),
        echoFade = Color(0x00F04040),
        stripe = listOf(Color(0xFF150F0F), Color(0xFF7A1614), Color(0xFFFFD0C8)),
        grainTop = Color(0xFF150F0F), grainBottom = Color(0xFFB52A28),
        artTop = Color(0xFF150F0F), artBottom = Color(0xFFF04040),
        trActive = Color(0xFF150F0F), trIdle = Color(0xFF8A2C2A),
        textEcho = Color(0xFFFFD0C8)
    )

    /** Светодиодная матрица: графит, лайм и электрик-синий. */
    val matrix = Colorway(
        key = "matrix", label = "Матрица",
        bg = Color(0xFF1A1A1A), surface = Color(0xFF242424),
        text = Color(0xFFD6F73C), textDim = Color(0xFF93A94C), textFaint = Color(0xFF5C6A33),
        accent = Color(0xFFC6F62B), accent2 = Color(0xFF2B4FE6), danger = Color(0xFFFF4A3C),
        line = Color(0x26C6F62B), lineSoft = Color(0x1AC6F62B), lineStrong = Color(0x40C6F62B),
        inset = Color(0xFF111111), knob = Color(0xFF2E2E2E), track = Color(0xFF3C4126), tile = Color(0xFF282B1E),
        ink = Color(0xFFD6F73C),
        echo = listOf(Color(0xFFC6F62B), Color(0xFF7FD936), Color(0xFF2B4FE6), Color(0xFF1B2FA8)),
        echoFade = Color(0x001B2FA8),
        stripe = listOf(Color(0xFF1B2FA8), Color(0xFF2B4FE6), Color(0xFF7FD936), Color(0xFFC6F62B)),
        grainTop = Color(0xFFC6F62B), grainBottom = Color(0xFF2B4FE6),
        artTop = Color(0xFF2B4FE6), artBottom = Color(0xFF1A1A1A),
        trActive = Color(0xFFC6F62B), trIdle = Color(0xFF566A22),
        textEcho = Color(0xFF2B4FE6)
    )

    /** Дизеринг: тёмно-синяя пиксельная каша с коралловыми вспышками. */
    val dither = Colorway(
        key = "dither", label = "Дизеринг",
        bg = Color(0xFF0B0C26), surface = Color(0xFF14163A),
        text = Color(0xFFDDE2FF), textDim = Color(0xFF8A92D8), textFaint = Color(0xFF555C9C),
        accent = Color(0xFFFF5148), accent2 = Color(0xFF4FD6E0), danger = Color(0xFFFF5148),
        line = Color(0x268A92D8), lineSoft = Color(0x1A8A92D8), lineStrong = Color(0x408A92D8),
        inset = Color(0xFF070820), knob = Color(0xFF1E2150), track = Color(0xFF2D3278), tile = Color(0xFF1A1D4A),
        ink = Color(0xFFCFE8FF),
        echo = listOf(Color(0xFFFF5148), Color(0xFF5A63E8), Color(0xFF3D3FA8), Color(0xFF1A1C5A)),
        echoFade = Color(0x001A1C5A),
        stripe = listOf(Color(0xFF1A1C5A), Color(0xFF5A63E8), Color(0xFF4FD6E0), Color(0xFFFF5148)),
        grainTop = Color(0xFF4FD6E0), grainBottom = Color(0xFFFF5148),
        artTop = Color(0xFF3D3FA8), artBottom = Color(0xFF0B0C26),
        trActive = Color(0xFF7FE0EA), trIdle = Color(0xFF4A4F96),
        textEcho = Color(0xFF4FD6E0)
    )

    /** Глитч: вертикальные сбои розового, оранжевого и сиреневого на чёрном. */
    val glitch = Colorway(
        key = "glitch", label = "Глитч",
        bg = Color(0xFF070607), surface = Color(0xFF151014),
        text = Color(0xFFFFE9E0), textDim = Color(0xFFC79AA6), textFaint = Color(0xFF7A5A66),
        accent = Color(0xFFFF7A12), accent2 = Color(0xFFE0407E), danger = Color(0xFFFF3B5C),
        line = Color(0x26FFB347), lineSoft = Color(0x1AFFB347), lineStrong = Color(0x40FFB347),
        inset = Color(0xFF030203), knob = Color(0xFF24161C), track = Color(0xFF3A2430), tile = Color(0xFF1E1218),
        ink = Color(0xFFFFE9E0),
        echo = listOf(Color(0xFFFF7A12), Color(0xFFF0407A), Color(0xFFB85CC4), Color(0xFF5B2A6E)),
        echoFade = Color(0x005B2A6E),
        stripe = listOf(Color(0xFF5B2A6E), Color(0xFFB85CC4), Color(0xFFF0407A), Color(0xFFFF7A12)),
        grainTop = Color(0xFFFFB347), grainBottom = Color(0xFFC03A8C),
        artTop = Color(0xFFF0407A), artBottom = Color(0xFF070607),
        trActive = Color(0xFFFFA25C), trIdle = Color(0xFF7A4A5E),
        textEcho = Color(0xFFF0407A)
    )

    /** Листья: мятные клетки с голубым ободком и мальвовой сердцевиной на чёрном. */
    val leaf = Colorway(
        key = "leaf", label = "Листья",
        bg = Color(0xFF040806), surface = Color(0xFF0D1512),
        text = Color(0xFFD8F7EA), textDim = Color(0xFF7FB5A0), textFaint = Color(0xFF4E7A6C),
        accent = Color(0xFF7CE3B8), accent2 = Color(0xFFB26A94), danger = Color(0xFFE0607A),
        line = Color(0x267CE3B8), lineSoft = Color(0x1A7CE3B8), lineStrong = Color(0x407CE3B8),
        inset = Color(0xFF020403), knob = Color(0xFF14211C), track = Color(0xFF223830), tile = Color(0xFF101B17),
        ink = Color(0xFFD8F7EA),
        echo = listOf(Color(0xFFB26A94), Color(0xFF5BA8D8), Color(0xFF68D7AE), Color(0xFF2F8F78)),
        echoFade = Color(0x002F8F78),
        stripe = listOf(Color(0xFF2F8F78), Color(0xFF68D7AE), Color(0xFF5BA8D8), Color(0xFFB26A94)),
        grainTop = Color(0xFF7CE3B8), grainBottom = Color(0xFFB26A94),
        artTop = Color(0xFF2F8F78), artBottom = Color(0xFF040806),
        trActive = Color(0xFF7CE3B8), trIdle = Color(0xFF3E6A5C),
        textEcho = Color(0xFFB26A94)
    )

    /** Плакат «Hermit»: уголь, запёкшийся красный, выцветшее золото и стальная синь. */
    val hermit = Colorway(
        key = "hermit", label = "Отшельник",
        bg = Color(0xFF171514), surface = Color(0xFF231C1B),
        text = Color(0xFFEDE3CB), textDim = Color(0xFF6F93B3), textFaint = Color(0xFF6B625A),
        accent = Color(0xFFE7BE78), accent2 = Color(0xFF6A2C2B), danger = Color(0xFFC0554B),
        line = Color(0x33EDE3CB), lineSoft = Color(0x1FEDE3CB), lineStrong = Color(0x66EDE3CB),
        inset = Color(0xFF100E0D), knob = Color(0xFF3A2423), track = Color(0xFF5C2A29), tile = Color(0xFF291F1E),
        ink = Color(0xFFF1E6C9),
        echo = listOf(Color(0xFFEDE0C0), Color(0xFFD3AC72), Color(0xFF9A8C74), Color(0xFF5C2A29)), echoFade = Color(0x005C2A29),
        stripe = listOf(Color(0xFF5C2A29), Color(0xFFE7BE78), Color(0xFF4F7090)),
        grainTop = Color(0xFFE7BE78), grainBottom = Color(0xFF6A2C2B),
        artTop = Color(0xFF6A2C2B), artBottom = Color(0xFF171514),
        trActive = Color(0xFFD3AC72), trIdle = Color(0xFF6B625A),
        textEcho = Color(0xFF6A2C2B)
    )

    /** Неоновый вестерн: ночное небо, оранжевый песок, цветное пламя. */
    val gunslinger = hermit.copy(
        fx = "gunslinger",
        key = "gunslinger", label = "Стрелок",
        bg = Color(0xFF0B0A1C), surface = Color(0xFF17143A), inset = Color(0xFF080716),
        text = Color(0xFFF3E9FF), textDim = Color(0xFFB4AEFF), textFaint = Color(0xFF807CC0),
        accent = Color(0xFFFF7A2F), accent2 = Color(0xFF8A45FF), ink = Color(0xFFFFF3E8),
        knob = Color(0xFF2A2466), track = Color(0xFF453CA0), tile = Color(0xFF1C1848),
        echo = listOf(Color(0xFFFFD36E), Color(0xFFFF7A2A), Color(0xFFFF4D8D), Color(0xFF8A45FF)), echoFade = Color(0x008A45FF),
        stripe = listOf(Color(0xFFFF7A2A), Color(0xFFFF4D8D), Color(0xFF8A45FF)),
        grainTop = Color(0xFFFF7A2A), grainBottom = Color(0xFF8A45FF),
        artTop = Color(0xFF453CA0), artBottom = Color(0xFF0B0A1C),
        trActive = Color(0xFFFF7A2F), trIdle = Color(0xFF5B5892), textEcho = Color(0xFFF4652A)
    )

    /** Орнамент: сиреневая бумага и чёрная краска ксерокса, как на плакате «Ornamental Vectors». Светлая тема. */
    val ornament = Colorway(
        key = "ornament", label = "Орнамент", light = true,
        bg = Color(0xFFDCACEC), surface = Color(0xFFE6BEF2),
        text = Color(0xFF1D101D), textDim = Color(0xFF563F5B), textFaint = Color(0xFF86668F),
        accent = Color(0xFF1D101D), accent2 = Color(0xFF7A3FA6), danger = Color(0xFF8E1A3C),
        line = Color(0x401D101D), lineSoft = Color(0x261D101D), lineStrong = Color(0x801D101D),
        inset = Color(0xFFCB96DE), knob = Color(0xFF2A1A2E), track = Color(0xFFB680CC), tile = Color(0xFFCB98DD),
        ink = Color(0xFF120A14),
        echo = listOf(Color(0xFF1D101D), Color(0xFF3C2447), Color(0xFF6E4585), Color(0xFFA878C0)),
        echoFade = Color(0x00A878C0),
        stripe = listOf(Color(0xFF1D101D), Color(0xFF6A3A8C), Color(0xFFB07CCB)),
        grainTop = Color(0xFF1D101D), grainBottom = Color(0xFF7E4AA3),
        artTop = Color(0xFF6A3A8C), artBottom = Color(0xFF1D101D),
        trActive = Color(0xFF5A1E86), trIdle = Color(0xFF8D6C9D),
        textEcho = Color(0xFF8A4FB3)
    )

    /** Сущность · Бумага: чёрно-зелёная краска с фиолетовым крапом и красными глазами на бледной сине-серой бумаге (цвета сняты с оттиска). Светлая тема. */
    val entityPaper = Colorway(
        key = "entity_paper", label = "Сущность · Бумага", light = true,
        bg = Color(0xFFC5CDD3), surface = Color(0xFFD2D9DE),
        text = Color(0xFF0D1F10), textDim = Color(0xFF3B4A3F), textFaint = Color(0xFF6E7C78),
        accent = Color(0xFF122414), accent2 = Color(0xFF8A74E8), danger = Color(0xFFD8323F),
        line = Color(0x400D1F10), lineSoft = Color(0x260D1F10), lineStrong = Color(0x800D1F10),
        inset = Color(0xFFB7C1C9), knob = Color(0xFF9A86F0), track = Color(0xFFA9B4BD), tile = Color(0xFFB9C3CB),
        ink = Color(0xFF0A1A0C),
        echo = listOf(Color(0xFF14281A), Color(0xFF3F3A7E), Color(0xFF8A74E8), Color(0xFFB7AEEF)),
        echoFade = Color(0x00B7AEEF),
        stripe = listOf(Color(0xFF0F2312), Color(0xFF8A74E8), Color(0xFF4C3620)),
        grainTop = Color(0xFF8A74E8), grainBottom = Color(0xFF14281A),
        artTop = Color(0xFF9B8AEA), artBottom = Color(0xFF0F2312),
        trActive = Color(0xFF4B3AB5), trIdle = Color(0xFF6E7C78),
        textEcho = Color(0xFF8A74E8)
    )

    /** Сущность · VHS: розово-сиреневая печать на чёрно-зелёном, красные глаза, жёлто-зелёное свечение плёнки. */
    val entityVhs = Colorway(
        key = "entity_vhs", label = "Сущность · VHS",
        bg = Color(0xFF0A0F08), surface = Color(0xFF131A10),
        text = Color(0xFFEAB8F6), textDim = Color(0xFFA67FB3), textFaint = Color(0xFF654D6D),
        accent = Color(0xFFE7A1F3), accent2 = Color(0xFF7B4FD0), danger = Color(0xFFFF3B4A),
        line = Color(0x33E7A1F3), lineSoft = Color(0x1FE7A1F3), lineStrong = Color(0x66E7A1F3),
        inset = Color(0xFF060904), knob = Color(0xFF1E2A1A), track = Color(0xFF2C3A27), tile = Color(0xFF16200F),
        ink = Color(0xFFF6E3FB),
        echo = listOf(Color(0xFFF6E3FB), Color(0xFFE7A1F3), Color(0xFF9C6BE0), Color(0xFF3F2A7A)),
        echoFade = Color(0x003F2A7A),
        stripe = listOf(Color(0xFFC2DB63), Color(0xFFE7A1F3), Color(0xFF7B4FD0)),
        grainTop = Color(0xFFE7A1F3), grainBottom = Color(0xFFC2DB63),
        artTop = Color(0xFF7B4FD0), artBottom = Color(0xFF0A0F08),
        trActive = Color(0xFFC2DB63), trIdle = Color(0xFF5B6B3A),
        textEcho = Color(0xFF86A63C)
    )

    /** Тема «Стихии»: цвета зависят от выбранной стихии ([Look.element]), здесь — образец для списка. */
    val elements = elementColorway(Element.STORM)

    /** «Стрелок 2»: фактура из шума и живое пламя. */
    val gunslinger2 = gunslinger.copy(key = "gunslinger2", fx = "gunslinger2", label = "Стрелок 2", bg = Color(0xFF0A0920))

    /** Плакат «Fear is a Liar» (синий): ледяная дымка, тёмная скала, красные буквы и точки. */
    val fear = Colorway(
        key = "fear", label = "Страх · прибой",
        bg = Color(0xFF111E25), surface = Color(0xFF1A2F3A),
        text = Color(0xFFD6E6EC), textDim = Color(0xFF77AEC3), textFaint = Color(0xFF487C8F),
        accent = Color(0xFFF2141B), accent2 = Color(0xFF77AEC3),
        line = Color(0x3377AEC3), lineSoft = Color(0x1F77AEC3), lineStrong = Color(0x6677AEC3),
        inset = Color(0xFF0B151A), knob = Color(0xFF24404D), track = Color(0xFF2F5565), tile = Color(0xFF1F3A47),
        ink = Color(0xFFEAF4F7),
        echo = listOf(Color(0xFFFF3A3C), Color(0xFFE8F3F6), Color(0xFF77AEC3), Color(0xFF316377)), echoFade = Color(0x00316377),
        stripe = listOf(Color(0xFFF2141B), Color(0xFFE8F3F6), Color(0xFF77AEC3)),
        grainTop = Color(0xFFE8F3F6), grainBottom = Color(0xFF316377),
        artTop = Color(0xFF316377), artBottom = Color(0xFF111E25),
        trActive = Color(0xFF9CCADB), trIdle = Color(0xFF47687A),
        textEcho = Color(0xFFD51418)
    )

    /** Тот же плакат на зелёных холмах: чёрная бирюза, шалфей, красные буквы. */
    val hills = Colorway(
        key = "hills", label = "Страх · холмы",
        bg = Color(0xFF0A1B1C), surface = Color(0xFF12302F),
        text = Color(0xFFD3DDD2), textDim = Color(0xFF8FA69D), textFaint = Color(0xFF536C68),
        accent = Color(0xFFF2141B), accent2 = Color(0xFF2C8CA6),
        line = Color(0x338FA69D), lineSoft = Color(0x1F8FA69D), lineStrong = Color(0x668FA69D),
        inset = Color(0xFF061213), knob = Color(0xFF1E3B3A), track = Color(0xFF2B4D4B), tile = Color(0xFF163230),
        ink = Color(0xFFEAF0E4),
        echo = listOf(Color(0xFFFF3A3C), Color(0xFFD3DDD2), Color(0xFF607271), Color(0xFF06455C)), echoFade = Color(0x0006455C),
        stripe = listOf(Color(0xFFF2141B), Color(0xFFD3DDD2), Color(0xFF2C8CA6)),
        grainTop = Color(0xFFD3DDD2), grainBottom = Color(0xFF06455C),
        artTop = Color(0xFF06455C), artBottom = Color(0xFF0A1B1C),
        trActive = Color(0xFFB4C9B8), trIdle = Color(0xFF4F6B68),
        textEcho = Color(0xFFD51418)
    )

    /** Плакат «The Witch»: уголь с бумажным зерном, костяные буквы, светящиеся глаза в чаще. */
    val witch = Colorway(
        key = "witch", label = "Ведьма",
        bg = Color(0xFF212123), surface = Color(0xFF2C2C2F),
        text = Color(0xFFDAD9DB), textDim = Color(0xFFA4A3A8), textFaint = Color(0xFF6A6A6F),
        accent = Color(0xFFEAE8EA), accent2 = Color(0xFF77767B), danger = Color(0xFFEAE8EA),
        line = Color(0x33DAD9DB), lineSoft = Color(0x1FDAD9DB), lineStrong = Color(0x66DAD9DB),
        inset = Color(0xFF171718), knob = Color(0xFF3A3A3E), track = Color(0xFF48484D), tile = Color(0xFF2A2A2D),
        ink = Color(0xFFFFFFFF),
        echo = listOf(Color(0xFFFFFFFF), Color(0xFFDAD9DB), Color(0xFF8E8E92), Color(0xFF4A4A4E)), echoFade = Color(0x004A4A4E),
        stripe = listOf(Color(0xFFF6F4F6), Color(0xFFA5A5A6), Color(0xFF55555A)),
        grainTop = Color(0xFFE6E5E7), grainBottom = Color(0xFF55555A),
        artTop = Color(0xFF55555A), artBottom = Color(0xFF1C1C1D),
        trActive = Color(0xFFF0EFF1), trIdle = Color(0xFF6A6A6E),
        textEcho = Color(0xFF6F6F74)
    )

    /** Афиша Jessica Pratt: тёплая чернота, пыльный коралл заголовка и сиреневая линейная графика. */
    val pratt = Colorway(
        key = "pratt", label = "Пратт",
        bg = Color(0xFF1F1B1C), surface = Color(0xFF2A2527),
        text = Color(0xFFC9C6E8), textDim = Color(0xFF8D8ABD), textFaint = Color(0xFF5A5878),
        accent = Color(0xFFC0635E), accent2 = Color(0xFF7B77B5),
        line = Color(0x337B77B5), lineSoft = Color(0x1F7B77B5), lineStrong = Color(0x667B77B5),
        inset = Color(0xFF151213), knob = Color(0xFF3A3440), track = Color(0xFF4A4457), tile = Color(0xFF302B33),
        ink = Color(0xFFDAD7F4),
        echo = listOf(Color(0xFFE0817A), Color(0xFFC0635E), Color(0xFF7B77B5), Color(0xFF4C4A7A)), echoFade = Color(0x004C4A7A),
        stripe = listOf(Color(0xFFC0635E), Color(0xFF7B77B5), Color(0xFFC9C6E8)),
        grainTop = Color(0xFFB4B0E0), grainBottom = Color(0xFF5B5890),
        artTop = Color(0xFF5B5890), artBottom = Color(0xFF1F1B1C),
        trActive = Color(0xFFA9A5DA), trIdle = Color(0xFF5E5C80),
        textEcho = Color(0xFFC0635E)
    )

    /** Boards of Canada — Inferno: тёмная умбра, жёлтый, киноварь и кремовая бумага, соты. */
    val inferno = Colorway(
        key = "inferno", label = "Inferno",
        bg = Color(0xFF1A1210), surface = Color(0xFF2A1814),
        text = Color(0xFFFAEBD9), textDim = Color(0xFFCDA878), textFaint = Color(0xFF7D5F49),
        accent = Color(0xFFFAB803), accent2 = Color(0xFFD74B34), danger = Color(0xFFE8423A),
        line = Color(0x33FAEBD9), lineSoft = Color(0x1FFAEBD9), lineStrong = Color(0x66FAEBD9),
        inset = Color(0xFF120C0A), knob = Color(0xFF4A2A20), track = Color(0xFF5C3326), tile = Color(0xFF35201A),
        ink = Color(0xFFFFF3DC),
        echo = listOf(Color(0xFFFAB803), Color(0xFFF08A24), Color(0xFFD74B34), Color(0xFF7A2418)), echoFade = Color(0x007A2418),
        stripe = listOf(Color(0xFFFAB803), Color(0xFFD74B34), Color(0xFFFAEBD9)),
        grainTop = Color(0xFFFAB803), grainBottom = Color(0xFFD74B34),
        artTop = Color(0xFFD74B34), artBottom = Color(0xFF1A1210),
        trActive = Color(0xFFF2C45A), trIdle = Color(0xFF7D5F49),
        textEcho = Color(0xFFD74B34)
    )

    /** Марка: чёрный лист, белые зубцы, спектр и приборная графика. */
    val stamp = Colorway(
        key = "stamp", label = "Марка",
        bg = Color(0xFF050505), surface = Color(0xFF262221),
        text = Color(0xFFF4F1EA), textDim = Color(0xFF8E8984), textFaint = Color(0xFF5C5855),
        accent = Color(0xFFF4F1EA), accent2 = Color(0xFF4A4644), danger = Color(0xFFD9342B),
        line = Color(0x33FFFFFF), lineSoft = Color(0x1FFFFFFF), lineStrong = Color(0x66FFFFFF),
        inset = Color(0xFF000000), knob = Color(0xFF262221), track = Color(0xFF34302E), tile = Color(0xFF1A1716),
        ink = Color(0xFFF4F1EA),
        echo = listOf(Color(0xFF1E5BFF), Color(0xFFB45CF0), Color(0xFFFF4A3D), Color(0xFFFFC56B)),
        echoFade = Color(0x001E5BFF),
        stripe = listOf(Color(0xFF1E5BFF), Color(0xFFFF4A3D), Color(0xFFFFC56B)),
        grainTop = Color(0xFFFF4A3D), grainBottom = Color(0xFF1E5BFF),
        artTop = Color(0xFF1E5BFF), artBottom = Color(0xFF050505),
        trActive = Color(0xFFF4F1EA), trIdle = Color(0xFF5C5855),
        textEcho = Color(0xFF1E5BFF)
    )

    /** Только чёрный фон и белое: вместо волны катится колесо из звёзд с Z. */
    val zring = Colorway(
        key = "zring", label = "Звёзды Z",
        bg = Color(0xFF191916), surface = Color(0xFF23231F),
        text = Color(0xFFFFFFFD), textDim = Color(0xFF9A9A95), textFaint = Color(0xFF5E5E59),
        accent = Color(0xFFFFFFFD), accent2 = Color(0xFF55554F), danger = Color(0xFFFFFFFD),
        line = Color(0x26FFFFFF), lineSoft = Color(0x1AFFFFFF), lineStrong = Color(0x4DFFFFFF),
        inset = Color(0xFF121210), knob = Color(0xFF2C2C28), track = Color(0xFF3A3A35), tile = Color(0xFF23231F),
        ink = Color(0xFFFFFFFD),
        echo = listOf(Color(0xFFFFFFFD), Color(0xFFCFD3D9), Color(0xFF8D9096), Color(0xFF55585E)), echoFade = Color(0x0055585E),
        stripe = listOf(Color(0xFFFFFFFD), Color(0xFFAAB6C6), Color(0xFF55585E)),
        grainTop = Color(0xFFFFFFFD), grainBottom = Color(0xFF6A6A65),
        artTop = Color(0xFF33332E), artBottom = Color(0xFF191916),
        trActive = Color(0xFFFFFFFD), trIdle = Color(0xFF66665F),
        textEcho = Color(0xFFAAB6C6)
    )

    /** DREXCIYA: белый фон, синий #0070C0 с афиши и серый подзаголовок; вместо волны синяя фигурка как ползунок. */
    val drexciya = Colorway(
        key = DREXCIYA, label = "DREXCIYA", light = true,
        bg = Color(0xFFFFFFFF), surface = Color(0xFFF3F6F9),
        text = Color(0xFF0070C0), textDim = Color(0xFF7D838A), textFaint = Color(0xFFB4B9BF),
        accent = Color(0xFF0070C0), accent2 = Color(0xFFBBD8EE), danger = Color(0xFF0070C0),
        line = Color(0x330070C0), lineSoft = Color(0x1A0070C0), lineStrong = Color(0x660070C0),
        inset = Color(0xFFEEF2F6), knob = Color(0xFFFFFFFF), track = Color(0xFFD3DEE9), tile = Color(0xFFF3F6F9),
        ink = Color(0xFF0070C0),
        echo = listOf(Color(0xFF0070C0), Color(0xFF3D94D3), Color(0xFF8FBFE5), Color(0xFFD3E5F4)), echoFade = Color(0x00D3E5F4),
        stripe = listOf(Color(0xFF0070C0), Color(0xFF8FBFE5), Color(0xFFB4B9BF)),
        grainTop = Color(0xFF0070C0), grainBottom = Color(0xFFBBD8EE),
        artTop = Color(0xFFD3E5F4), artBottom = Color(0xFFFFFFFF),
        trActive = Color(0xFF0070C0), trIdle = Color(0xFF9AA0A7),
        textEcho = Color(0xFF8FBFE5)
    )

    /** «Gesamtkunstwerk»: чёрный фон с текстурой плёнки (GesamtFx.kt), только белое; вместо волны серп и молот как ползунок. */
    val gesamt = Colorway(
        key = GESAMT, label = "Gesamtkunstwerk",
        bg = Color(0xFF000000), surface = Color(0xFF0D0D0D),
        text = Color(0xFFFFFFFD), textDim = Color(0xFF9A9A95), textFaint = Color(0xFF5E5E59),
        accent = Color(0xFFFFFFFD), accent2 = Color(0xFF55554F), danger = Color(0xFFFFFFFD),
        line = Color(0x26FFFFFF), lineSoft = Color(0x1AFFFFFF), lineStrong = Color(0x4DFFFFFF),
        inset = Color(0xFF050505), knob = Color(0xFF161616), track = Color(0xFF2A2A2A), tile = Color(0xFF0D0D0D),
        ink = Color(0xFFFFFFFD),
        echo = listOf(Color(0xFFFFFFFD), Color(0xFFCFD3D9), Color(0xFF8D9096), Color(0xFF55585E)), echoFade = Color(0x0055585E),
        stripe = listOf(Color(0xFFFFFFFD), Color(0xFFAAB6C6), Color(0xFF55585E)),
        grainTop = Color(0xFFFFFFFD), grainBottom = Color(0xFF6A6A65),
        artTop = Color(0xFF222222), artBottom = Color(0xFF000000),
        trActive = Color(0xFFFFFFFD), trIdle = Color(0xFF66665F),
        textEcho = Color(0xFFAAB6C6)
    )

    /** «Бестиарий»: семь плакатов со зверями (лев, леопард, два коня, бабочка, ласточка, цветок). Ночная синь неба, бронза шкур, золото и красный язык. */
    val wild = Colorway(
        key = WILD, label = "Бестиарий",
        bg = Color(0xFF0A1230), surface = Color(0xFF131E45),
        text = Color(0xFFEADFCB), textDim = Color(0xFFB3A68A), textFaint = Color(0xFF6A6D82),
        accent = Color(0xFFE0A93A), accent2 = Color(0xFFB5612F), danger = Color(0xFFD12A3C),
        line = Color(0x33EADFCB), lineSoft = Color(0x1FEADFCB), lineStrong = Color(0x66EADFCB),
        inset = Color(0xFF060B20), knob = Color(0xFF22336B), track = Color(0xFF2E4283), tile = Color(0xFF17234F),
        ink = Color(0xFFFFF3D6),
        echo = listOf(Color(0xFFF0BE4A), Color(0xFFC96A31), Color(0xFFB8283A), Color(0xFF2F4FA0)), echoFade = Color(0x002F4FA0),
        stripe = listOf(Color(0xFFE0A93A), Color(0xFFB5612F), Color(0xFF3A639B)),
        grainTop = Color(0xFFE0A93A), grainBottom = Color(0xFF1F3A82),
        artTop = Color(0xFF2A4A9A), artBottom = Color(0xFF0A1230),
        trActive = Color(0xFFE8C777), trIdle = Color(0xFF5A5F78),
        textEcho = Color(0xFFB5612F)
    )

    /** «Brodinski · Brava» (по обложке альбома Brava): почти чёрный фон, красное свечение, синий разнос у текста и значков, радужные переливы в полосе. */
    val brava = Colorway(
        key = BRAVA, label = "Brodinski · Brava",
        bg = Color(0xFF08060A), surface = Color(0xFF130E14),
        text = Color(0xFFF4EEF0), textDim = Color(0xFFB1A3AC), textFaint = Color(0xFF5E5058),
        accent = Color(0xFFFF4433), accent2 = Color(0xFF3D5AFE), danger = Color(0xFFFF5A4A),
        line = Color(0x33FF4433), lineSoft = Color(0x1FFF4433), lineStrong = Color(0x66FF4433),
        inset = Color(0xFF050307), knob = Color(0xFF241519), track = Color(0xFF3A1C22), tile = Color(0xFF170F13),
        ink = Color(0xFFFF5A3C),
        echo = listOf(Color(0xFFFF5A3C), Color(0xFFFF2A1E), Color(0xFFA81A2E), Color(0xFF4A1230)), echoFade = Color(0x004A1230),
        stripe = listOf(Color(0xFFFF3B2A), Color(0xFF3D5AFE), Color(0xFFD6338E)),
        grainTop = Color(0xFFFF6A4A), grainBottom = Color(0xFF7A1631),
        artTop = Color(0xFFFF3B2A), artBottom = Color(0xFF08060A),
        trActive = Color(0xFF8FB0FF), trIdle = Color(0xFF6A4A60),
        textEcho = Color(0xFF3D5AFE)
    )

    /** Библия природы: чёрная страница и 20 плиток старинных гравюр растений, превращённых в пиксельные мозаики из значков, кислотные цвета и кремовая бумага (постер «Bible Natural History»). */
    val bible = Colorway(
        key = DOT_BIBLE, label = "Библия природы",
        bg = Color(0xFF111113), surface = Color(0xFF1B1B1D),
        text = Color(0xFFF4E5CC), textDim = Color(0xFFBFB197), textFaint = Color(0xFF6E665A),
        accent = Color(0xFFFAC926), accent2 = Color(0xFF2156E6), danger = Color(0xFFEF2826),
        line = Color(0x33F4E5CC), lineSoft = Color(0x1FF4E5CC), lineStrong = Color(0x66F4E5CC),
        inset = Color(0xFF0A0A0B), knob = Color(0xFF2A2A2D), track = Color(0xFF3B3B40), tile = Color(0xFF1F1F22),
        ink = Color(0xFFFDF1D4),
        echo = listOf(Color(0xFFFAC926), Color(0xFFEF2826), Color(0xFFD34AA8), Color(0xFF2156E6)), echoFade = Color(0x002156E6),
        stripe = listOf(Color(0xFF2156E6), Color(0xFFFAC926), Color(0xFFEF2826), Color(0xFFD34AA8)),
        grainTop = Color(0xFFFAC926), grainBottom = Color(0xFF2156E6),
        artTop = Color(0xFF2156E6), artBottom = Color(0xFF111113),
        trActive = Color(0xFFFAC926), trIdle = Color(0xFF6E665A),
        textEcho = Color(0xFF2156E6)
    )

    /** Нагорье: чёрный фон, светодиодные буквы из белых точек, лиловый растр мотылька и чертополоха, болотная зелень полей (постеры «Silver Haze» и «Highland Thistle»). */
    val highland = Colorway(
        key = DOT_HIGH, label = "Нагорье",
        bg = Color(0xFF060606), surface = Color(0xFF11120D),
        text = Color(0xFFE2DBE4), textDim = Color(0xFF988DAA), textFaint = Color(0xFF5C5668),
        accent = Color(0xFFE2DBE4), accent2 = Color(0xFF8E81AD), danger = Color(0xFFC4553A),
        line = Color(0x33E2DBE4), lineSoft = Color(0x1FE2DBE4), lineStrong = Color(0x66E2DBE4),
        inset = Color(0xFF030303), knob = Color(0xFF2A2833), track = Color(0xFF3A3744), tile = Color(0xFF1A1A17),
        ink = Color(0xFFF4F2F6),
        echo = listOf(Color(0xFFF4F2F6), Color(0xFFB8ABD6), Color(0xFF8E81AD), Color(0xFF4F4D2C)), echoFade = Color(0x004F4D2C),
        stripe = listOf(Color(0xFF4F4D2C), Color(0xFF8E81AD), Color(0xFFE2DBE4)),
        grainTop = Color(0xFFE2DBE4), grainBottom = Color(0xFF4F4D2C),
        artTop = Color(0xFF706D8D), artBottom = Color(0xFF060606),
        trActive = Color(0xFFB8ABD6), trIdle = Color(0xFF5C5668),
        textEcho = Color(0xFF8E81AD)
    )

    /** Сила природы: светлая бумага, чёрные клетки-пиксели с точками внутри, небесная синь фотографий (постер «Force of nature»). */
    val force = Colorway(
        key = DOT_FORCE, label = "Сила природы", light = true,
        bg = Color(0xFFF3F3F3), surface = Color(0xFFFAFAFA),
        text = Color(0xFF161613), textDim = Color(0xFF5F5C58), textFaint = Color(0xFFA09E99),
        accent = Color(0xFF161613), accent2 = Color(0xFF4075AC), danger = Color(0xFFA8472E),
        line = Color(0x33161613), lineSoft = Color(0x1F161613), lineStrong = Color(0x66161613),
        inset = Color(0xFFE6E6E4), knob = Color(0xFF161613), track = Color(0xFFC9C8C4), tile = Color(0xFFDAD9D6),
        ink = Color(0xFF161613),
        echo = listOf(Color(0xFF161613), Color(0xFF403D3A), Color(0xFF6A778A), Color(0xFFADADA8)), echoFade = Color(0x00ADADA8),
        stripe = listOf(Color(0xFF161613), Color(0xFF4075AC), Color(0xFFADADA8)),
        grainTop = Color(0xFF161613), grainBottom = Color(0xFF4075AC),
        artTop = Color(0xFF6A778A), artBottom = Color(0xFF161613),
        trActive = Color(0xFF2F5F8E), trIdle = Color(0xFFA09E99),
        textEcho = Color(0xFF4075AC)
    )

    /** Ночь, красная: мятая чёрная бумага, красно-оранжевая мозаика букв, жёлтые метки и линии рельефа (постер «Sleep in the night»). */
    val nightRed = Colorway(
        key = DOT_NIGHT_RED, label = "Ночь · красная",
        bg = Color(0xFF151413), surface = Color(0xFF201D1B),
        text = Color(0xFFF1E2BC), textDim = Color(0xFFB59F6E), textFaint = Color(0xFF6B5E48),
        accent = Color(0xFFE14427), accent2 = Color(0xFFFAD583), danger = Color(0xFFE86544),
        line = Color(0x33F1E2BC), lineSoft = Color(0x1FF1E2BC), lineStrong = Color(0x66F1E2BC),
        inset = Color(0xFF0D0C0B), knob = Color(0xFF382B28), track = Color(0xFF4A3A35), tile = Color(0xFF2A2220),
        ink = Color(0xFFFAD583),
        echo = listOf(Color(0xFFFAD583), Color(0xFFE86544), Color(0xFFE14427), Color(0xFF803123)), echoFade = Color(0x00803123),
        stripe = listOf(Color(0xFFFAD583), Color(0xFFE14427), Color(0xFF803123)),
        grainTop = Color(0xFFE14427), grainBottom = Color(0xFF803123),
        artTop = Color(0xFF803123), artBottom = Color(0xFF151413),
        trActive = Color(0xFFFAD583), trIdle = Color(0xFF6B5E48),
        textEcho = Color(0xFF803123)
    )

    /** Ночь, чёрно-белая: тот же постер «Sleep in the night» в сером. */
    val nightBw = Colorway(
        key = DOT_NIGHT_BW, label = "Ночь · ч/б",
        bg = Color(0xFF151515), surface = Color(0xFF202020),
        text = Color(0xFFE6E6E6), textDim = Color(0xFFA8A8A8), textFaint = Color(0xFF626262),
        accent = Color(0xFFE6E6E6), accent2 = Color(0xFF6E6E6E), danger = Color(0xFFCFCFCF),
        line = Color(0x33E6E6E6), lineSoft = Color(0x1FE6E6E6), lineStrong = Color(0x66E6E6E6),
        inset = Color(0xFF0E0E0E), knob = Color(0xFF3C3C3C), track = Color(0xFF525252), tile = Color(0xFF292929),
        ink = Color(0xFFFFFFFF),
        echo = listOf(Color(0xFFFFFFFF), Color(0xFFCFCFCF), Color(0xFF989898), Color(0xFF525252)), echoFade = Color(0x00525252),
        stripe = listOf(Color(0xFFFFFFFF), Color(0xFF989898), Color(0xFF525252)),
        grainTop = Color(0xFFE6E6E6), grainBottom = Color(0xFF525252),
        artTop = Color(0xFF6E6E6E), artBottom = Color(0xFF151515),
        trActive = Color(0xFFCFCFCF), trIdle = Color(0xFF626262),
        textEcho = Color(0xFF6E6E6E)
    )

    /** Индиго: белая страница, густая синяя точка растра, чёрные тяжёлые заголовки и глубокий синий кант (постер «Voice of soul»). */
    val indigo = Colorway(
        key = DOT_INDIGO, label = "Индиго", light = true,
        bg = Color(0xFFFFFFFF), surface = Color(0xFFF4F3F8),
        text = Color(0xFF111111), textDim = Color(0xFF55535F), textFaint = Color(0xFF9B98AA),
        accent = Color(0xFF3C13B5), accent2 = Color(0xFF2F167E), danger = Color(0xFFC21F5B),
        line = Color(0x332F167E), lineSoft = Color(0x1F2F167E), lineStrong = Color(0x662F167E),
        inset = Color(0xFFECEAF4), knob = Color(0xFF3C13B5), track = Color(0xFFCFC8E6), tile = Color(0xFFE1DDEF),
        ink = Color(0xFF2F167E),
        echo = listOf(Color(0xFF2F167E), Color(0xFF3C13B5), Color(0xFF8C7BB5), Color(0xFFBAB1CE)), echoFade = Color(0x00BAB1CE),
        stripe = listOf(Color(0xFF2F167E), Color(0xFF3C13B5), Color(0xFF8C7BB5)),
        grainTop = Color(0xFF2F167E), grainBottom = Color(0xFF8C7BB5),
        artTop = Color(0xFF3C13B5), artBottom = Color(0xFF2F167E),
        trActive = Color(0xFF3C13B5), trIdle = Color(0xFF9B98AA),
        textEcho = Color(0xFF8C7BB5)
    )

    /** ANSI-ящер: чёрный экран, бирюза и кислотный лайм, как в блочной псевдографике. */
    val ansi = Colorway(
        key = ANSI, label = "ANSI · Ящер",
        bg = Color(0xFF000000), surface = Color(0xFF061314),
        text = Color(0xFF00F0F0), textDim = Color(0xFF00B4B4), textFaint = Color(0xFF007070),
        accent = Color(0xFF00F0F0), accent2 = Color(0xFF8CFF00), danger = Color(0xFF8CFF00),
        line = Color(0x3300F0F0), lineSoft = Color(0x1F00F0F0), lineStrong = Color(0x8000F0F0),
        inset = Color(0xFF000000), knob = Color(0xFF0B2A2A), track = Color(0xFF0F4444), tile = Color(0xFF041A1A),
        ink = Color(0xFF8CFF00),
        echo = listOf(Color(0xFF8CFF00), Color(0xFF00F0F0), Color(0xFF00A0A0), Color(0xFF005050)),
        echoFade = Color(0x00005050),
        stripe = listOf(Color(0xFF00F0F0), Color(0xFF8CFF00), Color(0xFF007070)),
        grainTop = Color(0xFF8CFF00), grainBottom = Color(0xFF00F0F0),
        artTop = Color(0xFF00F0F0), artBottom = Color(0xFF000000),
        trActive = Color(0xFF8CFF00), trIdle = Color(0xFF007070),
        textEcho = Color(0xFF3E7000)
    )

    /** Мозаика: чёрный экран, цветные клетки, спирали и штрихи. */
    val mosaic = Colorway(
        key = MOSAIC, label = "ANSI · Мозаика",
        bg = Color(0xFF000000), surface = Color(0xFF0E0E0E),
        text = Color(0xFFFFFFFF), textDim = Color(0xFFC9C9C9), textFaint = Color(0xFF6E6E6E),
        accent = Color(0xFFFFFFFF), accent2 = Color(0xFFF8B824), danger = Color(0xFFF8B824),
        line = Color(0x33FFFFFF), lineSoft = Color(0x1FFFFFFF), lineStrong = Color(0x80FFFFFF),
        inset = Color(0xFF000000), knob = Color(0xFF1F4E93), track = Color(0xFF2A2A2A), tile = Color(0xFF121212),
        ink = Color(0xFFF8B824),
        echo = listOf(Color(0xFFF8B824), Color(0xFFFFFFFF), Color(0xFFDD1010), Color(0xFF1F4E93)),
        echoFade = Color(0x001F4E93),
        stripe = listOf(Color(0xFFDD1010), Color(0xFFF8B824), Color(0xFF1F4E93), Color(0xFF127840)),
        grainTop = Color(0xFFF8B824), grainBottom = Color(0xFFFFFFFF),
        artTop = Color(0xFFFFFFFF), artBottom = Color(0xFF000000),
        trActive = Color(0xFFF8B824), trIdle = Color(0xFF6E6E6E),
        textEcho = Color(0xFF1F4E93)
    )

    val mercury = Colorway(
        key = "mercury", label = "Хром", light = true,
        bg = Color(0xFFC4C5C7), surface = Color(0xFFCBCCCE), text = Color(0xFF141416), textDim = Color(0xFF47484C), textFaint = Color(0xFF75777B),
        accent = Color(0xFF1B1C1F), accent2 = Color(0xFFF7F8F9), danger = Color(0xFFB3261E),
        line = Color(0x33141416), lineSoft = Color(0x1F141416), lineStrong = Color(0x66141416),
        inset = Color(0xFFB4B5B8), knob = Color(0xFFE4E5E7), track = Color(0xFF9A9CA0), tile = Color(0xFFBCBDC0), ink = Color(0xFF050506),
        echo = listOf(Color(0xFF0B0B0D), Color(0xFF45474B), Color(0xFF74767B), Color(0xFF9C9EA2)), echoFade = Color(0x009C9EA2),
        stripe = listOf(Color(0xFF0B0B0D), Color(0xFF45474B), Color(0xFF74767B)), grainTop = Color(0xFF45474B), grainBottom = Color(0xFF9C9EA2),
        artTop = Color(0xFF74767B), artBottom = Color(0xFFC4C5C7), trActive = Color(0xFF141416), trIdle = Color(0xFF75777B), textEcho = Color(0xFFF7F8F9)
    )

    val obsidian = Colorway(
        key = "obsidian", label = "Обсидиан", light = false,
        bg = Color(0xFF050506), surface = Color(0xFF111113), text = Color(0xFFE6E7EA), textDim = Color(0xFF94969C), textFaint = Color(0xFF5A5C62),
        accent = Color(0xFFDADCE0), accent2 = Color(0xFF4A4C52), danger = Color(0xFFE8E8EA),
        line = Color(0x33FFFFFF), lineSoft = Color(0x1FFFFFFF), lineStrong = Color(0x66FFFFFF),
        inset = Color(0xFF000000), knob = Color(0xFF232326), track = Color(0xFF2E2F33), tile = Color(0xFF141416), ink = Color(0xFFFFFFFF),
        echo = listOf(Color(0xFFFFFFFF), Color(0xFFB9BBC1), Color(0xFF6C6E74), Color(0xFF2C2D31)), echoFade = Color(0x002C2D31),
        stripe = listOf(Color(0xFFFFFFFF), Color(0xFFB9BBC1), Color(0xFF6C6E74)), grainTop = Color(0xFFB9BBC1), grainBottom = Color(0xFF2C2D31),
        artTop = Color(0xFF6C6E74), artBottom = Color(0xFF050506), trActive = Color(0xFFE6E7EA), trIdle = Color(0xFF5A5C62), textEcho = Color(0xFF4A4C52)
    )

    // «Пиксель»: ровный тёмный фон и обычный текст, «фото» только внутри ступенчатых фигур
    val pixelSky = classic.copy(
        key = PX_SKY, label = "Пиксель · Небо и луг", fx = PX_SKY,
        bg = Color(0xFF161618), surface = Color(0xFF1E1E21), text = Color(0xFFEFE6EC), textDim = Color(0xFFB4ABB2), textFaint = Color(0xFF6C666C),
        accent = Color(0xFFEFE6EC), accent2 = Color(0xFF8DA6EA), danger = Color(0xFFE8776B),
        line = Color(0x22EFE6EC), lineSoft = Color(0x16EFE6EC), lineStrong = Color(0x44EFE6EC),
        inset = Color(0xFF0F0F11), knob = Color(0xFF2A2A2E), track = Color(0xFF39393F), tile = Color(0xFF232327), ink = Color(0xFFEFE6EC),
        echo = listOf(Color(0xFFB4C8F2), Color(0xFF8DA6EA), Color(0xFF5F93A0), Color(0xFFB9C26E)), echoFade = Color(0x00B9C26E),
        stripe = listOf(Color(0xFFB4C8F2), Color(0xFF8DA6EA), Color(0xFF5F93A0), Color(0xFFB9C26E)), grainTop = Color(0xFFB4C8F2), grainBottom = Color(0xFFB9C26E),
        artTop = Color(0xFF8DA6EA), artBottom = Color(0xFF161618), trActive = Color(0xFFB4C8F2), trIdle = Color(0xFF6C666C), textEcho = Color(0xFF5F93A0)
    )

    val pixelDenim = classic.copy(
        key = PX_DENIM, label = "Пиксель · Деним", fx = PX_DENIM,
        bg = Color(0xFF0B0B0C), surface = Color(0xFF151517), text = Color(0xFFEFE6EC), textDim = Color(0xFFB4ABB2), textFaint = Color(0xFF6C666C),
        accent = Color(0xFFEFE6EC), accent2 = Color(0xFF7F9DB4), danger = Color(0xFFE8776B),
        line = Color(0x22EFE6EC), lineSoft = Color(0x16EFE6EC), lineStrong = Color(0x44EFE6EC),
        inset = Color(0xFF050506), knob = Color(0xFF222225), track = Color(0xFF303034), tile = Color(0xFF1A1A1D), ink = Color(0xFFEFE6EC),
        echo = listOf(Color(0xFFF0A08E), Color(0xFF7F9DB4), Color(0xFFA3B8C6), Color(0xFFF2B27C)), echoFade = Color(0x00F2B27C),
        stripe = listOf(Color(0xFFF0A08E), Color(0xFF7F9DB4), Color(0xFFA3B8C6), Color(0xFFF2B27C)), grainTop = Color(0xFFF0A08E), grainBottom = Color(0xFFF2B27C),
        artTop = Color(0xFF7F9DB4), artBottom = Color(0xFF0B0B0C), trActive = Color(0xFFF0A08E), trIdle = Color(0xFF6C666C), textEcho = Color(0xFFA3B8C6)
    )

    val pixelGlass = classic.copy(
        key = PX_GLASS, label = "Пиксель · Стекло и растр", fx = PX_GLASS,
        bg = Color(0xFF1C1D20), surface = Color(0xFF24262A), text = Color(0xFFEFE6EC), textDim = Color(0xFFB4ABB2), textFaint = Color(0xFF6C666C),
        accent = Color(0xFFEFE6EC), accent2 = Color(0xFF7FB0BE), danger = Color(0xFFE8776B),
        line = Color(0x22EFE6EC), lineSoft = Color(0x16EFE6EC), lineStrong = Color(0x44EFE6EC),
        inset = Color(0xFF141518), knob = Color(0xFF303338), track = Color(0xFF404349), tile = Color(0xFF2A2C31), ink = Color(0xFFEFE6EC),
        echo = listOf(Color(0xFFDFE9D6), Color(0xFF7FB0BE), Color(0xFF4F8EA3), Color(0xFF2D5F75)), echoFade = Color(0x002D5F75),
        stripe = listOf(Color(0xFFDFE9D6), Color(0xFF7FB0BE), Color(0xFF4F8EA3), Color(0xFF2D5F75)), grainTop = Color(0xFFDFE9D6), grainBottom = Color(0xFF2D5F75),
        artTop = Color(0xFF7FB0BE), artBottom = Color(0xFF1C1D20), trActive = Color(0xFFDFE9D6), trIdle = Color(0xFF6C666C), textEcho = Color(0xFF4F8EA3)
    )

    /** Белый лист: значки, обложка и волна из гладких распадаются в растр. */
    val portal = classic.copy(
        key = PORTAL, label = "Растр", light = true, fx = PORTAL,
        bg = Color(0xFF96C5BA), surface = Color(0xFFA8D0C6), text = Color(0xFF0B0710), textDim = Color(0xFF2E2140), textFaint = Color(0xFF4E6B66), accent = Color(0xFF5B14B0), accent2 = Color(0xFFE8561C), danger = Color(0xFFA80F17), line = Color(0x330B0710), lineSoft = Color(0x1F0B0710), lineStrong = Color(0x800B0710), inset = Color(0xFF86B5AA), knob = Color(0xFFF4F1EA), track = Color(0xFF6F9C93), tile = Color(0xFF85B7AB), ink = Color(0xFF0B0710),
        echo = listOf(Color(0xFF3B12C8), Color(0xFF7A27C2), Color(0xFFE8231C), Color(0xFFFF9A00)), echoFade = Color(0x00FF9A00),
        stripe = listOf(Color(0xFF7A27C2), Color(0xFFE8231C), Color(0xFFFF9A00)), grainTop = Color(0xFFFF9A00), grainBottom = Color(0xFF3B12C8), artTop = Color(0xFF7A27C2), artBottom = Color(0xFF0B0710), trActive = Color(0xFF5B14B0), trIdle = Color(0xFF4E6B66), textEcho = Color(0xFF7A27C2)
    )

    val silver1 = obsidian.copy(key = "silver1", label = "Серебро · Царапины", bg = Color.Black, fx = "silver1")
    val silver2 = obsidian.copy(key = "silver2", label = "Серебро · Завиток", bg = Color.Black, fx = "silver2")
    val silver3 = obsidian.copy(key = "silver3", label = "Серебро · Шипы", bg = Color.Black, fx = "silver3")
    val silver4 = obsidian.copy(key = "silver4", label = "Серебро · Фольга", bg = Color.Black, fx = "silver4")

    val dailypict = obsidian.copy(key = "dailypict", label = "Daily Pict · 3D", bg = Color.Black, fx = "dailypict")
    val keys3d = obsidian.copy(key = "keys3d", label = "Клавиши · 3D", bg = Color.Black, fx = "keys3d")
    val runner3d = obsidian.copy(key = "runner3d", label = "Перекур · 3D-игра", bg = Color.Black, fx = "runner3d")
    val tama = obsidian.copy(key = "tama", label = "Собачка · тамагочи", bg = Color(0xFFE8E6DF), fx = "tama")
    val pc95 = obsidian.copy(key = "pc95", label = "Компьютер 95 · игры", bg = Color.White, fx = "pc95")
    val hotel = obsidian.copy(key = "hotel", label = "Отель зеркал · порталы", bg = Color.Black, fx = "hotel")
    val penalty = obsidian.copy(key = "penalty", label = "Пенальти · финал", bg = Color.Black, fx = "penalty")
    val smilemaze = obsidian.copy(key = "smilemaze", label = "Лабиринт смайлов · отель", bg = Color.Black, fx = "smilemaze")
    val backrooms = obsidian.copy(key = "backrooms", label = "Закулисье · прятки", bg = Color.Black, fx = "backrooms")
    val tape3d = obsidian.copy(key = "tape3d", label = "Кассетник · 3D", bg = Color.Black, fx = "tape3d")
    val silver5 = obsidian.copy(key = "silver5", label = "Серебро · Сталь", bg = Color.Black, fx = "silver5")
    val silver6 = obsidian.copy(key = "silver6", label = "Серебро · Сталь · Завиток", bg = Color.Black, fx = "silver6")
    val silver7 = obsidian.copy(key = "silver7", label = "Серебро · Сталь · Звёзды", bg = Color.Black, fx = "silver7")
    /** Aleph (Gesaffelstein): графит плат на чёрном, как на обложке: дорожки #464646, оборот #383838. Алеф со схемой, волна платы, громкость-луч. */
    val aleph = Colorway(
        key = ALEPH_THEME, label = "Aleph · Плата",
        bg = Color(0xFF030303), surface = Color(0xFF0C0C0C),
        text = Color(0xFFD2D2D2), textDim = Color(0xFF8A8A8A), textFaint = Color(0xFF535353),
        accent = Color(0xFFEDEDED), accent2 = Color(0xFF4B4B4B), danger = Color(0xFFFFFFFF),
        line = Color(0x38FFFFFF), lineSoft = Color(0x1EFFFFFF), lineStrong = Color(0x66FFFFFF),
        inset = Color(0xFF000000), knob = Color(0xFF262626), track = Color(0xFF383838), tile = Color(0xFF161616),
        ink = Color(0xFFF4F4F4),
        echo = listOf(Color(0xFFD6D6D6), Color(0xFFA4A4A4), Color(0xFF727272), Color(0xFF3E3E3E)), echoFade = Color(0x003E3E3E),
        stripe = listOf(Color(0xFFE0E0E0), Color(0xFF8C8C8C), Color(0xFF4B4B4B)),
        grainTop = Color(0xFFE8E8E8), grainBottom = Color(0xFF4B4B4B),
        artTop = Color(0xFF3A3A3A), artBottom = Color(0xFF000000),
        trActive = Color(0xFFCFCFCF), trIdle = Color(0xFF5E5E5E),
        textEcho = Color(0xFF4B4B4B)
    )

    /** Aleph · Lamp: та же плата, но при тёплом свете лампы: чёрный, латунь и тёплый белый. Луч с простым алефом, дым и звёзды, громкость-лампа. */
    val alephLamp = Colorway(
        key = ALEPH_LAMP_THEME, label = "Aleph · Лампа",
        bg = Color(0xFF060504), surface = Color(0xFF100D0A),
        text = Color(0xFFEFE6D2), textDim = Color(0xFFA89E8A), textFaint = Color(0xFF5C5547),
        accent = Color(0xFFF1D898), accent2 = Color(0xFF6B5A3A), danger = Color(0xFFFFE6B0),
        line = Color(0x33F1D898), lineSoft = Color(0x1FF1D898), lineStrong = Color(0x66F1D898),
        inset = Color(0xFF020201), knob = Color(0xFF2A231A), track = Color(0xFF3A3123), tile = Color(0xFF181410),
        ink = Color(0xFFFFF1CF),
        echo = listOf(Color(0xFFFFF1CF), Color(0xFFF1D898), Color(0xFFA78A4E), Color(0xFF4A3B22)), echoFade = Color(0x004A3B22),
        stripe = listOf(Color(0xFFF1D898), Color(0xFFA78A4E), Color(0xFF6B5A3A)),
        grainTop = Color(0xFFFFE9B8), grainBottom = Color(0xFF6B5A3A),
        artTop = Color(0xFF3A3123), artBottom = Color(0xFF060504),
        trActive = Color(0xFFE8D6A8), trIdle = Color(0xFF6B5E45),
        textEcho = Color(0xFF6B5A3A)
    )

    /** Pixel 3D, светлая: всё из кубиков-вокселей; вместо волны смайлик-ползунок, громкость — столбик кубиков (PixelFx.kt). */
    val pixel3d = Colorway(
        key = "pixel3d", label = "Pixel 3D · Свет", light = true,
        bg = Color(0xFFF1F1F3), surface = Color(0xFFE9E9EE),
        text = Color(0xFF24242C), textDim = Color(0xFF85858F), textFaint = Color(0xFFB4B4BD),
        accent = Color(0xFF9A5CF0), accent2 = Color(0xFFC9B3F5), danger = Color(0xFFFF3355),
        line = Color(0x24000000), lineSoft = Color(0x14000000), lineStrong = Color(0x4D000000),
        inset = Color(0xFFE4E4EA), knob = Color(0xFFFFFFFF), track = Color(0xFFD5D5DD), tile = Color(0xFFE9E9EE),
        ink = Color(0xFF24242C),
        echo = listOf(Color(0xFF4AA8F0), Color(0xFF6F6CF0), Color(0xFF9A5CF0), Color(0xFFB84CF0)), echoFade = Color(0x00B84CF0),
        stripe = listOf(Color(0xFF4AA8F0), Color(0xFF9A5CF0), Color(0xFFF5B32C)),
        grainTop = Color(0xFF9A5CF0), grainBottom = Color(0xFF4AA8F0),
        artTop = Color(0xFFE4E4EA), artBottom = Color(0xFFF1F1F3),
        trActive = Color(0xFF9A5CF0), trIdle = Color(0xFF9A9AA5),
        textEcho = Color(0xFF6F6CF0)
    )

    /** Pixel 3D, ночная: те же кубики на тёмном фоне. */
    val pixel3dNight = Colorway(
        key = "pixel3d_night", label = "Pixel 3D · Ночь",
        bg = Color(0xFF0F0F13), surface = Color(0xFF191920),
        text = Color(0xFFECECF3), textDim = Color(0xFF8A8A98), textFaint = Color(0xFF5A5A66),
        accent = Color(0xFFA876F5), accent2 = Color(0xFF4B3A72), danger = Color(0xFFFF3355),
        line = Color(0x29FFFFFF), lineSoft = Color(0x14FFFFFF), lineStrong = Color(0x52FFFFFF),
        inset = Color(0xFF0A0A0D), knob = Color(0xFF26262E), track = Color(0xFF33333D), tile = Color(0xFF191920),
        ink = Color(0xFFECECF3),
        echo = listOf(Color(0xFF4AA8F0), Color(0xFF6F6CF0), Color(0xFF9A5CF0), Color(0xFFB84CF0)), echoFade = Color(0x00B84CF0),
        stripe = listOf(Color(0xFF4AA8F0), Color(0xFF9A5CF0), Color(0xFFF5B32C)),
        grainTop = Color(0xFF9A5CF0), grainBottom = Color(0xFF4AA8F0),
        artTop = Color(0xFF26262E), artBottom = Color(0xFF0F0F13),
        trActive = Color(0xFFA876F5), trIdle = Color(0xFF666672),
        textEcho = Color(0xFF6F6CF0)
    )

    /** Игровые темы: игра занимает весь экран плеера и сама рисует свои кнопки (assets/<тема>/index.html). Смайлика и кубиков громкости тут нет. */
    val dinoball = pixel3dNight.copy(key = "dinoball", label = "Шары против динозавра · игра", fx = "dinoball")
    val hebrewball = pixel3dNight.copy(key = "hebrewball", label = "Иврит · сбей лишнюю букву · игра", fx = "hebrewball")
    val dogrun = pixel3dNight.copy(key = "dogrun", label = "Побег от собак · игра", fx = "dogrun")
    val asciibird = pixel3dNight.copy(key = "asciibird", label = "ASCII 2 · полёт над охотниками", fx = "asciibird")

    /** «Кубик»: чёрный экран плеера с кубиком-рубиком, все кнопки на нём (CubeCore.kt, CubeUi.kt). */
    val cube = Colorway(
        key = CUBE_THEME, label = "Кубик",
        bg = Color(0xFF000000), surface = Color(0xFF12121A),
        text = Color(0xFFF6F6F2), textDim = Color(0xFF8E8E9C), textFaint = Color(0xFF55555F),
        accent = Color(0xFF3D74F5), accent2 = Color(0xFF0F22F0), danger = Color(0xFFFF5A3C),
        line = Color(0x33FFFFFF), lineSoft = Color(0x1AFFFFFF), lineStrong = Color(0x66FFFFFF),
        inset = Color(0xFF07070C), knob = Color(0xFF1C1C26), track = Color(0xFF2A2A36), tile = Color(0xFF12121A),
        ink = Color(0xFFF6F6F2),
        echo = listOf(Color(0xFFF2E205), Color(0xFFDDF59A), Color(0xFF3D74F5), Color(0xFF0F22F0)), echoFade = Color(0x000F22F0),
        stripe = listOf(Color(0xFF3D74F5), Color(0xFFF2E205), Color(0xFFFF5A3C)),
        grainTop = Color(0xFFF2E205), grainBottom = Color(0xFF3D74F5),
        artTop = Color(0xFF0F22F0), artBottom = Color(0xFF000000),
        trActive = Color(0xFFF2E205), trIdle = Color(0xFF66666F),
        textEcho = Color(0xFF0F22F0)
    )

    val asciimount = pixel3dNight.copy(key = "asciimount", label = "ASCII · гора и ястреб", fx = "asciimount",
        bg = Color(0xFFE4DEC6), surface = Color(0xFFD9D3BA), text = Color(0xFF25473A), textDim = Color(0xFF52705F), textFaint = Color(0xFF7F9484),
        accent = Color(0xFF25473A), accent2 = Color(0xFF8DA390), line = Color(0x2925473A), lineSoft = Color(0x1425473A), lineStrong = Color(0x5225473A),
        inset = Color(0xFFD3CDB4), knob = Color(0xFFE4DEC6), track = Color(0xFFBFC1AA), tile = Color(0xFFD9D3BA), ink = Color(0xFF25473A))

    val asciitennis = pixel3dNight.copy(key = "asciitennis", label = "ASCII · теннис", fx = "asciitennis",
        bg = Color(0xFF2B1FD8), surface = Color(0xFF3A2FE0), text = Color.White, textDim = Color(0xFFC9C5FF), textFaint = Color(0xFF9C96F0),
        accent = Color.White, accent2 = Color(0xFF7C74F0), inset = Color(0xFF2318B0), knob = Color(0xFF4A40E8), track = Color(0xFF5A52E8), tile = Color(0xFF3A2FE0), ink = Color.White)

    val asciirun = pixel3dNight.copy(key = "asciirun", label = "ASCII · бегун", fx = "asciirun",
        bg = Color.Black, surface = Color(0xFF101010), text = Color.White, textDim = Color(0xFFAAAAAA), textFaint = Color(0xFF777777),
        accent = Color.White, accent2 = Color(0xFF666666), inset = Color.Black, knob = Color(0xFF222222), track = Color(0xFF333333), tile = Color(0xFF101010), ink = Color.White)

    val glassbox = pixel3dNight.copy(key = "glassbox", label = "Колонка в кубе · 3D-головоломка", fx = "glassbox")

    val technolab = pixel3dNight.copy(key = "technolab", label = "Студия · синт и драм-машина", fx = "technolab")

    val all = listOf(technolab, glassbox, asciirun, asciitennis, asciimount, asciibird, dogrun, dinoball, hebrewball, hotel, penalty, smilemaze, backrooms, pc95, tama, runner3d, tape3d, keys3d, dailypict, cube, mosaic, ansi, silver5, silver6, silver7, silver1, silver2, silver3, silver4, mercury, obsidian, drexciya, pixel3d, pixel3dNight, gesamt, zring, stamp, classic, thermo, motion, dusk, esfeer, chladni, petri, gravure, magic, cutout, pisces, medusa, kali, michael, dore, castle, ruins, greenknight, mayhemRed, mayhemBw, knight, hermit, gunslinger, gunslinger2,
        prism, grunge, oil, toner, matrix, dither, glitch, leaf, ornament, entityPaper, entityVhs, elements, fear, hills, witch, pratt, inferno, wild, brava,
        bible, highland, force, nightRed, nightBw, indigo, aleph, alephLamp,
        pixelSky, pixelDenim, pixelGlass, portal)
}

// ───────────────────────── шрифты ─────────────────────────

enum class AppFont(val key: String, val label: String, val note: String) {
    SYSTEM("system", "Системный", "Как было"),
    GROTESK("grotesk", "Гротеск", "Плотный, как на плакате Motion Blur"),
    LIQUID("liquid", "Жидкий", "Широкие заголовки в духе Runblock, списки гротеском"),
    AURA("aura", "Аура", "Широкие тяжёлые заголовки"),
    TALL("tall", "Высокий", "Узкие плакатные буквы"),
    DRIP("drip", "Потёки", "Буквы с подтёками краски"),
    POSTER("poster", "Оттиск", "Плотный набор, как на плакате-гравюре"),
    GRIMOIRE("grimoire", "Гримуар", "Сказочная вязь для заголовков"),
    CUTOUT("cut", "Вырезка", "Неровные буквы, будто из бумаги"),
    NEPTUNE("neptune", "Нептун", "Волнистые буквы, как заголовок плаката «Рыбы»"),
    STONE("stone", "Горгона", "Тяжёлые угловатые буквы, как на плакате «Медуза»"),
    KALI("kali", "Кали", "Римские засечки, как заголовок плаката «Кали»"),
    SPUR("spur", "Архангел", "Высокие буквы с ромбами, как на плакате «Михаил»"),
    GRIT("grit", "Гравёр", "Узкие буквы с резаным краем, как на старых гравюрах"),
    GOTHIC("gothic", "Готика", "Узкая острая готика, как на архивных плакатах"),
    FRAKTUR("fraktur", "Фрактура", "Старонемецкие буквы, как на рыцарских постерах"),
    GRIM("grim", "Мрак", "Тяжёлая широкая готика"),
    DEER("deer", "Олень", "Буквы из слитых точек, как на плакате"),
    ANSI("ansi", "ANSI", "Блочные буквы из псевдографики"),
    MAYHEM("mayhem", "Оплав", "Рваные жирные буквы с листа Mayhem: только заглавные, латиница и кириллица"),
    GUN("gun", "Стрелок", "Вестерн-засечки с ромбами"),
    HERMIT("hermit", "Отшельник", "Старинный Garamond с неровной печатью"),
    PIXEL("pixel", "Пиксель", "Готические буквы из квадратных пикселей"),
    DISTRESS("distress", "Гранж", "Потёртые буквы, как с плохой печати"),
    PUDDLE("puddle", "Лужи", "Жидкие буквы с каплями, как на плакате «Нефть»"),
    FAX("fax", "Факс", "Рваные края, как у плохой копии факса"),
    GLITCH("glitch", "Глитч", "Буквы со сбоем и сдвигом"),
    CELLS("cells", "Клетки", "Буквы из живых клеток, как на плакате «Листья»"),
    ARCADE("arcade", "Аркада", "Восьмибитные широкие буквы старых игр"),
    OLDMASTER("master", "Старый мастер", "Лёгкая готика с росчерками, как на плакате The Old Master"),
    TROPIC("tropic", "Тропик", "Плотные буквы с растровой кромкой, как на плакате Tropic Session"),
    HAZE("haze", "Туман", "Размытый растр, курсив, как на немецком плакате с зелёными буквами"),
    RHYTHM("rhythm", "Ритм", "Размытая растровая антиква, как на плакате Dive into the Rhythm"),
    SCAN("scan", "Скан", "Буквы со строчной развёрсткой, как на плакате COAX"),
    CRT("crt", "ЭЛТ", "Высокие пиксели старого монитора, как на плакате LOA SZALA"),
    // лист «Medieval Fonts»: открытые аналоги, собраны tools/build_ornament_fonts.py
    ABADDON("abaddon", "Абаддон", "Тонкие высокие буквы старой рукописи"),
    ALBERT("albert", "Альберт", "Жирная готика с росчерками"),
    ANGULAR("angular", "Угловатый", "Острые геометричные буквы"),
    BLACKLETTER("blackletter", "Чёрная буква", "Тяжёлая фрактура, как «Blackletter ExtraBold»"),
    CHANG("chang", "Чанг", "Жирная готика с рваным краем"),
    GERMANICA("germanica", "Германика", "Полые буквы с рельефной тенью"),
    PROCLAMATE("proclamate", "Прокламация", "Толстая рельефная готика"),
    QUILL("quill", "Перо", "Каллиграфические капители"),
    SHADOWED("shadowed", "Тень", "Широкая готика со штрихованной тенью"),
    OMEN("omen", "Омен", "Старинная антиква, буквы разной высоты, как на афише «Ведьмы»"),
    SCROLL("scroll", "Свиток", "Каллиграфические засечки, как заголовок афиши Jessica Pratt"),
    BLIPPO("blippo", "Блиппо", "Сверхжирные округлые буквы Blippo Black, как в оформлении Boards of Canada"),
    BRAVA("brava", "Брава", "Рваные острые буквы с обложки Brodinski — Brava: латиница, кириллица и цифры"),
    GESAMT("gesamt", "Gesamt", "Широкие угловатые заглавные без засечек, как подпись DOPPLEREFFEKT / GESAMTKUNSTWERK; строчные — капителью, латиница и кириллица"),
    DREXCIYA("drexciya", "Drexciya", "Широкие римские заглавные с тонкими засечками, как заголовок афиши DREXCIYA; строчные — капителью, латиница и кириллица"),
    MERCURY("mercury", "Жидкий хром", "Стеклянно-хромовый контур, латиница, кириллица и цифры"),
    OBSIDIAN("obsidian", "Обсидиан", "Широкие объёмные буквы из чёрного глянца"),
    CHROME_DROP("chrome_drop", "Капли", "Пухлые хромовые буквы с твоего листа: латиница, кириллица и цифры"),
    CHROME_WIRE("chrome_wire", "Нить", "Тонкие широкие буквы из чёрного хрома с твоего листа: латиница, кириллица и цифры"),
    DOTS("dots", "Точки", "Светодиодная матрица из круглых точек, как заголовки «Silver Haze» (собрано tools/build_dots_font.py)"),
    ALEPH("aleph", "Алеф", "Высокие светлые буквы, снятые с присланной таблицы: латиница и кириллица")
}

private val grotesk = FontFamily(
    Font(R.font.inter_tight_regular, FontWeight.Normal),
    Font(R.font.inter_tight_medium, FontWeight.Medium),
    Font(R.font.inter_tight_semibold, FontWeight.SemiBold),
    Font(R.font.inter_tight_bold, FontWeight.Bold)
)

// одно начертание на все веса, чтобы Android не «жирнил» его искусственно
private val liquid = FontFamily(
    Font(R.font.neu_liquid, FontWeight.Normal),
    Font(R.font.neu_liquid, FontWeight.Medium),
    Font(R.font.neu_liquid, FontWeight.SemiBold),
    Font(R.font.neu_liquid, FontWeight.Bold)
)

private fun single(res: Int) = FontFamily(
    Font(res, FontWeight.Normal),
    Font(res, FontWeight.Medium),
    Font(res, FontWeight.SemiBold),
    Font(res, FontWeight.Bold)
)

private val poster by lazy {
    FontFamily(
        Font(R.font.philosopher_regular, FontWeight.Normal),
        Font(R.font.philosopher_regular, FontWeight.Medium),
        Font(R.font.philosopher_bold, FontWeight.SemiBold),
        Font(R.font.philosopher_bold, FontWeight.Bold)
    )
}
private val grimoire by lazy { single(R.font.ruslan) }
private val cutoutFont by lazy { single(R.font.underdog) }
private val neptune by lazy { single(R.font.neu_wave) }
private val stone by lazy { single(R.font.russo) }
private val forum by lazy { single(R.font.forum) }
private val spur by lazy { single(R.font.neu_spur) }
private val grit by lazy { single(R.font.neu_grit) }
// латиница готическая, кириллица — вязь Ruslan Display (собрано tools/build_gothic_fonts.py)
private val gothic by lazy { single(R.font.gothic) }
private val fraktur by lazy { single(R.font.fraktur) }
private val grim by lazy { single(R.font.grim) }
private val deerFont by lazy { single(R.font.neu_deer) }
private val ansiFont by lazy { single(R.font.neu_ansi) }
private val mayhemFont by lazy { single(R.font.neu_mayhem) }
private val bravaFont by lazy { single(R.font.neu_brava) }
private val drexciyaFont by lazy { single(R.font.drexciya) }
private val gesamtFont by lazy { single(R.font.gesamt) }
private val gunFont by lazy { single(R.font.neu_gun) }
private val hermitFont by lazy { single(R.font.neu_hermit) }
private val garamond by lazy { single(R.font.eb_garamond) }
private val pixelFont by lazy { single(R.font.neu_pixel) }
// шрифт «Алеф» (tools/build_aleph_font.py): контуры сняты с присланной таблицы букв
private val alephFont by lazy { single(R.font.neu_aleph) }
private val aura by lazy { single(R.font.dela) }
private val tall by lazy { single(R.font.oswald_bold) }
private val drip by lazy { single(R.font.wetpaint) }
// шрифты тем «с постеров» (см. tools/build_poster_fonts.py и CHANGES_AND_PLANS.md)
private val distress by lazy { single(R.font.rubik_distressed) }
private val puddle by lazy { single(R.font.rubik_puddles) }
private val fax by lazy { single(R.font.rubik_brokenfax) }
private val glitchF by lazy { single(R.font.rubik_glitch) }
private val cells by lazy { single(R.font.rubik_microbe) }
private val arcade by lazy { single(R.font.neu_arcade) }
private val oldMaster by lazy { single(R.font.neu_master) }
private val tropic by lazy { single(R.font.neu_tropic) }
private val haze by lazy { single(R.font.neu_haze) }
private val rhythm by lazy { single(R.font.neu_rhythm) }
private val scanF by lazy { single(R.font.neu_scan) }
private val crt by lazy { single(R.font.neu_crt) }
private val abaddon by lazy { single(R.font.abaddon) }
private val albert by lazy { single(R.font.albert) }
private val angular by lazy { single(R.font.angular) }
private val blackletter by lazy { single(R.font.blackletter) }
private val chang by lazy { single(R.font.chang) }
private val germanica by lazy { single(R.font.germanica) }
private val proclamate by lazy { single(R.font.proclamate) }
private val quill by lazy { single(R.font.quill) }
private val shadowed by lazy { single(R.font.shadowed) }
private val omen by lazy { single(R.font.cormorant_unicase) }
private val scroll by lazy { single(R.font.kurale) }
private val blippo by lazy { single(R.font.blippo_black) }
private val mercuryFont by lazy { single(R.font.mat_mercury_font) }
private val obsidianFont by lazy { single(R.font.mat_obsidian_font) }
private val dots by lazy { single(R.font.neu_dots) }
private val chromeDrop by lazy { single(R.font.chrome_drop_font) }
private val chromeWire by lazy { single(R.font.chrome_wire_font) }

// ───────────────────────── текущий выбор ─────────────────────────

/** Выбранные цвета и шрифт. Это состояние Compose: при смене экран перерисовывается сам. */
object Look {
    var colors by mutableStateOf(Colorways.classic)
        private set
    var font by mutableStateOf(AppFont.SYSTEM)
        private set
    var textFx by mutableStateOf(TextFx.PLAIN)
        private set
    var volume by mutableStateOf(VolStyle.GRAIN)
        private set
    var wave by mutableStateOf(WaveStyle.ECHO)
        private set
    /** Стихия для волны, громкости и руки в теме «Стихии» (и в стилях «Стихии» других тем). */
    var element by mutableStateOf(Element.STORM)
        private set
    /** Эффект поверх всего экрана (VHS, 1 бит, дым…), не зависит от темы. */
    var screenFx by mutableStateOf(ScreenFx.OFF)
        private set
    var brackets by mutableStateOf(true)
    var disc by mutableStateOf(false)
    var spin by mutableStateOf(true)
    var tinted by mutableStateOf(false)
    /** Свои картинки темы для треков без обложки (выкл — общие). */
    var themeCovers by mutableStateOf(true)
    /** Дым и пузырьки поверх экрана в теме Brava. */
    var bravaSmoke by mutableStateOf(true)
    var libAlbums by mutableStateOf(0)
    var libPlaylists by mutableStateOf(0)
    var libArtists by mutableStateOf(0)
        private set
    /** Настройки виджета: значения по ключам из [WidgetOpt]. */
    var widget by mutableStateOf(mapOf<String, String>())
        private set
    var sheetOpen by mutableStateOf(false)

    /** Шрифт обычного текста (null — системный). */
    val body: FontFamily? get() = when (font) { AppFont.SYSTEM -> null; AppFont.POSTER -> poster; AppFont.HERMIT -> garamond; else -> grotesk }

    /** Шрифт заголовков. */
    val display: FontFamily? get() = familyOf(font)

    fun familyOf(f: AppFont): FontFamily? = when (f) {
        AppFont.SYSTEM -> null
        AppFont.GROTESK -> grotesk
        AppFont.LIQUID -> liquid
        AppFont.AURA -> aura
        AppFont.TALL -> tall
        AppFont.DRIP -> drip
        AppFont.POSTER -> poster
        AppFont.GRIMOIRE -> grimoire
        AppFont.CUTOUT -> cutoutFont
        AppFont.NEPTUNE -> neptune
        AppFont.STONE -> stone
        AppFont.KALI -> forum
        AppFont.SPUR -> spur
        AppFont.GRIT -> grit
        AppFont.GOTHIC -> gothic
        AppFont.FRAKTUR -> fraktur
        AppFont.GRIM -> grim
        AppFont.DEER -> deerFont
        AppFont.ANSI -> ansiFont
        AppFont.MAYHEM -> mayhemFont
        AppFont.PIXEL -> pixelFont
        AppFont.ALEPH -> alephFont
        AppFont.HERMIT -> hermitFont
        AppFont.GUN -> gunFont
        AppFont.DISTRESS -> distress
        AppFont.PUDDLE -> puddle
        AppFont.FAX -> fax
        AppFont.GLITCH -> glitchF
        AppFont.CELLS -> cells
        AppFont.ARCADE -> arcade
        AppFont.OLDMASTER -> oldMaster
        AppFont.TROPIC -> tropic
        AppFont.HAZE -> haze
        AppFont.RHYTHM -> rhythm
        AppFont.SCAN -> scanF
        AppFont.CRT -> crt
        AppFont.ABADDON -> abaddon
        AppFont.ALBERT -> albert
        AppFont.ANGULAR -> angular
        AppFont.BLACKLETTER -> blackletter
        AppFont.CHANG -> chang
        AppFont.GERMANICA -> germanica
        AppFont.PROCLAMATE -> proclamate
        AppFont.QUILL -> quill
        AppFont.SHADOWED -> shadowed
        AppFont.OMEN -> omen
        AppFont.SCROLL -> scroll
        AppFont.BLIPPO -> blippo
        AppFont.BRAVA -> bravaFont
        AppFont.DREXCIYA -> drexciyaFont
        AppFont.GESAMT -> gesamtFont
        AppFont.DOTS -> dots
        AppFont.MERCURY -> mercuryFont
        AppFont.OBSIDIAN -> obsidianFont
        AppFont.CHROME_DROP -> chromeDrop
        AppFont.CHROME_WIRE -> chromeWire
    }

    /** Кегль заголовка: «жидкий» шрифт заметно шире, поэтому для него свой размер. */
    fun size(normal: Float, wide: Float): TextUnit = if (font == AppFont.LIQUID || font == AppFont.AURA || font == AppFont.GRIMOIRE || font == AppFont.STONE ||
        font == AppFont.ARCADE || font == AppFont.PUDDLE || font == AppFont.CELLS || font == AppFont.TROPIC || font == AppFont.HAZE ||
        font == AppFont.GERMANICA || font == AppFont.PROCLAMATE || font == AppFont.SHADOWED || font == AppFont.BLIPPO || font == AppFont.OBSIDIAN ||
        font == AppFont.DOTS || font == AppFont.CHROME_DROP || font == AppFont.CHROME_WIRE || font == AppFont.ANSI || font == AppFont.DEER) wide.sp else normal.sp

    fun load(ctx: Context) {
        WaveTex.init(ctx)
        MoodFx.init(ctx)
        OrnArt.init(ctx)
        EntArt.init(ctx)
        ElementArt.init(ctx)
        StripArt.init(ctx)
        ZRingArt.init(ctx)
        GesamtArt.init(ctx)
        DrexciyaArt.init(ctx)
        MayhemArt.init(ctx)
        MayhemPaper.init(ctx)
        WheelArt.init(ctx)
        BravaArt.init(ctx)
        AlephArt.init(ctx)
        PixelArt.init(ctx)
        val p = ctx.getSharedPreferences("neu", Context.MODE_PRIVATE)
        element = Element.entries.firstOrNull { it.key == p.getString("element", null) } ?: Element.STORM
        // эффект, после включения которого приложение ни разу не прожило 2,5 с (упало), не восстанавливаем
        val sfx = ScreenFx.entries.firstOrNull { it.key == p.getString("sfx", null) } ?: ScreenFx.OFF
        screenFx = if (sfx != ScreenFx.OFF && !p.getBoolean("sfx_ok", true)) ScreenFx.OFF else sfx
        colors = ThemeStore.find(ctx, p.getString("theme", null)) ?: Colorways.all.first { it.key == "esfeer" }
        if (colors.key == "elements") colors = elementColorway(element)
        font = AppFont.entries.firstOrNull { it.key == p.getString("font", null) } ?: AppFont.GROTESK
        textFx = TextFx.entries.firstOrNull { it.key == p.getString("textfx", null) } ?: TextFx.DUO
        volume = VolStyle.entries.firstOrNull { it.key == p.getString("volume", null) } ?: VolStyle.LINE
        wave = WaveStyle.entries.firstOrNull { it.key == p.getString("wave", null) } ?: WaveStyle.ECHO
        // темы «Серебро», выбранные до появления колеса, получают его один раз; потом громкость меняется как обычно
        if (!p.getBoolean("wheel_added", false)) {
            if (colors.fx.startsWith("silver") && volume == VolStyle.GLOW) chooseVolume(ctx, VolStyle.WHEEL)
            p.edit().putBoolean("wheel_added", true).apply()
        }
        // новые волны «Металла» и «Ночи»: один раз заменяют прежние у тех, кто уже на этих темах
        if (!p.getBoolean("own_waves_1", false)) {
            when (colors.key) {
                "mercury" -> WaveStyle.MERCURY_BEADS
                "obsidian" -> WaveStyle.SHARDS
                DOT_NIGHT_RED -> WaveStyle.RELIEF
                DOT_NIGHT_BW -> WaveStyle.TYPEWRITER
                else -> null
            }?.let { wave = it; p.edit().putString("wave", it.key).apply() }
            p.edit().putBoolean("own_waves_1", true).apply()
        }
        if (!p.getBoolean("own_waves_2", false)) {
            when (colors.key) {
                DOT_INDIGO -> WaveStyle.FLOCK
                DOT_FORCE -> WaveStyle.PIXEL_MOTH
                DOT_HIGH -> WaveStyle.HAZE
                DOT_BIBLE -> WaveStyle.HERBARIUM
                else -> null
            }?.let { wave = it; p.edit().putString("wave", it.key).apply() }
            p.edit().putBoolean("own_waves_2", true).apply()
        }
        if (!p.getBoolean("own_waves_3", false)) {
            if (colors.key == "obsidian") { wave = WaveStyle.ORB; p.edit().putString("wave", wave.key).apply() }
            p.edit().putBoolean("own_waves_3", true).apply()
        }
        brackets = p.getBoolean("brackets", true)
        disc = p.getBoolean("disc", false)
        spin = p.getBoolean("disc_spin", true)
        tinted = p.getBoolean("disc_tint", false)
        themeCovers = p.getBoolean("theme_covers", true)
        bravaSmoke = p.getBoolean("brava_smoke", true)
        libAlbums = p.getInt("lib_albums_style", if (p.getBoolean("lib_albums", false)) 1 else 0)
        libPlaylists = p.getInt("lib_playlists_style", if (p.getBoolean("lib_playlists", false)) 1 else 0)
        libArtists = p.getInt("lib_artists_style", if (p.getBoolean("lib_artists", false)) 1 else 0)
        widget = WidgetOpt.entries.associate { it.key to it.read(ctx) }
        ArtistThemes.load(ctx)
    }

    /** Выбрать тему: цвета, её набор вида (волна, громкость, текст, шрифт) и виджет. Потом любое можно поменять по отдельности. */
    fun chooseColors(ctx: Context, c: Colorway) {
        ArtistThemes.userChose() // тему выбрали руками — тема артиста её не перебивает, пока играет тот же артист
        colors = if (c.key == "elements") elementColorway(element) else c
        ThemeStore.bundleOf(c)?.let { applySet(ctx, it) }
        if (c.key == "stamp") {
            if (libAlbums == 0) cycleTo(ctx, "lib_albums").also { libAlbums = 4 }
            if (libPlaylists == 0) cycleTo(ctx, "lib_playlists").also { libPlaylists = 4 }
            if (libArtists == 0) cycleTo(ctx, "lib_artists").also { libArtists = 4 }
        }
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putString("theme", c.key).apply()
        PlayerWidget.render(ctx)
    }

    /**
     * Тема артиста: цвета и набор вида (волна, громкость, текст, шрифт) ставятся только на время и в prefs
     * не пишутся — там остаётся обычный выбранный вид, к нему возвращает [restoreSaved].
     */
    fun applyTemporary(ctx: Context, c: Colorway) {
        colors = if (c.key == "elements") elementColorway(element) else c
        ThemeStore.bundleOf(c)?.let { s ->
            wave = s.wave
            volume = s.volume
            textFx = s.textFx
            font = s.font
            s.brackets?.let { brackets = it }
        }
        PlayerWidget.render(ctx)
    }

    /** Вернуть выбранный и сохранённый вид (когда артист с темой закончился). */
    fun restoreSaved(ctx: Context) {
        val p = ctx.getSharedPreferences("neu", Context.MODE_PRIVATE)
        colors = ThemeStore.find(ctx, p.getString("theme", null)) ?: Colorways.all.first { it.key == "esfeer" }
        if (colors.key == "elements") colors = elementColorway(element)
        font = AppFont.entries.firstOrNull { it.key == p.getString("font", null) } ?: AppFont.GROTESK
        textFx = TextFx.entries.firstOrNull { it.key == p.getString("textfx", null) } ?: TextFx.DUO
        volume = VolStyle.entries.firstOrNull { it.key == p.getString("volume", null) } ?: VolStyle.LINE
        wave = WaveStyle.entries.firstOrNull { it.key == p.getString("wave", null) } ?: WaveStyle.ECHO
        brackets = p.getBoolean("brackets", true)
        PlayerWidget.render(ctx)
    }

    fun applySet(ctx: Context, s: LookSet) {
        chooseWave(ctx, s.wave)
        chooseVolume(ctx, s.volume)
        chooseTextFx(ctx, s.textFx)
        chooseFont(ctx, s.font)
        s.brackets?.let { chooseBrackets(ctx, it) }
    }

    fun chooseBrackets(ctx: Context, on: Boolean) {
        brackets = on
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putBoolean("brackets", on).apply()
    }

    fun chooseTextFx(ctx: Context, f: TextFx) {
        textFx = f
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putString("textfx", f.key).apply()
    }

    fun chooseVolume(ctx: Context, v: VolStyle) {
        volume = v
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putString("volume", v.key).apply()
    }

    /** Временный эффект для игр: не сохраняется в настройках. */
    fun tempScreenFx(fx: ScreenFx) { screenFx = fx }

    fun chooseScreenFx(ctx: Context, fx: ScreenFx) {
        screenFx = fx
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit()
            .putString("sfx", fx.key).putBoolean("sfx_ok", false).apply()
    }

    /** Эффект проработал несколько секунд без падения — можно запоминать насовсем. */
    fun confirmScreenFx(ctx: Context) {
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putBoolean("sfx_ok", true).apply()
    }

    /** Выбор стихии: волна и громкость переключаются на «Стихии», цвета темы «Стихии» перекрашиваются. */
    fun chooseElement(ctx: Context, e: Element) {
        element = e
        if (colors.key == "elements") colors = elementColorway(e)
        chooseWave(ctx, WaveStyle.ELEMENT)
        chooseVolume(ctx, VolStyle.ELEMENT)
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putString("element", e.key).apply()
        PlayerWidget.render(ctx)
    }

    fun chooseWave(ctx: Context, w: WaveStyle) {
        wave = w
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putString("wave", w.key).apply()
    }

    fun toggleBrackets(ctx: Context) {
        brackets = !brackets
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putBoolean("brackets", brackets).apply()
    }

    fun toggleDisc(ctx: Context, key: String) {
        val value = when (key) {
            "disc" -> { disc = !disc; disc }
            "disc_spin" -> { spin = !spin; spin }
            else -> { tinted = !tinted; tinted }
        }
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putBoolean(key, value).apply()
        PlayerWidget.render(ctx)
    }

    fun toggleBravaSmoke(ctx: Context) {
        bravaSmoke = !bravaSmoke
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putBoolean("brava_smoke", bravaSmoke).apply()
    }

    fun toggleThemeCovers(ctx: Context) {
        themeCovers = !themeCovers
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putBoolean("theme_covers", themeCovers).apply()
        PlayerWidget.render(ctx)
    }

    private fun cycleTo(ctx: Context, key: String) =
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putInt(key + "_style", 4).apply()

    fun cycleLib(ctx: Context, key: String) {
        val next = when (key) {
            "lib_albums" -> { libAlbums = (libAlbums + 1) % 5; libAlbums }
            "lib_playlists" -> { libPlaylists = (libPlaylists + 1) % 5; libPlaylists }
            else -> { libArtists = (libArtists + 1) % 5; libArtists }
        }
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putInt(key + "_style", next).apply()
    }

    /** Поставить значение настройки виджета прямо (список в меню «Оформление» → «Ещё»). */
    fun setWidget(ctx: Context, o: WidgetOpt, value: String) {
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putString(o.key, value).apply()
        widget = widget + (o.key to value)
        PlayerWidget.render(ctx)
    }

    fun cycleWidget(ctx: Context, o: WidgetOpt) {
        val keys = o.values.map { it.first }
        val next = keys[(keys.indexOf(o.read(ctx)) + 1) % keys.size]
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putString(o.key, next).apply()
        widget = widget + (o.key to next)
        PlayerWidget.render(ctx)
    }

    fun chooseFont(ctx: Context, f: AppFont) {
        font = f
        ctx.getSharedPreferences("neu", Context.MODE_PRIVATE).edit().putString("font", f.key).apply()
    }
}

/** Цвета текущей темы под прежними именами — остальной код обращается к ним как раньше. */
object Neu {
    val bg get() = Look.colors.bg
    val bgTop get() = bg
    val bgBottom get() = bg
    val flat get() = bg // плоский фон, без градиента
    val surface get() = Look.colors.surface
    val text get() = Look.colors.text
    val textDim get() = Look.colors.textDim
    val textFaint get() = Look.colors.textFaint
    val accent get() = Look.colors.accent
    val accent2 get() = Look.colors.accent2
    val danger get() = Look.colors.danger
    val line get() = Look.colors.line
    val lineSoft get() = Look.colors.lineSoft
    val lineStrong get() = Look.colors.lineStrong
    val inset get() = Look.colors.inset
    val knob get() = Look.colors.knob
    val track get() = Look.colors.track
    val tile get() = Look.colors.tile
    val ink get() = Look.colors.ink
    val artTop get() = Look.colors.artTop
    val artBottom get() = Look.colors.artBottom
    val trActive get() = Look.colors.trActive
    val trIdle get() = Look.colors.trIdle
}

private fun Typography.withFamily(f: FontFamily): Typography {
    fun TextStyle.f() = copy(fontFamily = f, letterSpacing = if (Look.font == AppFont.POSTER) (-0.3).sp else 0.sp)
    return copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f()
    )
}

@Composable
fun NeuTheme(content: @Composable () -> Unit) {
    val c = Look.colors
    val scheme = if (c.light)
        lightColorScheme(primary = c.text, onSurface = c.text, surface = c.surface, surfaceContainer = c.surface)
    else
        darkColorScheme(primary = c.text, onSurface = c.text, surface = c.surface, surfaceContainer = c.surface)
    val base = Typography()
    val body = Look.body

    // значки статус-бара: тёмные на светлой теме, светлые на тёмной
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = c.light
            isAppearanceLightNavigationBars = c.light
        }
        window.decorView.setBackgroundColor(c.bg.toArgb())
    }

    CompositionLocalProvider(LocalTextFx provides Look.textFx) {
        MaterialTheme(
            colorScheme = scheme,
            typography = if (body == null) base else base.withFamily(body),
            content = content
        )
    }
}

// ───────────────────────── меню «Оформление» ─────────────────────────

// Само меню «Оформление» (вкладки «Темы», «Вид», «Ещё») — в LookMenu.kt, семейства тем — в ThemeFamilies.kt.

/** Строка выбора. С [onLong] — ещё и долгое нажатие (так открывается меню темы). */
@Composable
internal fun ChoiceRow(
    selected: Boolean,
    onClick: () -> Unit,
    onLong: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLong)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .then(if (selected) Modifier.neuBrackets() else Modifier)
            .then(
                if (onLong == null) Modifier.selectable(selected = selected, onClick = onClick)
                else Modifier.pointerInput(Unit) { detectTapGestures(onTap = { click() }, onLongPress = { long?.invoke() }) }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** Образец темы: фон и её основные цвета. */
@Composable
internal fun Swatch(c: Colorway) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(c.bg)
            .border(1.dp, Neu.lineStrong, CircleShape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        (listOf(c.accent, c.accent2) + c.stripe + c.text).distinct().forEach {
            Box(Modifier.size(14.dp).clip(CircleShape).background(it))
        }
    }
}
