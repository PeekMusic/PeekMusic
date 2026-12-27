package com.metrolist.shared.ui.ranking

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

// The website builds its images with CSS. These helpers draw the same things on a canvas.

internal fun Double.toOneDecimal(): String = (this * 10).roundToInt().let { "${it / 10}.${it % 10}" }

internal fun DrawScope.drawText(
    text: TextLayoutResult,
    left: Float,
    centerY: Float,
) = drawText(text, topLeft = Offset(left, centerY - text.size.height / 2f))

internal fun DrawScope.drawPill(
    color: Color,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
) = drawRoundRect(color, Offset(left, top), Size(width, height), CornerRadius(height / 2))

internal fun DrawScope.drawIcon(
    icon: Path,
    color: Color,
    centerX: Float,
    centerY: Float,
    size: Float,
) = translate(centerX - size / 2, centerY - size / 2) {
    scale(size / 24, Offset.Zero) { drawPath(icon, color) }
}

// Plain paths, because a painter must not be shared between two threads
internal val NoteIcon by lazy { icon("M12 3v10.55A4 4 0 1 0 14 17V7h5V3h-7Z") }
internal val StarIcon by lazy { icon("M12 1.6 15.2 8.9 23.1 9.6 17.1 14.8 18.9 22.6 12 18.5 5.1 22.6 6.9 14.8.9 9.6 8.8 8.9Z") }
internal val PersonIcon by lazy { icon("M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm0 2c-2.7 0-8 1.3-8 4v2h16v-2c0-2.7-5.3-4-8-4Z") }
internal val LockIcon by lazy {
    icon("M18 8h-1V6A5 5 0 0 0 7 6v2H6a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V10a2 2 0 0 0-2-2ZM8.9 8V6a3.1 3.1 0 0 1 6.2 0v2Z")
}
internal val UpIcon by lazy { icon("m4 12 1.4 1.4L11 7.8V20h2V7.8l5.6 5.6L20 12l-8-8Z") }
internal val DownIcon by lazy { icon("m20 12-1.4-1.4L13 16.2V4h-2v12.2l-5.6-5.6L4 12l8 8Z") }
internal val SoundIcon by lazy { icon("M7 18h2V6H7Zm4 4h2V2h-2Zm-8-8h2v-4H3Zm12 4h2V6h-2Zm4-8v4h2v-4Z") }

private fun icon(path: String): Path = PathParser().parsePathString(path).toPath()

internal fun DrawScope.drawShape(
    shape: PeekRankingShape,
    color: Color,
    left: Float,
    top: Float,
    size: Float,
    rotation: Float,
) = rotate(rotation, Offset(left + size / 2, top + size / 2)) {
    drawPath(shape.path(Offset(left, top), size), color)
}

/** The shapes of Music Companion's `ExpressiveShape.tsx`: a circle whose radius swings [lobes] times by [depth]. */
internal enum class PeekRankingShape(
    val lobes: Int,
    val depth: Float,
) {
    COOKIE(9, 0.025f),
    FLOWER(6, 0.03f),
    CLOVER(4, 0.055f),
    BURST(8, 0.0175f),
    SQUIRCLE(0, 0f),
    ;

    fun path(
        topLeft: Offset,
        size: Float,
    ): Path =
        Path().apply {
            for (step in 0 until SHAPE_STEPS) {
                val angle = 2 * PI * step / SHAPE_STEPS
                val x: Double
                val y: Double
                if (this@PeekRankingShape == SQUIRCLE) {
                    x = 0.5 * sign(cos(angle)) * abs(cos(angle)).pow(0.5)
                    y = 0.5 * sign(sin(angle)) * abs(sin(angle)).pow(0.5)
                } else {
                    val radius = 0.5 - depth + depth * cos(lobes * angle)
                    x = radius * sin(angle)
                    y = -radius * cos(angle)
                }
                val left = topLeft.x + size * (0.5 + x).toFloat()
                val top = topLeft.y + size * (0.5 + y).toFloat()
                if (step == 0) moveTo(left, top) else lineTo(left, top)
            }
            close()
        }
}

private const val SHAPE_STEPS = 240

internal fun roundRect(
    rect: Rect,
    radius: Float,
): Path = Path().apply { addRoundRect(RoundRect(rect, CornerRadius(radius))) }

/** A box with an optional border, which lies inside the box as in CSS. */
internal fun DrawScope.drawPanel(
    rect: Rect,
    radius: Float,
    fill: Color,
    border: Color? = null,
    borderWidth: Float = 1f,
) {
    val corner = minOf(radius, rect.height / 2, rect.width / 2)
    drawRoundRect(fill, rect.topLeft, rect.size, CornerRadius(corner))
    if (border != null) {
        val line = rect.deflate(borderWidth / 2)
        drawRoundRect(border, line.topLeft, line.size, CornerRadius(corner - borderWidth / 2), Stroke(borderWidth))
    }
}

