package com.the1ux.wallzy.engine.clock

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import com.the1ux.wallzy.engine.scene.WallpaperColors
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Digits made of clear glass. [shape] is in the pixels of the clock's bitmap, which is [width] by
 * [height]; [size] is the clock's width, from which all thicknesses follow.
 */
class LiquidGlass internal constructor(
    private val shape: Path,
    private val width: Int,
    private val height: Int,
    internal val size: Float,
    internal val tint: Int,
) {
    /**
     * How the glass is curved, at half size. Red and green hold the slope, pointing outwards, with
     * 128 for flat. Blue holds the distance to the edge, 128 on the edge itself and more inside.
     */
    val lens: Bitmap by lazy { Surface(LENS_SCALE).toLens() }

    /** For screens which cannot bend a picture: the light on the glass and a little frost. */
    private val sheen: Bitmap by lazy { Surface(1f).toSheen() }

    /** Needs nothing behind it, and works on every canvas. */
    fun drawSheen(canvas: Canvas, x: Float, y: Float, paint: Paint) = canvas.drawBitmap(sheen, x, y, paint)

    /** The shape of the glass, worked out for every pixel. */
    private inner class Surface(private val scale: Float) {
        val w = max(1, (width * scale).roundToInt())
        val h = max(1, (height * scale).roundToInt())
        val bevel = max(1.5f, size * BEVEL * scale)

        /** Distance to the edge in these pixels, greater than zero inside. */
        val distance: FloatArray
        val slopeX = FloatArray(w * h)
        val slopeY = FloatArray(w * h)

        init {
            val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(mask).apply { scale(scale, scale) }.drawPath(shape, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })
            val pixels = IntArray(w * h).also { mask.getPixels(it, 0, w, 0, 0, w, h) }
            mask.recycle()
            distance = signedDistance(pixels, w, h)
            // Glass has no razor-sharp corners, and would magnify the smallest step.
            distance.blur(w, h, 1)

            // A rounded edge that levels out towards the middle of each stroke.
            val rise = FloatArray(w * h) {
                val t = (distance[it] / bevel).coerceIn(0f, 1f)
                sqrt(1f - (1f - t) * (1f - t))
            }
            // Strokes thinner than two bevels would otherwise have a hard ridge along their middle.
            val soft = (bevel * 0.16f).roundToInt()
            repeat(2) { rise.blur(w, h, soft) }
            for (y in 1 until h - 1) for (x in 1 until w - 1) {
                val i = y * w + x
                if (distance[i] < -2f) continue
                slopeX[i] = (rise[i - 1] - rise[i + 1]) * bevel * SLOPE
                slopeY[i] = (rise[i - w] - rise[i + w]) * bevel * SLOPE
            }
        }

        fun toLens(): Bitmap = bitmap { i ->
            val length = max(1f, hypot(slopeX[i], slopeY[i]))
            Color.rgb(
                byte(128 + slopeX[i] / length * 127), byte(128 + slopeY[i] / length * 127),
                byte(128 + distance[i] / scale / EDGE_RANGE * 127),
            )
        }

        fun toSheen(): Bitmap {
            val light = WallpaperColors.luminance(tint) > 0.4f
            val line = max(1f, size * RIM)
            return bitmap { i ->
                val cover = (distance[i] + 0.5f).coerceIn(0f, 1f)
                if (cover == 0f) return@bitmap 0
                val slope = min(1f, hypot(slopeX[i], slopeY[i]))
                val facing = if (slope < 0.01f) 0f else (slopeX[i] * LIGHT_X + slopeY[i] * LIGHT_Y) / hypot(slopeX[i], slopeY[i])
                val rim = (1f - (distance[i] - line) / line).coerceIn(0f, 1f) * (0.42f + 0.58f * facing * facing)
                val glow = slope.pow(3) * max(0f, facing) * 0.3f
                val shine = (rim * 0.85f + glow).coerceIn(0f, 1f)
                val body = if (light) 0.4f else 0.55f
                val alpha = body + (1f - body) * shine
                fun mix(c: Int) = byte((c * body * (1f - shine) + 255 * shine) / alpha)
                Color.argb(byte(alpha * cover * 255), mix(Color.red(tint)), mix(Color.green(tint)), mix(Color.blue(tint)))
            }
        }

        private inline fun bitmap(color: (Int) -> Int): Bitmap =
            Bitmap.createBitmap(IntArray(w * h) { color(it) }, w, h, Bitmap.Config.ARGB_8888)

        private fun byte(v: Float) = v.roundToInt().coerceIn(0, 255)
    }

    internal companion object {
        const val LENS_SCALE = 0.5f

        /** Blue in the lens covers this many screen pixels either side of the edge. */
        const val EDGE_RANGE = 16f

        /** Width of the curved edge, as a share of the clock's width. */
        const val BEVEL = 0.026f
        const val RIM = 0.0026f
        private const val SLOPE = 0.5f

        /** Towards the light: up and to the left. */
        const val LIGHT_X = -0.6f
        const val LIGHT_Y = -0.8f
    }
}

