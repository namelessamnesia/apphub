package com.example.neuplayer

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// Эффекты поверх всего экрана (меню «Оформление» → «Эффекты поверх экрана»). Не зависят от темы.
//  • Android 13+ (API 33): настоящий пост-эффект — шейдер AGSL обрабатывает готовую картинку интерфейса:
//    пикселизация, палитра, растр Байера, смещение строк и т. д.
//  • Ниже: упрощённый слой, нарисованный поверх (строки развёртки, зерно, туман, сетка пикселей, виньетка).
// Диалоги и нижние шторки — отдельные окна Android, эффект на них не ложится.

enum class ScreenFx(val key: String, val label: String, val note: String, val animated: Boolean) {
    OFF("off", "Выкл", "Без эффектов", false),
    VHS("vhs", "VHS", "Дрожание строк, цветные края, бегущая полоса помех, шум плёнки", true),
    CRT("crt", "ЭЛТ", "Кинескоп: выпуклый экран, строки развёртки, виньетка", true),
    BIT1("bit1", "1 бит", "Только чёрное и белое, растр Байера — как плакат в теме «Рыцарь»", false),
    BIT8("bit8", "8 бит", "256 цветов, крупные пиксели и растр", false),
    BIT16("bit16", "16 бит", "Мелкие пиксели, по 16 оттенков на цвет, мягкий растр", false),
    GAMEBOY("gameboy", "Game Boy", "Четыре оттенка зелёного и пиксели", false),
    SMOKE("smoke", "Дым", "Плывущий вверх туман, гуще внизу", true),
    GRAIN("grain", "Плёнка", "Живое зерно и тёмные углы", true)
}

// ───────────────────────── шейдеры (AGSL) ─────────────────────────

private const val HEAD = """
uniform shader content;
uniform float2 resolution;
uniform float time;
uniform float px;
float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
float bayer4(float2 c) {
    float2 q = mod(floor(c), 4.0);
    float2 a = mod(q, 2.0);
    float2 b = floor(q / 2.0);
    float v = (a.x < 0.5) ? ((a.y < 0.5) ? 0.0 : 2.0) : ((a.y < 0.5) ? 3.0 : 1.0);
    float w = (b.x < 0.5) ? ((b.y < 0.5) ? 0.0 : 2.0) : ((b.y < 0.5) ? 3.0 : 1.0);
    return (v * 4.0 + w + 0.5) / 16.0;
}
"""

private const val VHS_SRC = HEAD + """
half4 main(float2 fc) {
    float2 uv = fc / resolution;
    float bar = fract(time * 0.11);
    float band = smoothstep(0.07, 0.0, abs(uv.y - bar));
    float row = floor(fc.y / (2.0 * px));
    float n = hash(float2(row, floor(time * 24.0)));
    float jit = (n - 0.5) * 0.7 * px + band * (n - 0.5) * 16.0 * px;
    float gl = step(0.985, hash(float2(floor(time * 3.0), 7.0))) * step(abs(uv.y - fract(time * 0.37)), 0.03);
    jit += gl * 26.0 * px;
    float2 p = float2(fc.x + jit, fc.y);
    float ca = (1.6 + band * 3.5) * px;
    half4 cr = content.eval(float2(p.x + ca, p.y));
    half4 cg = content.eval(p);
    half4 cb = content.eval(float2(p.x - ca, p.y));
    half4 bl = content.eval(float2(p.x - 3.0 * px, p.y));
    half3 col = half3(cr.r, cg.g, cb.b);
    col = mix(col, bl.rgb, half(0.25));
    float sl = 0.5 + 0.5 * sin(fc.y / px * 3.14159265);
    col *= half(0.88 + 0.12 * sl);
    float nz = hash(fc + float2(time * 60.0, time * 37.0));
    col += half((nz - 0.5) * 0.10);
    half lum = dot(col, half3(0.3, 0.59, 0.11));
    col = mix(col, half3(lum + 0.12), half(band * 0.6));
    float2 q = uv - 0.5;
    col *= half(1.0 - dot(q, q) * 0.9);
    col *= half3(1.03, 1.0, 0.97);
    return half4(col, cg.a);
}
"""

