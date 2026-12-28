package com.the1ux.wallzy.engine.clock

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

internal enum class Ink { BODY, OTHER, ACCENT, PRIMARY }

/** Part of the time after an effect has been at it. */
internal class Piece(
    val path: Path,
    val part: ClockPart,
    /** BODY is the digit's own colour and OTHER is the opposite of it. */
    val ink: Ink = Ink.BODY,
    /** Below zero darker, above zero lighter. */
    val tone: Float = 0f,
    val alpha: Float = 1f,
    /** Greater than zero draws an outline of this width instead of a solid shape. */
    val line: Float = 0f,
    /** Radius of a halo in the piece's own colour. */
    val glow: Float = 0f,
)

internal class Digit(val path: Path, val part: ClockPart)

/**
 * Reshapes the digits of a clock. Everything is measured against [area], the space reserved for the
 * time, so a cut stays where it is as the minutes change.
 */
internal class EffectScope(val digits: List<Digit>, val area: RectF, val w: Float) {
    /** Drawn under, as and over the digits. */
    val under = ArrayList<Piece>()
    val pieces = ArrayList<Piece>()
    val over = ArrayList<Piece>()

    private val h get() = area.height()
    private val pad = w * 0.3f

    private fun each(change: (Path) -> Path) = digits.forEach { pieces += Piece(change(it.path), it.part) }

    private fun whole() = each { it }

    private fun cut(hole: Path) = each { it minus hole }

    private fun rasterOf(digit: Digit) = Raster(digit.path, digit.path.box.apply { inset(-w * 0.02f, -w * 0.02f) })

    private fun at(x: Float, y: Float) = Pt(area.left + area.width() * x, area.top + h * y)

    // --- Cuts right across the clock ---------------------------------------------------------

    private fun above(line: List<Pt>, dy: Float) =
        polygon(line.map { Pt(it.x, it.y + dy) } + listOf(Pt(area.right + pad, area.top - pad * 3), Pt(area.left - pad, area.top - pad * 3)))

    /** Cuts along each line, top to bottom, and slides the pieces apart by [slide]. */
    private fun slice(lines: List<List<Pt>>, gap: Float, slide: (Int) -> Pt, ink: (Int) -> Ink = { Ink.BODY }) {
        for (digit in digits) {
            for (i in 0..lines.size) {
                var piece = digit.path
                if (i < lines.size) piece = piece and above(lines[i], -gap / 2)
                if (i > 0) piece = piece minus above(lines[i - 1], gap / 2)
                val by = slide(i)
                if (!piece.isEmpty) pieces += Piece(piece.moved(by.x, by.y), digit.part, ink(i))
            }
        }
    }

    /** A straight cut through the point ([x], [y]) of the area, rising to the right when [rise] is positive. */
    private fun straight(y: Float, rise: Float, x: Float = 0.5f): List<Pt> {
        val c = at(x, y)
        return listOf(area.left - pad, area.right + pad).map { Pt(it, c.y - (it - c.x) * rise) }
    }

    private fun wavy(y: Float, size: Float, waves: Float) = (0..60).map {
        val t = it / 60f
        Pt(area.left - pad + (area.width() + 2 * pad) * t, area.top + h * y + sin(t * waves * 2 * PI.toFloat()) * size)
    }

    private fun torn(y: Float, rise: Float, steps: Int, jitter: Float, seed: Int): List<Pt> {
        val (a, b) = straight(y, rise)
        return jagged(a, b, steps, jitter, Random(seed))
    }

    fun slash() = slice(
        listOf(straight(0.5f, 0.3f), straight(0.575f, 0.3f)), w * 0.013f,
        { if (it == 0) Pt(w * 0.022f, 0f) else if (it == 1) Pt(w * 0.008f, 0f) else Pt(-w * 0.012f, 0f) },
    )

    fun katana() = slice(listOf(straight(0.5f, 0.85f)), w * 0.008f, { if (it == 0) Pt(-w * 0.028f, w * 0.024f) else Pt(w * 0.028f, -w * 0.024f) })

    fun ronin() = slice(
        listOf(straight(0.27f, 0.22f), straight(0.52f, 0.22f), straight(0.77f, 0.22f)), w * 0.012f,
        { Pt(if (it % 2 == 0) w * 0.026f else -w * 0.026f, 0f) },
    )

    fun halved() = slice(listOf(straight(0.5f, 0f)), w * 0.012f, { Pt(if (it == 0) -w * 0.035f else w * 0.035f, 0f) })

    fun torn() = slice(
        listOf(torn(0.52f, 0.12f, 26, w * 0.028f, 5)), w * 0.022f, { if (it == 0) Pt(-w * 0.012f, -w * 0.01f) else Pt(w * 0.016f, w * 0.01f) },
    )

