package com.the1ux.wallzy.engine.clock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.engine.scene.WallpaperColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A clock drawn once for one minute. Parallax only moves these bitmaps, so tilting costs two
 * bitmap copies per frame however elaborate the style is.
 */
class ClockFace(
    /** Goes under the subject. Null when nothing is there. */
    val behind: Bitmap?,
    /** Goes over the subject. */
    val front: Bitmap?,
    /** The point inside the bitmaps that belongs at the clock's centre position. */
    val anchorX: Float,
    val anchorY: Float,
    /** Where the clock itself starts inside the bitmaps. */
    val top: Float,
    /** Glass digits belonging to each layer, still to be drawn over its bitmap. */
    val behindGlass: LiquidGlass? = null,
    val frontGlass: LiquidGlass? = null,
)

class ClockFaceBuilder(private val assets: ClockAssets) {

    /**
     * [colors] are the wallpaper's, used unless the spec turns matching off or sets its own. With
     * [looseGlass] any glass is handed over apart from the bitmaps, for the caller to draw.
     */
    fun build(spec: ClockSpec, moment: ClockMoment, widthPx: Int, colors: WallpaperColors? = null, looseGlass: Boolean = false): ClockFace {
        val style = assets.style(spec.styleId)
        val layout = assets.layouts.getValue(style.layout)
        val round = layout.elements.any { it.type == ElementType.DIAL || it.type == ElementType.RING }
        // Stretching a round dial would only make it look broken.
        val stretch = if (round) 1f else spec.height.coerceIn(0.6f, 2f)
        val w = max(1, widthPx).toFloat()
        val rotation = if (round) 0f else style.rotate + spec.rotation.coerceIn(-MAX_ROTATION, MAX_ROTATION)
        val lean = abs(sin(rotation * PI.toFloat() / 180f)) + abs(style.skew)
        // Leaning moves the corners out by a share of the clock's longer side.
        val margin = w * ((if (style.effect.isEmpty()) MARGIN else EFFECT_MARGIN) + lean * max(1f, layout.height * stretch) * 0.6f)
        val bitmapWidth = ceil(w + 2 * margin).toInt()
        val bitmapHeight = ceil(w * layout.height * stretch + 2 * margin).toInt()

        val matrix = Matrix().apply {
            setTranslate(margin, margin)
            preRotate(rotation, w / 2f, layout.anchor * stretch * w)
            preTranslate(-style.skew * layout.anchor * stretch * w, 0f)
            preSkew(style.skew, 0f)
        }

        fun layer(front: Boolean): Pair<Bitmap, LiquidGlass?>? {
            val elements = layout.elements.filter { (it.part != ClockPart.DATE || spec.showDate) }
            val drawing = Drawing(spec, style, moment, w, stretch, front, colors.takeIf { spec.matchWallpaper })
            if (elements.none(drawing::isVisible)) return null
            val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
            drawing.canvas = Canvas(bitmap).apply { concat(matrix) }
            elements.forEach(drawing::draw)
            drawing.finish()
            val glass = drawing.glass?.let {
                it.transform(matrix)
                LiquidGlass(it, bitmapWidth, bitmapHeight, w, drawing.primary)
            }
            if (glass != null && !looseGlass) {
                glass.drawSheen(Canvas(bitmap), 0f, 0f, Paint())
                return bitmap to null
            }
            return bitmap to glass
        }
        val behind = layer(false)
        val over = layer(true)
        return ClockFace(
            behind?.first, over?.first, margin + w / 2f, margin + layout.anchor * stretch * w, margin, behind?.second, over?.second,
        )
    }

