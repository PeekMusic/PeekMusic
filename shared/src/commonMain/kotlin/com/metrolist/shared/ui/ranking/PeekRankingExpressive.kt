package com.metrolist.shared.ui.ranking

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle

private const val MARGIN = 44f
private const val HEADER_HEIGHT = 112f
private const val FOOTER_TOP = PEEK_RANKING_HEIGHT - 172f
private const val CONTENT_WIDTH = PEEK_RANKING_WIDTH - 2 * MARGIN

/** Material Expressive: flat areas and bold shapes in the colors of the cover. */
internal class PeekRankingExpressive(
    content: PeekRankingContent,
    measurer: TextMeasurer,
    textStyle: TextStyle,
) : PeekRankingRenderer(content, measurer, textStyle) {
    private val ranking = content.ranking
    private val texts = content.texts
    private val colors = content.colors

    override fun DrawScope.drawCover() {
        background(0.45f, 0.6f)
        drawShape(PeekRankingShape.FLOWER, colors.primaryContainer, PEEK_RANKING_WIDTH + 170f - 520, -170f, 520f, 18f)
        drawShape(PeekRankingShape.BURST, colors.tertiaryContainer, -200f, PEEK_RANKING_HEIGHT - 150f - 420, 420f, -14f)
        header()
        cover()
        footer()
    }

    override fun DrawScope.drawArtists(texts: PeekRankingArtistTexts) {
        drawRect(colors.canvas)
        drawShape(PeekRankingShape.FLOWER, colors.primaryContainer, PEEK_RANKING_WIDTH + 170f - 520, -170f, 520f, 15f)
        header()

        val statsTop = PEEK_RANKING_HEIGHT - 36f - 112
        val names = measure(ranking.artist, 28f, 700, colors.onSurfaceVariant, CONTENT_WIDTH, lines = 2)
        val namesTop = statsTop - 24 - names.size.height
        // Ends above the names, which would be hard to read on it
        drawShape(PeekRankingShape.BURST, colors.tertiaryContainer, -200f, namesTop - 12 - 420, 420f, -18f)
        drawCentered(names, namesTop + names.size.height / 2f)

        val count = ranking.artists.size
        val columns = if (count <= 4) 2 else 3
        val gap = if (count == 2) 48f else 36f
        val size = tileSize(columns, gap, CONTENT_WIDTH, if (count == 2) 548f else 488f)
        val rows = (count + columns - 1) / columns
        val title = measure(this@PeekRankingExpressive.texts.kind, 64f, 850, colors.primary, CONTENT_WIDTH, -0.03f)
        val name = content.username?.let { measure("@$it", 26f, 750, colors.onAccent2, CONTENT_WIDTH - 52) }
        val headHeight = 67f + (if (name == null) 0f else 69f) + 44
        val top = (HEADER_HEIGHT + namesTop - headHeight - rows * (size + gap) + gap) / 2
        drawCentered(title, top + 34)
        if (name != null) {
            val width = name.size.width + 52f
            drawPill(colors.accent2, (PEEK_RANKING_WIDTH - width) / 2, top + 81, width, 55f)
            drawCentered(name, top + 108.5f)
        }
        val frames = listOf(colors.accent, colors.accent2, colors.primaryContainer, colors.tertiaryContainer)
        tiles(count, columns, size, gap, top + headHeight).forEachIndexed { index, tile ->
            drawPanel(tile, 52f, frames[index % frames.size])
            val note = colors.onPrimaryContainer.copy(alpha = 0.6f)
            drawArtwork(content.artworks[index], tile.deflate(14f), 40f, colors.primaryContainer, note)
        }

        val width = (CONTENT_WIDTH - 40) / 3
        val cards =
            with(colors) {
                listOf(
                    StatCard(count.toString(), texts.artists, surface, accent2, onAccent2, PeekRankingShape.FLOWER, 68f, 0f),
                    StatCard(
                        content.songCount.toString(),
                        texts.songs,
                        surface,
                        secondaryContainer,
                        onSecondaryContainer,
                        PeekRankingShape.CLOVER,
                        68f,
                        0f,
                    ),
                    StatCard(
                        ranking.average.toOneDecimal(),
                        texts.rating,
                        primaryContainer,
                        accent,
                        onAccent,
                        PeekRankingShape.BURST,
                        76f,
                        10f,
                    ),
                )
            }
        cards.forEachIndexed { index, card ->
            val box = Rect(Offset(MARGIN + index * (width + 20), statsTop), Size(width, 112f))
            drawPanel(box, 32f, card.fill)
            drawShape(card.shape, card.badge, box.left + 26, box.center.y - card.size / 2, card.size, card.rotation)
            val value = measure(card.value, 26f, 900, card.onBadge)
            drawText(value, box.left + 26 + (card.size - value.size.width) / 2, box.center.y)
            val labelLeft = box.left + 44 + card.size
            val labelColor = if (card.fill == colors.surface) colors.onSurfaceVariant else colors.onPrimaryContainer
            drawText(measure(card.label, 22f, 700, labelColor, box.right - 20 - labelLeft), labelLeft, box.center.y)
        }
    }

    override fun DrawScope.drawSongs(page: PeekRankingPage.Songs) {
        background()
        drawShape(PeekRankingShape.FLOWER, colors.primaryContainer, PEEK_RANKING_WIDTH + 130f - 460, -150f, 460f, 20f)
        drawShape(PeekRankingShape.CLOVER, colors.tertiaryContainer, -190f, PEEK_RANKING_HEIGHT - 120f - 360, 360f, -12f)
        header()
        songs(page)
        footer()
    }

    override fun DrawScope.drawWords(page: PeekRankingPage.Words) {
        background()
        drawShape(PeekRankingShape.CLOVER, colors.primaryContainer, PEEK_RANKING_WIDTH + 130f - 460, -150f, 460f, 14f)
        drawShape(PeekRankingShape.BURST, colors.tertiaryContainer, -190f, PEEK_RANKING_HEIGHT - 130f - 360, 360f, -10f)
        header()
        val title = measure(wordsHeading(page), 52f, 850, colors.primary, CONTENT_WIDTH, -0.03f)
        drawText(title, MARGIN, HEADER_HEIGHT + 34)
        drawWordsIn(
            area = Rect(MARGIN, HEADER_HEIGHT + 90, PEEK_RANKING_WIDTH - MARGIN, FOOTER_TOP - 12),
            page = page,
            padding = 36f,
            titleSpace = 0f,
            textSize = 30f,
            textColor = colors.onSurface,
            monospace = false,
            cardGap = 18f,
            panel = { box ->
                drawPanel(box, 36f, colors.surface)
                clipPath(roundRect(box, 36f)) { drawRect(colors.accent, box.topLeft, Size(10f, box.height)) }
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
        val padding = if (current) 28f else 20f
        val width = box.width - 2 * padding
        val center = box.center.x
        val label = measure(card.label, 20f, 750, if (current) colors.accent else colors.onSurfaceVariant, width - 32)
        val textColor = if (current) colors.onPrimaryContainer else colors.onSurface
        val name = measure(card.name, if (current) 30f else 24f, 800, textColor, width, lines = 2)
        val artistColor = if (current) colors.onPrimaryContainer else colors.onSurfaceVariant
        val artist = card.artist?.let { measure(it, if (current) 22f else 19f, 550, artistColor, width) }
        val badge = if (current) 96f else 76f
        val average =
            measure(card.average.toOneDecimal(), if (current) 31f else 25f, 900, if (current) colors.accent else colors.onTertiaryContainer)
        val above =
            StackPart(36f) { top ->
                val pill = label.size.width + 36f
                drawPill(if (current) colors.canvas else colors.surfaceHigh, center - pill / 2, top, pill, 36f)
                drawText(label, center - label.size.width / 2f, top + 18)
            }
        val below =
            listOfNotNull(
                StackPart(name.size.height.toFloat(), 14f) { drawText(name, center - name.size.width / 2f, it + name.size.height / 2f) },
                artist?.let { text ->
                    StackPart(text.size.height.toFloat(), 4f) { drawText(text, center - text.size.width / 2f, it + text.size.height / 2f) }
                },
                StackPart(badge, 14f) { top ->
                    val shape =
                        when (card.relation) {
                            PeekRankingRelation.BETTER -> PeekRankingShape.FLOWER
                            PeekRankingRelation.CURRENT -> PeekRankingShape.BURST
                            PeekRankingRelation.WORSE -> PeekRankingShape.CLOVER
                        }
                    drawShape(
                        shape,
                        if (current) colors.canvas else colors.tertiaryContainer,
                        center - badge / 2,
                        top,
                        badge,
                        if (current) 10f else 0f,
                    )
                    drawText(average, center - average.size.width / 2f, top + badge / 2)
                },
            )
        val image = minOf(width, box.height - 2 * padding - above.height - below.height() - 14)
        val picture =
            StackPart(image, 14f) { top ->
                val note = colors.onPrimaryContainer.copy(alpha = 0.6f)
                val place = Rect(Offset(center - image / 2, top), Size(image, image))
                drawArtwork(card.image, place, if (current) 30f else 22f, colors.secondaryContainer, note)
            }
        val parts = listOf(above, picture) + below
        val height = parts.height() + 2 * padding
        val panel = Rect(Offset(box.left, box.center.y - height / 2), Size(box.width, height))
        drawPanel(panel, if (current) 40f else 30f, if (current) colors.primaryContainer else colors.surface)
        drawStack(parts, panel.top + padding)
    }

    private fun DrawScope.background(
        imageAlpha: Float = 0.4f,
        surfaceAlpha: Float = 0.67f,
    ) {
        drawRect(colors.canvas)
        content.backdrop?.let {
            drawBackdrop(it, if (isBlurred) 0.48f else 0.5f, imageAlpha)
            drawRect(colors.surface.copy(alpha = surfaceAlpha))
        }
    }

    private fun DrawScope.header() {
        val center = 62f
        val brand = measure(texts.brand, 26f, 800, colors.onSurface, spacing = -0.02f)
        drawPill(colors.surfaceHigh, MARGIN, center - 34, 98f + brand.size.width, 68f)
        drawShape(PeekRankingShape.COOKIE, colors.accent, MARGIN + 12, center - 24, 48f, -12f)
        drawIcon(NoteIcon, colors.onAccent, MARGIN + 36, center, 28f)
        drawText(brand, MARGIN + 74, center)

        val name = measure(ranking.album ?: ranking.artist, 24f, 700, colors.onTertiaryContainer, CONTENT_WIDTH * 0.48f - 48)
        val width = name.size.width + 48f
        drawPill(colors.tertiaryContainer, PEEK_RANKING_WIDTH - MARGIN - width, center - 25, width, 50f)
        drawText(name, PEEK_RANKING_WIDTH - MARGIN - width + 24, center)
    }

    private fun DrawScope.cover() {
        val imageSize = 860f
        val frame = imageSize + 48
        val name = content.username?.let { measure("@$it", 24f, 750, colors.onAccent2, CONTENT_WIDTH - 56, 0.04f) }
        val left = (PEEK_RANKING_WIDTH - frame) / 2
        val top = (HEADER_HEIGHT + FOOTER_TOP - frame - if (name != null) 92f else 0f) / 2
        drawRoundRect(colors.accent, Offset(left, top), Size(frame, frame), CornerRadius(72f))
        val image = Rect(Offset(left + 24, top + 24), Size(imageSize, imageSize))
        drawArtwork(content.artwork, image, 52f, colors.primaryContainer, colors.onPrimaryContainer.copy(alpha = 0.6f))
        drawShape(PeekRankingShape.FLOWER, colors.accent2, left - 46, top - 46, 150f, -16f)
        if (name != null) {
            val width = name.size.width + 56f
            drawPill(colors.accent2, (PEEK_RANKING_WIDTH - width) / 2, top + frame + 32, width, 60f)
            drawText(name, (PEEK_RANKING_WIDTH - width) / 2 + 28, top + frame + 62)
        }
    }

    private fun DrawScope.songs(page: PeekRankingPage.Songs) {
        val titleCenter = HEADER_HEIGHT + 34
        drawText(measure(texts.heading, 52f, 850, colors.primary, CONTENT_WIDTH - 200, -0.03f), MARGIN, titleCenter)
        if (page.count > 1) {
            val number = measure("${page.number} / ${page.count}", 20f, 750, colors.onAccent2)
            val width = number.size.width + 44f
            drawPill(colors.accent2, PEEK_RANKING_WIDTH - MARGIN - width, titleCenter - 23, width, 46f)
            drawText(number, PEEK_RANKING_WIDTH - MARGIN - width + 22, titleCenter)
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
        drawShape(look.shape, look.badge, MARGIN + 18, center - badge / 2, badge, look.rotation)
        val number = measure(song.number.toString(), titleSize - 5, 850, look.onBadge)
        drawText(number, MARGIN + 18 + (badge - number.size.width) / 2, center)

        val rating = measure(song.rating.toOneDecimal(), ratingSize, 850, colors.canvas)
        val star = ratingSize
        val pillWidth = 36 + star + 5 + rating.size.width
        val pillHeight = ratingSize + 10
        val pillLeft = PEEK_RANKING_WIDTH - MARGIN - 18 - pillWidth
        drawPill(PeekRankingColors.rating(song.rating), pillLeft, center - pillHeight / 2, pillWidth, pillHeight)
        drawIcon(StarIcon, colors.canvas, pillLeft + 18 + star / 2, center, star)
        drawText(rating, pillLeft + 18 + star + 5, center)

        val titleLeft = MARGIN + 34 + badge
        drawSongTitle(song, titleSize, if (song.place != null) 750 else 650, look.onRow, titleLeft, pillLeft - 16, center)
    }

    private fun DrawScope.legend() {
        val center = FOOTER_TOP - 29
        drawLegend(
            centerY = center,
            maxWidth = CONTENT_WIDTH - 52,
            textSize = 20f,
            weight = 650,
            color = colors.onSurfaceVariant,
            swatchSize = 14f,
            swatchGap = 7f,
            gap = 16f,
            background = { left, width -> drawPill(colors.surface, left - 26, center - 23, width + 52, 46f) },
            swatch = { rating, position -> drawCircle(PeekRankingColors.rating(rating), 7f, position) },
        )
    }

    private fun DrawScope.footer() {
        val top = FOOTER_TOP + 12
        val center = top + 70
        drawRoundRect(colors.surface, Offset(MARGIN, top), Size(CONTENT_WIDTH, 140f), CornerRadius(34f))

        val badgeLeft = PEEK_RANKING_WIDTH - MARGIN - 26 - 108
        drawShape(PeekRankingShape.BURST, colors.accent, badgeLeft, center - 54, 108f, 12f)
        val average = measure(ranking.average.toOneDecimal(), 32f, 900, colors.onAccent)
        val scale = measure("/ 10", 14f, 700, colors.onAccent.copy(alpha = 0.78f))
        drawText(average, badgeLeft + (108 - average.size.width) / 2, center - 8)
        drawText(scale, badgeLeft + (108 - scale.size.width) / 2, center + 17)

        val count = measure(texts.songCount, 22f, 700, colors.onSecondaryContainer)
        val countWidth = count.size.width + 44f
        val countLeft = badgeLeft - 18 - countWidth
        drawPill(colors.secondaryContainer, countLeft, center - 28, countWidth, 56f)
        drawText(count, countLeft + 22, center)

        val nameWidth = countLeft - 24 - MARGIN - 26
        val artist = measure(ranking.artist, 40f, 850, colors.onSurface, nameWidth, -0.025f)
        val album = ranking.album?.let { measure(it, 24f, 600, colors.onSurfaceVariant, nameWidth) }
        drawText(artist, MARGIN + 26, if (album == null) center else center - 20)
        if (album != null) drawText(album, MARGIN + 26, center + 25)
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
}

private class RowLook(
    val row: Color,
    val onRow: Color,
    val badge: Color,
    val onBadge: Color,
    val shape: PeekRankingShape,
    val rotation: Float,
)

/** A number in a shape with a word that says what it counts. */
private class StatCard(
    val value: String,
    val label: String,
    val fill: Color,
    val badge: Color,
    val onBadge: Color,
    val shape: PeekRankingShape,
    val size: Float,
    val rotation: Float,
)