    fun tide() = slice(listOf(wavy(0.4f, w * 0.03f, 3f), wavy(0.66f, w * 0.03f, 3f)), w * 0.018f, { Pt(if (it == 1) w * 0.02f else 0f, 0f) })

    fun split() = slice(listOf(straight(0.52f, 0.3f)), w * 0.004f, { Pt(0f, 0f) }, { if (it == 0) Ink.BODY else Ink.OTHER })

    fun cross() {
        cut(ribbon(listOf(at(-0.05f, 1.02f), at(1.05f, -0.02f))) { w * 0.022f } plus ribbon(listOf(at(-0.05f, -0.02f), at(1.05f, 1.02f))) { w * 0.022f })
    }

    fun claw() {
        val marks = Path()
        for (i in 0 until 4) {
            val x = 0.12f + i * 0.2f
            val line = listOf(at(x + 0.27f, -0.04f), at(x + 0.13f, 0.5f), at(x - 0.08f, 1.04f))
            marks.addPath(ribbon(line) { w * (0.006f + 0.036f * sin(it * PI.toFloat())) })
        }
        cut(marks)
    }

    fun glitch() {
        val random = Random(21)
        var y = area.top - pad
        val bottom = area.bottom + pad
        while (y < bottom) {
            val height = h * random.between(0.035f, 0.13f)
            val slide = if (random.nextFloat() < 0.45f) random.between(-0.06f, 0.06f) * w else 0f
            val band = Path().apply { addRect(area.left - pad, y, area.right + pad, y + height, Path.Direction.CW) }
            for (digit in digits) {
                val piece = digit.path and band
                if (piece.isEmpty) continue
                if (slide != 0f) under += Piece(piece.moved(-slide * 0.7f, 0f), digit.part, Ink.OTHER, alpha = 0.75f)
                pieces += Piece(piece.moved(slide, 0f), digit.part)
            }
            y += height
        }
    }

    fun blinds() {
        val holes = Path()
        val count = 9
        for (i in 0 until count) {
            val t = (i + 1f) / count
            val y = area.top + h * (0.32f + 0.72f * i / count)
            holes.addRect(area.left - pad, y, area.right + pad, y + h * 0.046f * t, Path.Direction.CW)
        }
        cut(holes)
    }

    // --- Breaking ------------------------------------------------------------------------------

    private fun crackFrom(from: Pt, angle: Float, length: Float, width: Float, random: Random, into: Path, depth: Int = 0) {
        val d = degrees(angle)
        val line = jagged(from, Pt(from.x + d.x * length, from.y + d.y * length), 7, length * 0.075f, random)
        into.op(ribbon(line) { t -> width * (1f - t * 0.85f) }, Path.Op.UNION)
        if (depth > 1) return
        for (i in listOf(2, 4)) {
            if (random.nextFloat() > 0.75f) continue
            val turn = random.between(28f, 55f) * if (random.nextBoolean()) 1 else -1
            crackFrom(line[i], angle + turn, length * random.between(0.35f, 0.55f), width * 0.6f, random, into, depth + 1)
        }
    }

    private fun cracks(seed: Int, x: Float, y: Float, count: Int, width: Float): Path {
        val random = Random(seed)
        val holes = Path()
        val start = random.nextFloat() * 360
        repeat(count) { crackFrom(at(x, y), start + it * 360f / count + random.between(-14f, 14f), w * random.between(0.5f, 0.85f), width, random, holes) }
        return holes
    }

    fun cracked() = cut(cracks(8, 0.45f, 0.45f, 7, w * 0.02f))

    fun fissure() {
        val random = Random(14)
        val holes = Path()
        for (x in listOf(0.14f, 0.4f, 0.63f, 0.88f)) {
            crackFrom(at(x, -0.03f), 90f + random.between(-12f, 12f), h * random.between(0.75f, 1.05f), w * 0.026f, random, holes)
        }
        cut(holes)
    }

    fun lava() {
        val holes = cracks(31, 0.55f, 0.6f, 8, w * 0.022f)
        for (digit in digits) {
            pieces += Piece(digit.path minus holes, digit.part)
            under += Piece(digit.path and holes, digit.part, Ink.OTHER, tone = 0.25f, glow = w * 0.022f)
        }
    }

    fun kintsugi() {
        val holes = cracks(47, 0.3f, 0.35f, 6, w * 0.013f)
        for (digit in digits) {
            pieces += Piece(digit.path, digit.part)
            over += Piece(digit.path and holes, digit.part, Ink.OTHER)
        }
    }

    private fun sites(columns: Int, rows: Int, seed: Int): List<Pt> {
        val random = Random(seed)
        return (0 until rows).flatMap { r ->
            (0 until columns).map { c ->
                at((c + 0.5f + random.between(-0.42f, 0.42f)) / columns, (r + 0.5f + random.between(-0.42f, 0.42f)) / rows)
            }
        }
    }

