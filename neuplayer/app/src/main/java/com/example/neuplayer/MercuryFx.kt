package com.example.neuplayer

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.sin

/** «Хром»: жидкая ртуть. Тяжёлая капля на позиции, струйка позади, капельки впереди сливаются с ней. */
private fun mercuryMargin(h: Float) = h * 0.22f

fun mercurySeek(x: Float, w: Float, h: Float): Float =
    ((x - mercuryMargin(h)) / (w - 2 * mercuryMargin(h))).coerceIn(0f, 1f)

private const val BALLS = 32

/** Шары (x, y, радиус) в dp; из их общего поля шейдер лепит одну поверхность. */
private fun balls(a: FloatArray, est: Float, t: Float, w: Float, h: Float): FloatArray {
    val out = FloatArray(BALLS * 3)
    var k = 0
    fun ball(x: Float, y: Float, r: Float) { out[k++] = x; out[k++] = y; out[k++] = r }
    val m = mercuryMargin(h)
    val cy = h / 2f
    val x = m + est * (w - 2 * m)
    val live = a[(est * (a.size - 1)).toInt().coerceIn(0, a.size - 1)].coerceAtMost(1f)
    val start = maxOf(m, x - 100f)
    for (i in 0 until 14) {
        val f = i / 14f
        val bx = start + (x - 10f - start) * f
        ball(bx, cy + 2.2f * sin(bx / 14f + t * 2f), 1.8f + 3.6f * f * f)
    }
    ball(x, cy, 15f + 2.5f * live + 0.5f * sin(t * 5f))
    ball(x - 14f, cy + 1f + sin(t * 3.1f), 9f)
    ball(x + 9f, cy - 2f + 2f * sin(t * 4.3f) * live, 8.5f)
    for (i in 0 until 15) {
        val f = (i + 0.5f) / 15f
        val dx = m + f * (w - 2 * m)
        var peak = 0f
        for (j in i * a.size / 15 until (i + 1) * a.size / 15) peak = maxOf(peak, a[j].coerceAtMost(1f))
        val pull = (1f - (dx - x) / 50f).coerceIn(0f, 1f)
        ball(dx - (dx - x) * pull * pull * 0.6f, cy + 2f * sin(i * 2.7f), if (dx <= x) 0f else 1.5f + 4f * peak)
    }
    return out
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object Liquid {
    val shader = RuntimeShader("""
uniform float3 balls[32];
uniform float density;

float2 field(float2 p) {
    float f = 0.0;
    float rs = 0.0;
    for (int i = 0; i < 32; i++) {
        float3 b = balls[i];
        float2 q = p - b.xy;
        float s = b.z * b.z / (dot(q, q) + 0.25);
        s = s * s;
        f += s;
        rs += s * b.z;
    }
    return float2(f, rs / max(f, 0.0001));
}

float height(float2 p) {
    float2 v = field(p);
    return sqrt(clamp(1.0 - 1.0 / sqrt(max(v.x, 1.0)), 0.0, 1.0)) * v.y * 0.8;
}

float band(float v) {
    float c = mix(0.27, 0.92, smoothstep(-1.0, -0.82, v));
    c = mix(c, 1.0, smoothstep(-0.82, -0.62, v));
    c = mix(c, 0.59, smoothstep(-0.62, -0.45, v));
    c = mix(c, 0.80, smoothstep(-0.45, -0.2, v));
    c = mix(c, 0.47, smoothstep(-0.2, 0.0, v));
    c = mix(c, 0.09, smoothstep(0.0, 0.14, v));
    c = mix(c, 0.24, smoothstep(0.14, 0.3, v));
    c = mix(c, 0.93, smoothstep(0.3, 0.5, v));
    c = mix(c, 0.75, smoothstep(0.5, 0.72, v));
    return mix(c, 0.16, smoothstep(0.72, 1.0, v));
}

half4 main(float2 fc) {
    float2 p = fc / density;
    float f = field(p).x;
    float a = smoothstep(0.88, 1.12, f);
    float sh = smoothstep(0.15, 1.3, field(p - float2(0.0, 3.5)).x) * 0.22;
    if (a <= 0.0) return half4(0.0, 0.0, 0.0, sh);
    float e = 0.6;
    float gx = (height(p + float2(e, 0.0)) - height(p - float2(e, 0.0))) / (2.0 * e);
    float gy = (height(p + float2(0.0, e)) - height(p - float2(0.0, e))) / (2.0 * e);
    float3 n = normalize(float3(-gx * 1.3, -gy * 1.3, 1.0));
    float2 r = 2.0 * n.z * n.xy;
    float c = band(clamp(r.y + 0.22 * r.x, -1.0, 1.0));
    float2 q = r - float2(-0.45, -0.5);
    c += 0.75 * exp(-dot(q, q) / 0.012);
    c *= mix(0.35, 1.0, smoothstep(0.3, 0.55, n.z));
    c = clamp(c, 0.0, 1.0);
    float3 col = float3(c - 0.004, c, c + 0.008) * a;
    return half4(half3(col), a + sh * (1.0 - a));
}
""")
    val paint = Paint().apply { shader = Liquid.shader }
}

fun DrawScope.mercuryBeads(a: FloatArray, est: Float, t: Float) {
    val b = balls(a, est, t, size.width / density, size.height / density)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Liquid.shader.setFloatUniform("balls", b)
        Liquid.shader.setFloatUniform("density", density)
        drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, Liquid.paint)
    } else for (i in 0 until BALLS) { // Android 12 и старше: отдельные капли без слияния
        val r = b[i * 3 + 2] * density
        if (r <= 0f) continue
        val o = Offset(b[i * 3] * density, b[i * 3 + 1] * density)
        drawCircle(Brush.radialGradient(
            0f to Color.White, 0.3f to Color(0xFFCDCFD3), 0.75f to Color(0xFF35373C), 1f to Color(0xFF9A9DA3),
            center = Offset(o.x - r * 0.3f, o.y - r * 0.35f), radius = r * 1.5f), r, o)
    }
}