    private inner class Drawing(
        private val spec: ClockSpec,
        private val style: ClockStyle,
        private val moment: ClockMoment,
        private val w: Float,
        private val stretch: Float,
        private val front: Boolean,
        colors: WallpaperColors?,
    ) {
        lateinit var canvas: Canvas

        val primary = style.primary(spec, colors)
        private val accent = style.accent(spec, colors)

        /** The digits to be made of glass, when the style asks for it. */
        var glass: Path? = null
            private set

        /** The time's digits, held back until all are known when an effect runs across them. */
        private val digits = ArrayList<Digit>()
        private val digitArea = RectF()
        private val fontId = spec.fontId ?: style.font
        private val weight = spec.weight ?: style.weight
        private val face = assets.typeface(fontId, weight)
        private val smallFace: Typeface = if (assets.font(fontId).category in READABLE) {
            assets.typeface(fontId, weight.coerceIn(500, 700))
        } else {
            assets.typeface(ClockAssets.INTER.id, 600)
        }

        private fun isFront(part: ClockPart) = when (part) {
            ClockPart.HOURS -> spec.hoursInFront
            ClockPart.MINUTES -> spec.minutesInFront
            else -> spec.hoursInFront && spec.minutesInFront
        }

        private fun here(part: ClockPart) = isFront(part) == front

        /** An effect needs every digit to know where to cut, even those painted on the other layer. */
        private fun touches(e: ClockElement) =
            isVisible(e) || (style.effect.isNotEmpty() && e.type == ElementType.TEXT && e.part in TIME_PARTS)

        fun isVisible(e: ClockElement) =
            here(e.part) || (e.part == ClockPart.TIME && (here(ClockPart.HOURS) || here(ClockPart.MINUTES)))

        fun draw(e: ClockElement) {
            if (!touches(e)) return
            val x = e.box[0] * w
            val y = e.box[1] * w * stretch
            val box = RectF(x, y, x + e.box[2] * w, y + e.box[3] * w * stretch)
            val color = if (e.accent) accent else primary
            when (e.type) {
                ElementType.TEXT -> when (e.text) {
                    "time" -> drawTime(e, box)
                    "poster" -> drawPoster(e, box)
                    else -> drawText(e, box, color)
                }
                ElementType.LINE -> canvas.drawLine(box.left, box.top, box.right, box.bottom, stroke(color, e.stroke * w))
                ElementType.BOX -> {
                    val r = e.radius * w
                    if (e.fillAlpha > 0f) {
                        canvas.drawRoundRect(box, r, r, fill(BOX_FILL, e.fillAlpha))
                        canvas.drawRoundRect(box, r, r, stroke(primary, w * 0.003f, 0.35f))
                    }
                    if (e.stroke > 0f) canvas.drawRoundRect(box, r, r, stroke(color, e.stroke * w))
                }
                ElementType.DOT -> canvas.drawOval(box, fill(color))
                ElementType.WEEK -> drawWeek(box)
                ElementType.HOUR_DOTS -> {
                    val lit = (moment.time.hour + 11) % 12 + 1
                    val r = min(box.height(), box.width() / 24f) / 2f
                    for (i in 0 until 12) {
                        val cx = box.left + box.width() * (i + 0.5f) / 12f
                        canvas.drawCircle(cx, box.centerY(), r, fill(accent, if (i < lit) 1f else 0.28f))
                    }
                }
                ElementType.MINUTE_BAR -> {
                    val r = box.height() / 2f
                    canvas.drawRoundRect(box, r, r, fill(primary, 0.28f))
                    val end = box.left + max(box.height(), box.width() * moment.time.minute / 60f)
                    canvas.drawRoundRect(RectF(box.left, box.top, end, box.bottom), r, r, fill(accent))
                }
                ElementType.RING -> {
                    canvas.drawOval(box, stroke(primary, e.stroke * w, 0.25f))
                    val sweep = max(2f, moment.time.minute * 6f)
                    canvas.drawArc(box, -90f, sweep, false, stroke(accent, e.stroke * w))
                }
                ElementType.DIAL -> drawDial(e, box)
                ElementType.HAND -> drawHand(e, box, color)
                ElementType.PIN -> {
                    canvas.drawCircle(box.centerX(), box.centerY(), box.width() * 0.035f, fill(accent))
                    canvas.drawCircle(box.centerX(), box.centerY(), box.width() * 0.012f, fill(BOX_FILL))
                }
            }
        }

        /** Hours, colon and minutes are separate shapes so either side can pass in front of the subject. */
        private fun drawTime(e: ClockElement, box: RectF) {
            val paint = textPaint(face)
            val gap = (e.spacing + spec.spacing) * REFERENCE_SIZE
            val hours = moment.hours(padded = false)
            val minutes = moment.minutes()
            val metrics = digitMetrics(paint)
            val colonWidth = paint.measureText(":")
            val reference = metrics.width * 4 + colonWidth + gap * 4
            val (sx, sy) = scales(e, box, reference, metrics.height)

            val actual = width(paint, hours, gap) + colonWidth + width(paint, minutes, gap) + gap * 2
            var x = start(e.align, box, actual * sx)
            val baseline = box.centerY() + metrics.height * sy / 2f
            val colon = path(paint, ":")
            val colonBounds = RectF().also { colon.computeBounds(it, true) }
            // Fonts set the colon on the baseline; between digits it looks right centred.
            colon.offset(0f, -metrics.height / 2f - colonBounds.centerY())

            for ((shape, advance, part) in listOf(
                Triple(path(paint, hours, gap), width(paint, hours, gap), ClockPart.HOURS),
                Triple(colon, colonWidth, ClockPart.TIME),
                Triple(path(paint, minutes, gap), width(paint, minutes, gap), ClockPart.MINUTES),
            )) {
                paintShape(shape.placed(sx, sy, x, baseline), part, box)
                x += (advance + gap) * sx
            }
        }

        /** Digits packed by their ink rather than their advance, so a 1 leaves no hole in the row. */
        private fun drawPoster(e: ClockElement, box: RectF) {
            val paint = textPaint(face)
            val metrics = digitMetrics(paint)
            val gap = (POSTER_GAP + e.spacing + spec.spacing) * metrics.height
            val text = when (e.part) {
                ClockPart.HOURS -> moment.hours(padded = true)
                ClockPart.MINUTES -> moment.minutes()
                else -> moment.hours(padded = true) + moment.minutes()
            }
            val shapes = text.map { path(paint, it.toString()).merged() }
            val bounds = shapes.map { it.box }
            val natural = bounds.sumOf { it.width().toDouble() }.toFloat() + gap * (text.length - 1)
            val sy = box.height() / metrics.height
            // Narrow times may widen to fill the row, but only as far as the font still looks itself.
            val typical = box.width() / (metrics.width * text.length)
            val sx = min(box.width() / natural, max(typical, min(sy * 1.1f, typical * 1.35f)))
            var x = start(e.align, box, natural * sx)
            shapes.forEachIndexed { i, shape ->
                val part = if (e.part != ClockPart.TIME) e.part else if (i < 2) ClockPart.HOURS else ClockPart.MINUTES
                paintShape(shape.placed(sx, sy, x - bounds[i].left * sx, box.bottom), part, box)
                x += (bounds[i].width() + gap) * sx
            }
        }

        private fun drawText(e: ClockElement, box: RectF, color: Int) {
            val text = moment.text(e.text).let { if (e.upper) it.uppercase(moment.locale) else it }
            if (text.isEmpty()) return
            val digits = text.all(Char::isDigit)
            val small = e.part == ClockPart.DATE && !digits && e.box[3] < SMALL_TEXT
            val paint = textPaint(if (small) smallFace else face)
            val gap = (e.spacing + if (e.part == ClockPart.DATE) 0f else spec.spacing) * REFERENCE_SIZE
            val height = if (digits) digitMetrics(paint).height else capHeight(paint)
            val reference = if (digits) digitMetrics(paint).width * text.length + gap * (text.length - 1) else width(paint, text, gap)
            val (sx, sy) = scales(e, box, reference, height)
            val baseline = box.centerY() + height * sy / 2f
            val shape = path(paint, text, gap).placed(sx, sy, start(e.align, box, width(paint, text, gap) * sx), baseline)
            if (e.part == ClockPart.DATE || e.part == ClockPart.DECOR) {
                canvas.drawPath(shape, fill(color).shadowed())
            } else {
                paintShape(shape, e.part, box)
            }
        }

        /** Applies the style's effect to the collected digits and paints the result. */
        fun finish() {
            if (digits.isEmpty()) return
            val scope = EffectScope(digits, digitArea, w)
            EffectScope.ALL.getValue(style.effect)(scope)
            val solid = Path()
            scope.pieces.filter { here(it.part) && it.line == 0f && it.alpha == 1f }.forEach { solid.addPath(it.path) }
            scope.under.filter { here(it.part) }.forEach(::paintPiece)
            // One shadow for the whole clock: separate ones would fall across neighbouring pieces.
            if (!solid.isEmpty && style.fill != ClockFill.FADE && scope.under.isEmpty()) {
                canvas.drawPath(solid, fill(if (style.swap) accent else primary).shadowed())
            }
            scope.pieces.filter { here(it.part) }.forEach(::paintPiece)
            scope.over.filter { here(it.part) }.forEach(::paintPiece)
        }

        private fun paintPiece(piece: Piece) {
            val own = if (piece.part == ClockPart.MINUTES && style.fill != ClockFill.SOLID) accent else primary
            val base = when (piece.ink) {
                Ink.BODY -> own
                Ink.OTHER -> if (own == accent) primary else accent
                Ink.ACCENT -> accent
                Ink.PRIMARY -> primary
            }
            val color = toned(base, piece.tone)
            val paint = if (piece.line > 0f) stroke(color, piece.line, piece.alpha) else fill(color, piece.alpha)
            if (piece.ink == Ink.BODY && piece.line == 0f) paint.shader = bodyShader(color, digitArea)
            if (piece.glow > 0f) paint.setShadowLayer(piece.glow, 0f, 0f, color)
            canvas.drawPath(piece.path, paint)
        }

        private fun bodyShader(color: Int, box: RectF): Shader? = when (style.fill) {
            ClockFill.FADE -> LinearGradient(
                0f, box.top, 0f, box.bottom, intArrayOf(color, color, withAlpha(color, 0.05f)), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP,
            )
            ClockFill.METAL -> LinearGradient(
                0f, box.top, 0f, box.bottom,
                intArrayOf(toned(color, 0.35f), color, toned(color, -0.42f), toned(color, 0.3f), toned(color, -0.15f)),
                floatArrayOf(0f, 0.38f, 0.52f, 0.56f, 1f), Shader.TileMode.CLAMP,
            )
            else -> null
        }

        private fun toned(color: Int, tone: Float): Int {
            val to = if (tone < 0f) 0 else 255
            val k = abs(tone)
            fun mix(v: Int) = (v + (to - v) * k).toInt().coerceIn(0, 255)
            return Color.argb(Color.alpha(color), mix(Color.red(color)), mix(Color.green(color)), mix(Color.blue(color)))
        }

        private fun paintShape(shape: Path, part: ClockPart, box: RectF) {
            if (style.effect.isNotEmpty()) {
                digits += Digit(shape.merged(), part)
                digitArea.union(box)
                return
            }
            if (!here(part)) return
            val twoTone = style.fill == ClockFill.DUO || style.fill == ClockFill.FADE || style.fill == ClockFill.METAL
            val color = if (twoTone && part == ClockPart.MINUTES) accent else primary
            val outlined = style.fill == ClockFill.OUTLINE ||
                (style.fill == ClockFill.HALF_OUTLINE && part == ClockPart.MINUTES)
            when {
                style.fill == ClockFill.LIQUID -> {
                    val solid = shape.merged()
                    glass = glass?.plus(solid) ?: solid
                    // Only the soft shadow around the glass: what is under it is hidden by the glass itself.
                    canvas.save()
                    canvas.clipOutPath(solid)
                    canvas.drawPath(solid, fill(Color.BLACK).apply { setShadowLayer(w * 0.03f, 0f, w * 0.008f, Color.argb(70, 0, 0, 0)) })
                    canvas.restore()
                }
                outlined -> canvas.drawPath(shape.merged(), stroke(color, w * 0.011f))
                style.fill == ClockFill.GLASS -> {
                    val merged = shape.merged()
                    canvas.drawPath(
                        merged,
                        fill(color).apply {
                            shader = LinearGradient(
                                0f, box.top, 0f, box.bottom,
                                withAlpha(color, 0.58f), withAlpha(color, 0.24f), Shader.TileMode.CLAMP,
                            )
                        },
                    )
                    canvas.drawPath(merged, stroke(color, w * 0.0045f, 0.85f))
                }
                style.fill == ClockFill.GRADIENT -> {
                    val end = if (spec.color != null && spec.accent == null) withAlpha(primary, 0.6f) else accent
                    canvas.drawPath(shape, fill(color).shadowed())
                    canvas.drawPath(
                        shape,
                        fill(color).apply {
                            shader = LinearGradient(0f, box.top, 0f, box.bottom, primary, end, Shader.TileMode.CLAMP)
                        },
                    )
                }
                style.fill == ClockFill.FADE || style.fill == ClockFill.METAL ->
                    canvas.drawPath(shape, fill(color).apply { shader = bodyShader(color, box) })
                else -> canvas.drawPath(shape, fill(color).shadowed())
            }
        }

        private fun drawWeek(box: RectF) {
            val (letters, today) = moment.week()
            val paint = textPaint(smallFace)
            val scale = box.height() * 0.62f / capHeight(paint)
            letters.forEachIndexed { i, letter ->
                val cx = box.left + box.width() * (i + 0.5f) / 7f
                val shape = path(paint, letter).placed(
                    scale, scale, cx - paint.measureText(letter) * scale / 2f, box.bottom - box.height() * 0.19f,
                )
                canvas.drawPath(shape, fill(if (i == today) accent else primary, if (i == today) 1f else 0.55f).shadowed())
                if (i == today) canvas.drawCircle(cx, box.bottom + box.height() * 0.3f, box.height() * 0.09f, fill(accent))
            }
        }

        private fun drawDial(e: ClockElement, box: RectF) {
            val r = box.width() / 2f
            if (e.rim > 0f) {
                val inset = e.rim * w / 2f
                canvas.drawCircle(box.centerX(), box.centerY(), r - inset, stroke(primary, e.rim * w))
            }
            if (e.numerals) {
                val paint = textPaint(face)
                val metrics = digitMetrics(paint)
                val scale = min(w * 0.082f / metrics.height, w * 0.062f / metrics.width)
                for (n in 1..12) {
                    val label = String.format(moment.locale, "%d", n)
                    val (x, y) = polar(box, r * 0.86f, n * 30f)
                    val shape = path(paint, label)
                        .placed(scale, scale, x - paint.measureText(label) * scale / 2f, y + metrics.height * scale / 2f)
                    canvas.drawPath(shape, fill(primary).shadowed())
                }
            }
            val outer = r * if (e.rim > 0f) 0.9f else 0.985f
            for (i in 0 until e.ticks) {
                val angle = 360f * i / e.ticks
                val major = e.major == 0 || i % e.major == 0
                if (e.dots) {
                    val (x, y) = polar(box, r * 0.93f, angle)
                    canvas.drawCircle(x, y, w * if (i % 3 == 0) 0.02f else 0.011f, fill(primary).shadowed())
                } else {
                    val (x0, y0) = polar(box, outer, angle)
                    val (x1, y1) = polar(box, outer - r * if (major) 0.13f else 0.06f, angle)
                    canvas.drawLine(x0, y0, x1, y1, stroke(primary, w * if (major) 0.013f else 0.006f, if (major) 1f else 0.7f))
                }
            }
        }

        private fun drawHand(e: ClockElement, box: RectF, color: Int) {
            val minute = moment.time.minute
            val angle = if (e.of == "hour") (moment.time.hour % 12) * 30f + minute * 0.5f else minute * 6f
            val (x, y) = polar(box, box.width() / 2f * e.length, angle)
            canvas.drawLine(box.centerX(), box.centerY(), x, y, stroke(color, e.stroke * w).shadowed())
        }

        private fun scales(e: ClockElement, box: RectF, textWidth: Float, textHeight: Float): Pair<Float, Float> {
            val fitX = box.width() / textWidth
            if (e.stretch) return fitX to box.height() / textHeight
            // The user's vertical stretch lengthens the digits but leaves dates in proportion.
            if (e.part == ClockPart.DATE) {
                val scale = min(fitX, box.height() / max(1f, stretch) / textHeight)
                return scale to scale
            }
            val scale = min(fitX, box.height() / stretch / textHeight)
            return scale to scale * stretch
        }

        private fun withAlpha(color: Int, alpha: Float) =
            Color.argb((Color.alpha(color) * alpha).toInt(), Color.red(color), Color.green(color), Color.blue(color))

        private fun fill(color: Int, alpha: Float = 1f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = withAlpha(color, alpha)
        }

        private fun stroke(color: Int, width: Float, alpha: Float = 1f) = fill(color, alpha).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        private fun Paint.shadowed() = apply { setShadowLayer(w * 0.025f, 0f, w * 0.005f, Color.argb(58, 0, 0, 0)) }
    }