    private val wide get() = RectF(area).apply { inset(-pad, -pad) }

    private fun cells(sites: List<Pt>, use: (site: Pt, cell: Path, digit: Digit, piece: Path) -> Unit, gap: Float) {
        val bounds = digits.map { it.path.box }
        voronoi(wide, sites).forEachIndexed { i, points ->
            if (points.size < 3) return@forEachIndexed
            val cell = polygon(points.shrunk(gap))
            val box = cell.box
            digits.forEachIndexed { d, digit ->
                if (RectF.intersects(box, bounds[d])) {
                    val piece = digit.path and cell
                    if (!piece.isEmpty) use(sites[i], cell, digit, piece)
                }
            }
        }
    }

    fun shatter() {
        val hit = at(0.62f, 0.5f)
        val random = Random(3)
        cells(sites(9, 6, 12), { site, _, digit, piece ->
            val dx = site.x - hit.x
            val dy = site.y - hit.y
            val near = max(0f, 1f - hypot(dx, dy) / (w * 0.42f))
            val push = near * 0.3f
            pieces += Piece(
                piece.turned(near * random.between(-22f, 22f), site.x, site.y, 1f - near * 0.18f).moved(dx * push, dy * push), digit.part,
                tone = near * random.between(-0.15f, 0.3f),
            )
        }, w * 0.0035f)
    }

    fun explode() {
        val random = Random(9)
        cells(sites(10, 7, 40), { site, _, digit, piece ->
            // Shards leave towards the upper right, further the closer they are to that corner.
            val t = ((site.x - area.left) / area.width() * 0.6f + (area.bottom - site.y) / h * 0.6f - 0.62f).coerceIn(0f, 0.6f)
            pieces += Piece(
                piece.turned(t * random.between(-110f, 110f), site.x, site.y, 1f - t * 0.75f).moved(t * w * 0.14f, -t * w * 0.12f), digit.part,
            )
        }, w * 0.002f)
    }

    fun gem() {
        val random = Random(17)
        cells(sites(8, 5, 6), { _, _, digit, piece -> pieces += Piece(piece, digit.part, tone = random.between(-0.32f, 0.36f)) }, 0f)
    }

    fun mosaic() = cells(sites(13, 9, 25), { _, _, digit, piece -> pieces += Piece(piece, digit.part) }, w * 0.006f)

    fun bullets() {
        val random = Random(33)
        val holes = Path()
        for ((x, y, r) in listOf(Triple(0.2f, 0.3f, 0.03f), Triple(0.44f, 0.7f, 0.036f), Triple(0.7f, 0.26f, 0.034f), Triple(0.88f, 0.66f, 0.028f))) {
            val c = at(x, y)
            holes.op(circle(c.x, c.y, r * w), Path.Op.UNION)
            repeat(7) {
                val d = degrees(it * 51f + random.between(-14f, 14f))
                val reach = w * r * random.between(2f, 3.4f)
                holes.op(ribbon(jagged(c, Pt(c.x + d.x * reach, c.y + d.y * reach), 4, w * 0.008f, random)) { t -> w * 0.013f * (1 - t) }, Path.Op.UNION)
            }
        }
        cut(holes)
    }

    fun chipped() {
        val random = Random(71)
        for (digit in digits) {
            val step = w * 0.012f
            val holes = Path()
            for (corner in digit.path.corners(rasterOf(digit), step)) {
                if (random.nextFloat() < 0.2f) continue
                val size = w * random.between(0.02f, 0.05f)
                holes.op(polygon((0 until 6).map {
                    val d = degrees(it * 60f + random.between(-20f, 20f))
                    val r = size * random.between(0.5f, 1.1f)
                    Pt(corner.at.x + d.x * r, corner.at.y + d.y * r)
                }), Path.Op.UNION)
            }
            pieces += Piece(digit.path minus holes, digit.part)
        }
    }

    // --- Electricity ---------------------------------------------------------------------------

    private fun bolt(line: List<Pt>, width: Float) = ribbon(line) { t -> width * (1f - 0.75f * t) + width * 0.1f }

    /** The classic flash: two long strokes joined by a short step back. */
    private fun flash(cx: Float, cy: Float, size: Float) = polygon(
        cx + size * 0.2f, cy - size, cx - size * 0.42f, cy + size * 0.1f, cx - size * 0.04f, cy + size * 0.1f,
        cx - size * 0.22f, cy + size, cx + size * 0.44f, cy - size * 0.18f, cx + size * 0.05f, cy - size * 0.18f, cx + size * 0.38f, cy - size,
    )

    private fun outlineOf(path: Path, by: Float) = path plus path.penned(by * 2)

    fun lightning() {
        val c = at(0.5f, 0.5f)
        val bolt = flash(c.x, c.y, h * 0.62f)
        cut(outlineOf(bolt, w * 0.014f))
        over += Piece(bolt, ClockPart.TIME, Ink.ACCENT, tone = 0.2f, glow = w * 0.03f)
    }