private const val CRT_SRC = HEAD + """
half4 main(float2 fc) {
    float2 uv = fc / resolution;
    float2 q = uv * 2.0 - 1.0;
    q *= 1.0 + 0.035 * dot(q, q);
    float2 u = q * 0.5 + 0.5;
    if (u.x < 0.0 || u.x > 1.0 || u.y < 0.0 || u.y > 1.0) { return half4(0.0, 0.0, 0.0, 1.0); }
    float2 p = u * resolution;
    float s = 0.6 * px;
    half4 cr = content.eval(p + float2(s, 0.0));
    half4 cg = content.eval(p);
    half4 cb = content.eval(p - float2(s, 0.0));
    half3 col = half3(cr.r, cg.g, cb.b);
    float line = 0.5 + 0.5 * sin(p.y / (px * 1.5) * 3.14159265);
    col *= half(0.80 + 0.20 * line);
    float m = mod(floor(p.x / px), 3.0);
    half3 mask = half3(m < 0.5 ? 1.0 : 0.88, (m > 0.5 && m < 1.5) ? 1.0 : 0.88, m > 1.5 ? 1.0 : 0.88);
    col *= mask;
    float2 w = uv - 0.5;
    col *= half(clamp(1.0 - 1.1 * dot(w, w), 0.0, 1.0));
    col *= half(1.08 + 0.012 * sin(time * 50.0));
    return half4(col, 1.0);
}
"""

private const val BIT1_SRC = HEAD + """
half4 main(float2 fc) {
    float cell = max(1.0, 1.25 * px);
    float2 id = floor(fc / cell);
    half4 c = content.eval((id + 0.5) * cell);
    float l = dot(c.rgb, half3(0.299, 0.587, 0.114));
    l = pow(clamp((l - 0.05) / 0.95, 0.0, 1.0), 0.6);
    float on = step(bayer4(id), l);
    return half4(half3(on), c.a);
}
"""

private const val BIT8_SRC = HEAD + """
half4 main(float2 fc) {
    float cell = max(1.0, 2.0 * px);
    float2 id = floor(fc / cell);
    half4 c = content.eval((id + 0.5) * cell);
    float t = bayer4(id) - 0.5;
    float3 v = clamp((float3(c.rgb) - 0.035) / 0.965, 0.0, 1.0);
    float3 lv = float3(7.0, 7.0, 3.0);
    float3 q = floor(v * lv + 0.5 + t * 0.9) / lv;
    return half4(half3(clamp(q, 0.0, 1.0)), c.a);
}
"""

private const val BIT16_SRC = HEAD + """
half4 main(float2 fc) {
    float cell = max(1.0, 1.5 * px);
    float2 id = floor(fc / cell);
    half4 c = content.eval((id + 0.5) * cell);
    float t = bayer4(id) - 0.5;
    float3 v = clamp((float3(c.rgb) - 0.03) / 0.97, 0.0, 1.0);
    float3 lv = float3(15.0, 15.0, 15.0);
    float3 q = floor(v * lv + 0.5 + t * 0.8) / lv;
    return half4(half3(clamp(q, 0.0, 1.0)), c.a);
}
"""

private const val GAMEBOY_SRC = HEAD + """
half4 main(float2 fc) {
    float cell = max(1.0, 2.0 * px);
    float2 id = floor(fc / cell);
    half4 c = content.eval((id + 0.5) * cell);
    float l = clamp((dot(c.rgb, half3(0.299, 0.587, 0.114)) - 0.04) / 0.96, 0.0, 1.0);
    float idx = floor(clamp(l * 3.0 + (bayer4(id) - 0.5) * 0.9 + 0.5, 0.0, 3.0));
    half3 col = idx < 0.5 ? half3(0.059, 0.220, 0.059)
              : (idx < 1.5 ? half3(0.188, 0.384, 0.188)
              : (idx < 2.5 ? half3(0.545, 0.675, 0.059) : half3(0.608, 0.737, 0.059)));
    return half4(col, c.a);
}
"""

