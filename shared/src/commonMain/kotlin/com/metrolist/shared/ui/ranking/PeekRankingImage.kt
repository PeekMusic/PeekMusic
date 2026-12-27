package com.metrolist.shared.ui.ranking

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.metrolist.shared.peek.PeekCompanionApi
import com.metrolist.shared.peek.PeekRatingGroup
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

internal const val PEEK_RANKING_WIDTH = 1400
internal const val PEEK_RANKING_HEIGHT = 1878

private const val MARGIN = 44f
private const val HEADER_HEIGHT = 112f
private const val FOOTER_TOP = PEEK_RANKING_HEIGHT - 172f
private const val CONTENT_WIDTH = PEEK_RANKING_WIDTH - 2 * MARGIN

/** One song of a ranking image. [place] is 1 to 3 for the best songs, which stand out. */
internal class PeekRankingSong(
    val number: Int,
    val title: String,
    val rating: Double,
    val place: Int?,
)

internal sealed interface PeekRankingPage {
    data object Cover : PeekRankingPage

    class Songs(
        val songs: List<PeekRankingSong>,
        val number: Int,
        val count: Int,
    ) : PeekRankingPage
}

/** What a ranking image says, already in the user's language. */
internal class PeekRankingTexts(
    val brand: String,
    val heading: String,
    val songCount: String,
    val legend: List<Pair<Double, String>>,
)

/** PeekMusic: the ranking of one artist or album as Music Companion exports it. Songs rated 0 are left out. */
internal class PeekRanking(
    group: PeekRatingGroup,
    val isAlbum: Boolean,
) {
    val artist: String = if (isAlbum) group.artists.firstOrNull().orEmpty() else group.name
    val album: String? = group.name.takeIf { isAlbum }
    val imageUrl: String? = group.imageUrl

    /** Every song in the order of the image: an album as it plays, an artist from the best song down. */
    val songs: List<PeekCompanionApi.RatedSong> =
        group.songs.filter { it.rating > 0 }.sortedWith(
            if (isAlbum) {
                compareBy({ it.discNumber }, { it.trackNumber })
            } else {
                compareByDescending<PeekCompanionApi.RatedSong> { it.rating }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            },
        )

    /** Music Companion pulls an artist with few ratings towards 7, so one loved song does not beat a whole career. */
    val average: Double =
        songs.sumOf { it.rating }.let { sum -> if (isAlbum) sum / songs.size else (7 * 5 + sum) / (5 + songs.size) }

    /** The pages for the songs in [range], counted from 1. */
    fun pages(
        range: IntRange,
        withCover: Boolean,
    ): List<PeekRankingPage> {
        val selected = songs.withIndex().filter { it.index + 1 in range }
        val chunks = mutableListOf<List<IndexedValue<PeekCompanionApi.RatedSong>>>()
        var rest = selected
        while (rest.isNotEmpty()) {
            val size = songsPerPage(rest.size)
            chunks += rest.take(size)
            rest = rest.drop(size)
        }
        val songPages =
            chunks.mapIndexed { page, chunk ->
                val best = if (isAlbum) chunk.sortedByDescending { it.value.rating }.take(3).map { it.index } else listOf(0, 1, 2)
                PeekRankingPage.Songs(
                    songs =
                        chunk.map { (index, song) ->
                            PeekRankingSong(index + 1, song.title, song.rating, (best.indexOf(index) + 1).takeIf { it > 0 })
                        },
                    number = page + 1,
                    count = chunks.size,
                )
            }
        return if (withCover) listOf(PeekRankingPage.Cover) + songPages else songPages
    }
}

private fun songsPerPage(songs: Int): Int =
    when {
        songs <= 10 -> 10
        songs <= 15 -> 15
        else -> 20
    }