    fun thunder() {
        val random = Random(4)
        val main = jagged(at(0.86f, -0.1f), at(0.12f, 1.08f), 9, w * 0.055f, random)
        val bolt = bolt(main, w * 0.03f)
        for ((i, turn) in listOf(3 to -34f, 5 to 30f, 6 to -30f)) {
            val d = degrees(128f + turn)
            val reach = w * random.between(0.16f, 0.26f)
            bolt.op(bolt(jagged(main[i], Pt(main[i].x + d.x * reach, main[i].y + d.y * reach), 5, w * 0.02f, random), w * 0.015f), Path.Op.UNION)
        }
        cut(outlineOf(bolt, w * 0.01f))
        over += Piece(bolt, ClockPart.TIME, Ink.ACCENT, tone = 0.3f, glow = w * 0.03f)
    }

    fun boltCut() {
        val zig = listOf(at(-0.3f, 0.78f), at(0.36f, 0.42f), at(0.4f, 0.62f), at(0.62f, 0.36f), at(0.66f, 0.56f), at(1.3f, 0.2f))
        slice(listOf(zig), w * 0.03f, { if (it == 0) Pt(w * 0.014f, -w * 0.008f) else Pt(-w * 0.014f, w * 0.008f) })
    }

    fun charged() {
        whole()
        val random = Random(77)
        for (digit in digits) {
            val box = digit.path.box
            repeat(3) {
                val y = box.top + box.height() * random.between(0.08f, 0.95f)
                val a = Pt(box.left - w * 0.03f, y)
                val b = Pt(box.right + w * 0.03f, y + h * random.between(-0.16f, 0.16f))
                over += Piece(ribbon(jagged(a, b, 9, w * 0.028f, random)) { w * 0.0065f }, ClockPart.TIME, Ink.OTHER, tone = 0.55f, glow = w * 0.018f)
            }
        }
    }

    fun current() {
        val random = Random(55)
        for (digit in digits) {
            pieces += Piece(digit.path, digit.part, alpha = 0.2f)
            for (pass in 0..1) {
                val points = Path()
                val measure = PathMeasure(digit.path, true)
                val pos = FloatArray(2)
                do {
                    val count = max(8, (measure.length / (w * 0.03f)).toInt())
                    points.addPath(polygon((0 until count).map {
                        measure.getPosTan(measure.length * it / count, pos, null)
                        val j = w * 0.011f * (pass + 0.5f)
                        Pt(pos[0] + random.between(-j, j), pos[1] + random.between(-j, j))
                    }))
                } while (measure.nextContour())
                over += Piece(points, digit.part, tone = if (pass == 0) 0.45f else 0f, line = w * if (pass == 0) 0.008f else 0.004f, glow = w * 0.022f)
            }
        }
    }

    // --- Growing things out of the digits --------------------------------------------------------

    private fun spiked(length: Float, base: Float, seed: Int) {
        val random = Random(seed)
        for (digit in digits) {
            val step = w * 0.012f
            val spikes = Path()
            for (c in digit.path.corners(rasterOf(digit), step)) {
                val reach = length * random.between(0.75f, 1.15f)
                spikes.op(polygon(
                    c.at.x - c.arrive.x * base, c.at.y - c.arrive.y * base, c.at.x + c.out.x * reach, c.at.y + c.out.y * reach,
                    c.at.x + c.leave.x * base, c.at.y + c.leave.y * base,
                    c.at.x - c.out.x * base * 0.8f, c.at.y - c.out.y * base * 0.8f,
                ), Path.Op.UNION)
            }
            pieces += Piece(digit.path plus spikes, digit.part)
        }
    }

    fun talon() = spiked(w * 0.05f, w * 0.045f, 2)

    fun thorns() {
        val random = Random(19)
        for (digit in digits) {
            val spikes = Path()
            val raster = rasterOf(digit)
            val measure = PathMeasure(digit.path, true)
            val pos = FloatArray(2)
            val tan = FloatArray(2)
            do {
                val count = (measure.length / (w * 0.075f)).toInt()
                for (i in 0 until count) {
                    measure.getPosTan(measure.length * (i + random.between(0.1f, 0.9f)) / count, pos, tan)
                    var nx = tan[1]
                    var ny = -tan[0]
                    if (raster.inside(pos[0] + nx * w * 0.012f, pos[1] + ny * w * 0.012f)) { nx = -nx; ny = -ny }
                    val reach = w * random.between(0.022f, 0.042f)
                    val b = w * 0.013f
                    // Leaning each thorn along the stem makes it look grown rather than stuck on.
                    spikes.op(polygon(
                        pos[0] - tan[0] * b - nx * b * 0.4f, pos[1] - tan[1] * b - ny * b * 0.4f,
                        pos[0] + nx * reach + tan[0] * b, pos[1] + ny * reach + tan[1] * b,
                        pos[0] + tan[0] * b - nx * b * 0.4f, pos[1] + tan[1] * b - ny * b * 0.4f,
                    ), Path.Op.UNION)
                }
            } while (measure.nextContour())
            pieces += Piece(digit.path plus spikes, digit.part)
        }
    }

