package com.metrolist.shared.ui.ranking

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle

private const val MARGIN = 32f
private const val LIST_MARGIN = 60f
private const val LIST_WIDTH = PEEK_RANKING_WIDTH - 2 * LIST_MARGIN
private const val HEADER_CENTER = 54f

/** Liquid Expression: dark glass over soft lights in the colors of the cover. */
internal class PeekRankingLiquid(
    content: PeekRankingContent,
    measurer: TextMeasurer,
    textStyle: TextStyle,
) : PeekRankingRenderer(content, measurer, textStyle) {
    private val ranking = content.ranking
    private val texts = content.texts
    private val edges = content.edges?.soft() ?: PeekRankingEdges(Color(0xFF181820), Color(0xFF181824))
    private val topLight = edges.top.toLight()
    private val bottomLight = edges.bottom.toLight()
    private val accent = Color(0xFF00F0FF)
    private val subtitle = Color(0xFFE0D4F5)
    private val footerTop = PEEK_RANKING_HEIGHT - 20f - if (ranking.album == null) 94f else 132f

    override fun DrawScope.drawCover() {
        if (!chosenBackground()) {
            val middle = lerpRgb(topLight, bottomLight, 0.5f)
            drawRect(imageGradient(160, 0f to edges.top, 1f to edges.bottom))
            drawRect(Color.Black.copy(alpha = 0.48f))
            drawLayer(BlendMode.Screen) {
                drawEllipseGradient(0.68f, 0.58f, 0.52f, 0.52f, 0f to middle.copy(alpha = 0.52f), 0.72f to middle.copy(alpha = 0f))
                drawLight(bottomLight, 0.92f, 0.72f, 0.78f, 0.72f, 0.68f, 0.24f, 0.44f, 0.76f)
                drawLight(topLight, 0.88f, 0.68f, 0.35f, 0.28f, 0.72f, 0.28f, 0.46f, 0.78f)
            }
        }
        header()

        val name = content.username?.let { measure(it.uppercase(), 22f, 700, subtitle, LIST_WIDTH - 60, 0.08f) }
        val bottom = footerTop - if (name == null) 0f else 55f
        val imageSize = 900f
        val image = Rect(Offset((PEEK_RANKING_WIDTH - imageSize) / 2, (128 + bottom - imageSize) / 2), Size(imageSize, imageSize))
        drawGlow(image.inflate(20f), 40f, 40f, Color.White.copy(alpha = 0.4f))
        drawGlow(image.translate(0f, 30f), 40f, 30f, Color.Black.copy(alpha = 0.6f), roundRect(image, 40f))
        drawArtwork(content.artwork, image, 40f, Color(0xFF2A2433), Color.White.copy(alpha = 0.5f))
        if (name != null) {
            val width = name.size.width + 42f
            val pill = Rect(Offset((PEEK_RANKING_WIDTH - width) / 2, bottom), Size(width, 47f))
            glassPill(pill)
            drawText(name, pill.left + 21, pill.center.y)
        }
        footer()
    }

    override fun DrawScope.drawArtists(texts: PeekRankingArtistTexts) {
        listBackground()
        header()

        val statsTop = PEEK_RANKING_HEIGHT - 40f - 105
        val names = measure(ranking.artist, 30f, 800, subtitle, PEEK_RANKING_WIDTH - 80f, lines = 2)
        val namesTop = statsTop - 30 - names.size.height
        drawCentered(names, namesTop + names.size.height / 2f)
        artistStats(texts, statsTop)

        val count = ranking.artists.size
        val columns = if (count <= 4) 2 else 3
        val gap = if (count == 2) 60f else 40f
        val size = tileSize(columns, gap, PEEK_RANKING_WIDTH - 80f, if (count == 2) 550f else 500f)
        val rows = (count + columns - 1) / columns
        val title = measure(this@PeekRankingLiquid.texts.kind.uppercase(), 60f, 900, Color.White, LIST_WIDTH, -0.017f)
        val name = content.username?.let { measure("@$it", 32f, 800, Color.White, LIST_WIDTH - 50) }
        val headHeight = title.size.height + (if (name == null) 0f else 76f) + 60
        val top = (108 + namesTop - headHeight - rows * (size + gap) + gap) / 2
        drawCentered(title, top + title.size.height / 2f)
        if (name != null) {
            val width = name.size.width + 50f
            val pill = Rect(Offset((PEEK_RANKING_WIDTH - width) / 2, top + title.size.height + 10), Size(width, 66f))
            glassPill(pill, 0.1f)
            drawCentered(name, pill.center.y)
        }
        val places = tiles(count, columns, size, gap, top + headHeight)
        places.forEach { tile ->
            drawGlow(tile.inflate(15f), size / 2 + 15, 30f, accent.copy(alpha = 0.3f), roundRect(tile, size / 2))
            drawGlow(tile.translate(0f, 20f), size / 2, 20f, Color.Black.copy(alpha = 0.5f), roundRect(tile, size / 2))
        }
        places.forEachIndexed { index, tile ->
            drawArtwork(content.artworks[index], tile, size / 2, Color(0xFF2A2433), Color.White.copy(alpha = 0.5f))
            drawPanel(tile, size / 2, Color.Transparent, Color.White.copy(alpha = 0.1f), 4f)
        }
    }

    private fun DrawScope.artistStats(
        texts: PeekRankingArtistTexts,
        top: Float,
    ) {
        val stats =
            listOf(
                texts.artists to ranking.artists.size.toString(),
                texts.songs to content.songCount.toString(),
                texts.rating to ranking.average.toOneDecimal(),
            ).map { (label, value) ->
                measure(label.uppercase(), 16f, 700, subtitle, 300f, 0.1f) to measure(value, 32f, 900, Color.White)
            }
        val star = 24f
        val widths =
            stats.mapIndexed { index, (label, value) ->
                maxOf(label.size.width.toFloat(), value.size.width + if (index == 2) star else 0f) + 66
            }
        var left = (PEEK_RANKING_WIDTH - widths.sum() - 40) / 2
        stats.forEachIndexed { index, (label, value) ->
            val box = Rect(Offset(left, top), Size(widths[index], 105f))
            val isRating = index == 2
            if (isRating) {
                accentPanel(box, 30f)
            } else {
                drawGlow(box.translate(0f, 8f), 30f, 16f, Color.Black.copy(alpha = 0.3f), roundRect(box, 30f))
                drawPanel(box, 30f, Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.1f))
            }
            drawText(label, box.center.x - label.size.width / 2f, top + 29)
            val valueLeft = box.center.x - (value.size.width - if (isRating) star else 0f) / 2
            if (isRating) drawIcon(StarIcon, accent, valueLeft - star / 2 - 2, top + 68, 18f)
            drawText(value, valueLeft, top + 67)
            left = box.right + 20
        }
    }

    /** A see-through box that glows in the accent color. */
    private fun DrawScope.accentPanel(
        box: Rect,
        radius: Float,
    ) {
        drawGlow(box, radius, 10f, accent.copy(alpha = 0.27f), roundRect(box, radius))
        clipPath(roundRect(box, radius)) {
            drawRect(
                Brush.linearGradient(listOf(accent.copy(alpha = 0.4f), accent.copy(alpha = 0f)), box.topLeft, box.bottomRight),
                box.topLeft,
                box.size,
            )
        }
        drawPanel(box, radius, Color.Transparent, accent.copy(alpha = 0.53f))
    }

    override fun DrawScope.drawSongs(page: PeekRankingPage.Songs) {
        listBackground()
        header()
        val titleCenter = 156f
        drawText(measure(texts.heading.uppercase(), 56f, 900, Color.White, LIST_WIDTH - 200, -0.03f), LIST_MARGIN, titleCenter)
        if (page.count > 1) {
            val number = measure("${page.number} / ${page.count}", 18f, 800, Color.White)
            val width = number.size.width + 42f
            val pill = Rect(Offset(PEEK_RANKING_WIDTH - LIST_MARGIN - width, titleCenter - 20), Size(width, 41f))
            glassPill(pill, 0.1f)
            drawText(number, pill.left + 21, pill.center.y)
        }

        val rows = songsPerPage(page.songs.size)
        val gap = 6f
        val listTop = 214f
        val listBottom = footerTop - 71
        val height = ((minOf(PEEK_RANKING_HEIGHT - 408f, listBottom - listTop) - gap * (rows - 1)) / rows).toInt().toFloat()
        val listHeight = page.songs.size * (height + gap) - gap
        val first = if (page.songs.size < rows) listTop + (listBottom - listTop - listHeight) / 2 else listTop
        val boxes =
            page.songs.indices.map { Rect(Offset(LIST_MARGIN, first + it * (height + gap)), Size(LIST_WIDTH, height)) }
        boxes.forEach { drawGlow(it.translate(0f, 4f), 16f, 10f, Color.Black.copy(alpha = 0.28f), roundRect(it, 16f)) }
        page.songs.forEachIndexed { index, song ->
            songRow(song, boxes[index], rowSize(rows, 28f, 23f, 19f), rowSize(rows, 26f, 21f, 17f))
        }
        legend()
        footer()
    }

    override fun DrawScope.drawWords(page: PeekRankingPage.Words) {
        listBackground()
        header()
        drawText(measure(wordsHeading(page).uppercase(), 52f, 900, Color.White, LIST_WIDTH, -0.03f), LIST_MARGIN, 156f)
        drawWordsIn(
            area = Rect(LIST_MARGIN, 214f, PEEK_RANKING_WIDTH - LIST_MARGIN, footerTop - 24),
            page = page,
            padding = 36f,
            titleSpace = 0f,
            textSize = 30f,
            textColor = Color.White.copy(alpha = 0.9f),
            monospace = false,
            cardGap = 16f,
            panel = { box ->
                drawGlow(box.translate(0f, 4f), 24f, 10f, Color.Black.copy(alpha = 0.28f), roundRect(box, 24f))
                drawPanel(box, 24f, Color.Black.copy(alpha = 0.42f), Color.White.copy(alpha = 0.12f))
            },
            card = { card, box -> card(card, box) },
        )
        footer()
    }

    private fun DrawScope.card(
        card: PeekRankingCard,
        box: Rect,
    ) {
        val current = card.isCurrent
        val padding = if (current) 30f else 20f
        val width = box.width - 2 * padding
        val center = box.center.x
        val color = ratingColor(card.average)
        val label = measure(card.label.uppercase(), if (current) 24f else 21f, 800, subtitle, width, 0.05f)
        val name = measure(card.name, if (current) 30f else 23f, 900, Color.White, width, lines = 2)
        val artist = card.artist?.let { measure(it, if (current) 21f else 18f, 500, Color(0xFFC4B5E0), width) }
        val average = measure(card.average.toOneDecimal(), 28f, 900, Color.White)

        fun text(
            text: TextLayoutResult,
            gap: Float,
        ) = StackPart(text.size.height.toFloat(), gap) { drawText(text, center - text.size.width / 2f, it + text.size.height / 2f) }
        val below =
            listOfNotNull(
                text(name, 16f),
                artist?.let { text(it, 4f) },
                StackPart(52f, 16f) { top ->
                    val pill = Rect(Offset(center - average.size.width / 2f - 37, top), Size(average.size.width + 74f, 52f))
                    drawPanel(pill, 20f, Color.Black.copy(alpha = 0.5f))
                    drawIcon(StarIcon, color, pill.left + 32, pill.center.y, 22f)
                    drawText(average, pill.left + 50, pill.center.y)
                },
            )
        val image = minOf(width, box.height - 2 * padding - label.size.height - below.height() - 16)
        val picture =
            StackPart(image, 16f) { top ->
                val place = Rect(Offset(center - image / 2, top), Size(image, image))
                drawGlow(place.translate(0f, 10f), 24f, 15f, Color.Black.copy(alpha = 0.4f), roundRect(place, 24f))
                drawArtwork(card.image, place, 24f, Color(0xFF2A2433), Color.White.copy(alpha = 0.5f))
            }
        val parts = listOf(text(label, 0f), picture) + below
        val height = parts.height() + 2 * padding
        val panel = Rect(Offset(box.left, box.center.y - height / 2), Size(box.width, height))
        // Filled as far as the rating goes
        val fillTop = panel.bottom - panel.height * (card.average / 10).toFloat()
        drawPanel(panel, 40f, Color.Black.copy(alpha = if (current) 0.3f else 0.38f))
        clipPath(roundRect(panel, 40f)) {
            drawRect(
                Brush.verticalGradient(listOf(color.copy(alpha = 0.03f), color.copy(alpha = 0.27f)), fillTop, panel.bottom),
                Offset(panel.left, fillTop),
                Size(panel.width, panel.bottom - fillTop),
            )
        }
        drawPanel(panel, 40f, Color.Transparent, Color.White.copy(alpha = if (current) 0.2f else 0.1f), if (current) 2f else 1f)
        drawStack(parts, panel.top + padding)
    }

    private fun ratingColor(rating: Double): Color =
        when {
            rating >= 9 -> Color(0xFF00F0FF)
            rating >= 7 -> Color(0xFFB026FF)
            rating >= 5 -> Color(0xFFFF3366)
            rating >= 3 -> Color(0xFFFF9900)
            else -> Color(0xFFFF003C)
        }

    /** Fills the image with the color or cover the user chose. False if they left it to the style. */
    private fun DrawScope.chosenBackground(): Boolean {
        val color = content.solid ?: SharedPalette.first().takeIf { ranking.isShared }
        val backdrop = content.backdrop
        when {
            color != null -> {
                drawRect(color)
            }

            backdrop != null -> {
                drawBackdrop(backdrop, if (isBlurred) 0.48f else 0.5f)
                drawRect(Color.Black.copy(alpha = 0.6f))
            }

            else -> {
                return false
            }
        }
        return true
    }

    private fun DrawScope.listBackground() {
        if (chosenBackground()) return
        drawRect(imageGradient(180, 0f to edges.top, 1f to edges.bottom))
        drawRect(Color.Black.copy(alpha = 0.48f))
        drawLayer(BlendMode.Screen) {
            drawLight(bottomLight, 1f, 0.82f, 0.22f, 0.82f, 0.72f, 0.28f, 0.46f, 0.78f)
            drawLight(topLight, 0.96f, 0.78f, 0.72f, 0.22f, 0.7f, 0.26f, 0.42f, 0.76f)
        }
    }

    private fun DrawScope.drawLight(
        color: Color,
        width: Float,
        height: Float,
        centerX: Float,
        centerY: Float,
        inner: Float,
        outer: Float,
        middle: Float,
        end: Float,
    ) = drawEllipseGradient(
        width,
        height,
        centerX,
        centerY,
        0f to color.copy(alpha = inner),
        middle to color.copy(alpha = outer),
        end to color.copy(alpha = 0f),
    )

    private fun DrawScope.glassPill(
        rect: Rect,
        alpha: Float = 0.05f,
    ) {
        val radius = rect.height / 2
        drawGlow(rect.translate(0f, 8f), radius, 16f, Color.Black.copy(alpha = 0.3f), roundRect(rect, radius))
        drawPanel(rect, radius, Color.White.copy(alpha = alpha), Color.White.copy(alpha = 0.1f))
    }

    private fun DrawScope.header() {
        val brand = measure(texts.brand.uppercase(), 28f, 900, Color.White, spacing = 0.1f)
        val pill = Rect(Offset(MARGIN, 24f), Size(brand.size.width + 58f, 60f))
        glassPill(pill)
        drawText(brand, pill.left + 21, HEADER_CENTER)
        val dot = Offset(pill.right - 24, HEADER_CENTER)
        drawGlow(Rect(dot, 3f), 3f, 5f, accent)
        drawCircle(accent, 3f, dot)
        val name =
            measure(
                (ranking.album ?: ranking.artist).uppercase(),
                30f,
                700,
                subtitle.copy(alpha = 0.8f),
                PEEK_RANKING_WIDTH - MARGIN - pill.right - 16,
                0.05f,
            )
        drawText(name, PEEK_RANKING_WIDTH - MARGIN - name.size.width, HEADER_CENTER)
    }

    private fun DrawScope.songRow(
        song: PeekRankingSong,
        box: Rect,
        titleSize: Float,
        ratingSize: Float,
    ) {
        val center = box.center.y
        val color = ratingColor(song.rating)
        drawPanel(box, 16f, Color.Black.copy(alpha = 0.34f), Color.White.copy(alpha = 0.12f))
        drawPill(color, box.left + 1, box.top + box.height * 0.15f, 5f, box.height * 0.7f)
        val number = measure(song.number.toString().padStart(2, '0'), titleSize - 4, 900, Color.White.copy(alpha = 0.3f))
        drawText(number, box.left + 31, center)

        val rating = measure(song.rating.toOneDecimal(), ratingSize, 900, Color.White)
        val pillWidth = 41 + ratingSize + rating.size.width
        val pillHeight = ratingSize * 1.5f + 11
        val pill = Rect(Offset(box.right - 17 - pillWidth, center - pillHeight / 2), Size(pillWidth, pillHeight))
        drawPanel(pill, 14f, color.copy(alpha = 0.25f), color.copy(alpha = 0.6f), 1.5f)
        drawIcon(StarIcon, color, pill.left + 17.5f + ratingSize / 2, center, ratingSize * 0.9f)
        drawText(rating, pill.left + 23.5f + ratingSize, center)

        val left = box.left + maxOf(81f, 47f + number.size.width)
        drawSongTitle(song, titleSize, 700, Color.White, left, pill.left - 12, center)
    }

    private fun DrawScope.legend() {
        val center = footerTop - 34
        drawLegend(
            centerY = center,
            maxWidth = LIST_WIDTH - 46,
            textSize = 22f,
            weight = 600,
            color = Color.White.copy(alpha = 0.9f),
            swatchSize = 16f,
            swatchGap = 7f,
            gap = 14f,
            background = { left, width ->
                val box = Rect(Offset(left - 23, center - 26), Size(width + 46, 52f))
                drawGlow(box.translate(0f, 4f), 24f, 10f, Color.Black.copy(alpha = 0.28f), roundRect(box, 24f))
                drawPanel(box, 24f, Color.Black.copy(alpha = 0.42f), Color.White.copy(alpha = 0.12f))
            },
            swatch = { rating, position ->
                drawGlow(Rect(position, 8f), 8f, 4f, ratingColor(rating))
                drawCircle(ratingColor(rating), 8f, position)
            },
        )
    }

    private fun DrawScope.footer() {
        val center = (footerTop + PEEK_RANKING_HEIGHT - 20) / 2
        val average = measure(ranking.average.toOneDecimal(), 36f, 900, Color.White, glow = accent, glowSize = 8f)
        val badge = Rect(PEEK_RANKING_WIDTH - MARGIN - average.size.width - 42, center - 25, PEEK_RANKING_WIDTH - MARGIN, center + 25)
        accentPanel(badge, 25f)
        drawText(average, badge.left + 21, center)

        val count = measure(texts.songCount.uppercase(), 22f, 700, subtitle, spacing = 0.05f)
        val pill = Rect(badge.left - 16 - count.size.width - 34, center - 25, badge.left - 16, center + 25)
        glassPill(pill)
        drawText(count, pill.left + 17, center)

        val width = pill.left - 24 - MARGIN
        val name = measure(ranking.artist.uppercase(), 36f, 900, Color.White, width, -0.02f)
        drawText(name, MARGIN, if (ranking.album == null) center else center - 19)
        ranking.album?.let { drawText(measure(it, 24f, 600, subtitle, width), MARGIN, center + 28) }
    }

    /** Lifts a dark edge of the cover to a light of the same hue. */
    private fun Color.toLight(): Color {
        val (hue, saturation, lightness) = toHsl()
        return Color.hsl(hue, (saturation * 1.45f + 0.22f).coerceAtMost(0.78f), (lightness * 1.8f + 0.32f).coerceIn(0.42f, 0.68f))
    }
}