private const val SMOKE_SRC = HEAD + """
float vn(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), u.x),
               mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x), u.y);
}
float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * vn(p);
        p = p * 2.02 + float2(17.0, 9.0);
        a *= 0.5;
    }
    return v;
}
half4 main(float2 fc) {
    float2 uv = fc / resolution;
    half4 c = content.eval(fc);
    float2 q = float2(uv.x * resolution.x / resolution.y, uv.y) * 2.6;
    q.y += time * 0.05;
    q.x += sin(time * 0.07) * 0.6;
    float n = fbm(q + 1.6 * fbm(q * 0.9 + float2(time * 0.04, 0.0)));
    float fog = smoothstep(0.30, 0.85, n);
    float k = fog * (0.25 + 0.55 * uv.y);
    half3 smoke = half3(0.72, 0.70, 0.78);
    half3 col = mix(c.rgb, smoke, half(k * 0.62));
    return half4(col, c.a);
}
"""

private const val GRAIN_SRC = HEAD + """
half4 main(float2 fc) {
    half4 c = content.eval(fc);
    float fr = floor(time * 24.0);
    float n = hash(floor(fc / max(1.0, 0.9 * px)) + fr * 17.0);
    float2 q = fc / resolution - 0.5;
    half3 col = c.rgb * half(1.0 - 0.9 * dot(q, q)) + half((n - 0.5) * 0.16);
    return half4(col, c.a);
}
"""

private fun agslSource(fx: ScreenFx): String? = when (fx) {
    ScreenFx.OFF -> null
    ScreenFx.VHS -> VHS_SRC
    ScreenFx.CRT -> CRT_SRC
    ScreenFx.BIT1 -> BIT1_SRC
    ScreenFx.BIT8 -> BIT8_SRC
    ScreenFx.BIT16 -> BIT16_SRC
    ScreenFx.GAMEBOY -> GAMEBOY_SRC
    ScreenFx.SMOKE -> SMOKE_SRC
    ScreenFx.GRAIN -> GRAIN_SRC
}

/** Шейдер или null (старый Android / ошибка компиляции — тогда рисуем упрощённый слой). */
private fun makeShader(fx: ScreenFx): Any? {
    val src = agslSource(fx) ?: return null
    if (Build.VERSION.SDK_INT < 33) return null
    return runCatching { newShader(src) }.getOrNull()
}

@RequiresApi(33)
private fun newShader(src: String): RuntimeShader = RuntimeShader(src)

@RequiresApi(33)
private fun GraphicsLayerScope.runShader(shader: Any, t: Float) {
    val s = shader as RuntimeShader
    s.setFloatUniform("resolution", size.width, size.height)
    s.setFloatUniform("time", t)
    s.setFloatUniform("px", density)
    renderEffect = RenderEffect.createRuntimeShaderEffect(s, "content").asComposeRenderEffect()
}

// ───────────────────────── корневой контейнер ─────────────────────────

/** Оборачивает всё приложение: накладывает выбранный экранный эффект ([Look.screenFx]). */
@Composable
fun ScreenFxHost(content: @Composable () -> Unit) {
    val fx = Look.screenFx
    val ctx = LocalContext.current
    val time = remember { mutableFloatStateOf(0f) }
    if (fx.animated) {
        LaunchedEffect(fx) {
            val t0 = androidx.compose.runtime.withFrameNanos { it }
            while (true) androidx.compose.runtime.withFrameNanos { time.floatValue = (it - t0) / 1_000_000_000f }
        }
    }
    // защита от «вечного краша»: эффект считается рабочим только если приложение прожило с ним пару секунд
    LaunchedEffect(fx) {
        if (fx != ScreenFx.OFF) { delay(2500); Look.confirmScreenFx(ctx) }
    }
    val shader = remember(fx) { if (fx == ScreenFx.OFF) null else makeShader(fx) }
    val fxMod = when {
        fx == ScreenFx.OFF -> Modifier
        shader != null -> Modifier.graphicsLayer {
            if (Build.VERSION.SDK_INT >= 33) runShader(shader, time.floatValue)
        }
        else -> Modifier.drawWithContent {
            drawContent()
            drawOverlay(fx, time.floatValue)
        }
    }
    Box(Modifier.fillMaxSize().then(fxMod)) { content() }
}

// ───────────────────────── упрощённый слой (Android ниже 13) ─────────────────────────

private fun DrawScope.scanlines(alpha: Float, period: Float, thick: Float) {
    val c = Color.Black.copy(alpha = alpha)
    var y = 0f
    while (y < size.height) {
        drawRect(c, Offset(0f, y), Size(size.width, thick))
        y += period
    }
}