    private fun hanging(seed: Int, spacing: Float, shape: (x: Float, y: Float, width: Float, random: Random) -> Path, fromTop: Boolean = false) {
        val random = Random(seed)
        for (digit in digits) {
            val raster = rasterOf(digit)
            val box = digit.path.box
            val extra = Path()
            var x = box.left + spacing * 0.5f
            while (x < box.right - spacing * 0.2f) {
                val y = if (fromTop) raster.top(x) else raster.bottom(x)
                if (y != null) extra.op(shape(x, y, spacing * random.between(0.75f, 1.2f), random), Path.Op.UNION)
                x += spacing * random.between(0.7f, 1f)
            }
            pieces += Piece(digit.path plus extra, digit.part)
        }
    }

    fun icicles() = hanging(6, w * 0.026f, { x, y, width, random ->
        val reach = w * random.between(0.025f, 0.12f)
        polygon(x - width / 2, y - w * 0.02f, x + width / 2, y - w * 0.02f, x + width * 0.1f, y + reach, x - width * 0.1f, y + reach)
    })

    fun drip() = hanging(11, w * 0.036f, { x, y, width, random ->
        val reach = w * random.between(0.0f, 0.12f)
        Path().apply { addRoundRect(x - width * 0.42f, y - w * 0.04f, x + width * 0.42f, y + reach, width * 0.42f, width * 0.42f, Path.Direction.CW) }
    })

    fun flames() = hanging(13, w * 0.034f, { x, y, width, random ->
        val reach = w * random.between(0.04f, 0.14f)
        val lean = w * random.between(-0.02f, 0.03f)
        Path().apply {
            moveTo(x - width * 0.75f, y + w * 0.05f)
            cubicTo(x - width * 0.9f, y - reach * 0.35f, x + lean - width * 0.1f, y - reach * 0.45f, x + lean, y - reach)
            cubicTo(x + lean + width * 0.3f, y - reach * 0.5f, x + width, y - reach * 0.2f, x + width * 0.75f, y + w * 0.05f)
            close()
        }
    }, fromTop = true)

    fun crown() = hanging(29, w * 0.05f, { x, y, width, _ ->
        polygon(x - width * 0.6f, y + w * 0.02f, x, y - w * 0.055f, x + width * 0.6f, y + w * 0.02f)
    }, fromTop = true)

    // --- Patterns cut into the digits --------------------------------------------------------------

    fun tiger() {
        val random = Random(23)
        val holes = Path()
        for (digit in digits) {
            val box = digit.path.box
            var y = box.top + h * 0.03f
            var left = true
            while (y < box.bottom) {
                val from = if (left) box.left - w * 0.01f else box.right + w * 0.01f
                val reach = box.width() * random.between(0.5f, 0.8f) * if (left) 1 else -1
                val drop = h * random.between(0.02f, 0.09f)
                val line = (0..8).map { t ->
                    val k = t / 8f
                    Pt(from + reach * k, y + drop * k + sin(k * 5f) * h * 0.012f)
                }
                holes.op(ribbon(line) { t -> h * 0.042f * (1 - t) }, Path.Op.UNION)
                y += h * random.between(0.05f, 0.085f)
                left = !left
            }
        }
        cut(holes)
    }

    fun web() {
        val c = at(0.5f, 0.42f)
        val holes = Path()
        val spokes = 14
        fun spoke(i: Int, r: Float) = degrees(i * 360f / spokes + 6f).let { Pt(c.x + it.x * r, c.y + it.y * r) }
        for (i in 0 until spokes) holes.addPath(ribbon(listOf(c, spoke(i, w * 0.9f))) { w * 0.0075f })
        val rings = Path()
        for (ring in 1..8) {
            val r = w * (0.035f * ring + 0.0055f * ring * ring)
            for (i in 0 until spokes) {
                val a = spoke(i, r)
                val b = spoke(i + 1, r)
                val m = Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
                rings.moveTo(a.x, a.y)
                rings.quadTo(m.x + (c.x - m.x) * 0.16f, m.y + (c.y - m.y) * 0.16f, b.x, b.y)
            }
        }
        cut(holes plus rings.penned(w * 0.0075f))
    }