/** Bends the picture through [LiquidGlass]. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class LiquidPainter {
    private val shader = RuntimeShader(SHADER)
    private val paint = Paint().also { it.shader = shader }
    private val sources = HashMap<String, Pair<Bitmap, BitmapShader>>()
    private val nothing by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }

    private fun source(name: String, bitmap: Bitmap): BitmapShader {
        sources[name]?.let { (known, shader) -> if (known === bitmap) return shader }
        return BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
            it.filterMode = BitmapShader.FILTER_MODE_LINEAR
            sources[name] = bitmap to it
        }
    }

    /**
     * [behind] and [over] are the pictures seen through the glass, each with where it was drawn.
     * The glass goes at [x], [y]. The light turns with [tiltX] and [tiltY].
     */
    fun draw(
        canvas: Canvas, glass: LiquidGlass, x: Float, y: Float, alpha: Float,
        behind: Bitmap, behindAt: Matrix, over: Bitmap?, overAt: Matrix, tiltX: Float, tiltY: Float,
    ) {
        val lens = glass.lens
        shader.setInputShader("behind", source("behind", behind).apply { setLocalMatrix(behindAt) })
        shader.setInputShader("over", source("over", over ?: nothing).apply { setLocalMatrix(overAt) })
        // A plain buffer: colour management must not touch what are really directions.
        shader.setInputBuffer("lens", source("lens", lens))
        shader.setFloatUniform("origin", x, y)
        shader.setFloatUniform("size", glass.size)
        shader.setFloatUniform("hasOver", if (over == null) 0f else 1f)
        shader.setFloatUniform("alpha", alpha)
        val light = WallpaperColors.luminance(glass.tint) > 0.4f
        shader.setFloatUniform(
            "tint", Color.red(glass.tint) / 255f, Color.green(glass.tint) / 255f, Color.blue(glass.tint) / 255f, if (light) 0.5f else 0.56f,
        )
        val lx = LiquidGlass.LIGHT_X + tiltX * 0.9f
        val ly = LiquidGlass.LIGHT_Y + tiltY * 0.6f
        val length = max(0.1f, hypot(lx, ly))
        shader.setFloatUniform("light", lx / length, ly / length)
        canvas.drawRect(x, y, x + lens.width / LiquidGlass.LENS_SCALE, y + lens.height / LiquidGlass.LENS_SCALE, paint)
    }

    private companion object {
        const val SHADER = """
uniform shader behind;
uniform shader over;
uniform shader lens;
uniform float2 origin;
uniform float size;
uniform float hasOver;
uniform float alpha;
uniform float4 tint;
uniform float2 light;

half3 seen(float2 p) {
    half4 c = behind.eval(p);
    if (hasOver > 0.5) { half4 o = over.eval(p); c = o + c * (1.0 - o.a); }
    return c.rgb;
}

half4 main(float2 p) {
    float4 m = lens.eval((p - origin) * ${LiquidGlass.LENS_SCALE});
    float inside = (m.b * 255.0 - 128.0) / 127.0 * ${LiquidGlass.EDGE_RANGE};
    float cover = clamp(inside + 0.5, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0);

    float2 slope = (m.rg * 255.0 - 128.0) / 127.0;
    float steep = min(length(slope), 1.0);
    float2 out_ = steep > 0.02 ? slope / length(slope) : float2(0.0);

    // The steeper the glass, the further it bends the light, and blue further than red.
    float reach = size * 0.085 * steep * steep;
    float frost = size * 0.0045;
    half3 sum = half3(0.0);
    half3 share = half3(0.0);
    for (int i = 0; i < 6; i++) {
        float t = float(i) / 5.0;
        half3 band = half3(max(0.0, 1.0 - 1.6 * t), 1.0 - abs(2.0 * t - 1.0) * 0.9, max(0.0, 1.6 * t - 0.6));
        float2 at = p - out_ * reach * (0.86 + 0.28 * t);
        float a = 2.4 * float(i);
        float2 blur = float2(cos(a), sin(a)) * frost * (0.4 + 0.6 * t);
        sum += band * (seen(at + blur) + seen(at - blur));
        share += band * 2.0;
    }
    half3 c = sum / share;

    c = mix(c * 1.05, half3(tint.rgb), half(tint.a * (1.0 - 0.55 * steep)));

    float facing = dot(out_, light);
    float line = size * ${LiquidGlass.RIM};
    float rim = clamp(2.0 - inside / line, 0.0, 1.0) * (0.42 + 0.58 * facing * facing);
    float glow = steep * steep * steep * max(facing, 0.0) * 0.30;
    float shade = steep * steep * max(-facing, 0.0) * 0.22;
    c = c * half(1.0 - shade);
    c = mix(c, half3(1.0), half(clamp(rim * 0.85 + glow, 0.0, 1.0)));
    float a = cover * alpha;
    return half4(c * half(a), half(a));
}
"""
    }
}