/** The places of [count] square tiles below [top], in centered rows of up to [columns]. */
internal fun tiles(
    count: Int,
    columns: Int,
    size: Float,
    gap: Float,
    top: Float,
): List<Rect> =
    List(count) { index ->
        val row = index / columns
        val inRow = minOf(columns, count - row * columns)
        val left = (PEEK_RANKING_WIDTH - inRow * (size + gap) + gap) / 2
        Rect(Offset(left + index % columns * (size + gap), top + row * (size + gap)), Size(size, size))
    }

/** The largest tile that fits [columns] times into [width]. */
internal fun tileSize(
    columns: Int,
    gap: Float,
    width: Float,
    largest: Float,
): Float = minOf(largest, (width - gap * (columns - 1)) / columns)

/** Fills [rect] with [image], cut to a square, or with [fallback] and a note when there is none. */
internal fun DrawScope.drawArtwork(
    image: ImageBitmap?,
    rect: Rect,
    radius: Float,
    fallback: Color,
    note: Color,
) = clipPath(roundRect(rect, radius)) {
    if (image == null) {
        drawRect(fallback, rect.topLeft, rect.size)
        drawIcon(NoteIcon, note, rect.center.x, rect.center.y, rect.width / 3)
    } else {
        val crop = minOf(image.width, image.height)
        drawImage(
            image,
            srcOffset = IntOffset((image.width - crop) / 2, (image.height - crop) / 2),
            srcSize = IntSize(crop, crop),
            dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
            dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt()),
            filterQuality = FilterQuality.High,
        )
    }
}

/**
 * The blurred shadow or glow of a box. [blur] is the standard deviation, half the blur of a CSS `box-shadow`.
 * Built from gradients, because a blur is not available on every canvas that draws into a bitmap.
 */
internal fun DrawScope.drawGlow(
    rect: Rect,
    radius: Float,
    blur: Float,
    color: Color,
    cutOut: Path? = null,
) {
    val reach = (blur * 2.5f).roundToInt()
    // Whole pixels keep the parts from leaving seams
    val left = rect.left.roundToInt()
    val top = rect.top.roundToInt()
    val right = rect.right.roundToInt()
    val bottom = rect.bottom.roundToInt()
    val corner = minOf(maxOf(radius.roundToInt(), reach), (right - left) / 2, (bottom - top) / 2)
    val extent = (corner + reach).toFloat()
    val stops =
        Array(GLOW_STEPS + 1) { step ->
            val fraction = step.toFloat() / GLOW_STEPS
            val strength = if (step == GLOW_STEPS) 0f else 1 / (1 + exp(1.7f * (fraction * extent - corner) / blur))
            fraction to color.copy(alpha = color.alpha * strength)
        }

    fun DrawScope.parts() {
        val inner = Rect(left + corner.toFloat(), top + corner.toFloat(), right - corner.toFloat(), bottom - corner.toFloat())
        drawRect(stops.first().second, inner.topLeft, inner.size)
        for (atRight in listOf(false, true)) {
            for (atBottom in listOf(false, true)) {
                val center = Offset(if (atRight) inner.right else inner.left, if (atBottom) inner.bottom else inner.top)
                val start = Offset(if (atRight) center.x else center.x - extent, if (atBottom) center.y else center.y - extent)
                drawRect(Brush.radialGradient(*stops, center = center, radius = extent), start, Size(extent, extent))
            }
        }
        val vertical = Size(inner.width, extent)
        val horizontal = Size(extent, inner.height)
        drawRect(
            Brush.verticalGradient(*stops, startY = inner.top, endY = inner.top - extent),
            Offset(inner.left, inner.top - extent),
            vertical,
        )
        drawRect(
            Brush.verticalGradient(*stops, startY = inner.bottom, endY = inner.bottom + extent),
            Offset(inner.left, inner.bottom),
            vertical,
        )
        drawRect(
            Brush.horizontalGradient(*stops, startX = inner.left, endX = inner.left - extent),
            Offset(inner.left - extent, inner.top),
            horizontal,
        )
        drawRect(
            Brush.horizontalGradient(*stops, startX = inner.right, endX = inner.right + extent),
            Offset(inner.right, inner.top),
            horizontal,
        )
    }
    if (cutOut == null) parts() else clipPath(cutOut, ClipOp.Difference) { parts() }
}

private const val GLOW_STEPS = 16

/** A CSS `linear-gradient` over the whole image. */
internal fun imageGradient(
    degrees: Int,
    vararg stops: Pair<Float, Color>,
): Brush {
    val angle = degrees * PI / 180
    val x = sin(angle).toFloat()
    val y = -cos(angle).toFloat()
    val half = (abs(PEEK_RANKING_WIDTH * x) + abs(PEEK_RANKING_HEIGHT * y)) / 2
    val center = Offset(PEEK_RANKING_WIDTH / 2f, PEEK_RANKING_HEIGHT / 2f)
    return Brush.linearGradient(*stops, start = center - Offset(x, y) * half, end = center + Offset(x, y) * half)
}