    fun honeycomb() {
        val r = w * 0.034f
        val cells = Path()
        var row = 0
        var y = area.top - r
        while (y < area.bottom + r) {
            var x = area.left - pad + if (row % 2 == 0) 0f else r * 0.866f
            while (x < area.right + pad) {
                cells.addPath(polygon((0 until 6).map { degrees(it * 60f + 30f).let { d -> Pt(x + d.x * r * 0.88f, y + d.y * r * 0.88f) } }))
                x += r * 1.732f
            }
            y += r * 1.5f
            row++
        }
        each { it and cells }
    }

    fun halftone() {
        val holes = Path()
        val step = w * 0.038f
        var row = 0
        var y = area.top + h * 0.3f
        while (y < area.bottom + step) {
            val t = (y - area.top - h * 0.3f) / (h * 0.7f)
            var x = area.left - pad + if (row % 2 == 0) 0f else step / 2
            while (x < area.right + pad) {
                holes.addCircle(x, y, step * (0.08f + 0.4f * t), Path.Direction.CW)
                x += step
            }
            y += step * 0.87f
            row++
        }
        cut(holes)
    }

    fun dissolve() {
        val random = Random(88)
        val size = w * 0.026f
        val holes = Path()
        val loose = Path()
        var y = area.top - size
        while (y < area.bottom + size) {
            var x = area.left - pad
            while (x < area.right) {
                val t = ((x - area.left) / area.width() * 0.45f + (y - area.top) / h * 0.75f - 0.45f)
                if (random.nextFloat() < t * 1.2f) {
                    holes.addRect(x, y, x + size, y + size, Path.Direction.CW)
                    if (random.nextFloat() < 0.35f && x > area.left) {
                        val s = size * random.between(0.35f, 0.85f)
                        val lx = min(x + w * random.between(0.01f, 0.05f), area.right + w * 0.05f)
                        val ly = y + w * random.between(0.01f, 0.05f)
                        loose.addRect(lx, ly, lx + s, ly + s, Path.Direction.CW)
                    }
                }
                x += size
            }
            y += size
        }
        cut(holes)
        for (digit in digits) {
            val reach = RectF(digit.path.box).apply { offset(w * 0.02f, w * 0.03f) }
            val zone = Path().apply { addRect(reach, Path.Direction.CW) }
            pieces += Piece(loose and zone, digit.part)
        }
    }

    fun ink() {
        val random = Random(64)
        val holes = Path()
        repeat(150) {
            val p = random.within(wide)
            val r = w * random.nextFloat().let { it * it * it } * 0.02f + w * 0.0025f
            holes.op(polygon((0 until 8).map { i -> degrees(i * 45f).let { d ->
                val q = r * random.between(0.6f, 1.3f)
                Pt(p.x + d.x * q * 1.4f, p.y + d.y * q)
            } }), Path.Op.UNION)
        }
        cut(holes)
        for (digit in digits) {
            val box = digit.path.box
            val drops = Path()
            repeat(16) {
                val d = degrees(random.nextFloat() * 360)
                drops.addCircle(
                    box.centerX() + d.x * box.width() * random.between(0.5f, 0.66f), box.centerY() + d.y * h * random.between(0.46f, 0.56f),
                    w * random.between(0.002f, 0.011f), Path.Direction.CW,
                )
            }
            pieces += Piece(drops, digit.part)
        }
    }

    fun dryBrush() {
        val random = Random(42)
        val holes = Path()
        repeat(64) {
            val y = area.top + h * random.nextFloat()
            val from = area.left + area.width() * random.between(-0.05f, 0.95f)
            val reach = w * random.between(0.08f, 0.34f)
            holes.op(ribbon((0..4).map { Pt(from + reach * it / 4, y - reach * 0.14f * it / 4) }) { t -> h * 0.011f * sin(t * PI.toFloat()) + 0.2f }, Path.Op.UNION)
        }
        cut(holes)
    }

    fun inline() = each { it minus (it.inset(w * 0.017f) minus it.inset(w * 0.026f)) }

    fun contours() {
        for (digit in digits) {
            for (i in 0..3) pieces += Piece(digit.path.inset(w * 0.002f + i * w * 0.0125f), digit.part, line = w * 0.0055f)
        }
    }

    fun chiseled() = digits.forEach { digit ->
        val size = w * 0.034f
        val holes = Path()
        for (c in digit.path.corners(rasterOf(digit), w * 0.012f)) {
            holes.op(polygon(
                c.at.x - c.arrive.x * size, c.at.y - c.arrive.y * size, c.at.x + c.out.x * size, c.at.y + c.out.y * size,
                c.at.x + c.leave.x * size, c.at.y + c.leave.y * size,
            ), Path.Op.UNION)
        }
        val body = digit.path minus holes
        pieces += Piece(body, digit.part)
        pieces += Piece(body.inset(w * 0.012f), digit.part, tone = 0.28f)
        pieces += Piece(body.inset(w * 0.02f), digit.part)
    }

