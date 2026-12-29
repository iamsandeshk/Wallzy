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

    // --- Cinematic -----------------------------------------------------------------------------------

    private fun Path.grown(by: Float, from: Pt) = turned(0f, from.x, from.y, by)

    /** Block letters rising out of the depths, as on a poster for a very loud film. */
    fun extrude() {
        val from = at(0.5f, 2.1f)
        val step = min(0.011f, w * 0.15f / (h * 1.1f) / 16)
        for (i in 16 downTo 1) digits.forEach { under += Piece(it.path.grown(1f - i * step, from), it.part, tone = -0.42f - i * 0.022f) }
        for (digit in digits) {
            pieces += Piece(digit.path, digit.part)
            over += Piece(digit.path minus digit.path.moved(0f, w * 0.007f), digit.part, tone = 0.5f)
        }
    }

    /** Almost black, with only the edge that faces the light to be seen. */
    fun rimLight() = digits.forEach {
        under += Piece(it.path, it.part, tone = -0.55f, alpha = 0.6f)
        pieces += Piece(it.path minus it.path.moved(w * 0.009f, w * 0.011f), it.part, tone = 0.2f, glow = w * 0.02f)
        pieces += Piece(it.path minus it.path.moved(-w * 0.004f, -w * 0.004f), it.part, Ink.OTHER, alpha = 0.7f)
    }

    /** Light through a blind. */
    fun noir() {
        val lit = Path()
        for (i in -2..9) {
            val top = straight(i * 0.15f, 0.16f)
            lit.addPath(polygon(top[0].x, top[0].y, top[1].x, top[1].y, top[1].x, top[1].y + h * 0.092f, top[0].x, top[0].y + h * 0.092f))
        }
        for (digit in digits) {
            under += Piece(digit.path, digit.part, tone = -0.75f, alpha = 0.72f)
            pieces += Piece(digit.path and lit, digit.part)
        }
    }

    fun hologram() {
        val lines = Path()
        var y = area.top - pad
        while (y < area.bottom + pad) {
            lines.addRect(area.left - pad, y, area.right + pad, y + w * 0.0055f, Path.Direction.CW)
            y += w * 0.0125f
        }
        for (digit in digits) {
            under += Piece(digit.path.moved(w * 0.012f, 0f), digit.part, Ink.OTHER, alpha = 0.3f)
            under += Piece(digit.path, digit.part, alpha = 0.22f)
            pieces += Piece(digit.path and lines, digit.part, tone = 0.15f, glow = w * 0.012f)
            over += Piece(digit.path, digit.part, tone = 0.5f, line = w * 0.004f)
        }
    }

    /** Burning away from the top, the sparks drifting up. */
    fun embers() {
        val edge = torn(0.2f, 0.12f, 34, w * 0.05f, 12)
        val below = Path().apply { addRect(wide, Path.Direction.CW) } minus above(edge, 0f)
        val hot = above(edge, w * 0.02f) minus above(edge, 0f)
        for (digit in digits) {
            pieces += Piece(digit.path and below, digit.part)
            over += Piece(digit.path and hot, digit.part, Ink.OTHER, tone = 0.25f, glow = w * 0.02f)
        }
        val random = Random(61)
        val sparks = Path()
        repeat(90) {
            val t = random.nextFloat()
            val p = at(random.nextFloat() + t * 0.08f, 0.24f - t * t * 0.24f).let { Pt(it.x, it.y - t * t * w * 0.14f) }
            sparks.addCircle(p.x, p.y, w * (0.0075f - 0.006f * t) * random.between(0.5f, 1.2f), Path.Direction.CW)
        }
        over += Piece(sparks, ClockPart.TIME, Ink.ACCENT, tone = 0.25f, glow = w * 0.012f)
    }

    /** Polished steel under an open sky: a bright bevel and a dark horizon. */
    fun chrome() {
        val sky = above(wavy(0.52f, w * 0.008f, 1.5f), 0f)
        for (digit in digits) {
            pieces += Piece(digit.path, digit.part, tone = 0.45f)
            val face = digit.path.inset(w * 0.009f)
            pieces += Piece(face and sky, digit.part)
            pieces += Piece(face minus sky, digit.part, tone = -0.55f)
            val low = above(straight(0.8f, 0f), 0f)
            pieces += Piece(face minus low, digit.part, tone = -0.1f)
        }
    }

    /** Four slabs with the digits cut out of them. */
    fun monolith() {
        val gap = w * 0.008f
        for (digit in digits) {
            val box = digit.path.box
            val slab = Path().apply { addRect(box.left - gap * 1.6f, area.top - w * 0.035f, box.right + gap * 1.6f, area.bottom + w * 0.035f, Path.Direction.CW) }
            under += Piece(slab.moved(w * 0.006f, w * 0.01f), digit.part, tone = -0.95f, alpha = 0.34f)
            pieces += Piece(slab minus digit.path, digit.part)
        }
    }

    fun skyfall() = digits.forEachIndexed { i, digit ->
        val drop = listOf(-0.02f, 0.05f, -0.035f, 0.03f)[i % 4] * w
        for (k in 9 downTo 1) under += Piece(digit.path.moved(0f, drop - k * w * 0.014f), digit.part, alpha = 0.16f * (1f - k / 10f))
        pieces += Piece(digit.path.moved(0f, drop), digit.part)
    }

    /** A disc passes over the time, which turns to the other colour inside it. */
    fun eclipse() {
        val c = at(0.5f, 0.5f)
        val r = min(h * 0.44f, w * 0.27f)
        val disc = circle(c.x, c.y, r)
        for (digit in digits) {
            pieces += Piece(digit.path minus circle(c.x, c.y, r + w * 0.008f), digit.part)
            pieces += Piece(digit.path and disc, digit.part, Ink.OTHER)
        }
        over += Piece(circle(c.x, c.y, r + w * 0.004f), ClockPart.TIME, Ink.ACCENT, tone = 0.45f, line = w * 0.006f, glow = w * 0.03f)
    }

    fun warp() {
        val from = at(0.5f, 0.5f)
        for (i in 12 downTo 1) digits.forEach { under += Piece(it.path.grown(1f + i * 0.024f, from), it.part, if (i > 5) Ink.OTHER else Ink.BODY, alpha = 0.13f * (1f - i / 14f)) }
        whole()
    }

    /** Two tubes of light following each digit, with breaks where they are held. */
    fun arcLight() {
        for (digit in digits) {
            under += Piece(digit.path, digit.part, tone = -0.8f, alpha = 0.3f)
            for (pass in 0..1) {
                val tube = Path()
                val measure = PathMeasure(digit.path.inset(w * (0.004f + pass * 0.017f)), true)
                do {
                    val n = measure.length
                    if (n < w * 0.02f) continue
                    val gap = w * 0.022f
                    measure.getSegment(n * 0.12f * pass + gap, n * 0.5f + n * 0.12f * pass, tube, true)
                    measure.getSegment(n * 0.5f + n * 0.12f * pass + gap, n, tube, true)
                } while (measure.nextContour())
                val ink = if (pass == 0) Ink.BODY else Ink.OTHER
                over += Piece(tube, digit.part, ink, line = w * 0.008f, glow = w * 0.026f)
                over += Piece(tube, digit.part, ink, tone = 0.8f, line = w * 0.0035f)
            }
        }
    }

    fun longShadow() {
        for (i in 26 downTo 1) digits.forEach { under += Piece(it.path.moved(i * w * 0.0055f, i * w * 0.0055f), it.part, tone = -0.92f, alpha = 0.07f) }
        whole()
    }

    /** Streaks leaving the digits towards the upper right. */
    fun meteor() {
        val random = Random(37)
        for (digit in digits) {
            val raster = rasterOf(digit)
            val box = digit.path.box
            val tails = Path()
            var x = box.left + w * 0.012f
            while (x < box.right) {
                raster.top(x)?.let { y ->
                    val reach = w * random.nextFloat().let { it * it } * 0.13f + w * 0.02f
                    val b = w * random.between(0.006f, 0.013f)
                    tails.op(polygon(x - b, y + w * 0.02f, x + reach * 0.75f, y - reach, x + b * 1.6f, y + w * 0.03f), Path.Op.UNION)
                }
                x += w * random.between(0.011f, 0.022f)
            }
            under += Piece(tails, digit.part, Ink.OTHER, alpha = 0.85f, glow = w * 0.012f)
            pieces += Piece(digit.path, digit.part)
        }
    }

    /** A tilted ring which passes behind the digits at the top and in front of them below. */
    fun orbit() {
        val c = at(0.5f, 0.5f)
        val rx = area.width() * 0.56f
        val ry = min(h * 0.24f, w * 0.12f)
        fun half(from: Int, r: Float) = (from..from + 40).map {
            val d = degrees(it * 4.5f)
            val x = d.x * rx * r
            val y = d.y * ry * r
            Pt(c.x + x * 0.978f + y * 0.208f, c.y - x * 0.208f + y * 0.978f)
        }
        fun band(from: Int, by: Float) = ribbon(half(from, 1f)) { w * 0.013f + by } plus ribbon(half(from, 0.9f)) { w * 0.004f + by }
        under += Piece(band(40, 0f), ClockPart.TIME, Ink.ACCENT, tone = -0.25f)
        val front = band(0, 0f)
        cut(band(0, w * 0.014f))
        over += Piece(front, ClockPart.TIME, Ink.ACCENT, tone = 0.15f)
        val moon = half(0, 1f)[9]
        over += Piece(circle(moon.x, moon.y, w * 0.024f), ClockPart.TIME, Ink.ACCENT, tone = 0.6f, glow = w * 0.02f)
    }

    fun doubleExposure() = digits.forEach {
        val a = it.path.moved(-w * 0.013f, -w * 0.009f)
        val b = it.path.moved(w * 0.013f, w * 0.009f)
        under += Piece(a minus b, it.part, Ink.OTHER, alpha = 0.72f)
        under += Piece(b minus a, it.part, Ink.OTHER, tone = -0.45f, alpha = 0.72f)
        pieces += Piece(a and b, it.part)
    }

    /** Light from above streaming past the digits. */
    fun godRays() {
        val from = at(0.5f, -0.75f)
        val step = w * 0.15f / (h * 1.75f) / 16
        for (i in 16 downTo 1) digits.forEach { under += Piece(it.path.grown(1f + i * step, from), it.part, Ink.OTHER, alpha = 0.1f * (1.1f - i / 16f)) }
        for (digit in digits) {
            pieces += Piece(digit.path, digit.part)
            over += Piece(digit.path minus digit.path.moved(0f, w * 0.008f), digit.part, tone = 0.6f, glow = w * 0.012f)
        }
    }

    fun constellation() {
        val random = Random(83)
        for (digit in digits) {
            val stars = Path()
            val lines = Path()
            val measure = PathMeasure(digit.path, true)
            val pos = FloatArray(2)
            do {
                val count = max(6, (measure.length / (w * 0.062f)).toInt())
                val points = (0 until count).map {
                    measure.getPosTan(measure.length * (it + random.between(-0.2f, 0.2f) + 1f) / (count + 1), pos, null)
                    Pt(pos[0], pos[1])
                }
                lines.addPath(polygon(points))
                points.forEach { stars.addCircle(it.x, it.y, w * random.nextFloat().let { r -> 0.0035f + 0.0075f * r * r * r }, Path.Direction.CW) }
            } while (measure.nextContour())
            under += Piece(digit.path, digit.part, alpha = 0.32f)
            pieces += Piece(lines, digit.part, alpha = 0.75f, line = w * 0.003f)
            over += Piece(stars, digit.part, tone = 0.5f, glow = w * 0.02f)
        }
    }

    private fun streak(y: Float, thick: Float, from: Float = -0.12f, to: Float = 1.12f) =
        ribbon((0..12).map { at(from + (to - from) * it / 12f, y) }) { t -> w * thick * sin(t * PI.toFloat()) + 0.1f }

    /** The long blue flare of a wide cinema lens. */
    fun flare() {
        whole()
        over += Piece(streak(0.43f, 0.011f), ClockPart.TIME, Ink.ACCENT, tone = 0.2f, glow = w * 0.035f)
        over += Piece(streak(0.43f, 0.0045f, 0.05f, 0.95f), ClockPart.TIME, Ink.ACCENT, tone = 0.9f)
        val c = at(0.63f, 0.43f)
        over += Piece(circle(c.x, c.y, w * 0.015f), ClockPart.TIME, Ink.ACCENT, tone = 0.9f, glow = w * 0.05f)
        for ((x, r) in listOf(0.38f to 0.03f, 0.24f to 0.018f, 0.84f to 0.042f)) at(x, 0.43f).let { over += Piece(circle(it.x, it.y, w * r), ClockPart.TIME, Ink.ACCENT, alpha = 0.22f) }
    }

    fun hud() {
        for (digit in digits) {
            under += Piece(digit.path, digit.part, alpha = 0.34f)
            pieces += Piece(digit.path.inset(w * 0.003f), digit.part, line = w * 0.008f)
        }
        val lines = Path()
        val m = w * 0.03f
        val r = RectF(area).apply { inset(-m, -m) }
        val arm = w * 0.06f
        for ((x, sx) in listOf(r.left to 1f, r.right to -1f)) for ((y, sy) in listOf(r.top to 1f, r.bottom to -1f)) {
            lines.moveTo(x + sx * arm, y)
            lines.lineTo(x, y)
            lines.lineTo(x, y + sy * arm)
        }
        for (i in 0..40) {
            val x = r.left + arm * 1.4f + (r.width() - arm * 2.8f) * i / 40
            lines.moveTo(x, r.bottom)
            lines.lineTo(x, r.bottom - w * if (i % 10 == 0) 0.022f else 0.009f)
        }
        over += Piece(lines, ClockPart.TIME, Ink.ACCENT, line = w * 0.0045f, glow = w * 0.008f)
        val c = at(0.5f, 0.5f)
        val sight = circle(c.x, c.y, w * 0.05f)
        sight.moveTo(c.x - w * 0.075f, c.y); sight.lineTo(c.x - w * 0.03f, c.y)
        sight.moveTo(c.x + w * 0.03f, c.y); sight.lineTo(c.x + w * 0.075f, c.y)
        over += Piece(sight, ClockPart.TIME, Ink.ACCENT, line = w * 0.004f)
    }

    /** The time stands on water. */
    fun mirror() {
        val shore = area.top + h * 0.64f
        for (digit in digits) {
            val up = Path(digit.path).apply { transform(Matrix().apply { setScale(1f, 0.63f, 0f, area.top) }) }
            pieces += Piece(up, digit.part)
            val down = Path(digit.path).apply { transform(Matrix().apply { setScale(1f, -0.52f, 0f, area.top); postTranslate(0f, shore - area.top + h * 0.535f) }) }
            for (i in 0 until 14) {
                val y = shore + h * 0.012f + h * 0.036f * i
                val band = Path().apply { addRect(area.left - pad, y, area.right + pad, y + h * (0.034f - 0.0016f * i), Path.Direction.CW) }
                under += Piece((down and band).moved(sin(i * 1.9f) * w * 0.0011f * (i + 1), 0f), digit.part, Ink.OTHER, alpha = 0.62f * (1f - i / 15f))
            }
        }
    }

    /** One stroke of a blade, still glowing. */
    fun blade() {
        val line = straight(0.52f, 0.62f)
        slice(listOf(line), w * 0.016f, { if (it == 0) Pt(-w * 0.014f, w * 0.009f) else Pt(w * 0.014f, -w * 0.009f) })
        val a = Pt(area.left - w * 0.06f, 0f)
        val b = Pt(area.right + w * 0.06f, 0f)
        fun on(t: Float) = (a.x + (b.x - a.x) * t).let { x -> Pt(x, line[0].y + (line[1].y - line[0].y) * (x - line[0].x) / (line[1].x - line[0].x)) }
        val cut = ribbon((0..14).map { on(it / 14f) }) { t -> w * 0.009f * sin(t * PI.toFloat()) + 0.2f }
        over += Piece(cut, ClockPart.TIME, Ink.ACCENT, tone = 0.55f, glow = w * 0.028f)
    }

    /** Frozen from the ground up. */
    fun frost() {
        val line = torn(0.5f, 0.1f, 18, w * 0.06f, 27)
        val random = Random(90)
        val top = above(line, 0f)
        digits.forEach { pieces += Piece(it.path and top, it.part) }
        cells(sites(15, 11, 52), { _, cell, digit, _ ->
            val piece = (digit.path minus top) and cell
            if (!piece.isEmpty) pieces += Piece(piece, digit.part, Ink.OTHER, tone = random.between(0f, 0.55f), alpha = random.between(0.45f, 0.95f))
        }, w * 0.0014f)
    }

    /** Going down behind the edge of the world. */
    fun horizon() {
        val y = 0.7f
        val sky = above(straight(y, 0f), 0f)
        val shine = Path()
        for (i in 0 until 7) shine.addRect(area.left - pad, area.top + h * (y + 0.025f + i * 0.042f), area.right + pad, area.top + h * (y + 0.05f + i * 0.0395f), Path.Direction.CW)
        for (digit in digits) {
            pieces += Piece(digit.path and sky, digit.part)
            under += Piece(digit.path and shine, digit.part, Ink.OTHER, alpha = 0.75f)
        }
        over += Piece(streak(y, 0.0065f), ClockPart.TIME, Ink.ACCENT, tone = 0.7f, glow = w * 0.03f)
    }

    /** The countdown at the start of an old reel. */
    fun leader() {
        val c = at(0.5f, 0.5f)
        val big = max(area.width(), h)
        val sweep = Path().apply {
            moveTo(c.x, c.y)
            arcTo(RectF(c.x - big, c.y - big, c.x + big, c.y + big), -90f, 128f)
            close()
        }
        for (digit in digits) {
            pieces += Piece(digit.path minus sweep, digit.part)
            pieces += Piece(digit.path and sweep, digit.part, Ink.OTHER)
        }
        val r = min(h * 0.46f, w * 0.3f)
        val lines = circle(c.x, c.y, r)
        lines.addCircle(c.x, c.y, r * 0.86f, Path.Direction.CW)
        lines.moveTo(area.left - w * 0.03f, c.y); lines.lineTo(area.right + w * 0.03f, c.y)
        lines.moveTo(c.x, area.top - w * 0.04f); lines.lineTo(c.x, area.bottom + w * 0.04f)
        without(lines.penned(w * 0.012f))
        over += Piece(lines, ClockPart.TIME, Ink.ACCENT, line = w * 0.004f)
    }

    /** Takes [hole] out of everything made so far. */
    private fun without(hole: Path) {
        val made = pieces.toList()
        pieces.clear()
        made.mapTo(pieces) { Piece(it.path minus hole, it.part, it.ink, it.tone, it.alpha, it.line, it.glow) }
    }

    /** A board of lamps, a few of which are lit. [size] gives each lamp's radius, as a share of [step]. */
    private fun lamps(step: Float, size: (x: Float, y: Float) -> Float, unlit: Float, square: Boolean = false) {
        val off = Path()
        val lit = digits.map { Path() }
        val rasters = digits.map { rasterOf(it) }
        val boxes = digits.map { it.path.box }
        fun Path.lamp(x: Float, y: Float, r: Float) =
            if (square) addRect(x - r, y - r, x + r, y + r, Path.Direction.CW) else addCircle(x, y, r, Path.Direction.CW)
        val columns = (area.width() / step).toInt()
        val rows = (h / step).toInt()
        val left = area.centerX() - (columns - 1) * step / 2
        val top = area.centerY() - (rows - 1) * step / 2
        for (row in 0 until rows) for (column in 0 until columns) {
            val x = left + column * step
            val y = top + row * step
            val on = digits.indices.firstOrNull { boxes[it].contains(x, y) && rasters[it].inside(x, y) }
            if (on == null) off.lamp(x, y, step * unlit) else lit[on].lamp(x, y, step * size(column / (columns - 1f), row / (rows - 1f)))
        }
        under += Piece(off, ClockPart.TIME, Ink.PRIMARY, alpha = 0.22f)
        digits.forEachIndexed { i, digit -> pieces += Piece(lit[i], digit.part) }
    }

    fun ledWall() = lamps(w * 0.0235f, { _, _ -> 0.42f }, 0.2f)

    fun bigDots() {
        lamps(w * 0.034f, { x, y -> 0.24f + 0.25f * ((x + 1f - y) / 2f) }, 0.07f)
        val c = at(0.5f, 0.5f)
        over += Piece(circle(c.x, c.y - h * 0.13f, w * 0.0135f) plus circle(c.x, c.y + h * 0.13f, w * 0.0135f), ClockPart.TIME, Ink.ACCENT)
    }

    /** The right half seen through ribbed glass. */
    fun splitGlass() {
        val from = area.left + area.width() * 0.52f
        val rib = w * 0.052f
        val clear = Path().apply { addRect(area.left - pad, area.top - pad, from, area.bottom + pad, Path.Direction.CW) }
        for (digit in digits) (digit.path and clear).let { if (!it.isEmpty) pieces += Piece(it, digit.part) }
        val shine = Path()
        var x = from
        while (x < area.right + w * 0.03f) {
            val band = Path().apply { addRect(x + w * 0.0015f, area.top - pad, x + rib - w * 0.0015f, area.bottom + pad, Path.Direction.CW) }
            // Each rib is a lens: it squeezes a wide strip of what is behind it into its own width.
            val lens = Matrix().apply { setScale(0.62f, 1f, x + rib / 2, 0f) }
            for (digit in digits) {
                val seen = Path(digit.path).apply { transform(lens) } and band
                if (!seen.isEmpty) pieces += Piece(seen, digit.part, Ink.OTHER, alpha = 0.88f)
            }
            shine.addRect(x, area.top - w * 0.03f, x + w * 0.0025f, area.bottom + w * 0.03f, Path.Direction.CW)
            x += rib
        }
        over += Piece(shine, ClockPart.TIME, Ink.PRIMARY, alpha = 0.45f)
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
            "extrude" to { extrude() }, "rimLight" to { rimLight() }, "noir" to { noir() }, "hologram" to { hologram() },
            "embers" to { embers() }, "chrome" to { chrome() }, "monolith" to { monolith() }, "skyfall" to { skyfall() },
            "eclipse" to { eclipse() }, "warp" to { warp() }, "arcLight" to { arcLight() }, "longShadow" to { longShadow() },
            "meteor" to { meteor() }, "orbit" to { orbit() }, "doubleExposure" to { doubleExposure() }, "godRays" to { godRays() },
            "constellation" to { constellation() }, "flare" to { flare() }, "hud" to { hud() }, "mirror" to { mirror() },
            "blade" to { blade() }, "frost" to { frost() }, "horizon" to { horizon() }, "leader" to { leader() },
            "ledWall" to { ledWall() }, "bigDots" to { bigDots() }, "splitGlass" to { splitGlass() },
        )
    }
}