private fun DrawScope.vignette(alpha: Float) {
    val r = hypot(size.width, size.height) * 0.62f
    drawRect(
        Brush.radialGradient(
            0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = alpha),
            center = center, radius = r
        )
    )
}

private fun DrawScope.pixelGrid(cell: Float, alpha: Float) {
    val c = Color.Black.copy(alpha = alpha)
    var x = cell
    while (x < size.width) { drawRect(c, Offset(x, 0f), Size(1f, size.height)); x += cell }
    var y = cell
    while (y < size.height) { drawRect(c, Offset(0f, y), Size(size.width, 1f)); y += cell }
}

private fun DrawScope.drawOverlay(fx: ScreenFx, t: Float) {
    val d = density
    val w = size.width
    val h = size.height
    val modes = Build.VERSION.SDK_INT >= 29 // режимы наложения Saturation/Color на API 28 не поддерживаются
    when (fx) {
        ScreenFx.OFF -> {}
        ScreenFx.VHS -> {
            scanlines(0.16f, 3f * d, 1f * d)
            val bh = h * 0.08f
            val y0 = ((t * 0.11f) % 1f) * h
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.08f), Color.Transparent), startY = y0, endY = y0 + bh),
                Offset(0f, y0), Size(w, bh)
            )
            val rnd = Random((t * 24f).toInt())
            repeat(10) {
                val yy = y0 + rnd.nextFloat() * bh
                val x = rnd.nextFloat() * w
                drawRect(Color.White.copy(alpha = 0.14f), Offset(x, yy), Size(rnd.nextFloat() * w * 0.4f, 1.2f * d))
            }
            val g = Random((t * 8f).toInt())
            if (g.nextFloat() > 0.88f) {
                val yy = g.nextFloat() * h
                drawRect(Color(0xFF00E5FF).copy(alpha = 0.10f), Offset(0f, yy), Size(w, 5f * d))
                drawRect(Color(0xFFFF2D95).copy(alpha = 0.10f), Offset(6f * d, yy + 2f * d), Size(w, 3f * d))
            }
            vignette(0.45f)
        }
        ScreenFx.CRT -> {
            scanlines(0.22f, 3f * d, 1.4f * d)
            vignette(0.6f)
            drawRect(Color.White.copy(alpha = 0.012f * (1f + sin(t * 50f))))
        }
        ScreenFx.BIT1 -> {
            if (modes) drawRect(Color(0xFF808080), blendMode = BlendMode.Saturation)
            drawRect(Color.Black.copy(alpha = 0.22f))
            pixelGrid(2f * d, 0.35f)
        }
        ScreenFx.BIT8 -> pixelGrid(2.5f * d, 0.30f)
        ScreenFx.BIT16 -> pixelGrid(1.6f * d, 0.18f)
        ScreenFx.GAMEBOY -> {
            if (modes) drawRect(Color(0xFF8BAC0F), blendMode = BlendMode.Color)
            else drawRect(Color(0xFF8BAC0F).copy(alpha = 0.25f))
            drawRect(Color(0xFF0F380F).copy(alpha = 0.18f))
            pixelGrid(2f * d, 0.30f)
        }
        ScreenFx.SMOKE -> {
            repeat(6) { i ->
                val r = w * (0.55f + 0.15f * sin(i + t * 0.1f))
                val cx = w * (0.5f + 0.5f * sin(t * 0.07f + i * 1.7f))
                val cy = h * (1.05f - ((t * 0.02f + i * 0.17f) % 1.1f))
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFB8B4C8).copy(alpha = 0.17f), Color.Transparent), center = Offset(cx, cy), radius = r),
                    r, Offset(cx, cy)
                )
            }
        }
        ScreenFx.GRAIN -> {
            val rnd = Random((t * 24f).toInt())
            repeat(900) {
                val light = rnd.nextBoolean()
                drawRect(
                    (if (light) Color.White else Color.Black).copy(alpha = 0.05f + rnd.nextFloat() * 0.12f),
                    Offset(rnd.nextFloat() * w, rnd.nextFloat() * h), Size(1.3f * d, 1.3f * d)
                )
            }
            vignette(0.35f)
        }
    }
}