/** A CSS `radial-gradient(ellipse …)` over the whole image; sizes and the center are fractions of it. */
internal fun DrawScope.drawEllipseGradient(
    width: Float,
    height: Float,
    centerX: Float,
    centerY: Float,
    vararg stops: Pair<Float, Color>,
) {
    val center = Offset(centerX * PEEK_RANKING_WIDTH, centerY * PEEK_RANKING_HEIGHT)
    val radius = width * PEEK_RANKING_WIDTH
    scale(1f, height * PEEK_RANKING_HEIGHT / radius, center) {
        drawCircle(Brush.radialGradient(*stops, center = center, radius = radius), radius, center)
    }
}

/** Draws [content] as one layer that is then blended as a whole. */
internal fun DrawScope.drawLayer(
    blendMode: BlendMode,
    content: DrawScope.() -> Unit,
) {
    val canvas = drawContext.canvas
    val paint = Paint().apply { this.blendMode = blendMode }
    canvas.saveLayer(Rect(0f, 0f, PEEK_RANKING_WIDTH.toFloat(), PEEK_RANKING_HEIGHT.toFloat()), paint)
    content()
    canvas.restore()
}

/** The stops between two colors as CSS mixes them, where a see-through color does not darken the other one. */
internal fun cssStops(
    from: Pair<Float, Color>,
    to: Pair<Float, Color>,
): Array<Pair<Float, Color>> =
    Array(9) { step ->
        val fraction = step / 8f
        val alpha = from.second.alpha * (1 - fraction) + to.second.alpha * fraction

        fun mix(channel: (Color) -> Float) =
            if (alpha == 0f) {
                channel(to.second)
            } else {
                (channel(from.second) * from.second.alpha * (1 - fraction) + channel(to.second) * to.second.alpha * fraction) / alpha
            }
        from.first + (to.first - from.first) * fraction to
            Color(mix { it.red }.coerceIn(0f, 1f), mix { it.green }.coerceIn(0f, 1f), mix { it.blue }.coerceIn(0f, 1f), alpha)
    }

/** One part of a stack, [gap] below the one before it. */
internal class StackPart(
    val height: Float,
    val gap: Float = 0f,
    val draw: DrawScope.(top: Float) -> Unit,
)

internal fun List<StackPart>.height(): Float = sumOf { (it.height + it.gap).toDouble() }.toFloat()

internal fun DrawScope.drawStack(
    parts: List<StackPart>,
    top: Float,
) {
    var next = top
    parts.forEach {
        it.draw(this, next + it.gap)
        next += it.gap + it.height
    }
}

/**
 * Cuts [image] to the shape of a ranking image and blurs it. Every halving and doubling with a linear filter
 * blurs by about 0.6 · 2ⁿ pixels, so the size to start from sets how strong the blur gets.
 */
internal fun rankingBackdrop(
    image: ImageBitmap,
    blur: Int,
): ImageBitmap {
    val deviation = blur * 0.92f
    val halvings =
        when {
            blur == 0 -> 0
            deviation < 3 -> 1
            deviation < 6 -> 2
            else -> 3
        }
    val step = 1 shl halvings
    val ratio = PEEK_RANKING_HEIGHT.toFloat() / PEEK_RANKING_WIDTH
    val wanted = if (blur == 0) image.height / ratio else PEEK_RANKING_WIDTH * 0.6f * step / deviation
    val columns = (wanted.coerceIn(1f, PEEK_RANKING_WIDTH.toFloat()) / step).roundToInt().coerceAtLeast(1)
    val rows = (columns * ratio).roundToInt()

    val cropWidth = minOf(image.width.toFloat(), image.height / ratio).toInt().coerceAtLeast(1)
    val cropHeight = minOf(image.height.toFloat(), image.width * ratio).toInt().coerceAtLeast(1)
    val offset = IntOffset((image.width - cropWidth) / 2, (image.height - cropHeight) / 2)
    var result = image.resized(columns * step, rows * step, offset, IntSize(cropWidth, cropHeight), FilterQuality.Medium)
    val sizes = (halvings - 1 downTo 0).map { 1 shl it }.let { it + it.reversed().drop(1) + listOfNotNull(step.takeIf { halvings > 0 }) }
    sizes.forEach { result = result.resized(columns * it, rows * it) }
    return result
}

private fun ImageBitmap.resized(
    width: Int,
    height: Int,
    offset: IntOffset = IntOffset.Zero,
    size: IntSize = IntSize(this.width, this.height),
    quality: FilterQuality = FilterQuality.Low,
): ImageBitmap {
    val result = ImageBitmap(width, height)
    val paint = Paint().apply { filterQuality = quality }
    Canvas(result).drawImageRect(this, offset, size, IntOffset.Zero, IntSize(width, height), paint)
    return result
}