private const val FAR = 1e12f

/** Distance of every pixel to the edge of the shape in the alpha of [pixels], negative outside. */
private fun signedDistance(pixels: IntArray, w: Int, h: Int): FloatArray {
    fun cover(i: Int) = (pixels[i] ushr 24) / 255f
    val squared = FloatArray(w * h) { i ->
        val a = pixels[i] ushr 24
        val x = i % w
        val edge = a in 1..254 || a == 255 && (
            x > 0 && pixels[i - 1] ushr 24 == 0 || x < w - 1 && pixels[i + 1] ushr 24 == 0 ||
                i >= w && pixels[i - w] ushr 24 == 0 || i < w * (h - 1) && pixels[i + w] ushr 24 == 0
            )
        if (edge) 0f else FAR
    }
    val nearest = nearestZero(squared, w, h)
    // How much of the nearest edge pixel is covered tells where in that pixel the edge runs.
    return FloatArray(w * h) { i ->
        val a = cover(nearest[i]) - 0.5f
        when {
            nearest[i] == i -> a
            cover(i) > 0.5f -> sqrt(squared[i]) + a
            else -> a - sqrt(squared[i])
        }
    }
}

/**
 * Replaces each value with the squared distance to the nearest zero, after Felzenszwalb and
 * Huttenlocher, and tells where that zero is.
 */
private fun nearestZero(grid: FloatArray, w: Int, h: Int): IntArray {
    val nearest = IntArray(w * h) { it }
    val n = max(w, h)
    val f = FloatArray(n)
    val from = IntArray(n)
    val v = IntArray(n)
    val z = FloatArray(n + 1)
    fun line(start: Int, step: Int, length: Int) {
        for (q in 0 until length) {
            f[q] = grid[start + q * step]
            from[q] = nearest[start + q * step]
        }
        var k = -1
        for (q in 0 until length) {
            if (f[q] >= FAR) continue
            var s = -FAR
            while (k >= 0) {
                val r = v[k]
                s = ((f[q] - f[r]) / (q - r) + q + r) / 2f
                if (s > z[k]) break
                k--
            }
            k++
            v[k] = q
            z[k] = if (k == 0) -FAR else s
            z[k + 1] = FAR
        }
        if (k < 0) return
        k = 0
        for (q in 0 until length) {
            while (z[k + 1] < q) k++
            val r = v[k]
            grid[start + q * step] = f[r] + (q - r) * (q - r).toFloat()
            nearest[start + q * step] = from[r]
        }
    }
    for (x in 0 until w) line(x, w, h)
    for (y in 0 until h) line(y * w, 1, w)
    return nearest
}

/** Averages each value with those up to [radius] away, across and then down. */
private fun FloatArray.blur(w: Int, h: Int, radius: Int) {
    if (radius < 1) return
    val copy = FloatArray(max(w, h))
    fun line(start: Int, step: Int, length: Int) {
        for (i in 0 until length) copy[i] = this[start + i * step]
        var sum = 0f
        for (i in -radius..radius) sum += copy[i.coerceIn(0, length - 1)]
        for (i in 0 until length) {
            this[start + i * step] = sum / (2 * radius + 1)
            sum += copy[min(length - 1, i + radius + 1)] - copy[max(0, i - radius)]
        }
    }
    for (y in 0 until h) line(y * w, 1, w)
    for (x in 0 until w) line(x, w, h)
}