/** Draws the pages of a ranking image in the style Expressive, for the preview and for the saved file alike. */
internal class PeekRankingRenderer(
    private val ranking: PeekRanking,
    private val texts: PeekRankingTexts,
    private val username: String?,
    private val artwork: ImageBitmap?,
    private val colors: PeekRankingColors,
    private val measurer: TextMeasurer,
    private val textStyle: TextStyle,
) {
    fun render(page: PeekRankingPage): ImageBitmap {
        val bitmap = ImageBitmap(PEEK_RANKING_WIDTH, PEEK_RANKING_HEIGHT)
        val size = Size(PEEK_RANKING_WIDTH.toFloat(), PEEK_RANKING_HEIGHT.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), size) { draw(this, page) }
        return bitmap
    }

    /** Draws at full size; a preview scales the [scope] down. */
    fun draw(
        scope: DrawScope,
        page: PeekRankingPage,
    ) = with(scope) {
        drawRect(colors.canvas, size = Size(PEEK_RANKING_WIDTH.toFloat(), PEEK_RANKING_HEIGHT.toFloat()))
        when (page) {
            PeekRankingPage.Cover -> {
                shape(PeekRankingShape.FLOWER, colors.primaryContainer, PEEK_RANKING_WIDTH + 170f - 520, -170f, 520f, 18f)
                shape(PeekRankingShape.BURST, colors.tertiaryContainer, -200f, PEEK_RANKING_HEIGHT - 150f - 420, 420f, -14f)
                header()
                cover()
            }

            is PeekRankingPage.Songs -> {
                shape(PeekRankingShape.FLOWER, colors.primaryContainer, PEEK_RANKING_WIDTH + 130f - 460, -150f, 460f, 20f)
                shape(PeekRankingShape.CLOVER, colors.tertiaryContainer, -190f, PEEK_RANKING_HEIGHT - 120f - 360, 360f, -12f)
                header()
                songs(page)
            }
        }
        footer()
    }

    private fun DrawScope.header() {
        val center = 62f
        val brand = measure(texts.brand, 26f, 800, colors.onSurface, spacing = -0.02f)
        pill(colors.surfaceHigh, MARGIN, center - 34, 98f + brand.size.width, 68f)
        shape(PeekRankingShape.COOKIE, colors.accent, MARGIN + 12, center - 24, 48f, -12f)
        icon(NoteIcon, colors.onAccent, MARGIN + 36, center, 28f)
        text(brand, MARGIN + 74, center)

        val name = measure(ranking.album ?: ranking.artist, 24f, 700, colors.onTertiaryContainer, CONTENT_WIDTH * 0.48f - 48)
        val width = name.size.width + 48f
        pill(colors.tertiaryContainer, PEEK_RANKING_WIDTH - MARGIN - width, center - 25, width, 50f)
        text(name, PEEK_RANKING_WIDTH - MARGIN - width + 24, center)
    }

    private fun DrawScope.cover() {
        val imageSize = 860f
        val frame = imageSize + 48
        val name = username?.let { measure("@$it", 24f, 750, colors.onAccent2, CONTENT_WIDTH - 56, 0.04f) }
        val left = (PEEK_RANKING_WIDTH - frame) / 2
        val top = (HEADER_HEIGHT + FOOTER_TOP - frame - if (name != null) 92f else 0f) / 2
        drawRoundRect(colors.accent, Offset(left, top), Size(frame, frame), CornerRadius(72f))
        val image = Rect(Offset(left + 24, top + 24), Size(imageSize, imageSize))
        clipPath(Path().apply { addRoundRect(RoundRect(image, CornerRadius(52f))) }) {
            drawRect(colors.primaryContainer, image.topLeft, image.size)
            if (artwork == null) {
                icon(NoteIcon, colors.onPrimaryContainer.copy(alpha = 0.6f), image.center.x, image.center.y, 280f)
            } else {
                val crop = minOf(artwork.width, artwork.height)
                drawImage(
                    artwork,
                    srcOffset = IntOffset((artwork.width - crop) / 2, (artwork.height - crop) / 2),
                    srcSize = IntSize(crop, crop),
                    dstOffset = IntOffset(image.left.roundToInt(), image.top.roundToInt()),
                    dstSize = IntSize(imageSize.toInt(), imageSize.toInt()),
                    filterQuality = FilterQuality.High,
                )
            }
        }
        shape(PeekRankingShape.FLOWER, colors.accent2, left - 46, top - 46, 150f, -16f)
        if (name != null) {
            val width = name.size.width + 56f
            pill(colors.accent2, (PEEK_RANKING_WIDTH - width) / 2, top + frame + 32, width, 60f)
            text(name, (PEEK_RANKING_WIDTH - width) / 2 + 28, top + frame + 62)
        }
    }

    private fun DrawScope.songs(page: PeekRankingPage.Songs) {
        val titleCenter = HEADER_HEIGHT + 34
        text(measure(texts.heading, 52f, 850, colors.primary, CONTENT_WIDTH - 200, -0.03f), MARGIN, titleCenter)
        if (page.count > 1) {
            val number = measure("${page.number} / ${page.count}", 20f, 750, colors.onAccent2)
            val width = number.size.width + 44f
            pill(colors.accent2, PEEK_RANKING_WIDTH - MARGIN - width, titleCenter - 23, width, 46f)
            text(number, PEEK_RANKING_WIDTH - MARGIN - width + 22, titleCenter)
        }

        val rows = songsPerPage(page.songs.size)
        val gap = if (rows == 10) 10f else 7f
        val rowHeight = ((PEEK_RANKING_HEIGHT - 474 - gap * (rows - 1)) / rows).toInt().toFloat()
        val titleSize = rowSize(rows, 28f, 23f, 19f)
        val ratingSize = rowSize(rows, 25f, 20f, 17f)
        val listTop = HEADER_HEIGHT + 80
        val listBottom = FOOTER_TOP - 64
        val listHeight = page.songs.size * (rowHeight + gap) - gap
        var top = if (page.songs.size < rows) listTop + (listBottom - listTop - listHeight) / 2 else listTop
        page.songs.forEach { song ->
            songRow(song, top, rowHeight, titleSize, ratingSize)
            top += rowHeight + gap
        }
        legend()
    }

    private fun DrawScope.songRow(
        song: PeekRankingSong,
        top: Float,
        height: Float,
        titleSize: Float,
        ratingSize: Float,
    ) {
        val look = rowLook(song.place)
        val center = top + height / 2
        drawRoundRect(look.row, Offset(MARGIN, top), Size(CONTENT_WIDTH, height), CornerRadius(26f))

        val badge = minOf(height - 10, 58f)
        shape(look.shape, look.badge, MARGIN + 18, center - badge / 2, badge, look.rotation)
        val number = measure(song.number.toString(), titleSize - 5, 850, look.onBadge)
        text(number, MARGIN + 18 + (badge - number.size.width) / 2, center)

        val rating = measure(song.rating.toOneDecimal(), ratingSize, 850, colors.canvas)
        val star = ratingSize
        val pillWidth = 36 + star + 5 + rating.size.width
        val pillHeight = ratingSize + 10
        val pillLeft = PEEK_RANKING_WIDTH - MARGIN - 18 - pillWidth
        pill(PeekRankingColors.rating(song.rating), pillLeft, center - pillHeight / 2, pillWidth, pillHeight)
        icon(StarIcon, colors.canvas, pillLeft + 18 + star / 2, center, star)
        text(rating, pillLeft + 18 + star + 5, center)

        val titleLeft = MARGIN + 34 + badge
        text(measure(song.title, titleSize, if (song.place != null) 750 else 650, look.onRow, pillLeft - 16 - titleLeft), titleLeft, center)
    }

    private fun DrawScope.legend() {
        fun labels(size: Float) = texts.legend.map { (rating, label) -> rating to measure(label, size, 650, colors.onSurfaceVariant) }

        fun width(labels: List<Pair<Double, TextLayoutResult>>) = 52f + labels.sumOf { it.second.size.width + 21 } + 16 * (labels.size - 1)

        // Translations can be longer than the line
        val labels =
            generateSequence(20f) { it - 1 }.takeWhile { it >= 12 }.map(::labels).let { sizes ->
                sizes.firstOrNull { width(it) <= CONTENT_WIDTH } ?: sizes.last()
            }
        val width = width(labels)
        val center = FOOTER_TOP - 29
        var left = (PEEK_RANKING_WIDTH - width) / 2
        pill(colors.surface, left, center - 23, width, 46f)
        left += 26
        labels.forEach { (rating, label) ->
            drawCircle(PeekRankingColors.rating(rating), 7f, Offset(left + 7, center))
            text(label, left + 21, center)
            left += label.size.width + 37
        }
    }

    private fun DrawScope.footer() {
        val top = FOOTER_TOP + 12
        val center = top + 70
        drawRoundRect(colors.surface, Offset(MARGIN, top), Size(CONTENT_WIDTH, 140f), CornerRadius(34f))

        val badgeLeft = PEEK_RANKING_WIDTH - MARGIN - 26 - 108
        shape(PeekRankingShape.BURST, colors.accent, badgeLeft, center - 54, 108f, 12f)
        val average = measure(ranking.average.toOneDecimal(), 32f, 900, colors.onAccent)
        val scale = measure("/ 10", 14f, 700, colors.onAccent.copy(alpha = 0.78f))
        text(average, badgeLeft + (108 - average.size.width) / 2, center - 8)
        text(scale, badgeLeft + (108 - scale.size.width) / 2, center + 17)

        val count = measure(texts.songCount, 22f, 700, colors.onSecondaryContainer)
        val countWidth = count.size.width + 44f
        val countLeft = badgeLeft - 18 - countWidth
        pill(colors.secondaryContainer, countLeft, center - 28, countWidth, 56f)
        text(count, countLeft + 22, center)

        val nameWidth = countLeft - 24 - MARGIN - 26
        val artist = measure(ranking.artist, 40f, 850, colors.onSurface, nameWidth, -0.025f)
        val album = ranking.album?.let { measure(it, 24f, 600, colors.onSurfaceVariant, nameWidth) }
        text(artist, MARGIN + 26, if (album == null) center else center - 20)
        if (album != null) text(album, MARGIN + 26, center + 25)
    }

    private fun rowLook(place: Int?): RowLook =
        with(colors) {
            when (place) {
                1 -> RowLook(primaryContainer, onPrimaryContainer, canvas, accent, PeekRankingShape.BURST, 12f)
                2 -> RowLook(tertiaryContainer, onTertiaryContainer, canvas, accent2, PeekRankingShape.FLOWER, -8f)
                3 -> RowLook(surfaceHigh, onSurface, accent, onAccent, PeekRankingShape.COOKIE, 18f)
                else -> RowLook(surfaceLow, onSurface, surfaceHigh, onSurfaceVariant, PeekRankingShape.SQUIRCLE, 0f)
            }
        }

    private fun measure(
        text: String,
        size: Float,
        weight: Int,
        color: Color,
        maxWidth: Float = CONTENT_WIDTH,
        spacing: Float = 0f,
    ): TextLayoutResult =
        measurer.measure(
            text,
            style =
                textStyle.copy(
                    color = color,
                    fontSize = size.sp,
                    lineHeight = (size * 1.2f).sp,
                    fontWeight = FontWeight(weight),
                    letterSpacing = spacing.em,
                    fontFeatureSettings = "tnum",
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = maxWidth.toInt().coerceAtLeast(0)),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(1f),
        )
}

