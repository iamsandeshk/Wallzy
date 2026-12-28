package com.the1ux.wallzy.engine.clock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

internal class Pt(val x: Float, val y: Float)

private fun Path.combined(other: Path, op: Path.Op): Path {
    val result = Path()
    // A failed operation leaves the digit whole, which still tells the time.
    return if (result.op(this, other, op)) result else Path(this)
}

internal infix fun Path.minus(other: Path) = combined(other, Path.Op.DIFFERENCE)

internal infix fun Path.and(other: Path) = combined(other, Path.Op.INTERSECT)

internal infix fun Path.plus(other: Path) = combined(other, Path.Op.UNION)

internal fun Path.moved(dx: Float, dy: Float) = Path(this).also { it.offset(dx, dy) }

internal fun Path.turned(degrees: Float, cx: Float, cy: Float, scale: Float = 1f) = Path(this).also {
    it.transform(Matrix().apply {
        setRotate(degrees, cx, cy)
        postScale(scale, scale, cx, cy)
    })
}

internal val Path.box: RectF get() = RectF().also { computeBounds(it, true) }

internal fun polygon(points: List<Pt>) = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    close()
}

internal fun polygon(vararg xy: Float) = polygon(xy.toList().chunked(2) { Pt(it[0], it[1]) })

internal fun circle(x: Float, y: Float, r: Float) = Path().apply { addCircle(x, y, r, Path.Direction.CW) }

internal fun polyline(points: List<Pt>) = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
}

/** The area covered by drawing this path with a pen. */
internal fun Path.penned(width: Float, round: Boolean = false): Path = Path().also {
    Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeJoin = if (round) Paint.Join.ROUND else Paint.Join.MITER
        strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
    }.getFillPath(this, it)
}

/** Shrinks a shape by [by] on every side. */
internal fun Path.inset(by: Float) = this minus penned(by * 2)

/** A line of varying width: [width] is given the distance along it, 0..1. */
internal fun ribbon(points: List<Pt>, width: (Float) -> Float): Path {
    val left = ArrayList<Pt>()
    val right = ArrayList<Pt>()
    points.forEachIndexed { i, p ->
        val a = points[max(0, i - 1)]
        val b = points[minOf(points.lastIndex, i + 1)]
        val length = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(0.001f)
        val half = width(i / points.lastIndex.toFloat()) / 2f
        val nx = -(b.y - a.y) / length * half
        val ny = (b.x - a.x) / length * half
        left += Pt(p.x + nx, p.y + ny)
        right += Pt(p.x - nx, p.y - ny)
    }
    return polygon(left + right.asReversed())
}

/** A jagged line from [a] to [b], as a crack or a bolt would run. */
internal fun jagged(a: Pt, b: Pt, steps: Int, jitter: Float, random: Random): List<Pt> {
    val length = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(0.001f)
    val nx = -(b.y - a.y) / length
    val ny = (b.x - a.x) / length
    return (0..steps).map { i ->
        val t = (i + if (i in 1 until steps) random.between(-0.28f, 0.28f) else 0f) / steps
        val side = if (i % 2 == 0) 1f else -1f
        val off = if (i in 1 until steps) side * jitter * random.between(0.35f, 1f) else 0f
        Pt(a.x + (b.x - a.x) * t + nx * off, a.y + (b.y - a.y) * t + ny * off)
    }
}

internal fun Random.between(from: Float, to: Float) = from + nextFloat() * (to - from)

internal fun Random.within(r: RectF) = Pt(between(r.left, r.right), between(r.top, r.bottom))

/** Splits [area] into one convex cell around each site. */
internal fun voronoi(area: RectF, sites: List<Pt>): List<List<Pt>> = sites.map { site ->
    var cell = listOf(Pt(area.left, area.top), Pt(area.right, area.top), Pt(area.right, area.bottom), Pt(area.left, area.bottom))
    for (other in sites) {
        if (other === site || cell.isEmpty()) continue
        val mx = (site.x + other.x) / 2
        val my = (site.y + other.y) / 2
        fun side(p: Pt) = (p.x - mx) * (other.x - site.x) + (p.y - my) * (other.y - site.y)
        val next = ArrayList<Pt>()
        for (i in cell.indices) {
            val a = cell[i]
            val b = cell[(i + 1) % cell.size]
            val sa = side(a)
            val sb = side(b)
            if (sa <= 0) next += a
            if ((sa < 0 && sb > 0) || (sa > 0 && sb < 0)) {
                val t = sa / (sa - sb)
                next += Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            }
        }
        cell = next
    }
    cell
}