    fun stencil() {
        val holes = Path()
        for (digit in digits) digit.path.box.let {
            holes.addRect(it.centerX() - w * 0.009f, it.top - 1, it.centerX() + w * 0.009f, it.bottom + 1, Path.Direction.CW)
        }
        holes.addRect(area.left - pad, area.top + h * 0.7f, area.right + pad, area.top + h * 0.7f + w * 0.014f, Path.Direction.CW)
        cut(holes)
    }

    fun circuit() {
        val random = Random(101)
        val lines = Path()
        val nodes = Path()
        repeat(22) {
            var p = random.within(area)
            lines.moveTo(p.x, p.y)
            nodes.op(circle(p.x, p.y, w * 0.013f), Path.Op.UNION)
            repeat(3) { step ->
                val d = degrees(listOf(0f, 45f, 90f, 135f, 180f, 270f).random(random))
                val reach = w * random.between(0.03f, 0.09f)
                p = Pt(p.x + d.x * reach, p.y + d.y * reach)
                lines.lineTo(p.x, p.y)
                if (step == 2) nodes.op(circle(p.x, p.y, w * 0.01f), Path.Op.UNION)
            }
        }
        cut(lines.penned(w * 0.007f) plus nodes)
    }

    fun bricks() {
        val lines = Path()
        val height = h / 12
        for (row in 0..12) {
            val y = area.top + row * height
            lines.addRect(area.left - pad, y - w * 0.0035f, area.right + pad, y + w * 0.0035f, Path.Direction.CW)
            var x = area.left - pad + if (row % 2 == 0) 0f else height * 1.1f
            while (x < area.right + pad) {
                lines.addRect(x - w * 0.0035f, y + w * 0.0035f, x + w * 0.0035f, y + height - w * 0.0035f, Path.Direction.CW)
                x += height * 2.2f
            }
        }
        cut(lines)
    }

    fun scales() {
        val r = w * 0.036f
        val lines = Path()
        var row = 0
        var y = area.top - r
        while (y < area.bottom + r) {
            var x = area.left - r + if (row % 2 == 0) 0f else r
            while (x < area.right + r * 2) {
                lines.addArc(x - r, y - r, x + r, y + r, 0f, 180f)
                x += r * 2
            }
            y += r * 0.9f
            row++
        }
        cut(lines.penned(w * 0.008f))
    }

    fun sunburst() {
        val c = at(0.5f, 1.15f)
        val rays = Path()
        for (i in 0 until 40 step 2) {
            val a = degrees(180f + i * 4.5f)
            val b = degrees(180f + (i + 0.62f) * 4.5f)
            rays.addPath(polygon(c.x, c.y, c.x + a.x * w * 2, c.y + a.y * w * 2, c.x + b.x * w * 2, c.y + b.y * w * 2))
        }
        cut(rays)
    }

    fun ripple() {
        val c = at(0.72f, 0.62f)
        val rings = Path()
        for (i in 1..16) rings.addCircle(c.x, c.y, w * 0.055f * i, Path.Direction.CW)
        cut(rings.penned(w * 0.013f))
    }

    fun checker() {
        val size = w * 0.036f
        val holes = Path()
        for (row in 0..4) {
            var x = area.left - pad + if (row % 2 == 0) 0f else size
            val y = area.bottom - size * (row + 1.2f)
            while (x < area.right + pad) {
                holes.addRect(x, y, x + size, y + size, Path.Direction.CW)
                x += size * 2
            }
        }
        cut(holes)
    }

    fun stitched() {
        whole()
        for (digit in digits) {
            val seam = Path()
            val measure = PathMeasure(digit.path.inset(w * 0.016f), true)
            do {
                val count = max(1, (measure.length / (w * 0.034f)).toInt())
                for (i in 0 until count) measure.getSegment(measure.length * i / count, measure.length * (i + 0.58f) / count, seam, true)
            } while (measure.nextContour())
            over += Piece(seam, digit.part, Ink.OTHER, line = w * 0.007f)
        }
    }

    fun scar() {
        val line = straight(0.5f, 0.24f)
        val seam = ribbon(line) { w * 0.009f }
        val (a, b) = line
        for (i in 0..26) {
            val t = i / 26f
            val x = a.x + (b.x - a.x) * t
            val y = a.y + (b.y - a.y) * t
            seam.op(ribbon(listOf(Pt(x - w * 0.012f, y - w * 0.032f), Pt(x + w * 0.012f, y + w * 0.032f))) { w * 0.0085f }, Path.Op.UNION)
        }
        cut(seam)
    }

    // --- Depth and motion ----------------------------------------------------------------------------

    fun block() {
        for (i in 14 downTo 1) digits.forEach { under += Piece(it.path.moved(i * w * 0.0032f, i * w * 0.0032f), it.part, tone = -0.5f) }
        whole()
    }