private class RowLook(
    val row: Color,
    val onRow: Color,
    val badge: Color,
    val onBadge: Color,
    val shape: PeekRankingShape,
    val rotation: Float,
)

private fun rowSize(
    rows: Int,
    few: Float,
    some: Float,
    many: Float,
): Float =
    when (rows) {
        10 -> few
        15 -> some
        else -> many
    }

private fun Double.toOneDecimal(): String = (this * 10).roundToInt().let { "${it / 10}.${it % 10}" }

private fun DrawScope.text(
    text: TextLayoutResult,
    left: Float,
    centerY: Float,
) = drawText(text, topLeft = Offset(left, centerY - text.size.height / 2f))

private fun DrawScope.pill(
    color: Color,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
) = drawRoundRect(color, Offset(left, top), Size(width, height), CornerRadius(height / 2))

private fun DrawScope.icon(
    icon: Path,
    color: Color,
    centerX: Float,
    centerY: Float,
    size: Float,
) = translate(centerX - size / 2, centerY - size / 2) {
    scale(size / 24, Offset.Zero) { drawPath(icon, color) }
}

// Plain paths, because a painter must not be shared between the preview and the thread that saves
private val NoteIcon by lazy { PathParser().parsePathString("M12 3v10.55A4 4 0 1 0 14 17V7h5V3h-7Z").toPath() }
private val StarIcon by lazy {
    PathParser().parsePathString("M12 1.6 15.2 8.9 23.1 9.6 17.1 14.8 18.9 22.6 12 18.5 5.1 22.6 6.9 14.8.9 9.6 8.8 8.9Z").toPath()
}

private fun DrawScope.shape(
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
private enum class PeekRankingShape(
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