internal fun List<Pt>.shrunk(by: Float): List<Pt> {
    if (isEmpty()) return this
    val cx = map { it.x }.average().toFloat()
    val cy = map { it.y }.average().toFloat()
    return map { p ->
        val d = hypot(p.x - cx, p.y - cy).coerceAtLeast(0.001f)
        val k = max(0f, 1f - by / d)
        Pt(cx + (p.x - cx) * k, cy + (p.y - cy) * k)
    }
}

/** A corner of an outline: where it is, and the directions the outline arrives and leaves in. */
internal class Corner(val at: Pt, val arrive: Pt, val leave: Pt) {
    /** Unit vector pointing away from the shape. */
    val out: Pt = run {
        val x = arrive.x - leave.x
        val y = arrive.y - leave.y
        val l = hypot(x, y).coerceAtLeast(0.001f)
        Pt(x / l, y / l)
    }
}

/** Convex corners of a shape sharper than about 45 degrees. */
internal fun Path.corners(raster: Raster, step: Float): List<Corner> {
    val found = ArrayList<Corner>()
    val measure = PathMeasure(this, true)
    val pos = FloatArray(2)
    do {
        val count = (measure.length / step).toInt()
        if (count < 8) continue
        val points = (0 until count).map {
            measure.getPosTan(measure.length * it / count, pos, null)
            Pt(pos[0], pos[1])
        }
        fun direction(from: Int, to: Int): Pt {
            val a = points[Math.floorMod(from, count)]
            val b = points[Math.floorMod(to, count)]
            val l = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(0.001f)
            return Pt((b.x - a.x) / l, (b.y - a.y) / l)
        }
        // How far from straight the outline is at each point; 1 is straight, 0 a right angle.
        val straight = FloatArray(count) {
            val a = direction(it - 2, it)
            val b = direction(it, it + 2)
            a.x * b.x + a.y * b.y
        }
        for (i in 0 until count) {
            if (straight[i] > 0.7f) continue
            val lowest = (1..4).all { k ->
                straight[i] < straight[Math.floorMod(i - k, count)] && straight[i] <= straight[Math.floorMod(i + k, count)]
            }
            if (!lowest) continue
            val corner = Corner(points[i], direction(i - 3, i - 1), direction(i + 1, i + 3))
            val probe = step * 2.5f
            if (!raster.inside(corner.at.x + corner.out.x * probe, corner.at.y + corner.out.y * probe)) found += corner
        }
    } while (measure.nextContour())
    return found
}

/** A small bitmap of a shape, for asking which points it covers. */
internal class Raster(shape: Path, private val area: RectF) {
    private val scale = 220f / max(area.width(), area.height()).coerceAtLeast(1f)
    private val width = max(1, (area.width() * scale).toInt())
    private val height = max(1, (area.height() * scale).toInt())
    private val pixels = IntArray(width * height)

    init {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            scale(scale, scale)
            translate(-area.left, -area.top)
            drawPath(shape, Paint())
        }
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        bitmap.recycle()
    }

    private fun covered(x: Int, y: Int) = x in 0 until width && y in 0 until height && pixels[y * width + x] ushr 24 > 127

    fun inside(x: Float, y: Float) = covered(((x - area.left) * scale).toInt(), ((y - area.top) * scale).toInt())

    /** The lowest covered point at [x], or null. */
    fun bottom(x: Float): Float? {
        val column = ((x - area.left) * scale).toInt()
        return (height - 1 downTo 0).firstOrNull { covered(column, it) }?.let { area.top + (it + 1) / scale }
    }

    fun top(x: Float): Float? {
        val column = ((x - area.left) * scale).toInt()
        return (0 until height).firstOrNull { covered(column, it) }?.let { area.top + it / scale }
    }
}

internal fun degrees(angle: Float) = Pt(cos(angle * PI.toFloat() / 180f), sin(angle * PI.toFloat() / 180f))