    fun echo() {
        for (i in 3 downTo 1) {
            digits.forEach { under += Piece(it.path.moved(i * w * 0.016f, i * w * 0.016f), it.part, line = w * 0.0045f, alpha = 1f - i * 0.22f) }
        }
        // The front digit hides the lines behind it only where it is solid.
        whole()
    }

    fun ghost() = digits.forEach {
        under += Piece(it.path.moved(-w * 0.014f, -w * 0.006f), it.part, Ink.ACCENT, tone = 0.15f, alpha = 0.85f)
        under += Piece(it.path.moved(w * 0.014f, w * 0.006f), it.part, Ink.PRIMARY, tone = -0.35f, alpha = 0.85f)
        pieces += Piece(it.path, it.part, Ink.PRIMARY)
    }

    fun halfGhost() {
        val top = above(straight(0.52f, 0.3f), 0f)
        for (digit in digits) {
            pieces += Piece(digit.path and top, digit.part)
            pieces += Piece((digit.path minus top).inset(w * 0.003f), digit.part, line = w * 0.007f)
        }
    }

    fun velocity() {
        val random = Random(5)
        for (digit in digits) {
            val box = digit.path.box
            val holes = Path()
            var y = box.top
            while (y < box.bottom) {
                val reach = box.width() * random.between(0.12f, 0.75f)
                holes.op(polygon(box.left - w * 0.02f, y, box.left + reach, y + h * 0.011f, box.left - w * 0.02f, y + h * 0.024f), Path.Op.UNION)
                y += h * random.between(0.035f, 0.06f)
            }
            pieces += Piece(digit.path minus holes, digit.part)
        }
    }

    fun tumble() = digits.forEachIndexed { i, digit ->
        val box = digit.path.box
        val turn = listOf(-9f, 7f, -5f, 10f)[i % 4]
        val lift = listOf(0.02f, -0.03f, 0.03f, -0.01f)[i % 4]
        pieces += Piece(digit.path.turned(turn, box.centerX(), box.centerY(), 0.94f).moved(0f, lift * w), digit.part)
    }

    fun ascend() = digits.forEachIndexed { i, digit ->
        val box = digit.path.box
        val k = 0.58f + 0.42f * i / max(1, digits.lastIndex)
        val shape = Path(digit.path)
        shape.transform(Matrix().apply { setScale(1f, k, box.centerX(), area.bottom) })
        pieces += Piece(shape, digit.part)
    }

    fun ledge() = digits.forEachIndexed { i, digit ->
        pieces += Piece(digit.path.moved(0f, (if (i % 2 == 0) -1 else 1) * w * 0.035f), digit.part)
    }

    fun neon() = digits.forEach {
        under += Piece(it.path, it.part, line = w * 0.02f, glow = w * 0.035f)
        over += Piece(it.path, it.part, tone = 0.75f, line = w * 0.0075f)
    }

    companion object {
        val ALL: Map<String, EffectScope.() -> Unit> = mapOf(
            "slash" to { slash() }, "katana" to { katana() }, "ronin" to { ronin() }, "halved" to { halved() },
            "torn" to { torn() }, "tide" to { tide() }, "split" to { split() }, "cross" to { cross() }, "claw" to { claw() },
            "glitch" to { glitch() }, "blinds" to { blinds() }, "cracked" to { cracked() }, "fissure" to { fissure() },
            "lava" to { lava() }, "kintsugi" to { kintsugi() }, "shatter" to { shatter() }, "explode" to { explode() },
            "gem" to { gem() }, "mosaic" to { mosaic() }, "bullets" to { bullets() }, "chipped" to { chipped() },
            "lightning" to { lightning() }, "thunder" to { thunder() }, "boltCut" to { boltCut() }, "charged" to { charged() },
            "current" to { current() }, "talon" to { talon() }, "thorns" to { thorns() }, "icicles" to { icicles() },
            "drip" to { drip() }, "flames" to { flames() }, "crown" to { crown() }, "tiger" to { tiger() }, "web" to { web() },
            "honeycomb" to { honeycomb() }, "halftone" to { halftone() }, "dissolve" to { dissolve() }, "ink" to { ink() },
            "dryBrush" to { dryBrush() }, "inline" to { inline() }, "contours" to { contours() }, "chiseled" to { chiseled() },
            "stencil" to { stencil() }, "circuit" to { circuit() }, "bricks" to { bricks() }, "scales" to { scales() },
            "sunburst" to { sunburst() }, "ripple" to { ripple() }, "checker" to { checker() }, "stitched" to { stitched() },
            "scar" to { scar() }, "block" to { block() }, "echo" to { echo() }, "ghost" to { ghost() },
            "halfGhost" to { halfGhost() }, "velocity" to { velocity() }, "tumble" to { tumble() }, "ascend" to { ascend() },
            "ledge" to { ledge() }, "neon" to { neon() },
        )
    }
}