    private class DigitMetrics(val width: Float, val height: Float)

    private fun textPaint(face: Typeface) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textSize = REFERENCE_SIZE
        fontFeatureSettings = "'tnum','lnum'"
    }

    /** Widest digit and the height of a zero, so the clock keeps its size as the minutes change. */
    private fun digitMetrics(paint: Paint): DigitMetrics {
        val bounds = RectF().also { path(paint, "0").computeBounds(it, true) }
        return DigitMetrics(('0'..'9').maxOf { paint.measureText(it.toString()) }, -bounds.top)
    }

    private fun capHeight(paint: Paint) = -RectF().also { path(paint, "H").computeBounds(it, true) }.top

    // Letters are spaced here rather than with Paint.letterSpacing, whose treatment of the first and
    // last letter differs between Android versions.
    private fun width(paint: Paint, text: String, gap: Float) = paint.measureText(text) + gap * (text.length - 1)

    private fun path(paint: Paint, text: String, gap: Float = 0f): Path {
        val whole = Path()
        if (gap == 0f) {
            paint.getTextPath(text, 0, text.length, 0f, 0f, whole)
            return whole
        }
        for (i in text.indices) {
            val x = paint.measureText(text, 0, i) + gap * i
            whole.addPath(Path().also { paint.getTextPath(text, i, i + 1, x, 0f, it) })
        }
        return whole
    }

    private fun Path.placed(sx: Float, sy: Float, x: Float, y: Float) = apply {
        transform(Matrix().apply {
            setScale(sx, sy)
            postTranslate(x, y)
        })
    }

    /** Variable fonts build letters from overlapping pieces, which would show in an outline. */
    private fun Path.merged() = Path(this).also { it.op(this, Path.Op.UNION) }

    private fun start(align: Align, box: RectF, width: Float) = when (align) {
        Align.LEFT -> box.left
        Align.CENTER -> box.centerX() - width / 2f
        Align.RIGHT -> box.right - width
    }

    private fun polar(box: RectF, radius: Float, degrees: Float): Pair<Float, Float> {
        val a = (degrees - 90f) * PI.toFloat() / 180f
        return box.centerX() + radius * cos(a) to box.centerY() + radius * sin(a)
    }

    private companion object {
        const val MARGIN = 0.12f
        const val EFFECT_MARGIN = 0.2f
        const val MAX_ROTATION = 20f
        const val POSTER_GAP = 0.045f
        val TIME_PARTS = setOf(ClockPart.TIME, ClockPart.HOURS, ClockPart.MINUTES)
        const val REFERENCE_SIZE = 200f
        const val SMALL_TEXT = 0.1f
        const val BOX_FILL = 0xFF101218.toInt()
        val READABLE = setOf("Sans", "Serif", "Rounded", "Mono", "Condensed")
    }
}
