package com.metrolist.shared.ui.ranking

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import com.metrolist.shared.ui.menu.formatPeekRating
import kotlin.math.roundToInt

private const val MARGIN = 32f
private const val CONTENT_WIDTH = PEEK_RANKING_WIDTH - 2 * MARGIN
private const val HEADER_CENTER = 48f
private const val SONGS_TOP = 125f
private const val RATING_WIDTH = 110f
private const val SITE = "music-companion.org"

/** Glass Dark and Neon Arcade: the same layout over a gradient from the cover, calm or glowing. */
internal class PeekRankingGlow(
    private val neon: Boolean,
    content: PeekRankingContent,
    measurer: TextMeasurer,
    textStyle: TextStyle,
) : PeekRankingRenderer(content, measurer, textStyle) {
    private val ranking = content.ranking
    private val texts = content.texts
    private val edges = content.edges?.vivid()
    private val accent = if (neon) content.neonAccent else Color(0xFFD0BCFF)
    private val average = "Ø ${ranking.average.toOneDecimal()}"
    private val averageColor = ratingColor(ranking.average.roundToInt().toDouble())
    private val footerTop = PEEK_RANKING_HEIGHT - if (neon) 111f else 107f

    override fun DrawScope.drawCover() {
        background()
        header()
        val footerHeight = if (neon) 360f else 340f
        val area = Rect(0f, 90f, PEEK_RANKING_WIDTH.toFloat(), PEEK_RANKING_HEIGHT - footerHeight)
        val imageSize = if (neon) 910f else 980f
        val badgeHeight =
            when {
                neon -> 45f
                content.username != null -> 142f
                else -> 91f
            }
        val gap = if (neon) 20f else 24f
        val top = area.center.y - (badgeHeight + gap + imageSize) / 2
        if (neon) neonBadge(top, badgeHeight) else glassBadge(top, badgeHeight)
        artwork(Rect(Offset((PEEK_RANKING_WIDTH - imageSize) / 2, top + badgeHeight + gap), Size(imageSize, imageSize)))
        if (neon) neonTitle() else glassTitle()
    }

    override fun DrawScope.drawArtists(texts: PeekRankingArtistTexts) {
        background()
        header()
        val footerHeight = artistsFooter(texts)
        val count = ranking.artists.size
        val columns = if (count == 2 || count == 4) 2 else 3
        val gap = if (neon) 20f else 16f
        val size = tileSize(columns, gap, PEEK_RANKING_WIDTH - 60f, if (count == 2) 550f else 500f)
        val rows = (count + columns - 1) / columns

        val kind = this@PeekRankingGlow.texts.kind.uppercase()
        val title =
            if (neon) {
                measure(kind, 28f, 900, accent, CONTENT_WIDTH, 0.16f, true, accent.copy(alpha = 0.53f), 6f)
            } else {
                measure(kind, 56f, 800, Color.White, CONTENT_WIDTH - 64, 0.07f)
            }
        val nameSize = if (neon) 20f else 28f
        val nameColor = Color.White.copy(alpha = if (neon) 0.7f else 0.9f)
        val name =
            content.username?.let { measure("@$it", nameSize, if (neon) 700 else 500, nameColor, CONTENT_WIDTH - 64, monospace = neon) }
        val padding = if (neon) 16f else 24f
        val boxHeight = 2 * padding + title.size.height + if (name == null) 0f else 8f + name.size.height
        val boxGap = if (neon) 24f else 16f
        val top = (90 + PEEK_RANKING_HEIGHT - footerHeight - boxHeight - boxGap - rows * (size + gap) + gap) / 2
        val boxWidth = maxOf(title.size.width, name?.size?.width ?: 0) + 64f
        val box = Rect(Offset((PEEK_RANKING_WIDTH - boxWidth) / 2, top), Size(boxWidth, boxHeight))
        if (neon) {
            drawGlow(box, 4f, 8f, accent.copy(alpha = 0.2f), roundRect(box, 4f))
            drawPanel(box, 4f, NeonPanel, accent.copy(alpha = 0.53f), 2f)
        } else {
            drawPanel(box, 28f, GlassCard, GlassBorder)
        }
        drawCentered(title, box.top + padding + title.size.height / 2f)
        if (name != null) drawCentered(name, box.bottom - padding - name.size.height / 2f)

        val places = tiles(count, columns, size, gap, box.bottom + boxGap)
        // All shadows first, so that none lies on the picture next to it
        places.forEach { tile ->
            if (neon) {
                drawGlow(tile, 4f, 8f, accent.copy(alpha = 0.27f), roundRect(tile, 4f))
            } else {
                drawGlow(tile.translate(0f, 8f), 16f, 16f, Color.Black.copy(alpha = 0.4f), roundRect(tile, 16f))
            }
        }
        places.forEachIndexed {
            index,
            tile,
            ->
            artistTile(ranking.artists[index].name, texts.songCounts[index], content.artworks[index], tile)
        }
    }

    private fun DrawScope.artistTile(
        name: String,
        songs: String,
        picture: ImageBitmap?,
        tile: Rect,
    ) {
        val radius = if (neon) 4f else 16f
        drawArtwork(picture, tile, radius, if (neon) Color(0xFF080810) else Color(0xFF2A2A4E), accent.copy(alpha = 0.6f))
        val shade = Color.Black
        val captionTop = tile.bottom - 120
        clipPath(roundRect(tile, radius)) {
            drawRect(
                Brush.verticalGradient(
                    0f to shade.copy(alpha = 0f),
                    0.45f to shade.copy(alpha = if (neon) 0.6f else 0.5f),
                    1f to shade.copy(alpha = if (neon) 0.95f else 0.85f),
                    startY = captionTop,
                    endY = tile.bottom,
                ),
                Offset(tile.left, captionTop),
                Size(tile.width, 120f),
            )
        }
        drawPanel(tile, radius, Color.Transparent, if (neon) accent.copy(alpha = 0.53f) else Color.White.copy(alpha = 0.2f), 2f)
        val title = measure(name, 26f, 700, Color.White, tile.width - 32)
        val count =
            measure(songs, 19f, 500, if (neon) accent else Color.White.copy(alpha = 0.75f), tile.width - 32, monospace = neon)
        drawText(title, tile.center.x - title.size.width / 2f, tile.bottom - 58)
        drawText(count, tile.center.x - count.size.width / 2f, tile.bottom - 26)
    }

    /** The names and numbers below the artists. Returns how much of the image they take. */
    private fun DrawScope.artistsFooter(texts: PeekRankingArtistTexts): Float {
        val shrink = (ranking.artist.length - 40).coerceAtLeast(0) / 20 * 2f
        val nameWidth = CONTENT_WIDTH - if (neon) 8f else 74f
        val names =
            if (neon) {
                val glow = Color.White.copy(alpha = 0.2f)
                measure(ranking.artist, maxOf(24f, 40 - shrink), 900, Color.White, nameWidth, -0.02f, false, glow, 16f, lines = 2)
            } else {
                measure(ranking.artist, maxOf(24f, 36 - shrink), 800, Color.White, nameWidth, lines = 2)
            }
        val bottom = PEEK_RANKING_HEIGHT - 24f
        val center = bottom - if (neon) 21f else 53f
        val namesBottom = center - 24 - if (neon) 14f else 18f
        val top = namesBottom - names.size.height - if (neon) 24f else 28f
        if (neon) {
            line(36f, top, PEEK_RANKING_WIDTH - 72f, 1f, 0.4f)
        } else {
            drawPanel(Rect(MARGIN, top, PEEK_RANKING_WIDTH - MARGIN, bottom), 28f, GlassCard, GlassBorder)
        }
        drawCentered(names, namesBottom - names.size.height / 2f)

        val color = Color.White.copy(alpha = if (neon) 0.5f else 0.8f)
        val counts =
            listOf(texts.artistCount, this@PeekRankingGlow.texts.songCount).map { measure(it, 20f, 500, color, monospace = neon) }
        val rating =
            if (neon) {
                measure(average, 22f, 800, accent, monospace = true, glow = accent.copy(alpha = 0.53f), glowSize = 5f)
            } else {
                measure(average, 20f, 800, accent)
            }
        val ratingWidth = rating.size.width + 34f
        var left = (PEEK_RANKING_WIDTH - counts.sumOf { it.size.width } - 2 * 22f - ratingWidth) / 2
        counts.forEach {
            drawText(it, left, center)
            left += it.size.width + 22
        }
        val box = Rect(Offset(left, center - 22), Size(ratingWidth, 44f))
        if (neon) {
            drawGlow(box, 4f, 6f, accent.copy(alpha = 0.13f), roundRect(box, 4f))
            drawPanel(box, 4f, Color.Transparent, accent.copy(alpha = 0.4f))
        } else {
            drawPanel(box, 22f, accent.copy(alpha = 0.13f), accent.copy(alpha = 0.33f), 1.5f)
        }
        drawText(rating, box.left + 17, center)
        return PEEK_RANKING_HEIGHT - top
    }

    override fun DrawScope.drawSongs(page: PeekRankingPage.Songs) {
        background()
        header()
        if (page.count > 1) {
            val number = measure("${page.number}/${page.count}", 16f, 500, Color.White.copy(alpha = 0.6f))
            drawText(number, PEEK_RANKING_WIDTH - MARGIN - number.size.width, 109f)
        }
        val rows = songsPerPage(page.songs.size)
        val gap = 4f
        val height = ((PEEK_RANKING_HEIGHT - 363 - gap * (rows - 1)) / rows).toInt().toFloat()
        val bottom = footerTop - 81
        val listHeight = page.songs.size * (height + gap) - gap
        var top = if (page.songs.size < rows) SONGS_TOP + (bottom - SONGS_TOP - listHeight) / 2 else SONGS_TOP
        page.songs.forEach { song ->
            songRow(song, top, height, rowSize(rows, 26f, 23f, 20f), rowSize(rows, 24f, 20f, 16f))
            top += height + gap
        }
        legend()
        if (neon) neonFooter() else glassFooter()
    }

    override fun DrawScope.drawWords(page: PeekRankingPage.Words) {
        background()
        header()
        val title = measure(texts.words.thoughts, 30f, 700, TitleColor, CONTENT_WIDTH - 72, monospace = neon)
        drawWordsIn(
            area = Rect(MARGIN, 104f, PEEK_RANKING_WIDTH - MARGIN, footerTop - 8),
            page = page,
            padding = 36f,
            titleSpace = title.size.height + 24f,
            textSize = 30f,
            textColor = Color.White.copy(alpha = if (neon) 0.75f else 0.8f),
            monospace = neon,
            cardGap = 24f,
            panel = { box ->
                wordsPanel(box, 24f, 0.27f, 0.13f)
                drawText(title, box.left + 36, box.top + 36 + title.size.height / 2f)
            },
            card = { card, box -> card(card, box) },
        )
        if (neon) neonFooter() else glassFooter()
    }

    private fun DrawScope.wordsPanel(
        box: Rect,
        radius: Float,
        borderAlpha: Float,
        glowAlpha: Float,
    ) {
        if (neon) {
            drawGlow(box, 4f, 9f, accent.copy(alpha = glowAlpha), roundRect(box, 4f))
            drawPanel(box, 4f, NeonPanel, accent.copy(alpha = borderAlpha))
        } else {
            drawPanel(box, radius, GlassCard, GlassBorder)
        }
    }

    private fun DrawScope.card(
        card: PeekRankingCard,
        box: Rect,
    ) {
        val current = card.isCurrent
        val center = box.center.x
        val textSize = if (current) 28f else 24f
        val width = box.width - 28

        fun line(
            text: TextLayoutResult,
            gap: Float,
            icon: Path? = null,
            color: Color = TitleColor,
        ) = StackPart(text.size.height.toFloat(), gap) { top ->
            val space = if (icon == null) 0f else textSize + 4
            val left = center - (text.size.width + space) / 2
            if (icon != null) drawIcon(icon, color, left + textSize / 2, top + text.size.height / 2f, textSize)
            drawText(text, left + space, top + text.size.height / 2f)
        }
        val name = measure(card.name, textSize, 700, TitleColor, width, monospace = neon)
        val artist = card.artist?.let { measure(it, textSize - 3, 400, Color.White.copy(alpha = 0.6f), width, monospace = neon) }
        val average = measure(card.average.toOneDecimal(), textSize, 700, TitleColor, monospace = neon)
        val label =
            when (card.relation) {
                PeekRankingRelation.BETTER -> UpIcon to Color(0xFF81C784)
                PeekRankingRelation.CURRENT -> null
                PeekRankingRelation.WORSE -> DownIcon to Color(0xFFFFB74D)
            }?.let { (icon, color) ->
                line(measure(card.label, textSize, 600, TitleColor, width - textSize - 4, monospace = neon), 0f, icon, color)
            }
        val lines =
            listOfNotNull(
                label,
                line(name, if (label == null) 0f else 4f),
                artist?.let { line(it, 2f) },
                line(average, 4f, StarIcon, Color(0xFFD0BCFF)),
            )
        val panelHeight = lines.height() + 24
        val image = minOf(box.width, box.height - panelHeight - 12)
        val top = box.center.y - (image + 12 + panelHeight) / 2
        val place = Rect(Offset(center - image / 2, top), Size(image, image))
        drawGlow(place.translate(0f, 5f), 12f, 8f, Color.Black.copy(alpha = 0.4f), roundRect(place, 12f))
        drawArtwork(card.image, place, 12f, if (neon) Color(0xFF14121F) else Color(0xFF2A2A4E), accent.copy(alpha = 0.6f))
        drawPanel(place, 12f, Color.Transparent, Color.White.copy(alpha = if (current) 0.5f else 0.3f), if (current) 3f else 2f)
        val panel = Rect(box.left, place.bottom + 12, box.right, place.bottom + 12 + panelHeight)
        if (current) wordsPanel(panel, 14f, 0.53f, 0.27f) else wordsPanel(panel, 14f, 0.27f, 0.13f)
        drawStack(lines, panel.top + 12)
    }

    private fun ratingColor(rating: Double): Color =
        if (neon) {
            when {
                rating >= 9 -> Color(0xFFFF2D78)
                rating >= 7 -> Color(0xFF00E5FF)
                rating >= 5 -> Color(0xFF69FF47)
                rating >= 3 -> Color(0xFFFFD600)
                else -> Color(0xFFFF6B35)
            }
        } else {
            when {
                rating >= 9 -> Color(0xFFD0BCFF)
                rating >= 7 -> Color(0xFF81C784)
                rating >= 5 -> Color(0xFF90CAF9)
                rating >= 3 -> Color(0xFFFFB74D)
                else -> Color(0xFFEF9A9A)
            }
        }

    private fun DrawScope.background() {
        val backdrop = content.backdrop
        if (ranking.isShared) {
            // No single cover to take the colors from
            drawRect(content.solid ?: SharedPalette.first())
            if (neon) {
                val dark = Color.Black
                drawEllipseGradient(0.7072f, 0.7072f, 0.5f, 0.5f, 0.3f to dark.copy(alpha = 0f), 1f to dark.copy(alpha = 0.85f))
            }
        } else if (content.solid != null) {
            drawRect(content.solid ?: return)
            return
        } else if (backdrop != null) {
            drawBackdrop(backdrop, if (isBlurred) 0.48f else 0.58f)
            val dim = if (neon) 0.5f else 0.26f
            if (neon || !isBlurred) drawRect(Color.Black.copy(alpha = dim))
            val edge = Color.Black.copy(alpha = if (neon) 0.65f else 0.55f)
            drawEllipseGradient(0.7072f, 0.7072f, 0.5f, 0.5f, (if (neon) 0.25f else 0.3f) to edge.copy(alpha = 0f), 1f to edge)
        } else if (edges == null) {
            val stops = if (neon) listOf(0xFF080810, 0xFF0D0B18, 0xFF080810) else listOf(0xFF1C1B1F, 0xFF211F26, 0xFF161418)
            drawRect(imageGradient(if (neon) 160 else 135, 0f to Color(stops[0]), 0.5f to Color(stops[1]), 1f to Color(stops[2])))
        } else {
            val (top, bottom) = edges.top to edges.bottom
            val upper = lerpRgb(top, bottom, 0.18f)
            drawRect(
                imageGradient(
                    155,
                    0f to top,
                    0.22f to upper,
                    0.5f to lerpRgb(top, bottom, 0.48f),
                    0.78f to lerpRgb(top, bottom, 0.78f),
                    1f to bottom,
                ),
            )
            drawEllipseGradient(0.8f, 0.6f, 0.5f, 0.35f, 0f to upper.copy(alpha = 0.45f), 0.7f to upper.copy(alpha = 0f))
            drawEllipseGradient(1.3f, 0.9f, 1f, 1f, 0f to bottom, 0.52f to bottom.copy(alpha = 0f))
            drawEllipseGradient(1.3f, 0.9f, 0f, 0f, 0f to top.copy(alpha = 0.95f), 0.52f to top.copy(alpha = 0f))
        }
        if (neon) {
            // Faint lines as on an old screen
            for (y in 0 until PEEK_RANKING_HEIGHT step 4) {
                drawRect(Color.White.copy(alpha = 0.018f), Offset(0f, y.toFloat()), Size(PEEK_RANKING_WIDTH.toFloat(), 1f))
            }
            line(0f, 0f, PEEK_RANKING_WIDTH.toFloat(), 2f, 0.53f)
        }
    }

    /** A line that fades out at both ends, from the accent to the color of a good rating. */
    private fun DrawScope.line(
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        alpha: Float,
    ) {
        val good = ratingColor(7.0)
        drawRect(
            Brush.horizontalGradient(
                0f to accent.copy(alpha = 0f),
                0.33f to accent.copy(alpha = 0.53f),
                0.67f to good.copy(alpha = alpha),
                1f to good.copy(alpha = 0f),
                startX = left,
                endX = left + width,
            ),
            Offset(left, top),
            Size(width, height),
        )
    }

    private fun DrawScope.header() {
        if (neon) {
            val box = Rect(MARGIN, 20f, PEEK_RANKING_WIDTH - MARGIN, 77f)
            drawGlow(box, 8f, 9f, accent.copy(alpha = 0.12f), roundRect(box, 8f))
            drawPanel(box, 8f, Color(0xF2080810), accent.copy(alpha = 0.15f))
            clipPath(roundRect(box, 8f)) { drawRect(accent, box.topLeft, Size(box.width, 2f)) }
            drawIcon(SoundIcon, accent, box.left + 36, HEADER_CENTER, 26f)
            val site =
                measure(
                    SITE.uppercase(),
                    18f,
                    900,
                    accent,
                    spacing = 0.2f,
                    monospace = true,
                    glow = accent.copy(alpha = 0.53f),
                    glowSize = 6f,
                )
            drawText(site, box.left + 59, HEADER_CENTER)
            val name = measure(ranking.album ?: ranking.artist, 20f, 500, Color.White.copy(alpha = 0.65f), 400f)
            val nameLeft = box.right - 23 - name.size.width
            drawText(name, nameLeft, HEADER_CENTER)
            val lineLeft = box.left + 75 + site.size.width
            if (nameLeft - 16 > lineLeft) {
                drawRect(
                    Brush.horizontalGradient(listOf(accent.copy(alpha = 0.27f), accent.copy(alpha = 0f)), lineLeft, nameLeft - 16),
                    Offset(lineLeft, HEADER_CENTER),
                    Size(nameLeft - 16 - lineLeft, 1f),
                )
            }
        } else {
            val box = Rect(MARGIN, 20f, PEEK_RANKING_WIDTH - MARGIN, 76f)
            drawPanel(box, 28f, GlassPanel, GlassBorder)
            listOf(0xB3FF605C, 0xB3FFBD44, 0xB328C841).forEachIndexed { index, color ->
                drawCircle(Color(color), 4.5f, Offset(box.left + 27.5f + index * 15, HEADER_CENTER))
            }
            drawRect(Color.White.copy(alpha = 0.12f), Offset(box.left + 76, HEADER_CENTER - 9), Size(1f, 18f))
            drawIcon(LockIcon, Color.White.copy(alpha = 0.55f), box.left + 96, HEADER_CENTER, 17f)
            val site = measure("$SITE/", 19f, 500, Color.White.copy(alpha = 0.38f), spacing = 0.01f, monospace = true)
            drawText(site, box.left + 115, HEADER_CENTER)
            val path = (ranking.album?.let { "album/$it" } ?: "artist/${ranking.artist}").lowercase().replace(Regex("\\s+"), "-")
            val pathLeft = box.left + 115 + site.size.width
            drawText(
                measure(path, 19f, 500, Color.White.copy(alpha = 0.9f), box.right - 23 - pathLeft, 0.01f, monospace = true),
                pathLeft,
                HEADER_CENTER,
            )
        }
    }

    private fun DrawScope.glassBadge(
        top: Float,
        height: Float,
    ) {
        val kind = measure(texts.kind.uppercase(), 18f, 700, accent, spacing = 0.12f)
        val name = content.username?.let { measure(it, 18f, 500, Color.White.copy(alpha = 0.8f), 700f) }
        val kindWidth = kind.size.width + 38f
        val nameWidth = (name?.size?.width ?: 0) + 54f
        val width = maxOf(kindWidth, if (name == null) 0f else nameWidth) + 82
        val middle = PEEK_RANKING_WIDTH / 2f
        drawPanel(Rect(middle - width / 2, top, middle + width / 2, top + height), 28f, Color(0xC71C1A20), GlassBorder)
        val kindBox = Rect(Offset(middle - kindWidth / 2, top + 25), Size(kindWidth, 41f))
        drawPanel(kindBox, 21f, accent.copy(alpha = 0.125f), accent.copy(alpha = 0.27f))
        drawText(kind, kindBox.left + 19, kindBox.center.y)
        if (name != null) {
            val nameBox = Rect(Offset(middle - nameWidth / 2, top + 78), Size(nameWidth, 39f))
            drawPanel(nameBox, 20f, Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.12f))
            drawIcon(PersonIcon, Color.White.copy(alpha = 0.55f), nameBox.left + 23, nameBox.center.y, 16f)
            drawText(name, nameBox.left + 39, nameBox.center.y)
        }
    }

    private fun DrawScope.neonBadge(
        top: Float,
        height: Float,
    ) {
        val kind = measure(texts.kind.uppercase(), 18f, 900, accent, spacing = 0.18f, monospace = true, glow = accent, glowSize = 6f)
        val name = content.username?.let { measure(it, 17f, 500, Color.White.copy(alpha = 0.65f), 700f, 0.04f, monospace = true) }
        val width = 74f + kind.size.width + if (name == null) 0f else 48f + name.size.width
        val box = Rect(Offset((PEEK_RANKING_WIDTH - width) / 2, top), Size(width, height))
        drawGlow(box, 4f, 8f, accent.copy(alpha = 0.13f), roundRect(box, 4f))
        drawPanel(box, 4f, NeonPanel, accent.copy(alpha = 0.53f))
        drawIcon(SoundIcon, accent, box.left + 32, box.center.y, 22f)
        drawText(kind, box.left + 53, box.center.y)
        if (name != null) {
            val left = box.left + 63 + kind.size.width
            drawRect(accent.copy(alpha = 0.27f), Offset(left, box.center.y - 9), Size(1f, 18f))
            drawIcon(PersonIcon, Color.White.copy(alpha = 0.45f), left + 19.5f, box.center.y, 17f)
            drawText(name, left + 38, box.center.y)
        }
    }

    private fun DrawScope.artwork(rect: Rect) {
        val radius = if (neon) 8f else 20f
        val shape = roundRect(rect, radius)
        if (neon) {
            drawGlow(rect.inflate(8f), 10f, 24f, accent.copy(alpha = 0.09f))
            drawGlow(rect.inflate(2f), 10f, 10f, accent.copy(alpha = 0.2f), shape)
            drawGlow(rect.translate(0f, 12f), radius, 24f, Color.Black.copy(alpha = 0.7f), shape)
            drawPanel(rect.inflate(2f), 10f, Color.Transparent, accent.copy(alpha = 0.27f))
        } else {
            drawGlow(rect.inflate(10f), 24f, 20f, accent.copy(alpha = 0.1f))
            drawGlow(rect.translate(0f, 12f), radius, 24f, Color.Black.copy(alpha = 0.55f), shape)
        }
        drawArtwork(content.artwork, rect, radius, Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.5f))
    }

    private fun DrawScope.glassTitle() {
        val name = measure(ranking.artist, 52f, 800, Color.White, CONTENT_WIDTH - 74, -0.02f)
        val album = ranking.album?.let { measure(it, 34f, 500, Color.White.copy(alpha = 0.8f), CONTENT_WIDTH - 74, -0.01f) }
        val height = if (album == null) 177f else 230f
        val box = Rect(MARGIN, PEEK_RANKING_HEIGHT - 20 - height, PEEK_RANKING_WIDTH - MARGIN, PEEK_RANKING_HEIGHT - 20f)
        drawPanel(box, 28f, GlassCard, GlassBorder)
        drawCentered(name, box.top + 56)
        if (album != null) drawCentered(album, box.top + 116)
        val count = measure(texts.songCount, 20f, 500, Color.White.copy(alpha = 0.55f))
        val rating = measure(average, 22f, 800, averageColor, spacing = -0.01f)
        val ratingWidth = rating.size.width + 39f
        val center = box.bottom - 53
        val left = (PEEK_RANKING_WIDTH - count.size.width - 12 - ratingWidth) / 2
        drawText(count, left, center)
        val pill = Rect(Offset(left + count.size.width + 12, center - 24), Size(ratingWidth, 48f))
        drawPanel(pill, 24f, averageColor.copy(alpha = 0.13f), averageColor.copy(alpha = 0.33f), 1.5f)
        drawText(rating, pill.left + 19.5f, center)
    }

    private fun DrawScope.neonTitle() {
        val name =
            measure(ranking.artist, 58f, 900, Color.White, CONTENT_WIDTH, -0.03f, glow = Color.White.copy(alpha = 0.15f), glowSize = 34f)
        val album =
            ranking.album?.let {
                measure(it, 30f, 600, accent.copy(alpha = 0.8f), CONTENT_WIDTH, 0.01f, glow = accent.copy(alpha = 0.4f), glowSize = 14f)
            }
        val ratingCenter = PEEK_RANKING_HEIGHT - 41f
        val nameCenter = ratingCenter - 21 - 8 - 29 - if (album == null) 0f else 52f
        line(36f, nameCenter - 50, PEEK_RANKING_WIDTH - 72f, 1f, 0.4f)
        drawCentered(name, nameCenter)
        if (album != null) drawCentered(album, ratingCenter - 55)
        val count = measure(texts.songCount, 18f, 500, Color.White.copy(alpha = 0.35f), monospace = true)
        val rating = neonAverage(20f)
        val ratingWidth = rating.size.width + 30f
        val left = (PEEK_RANKING_WIDTH - count.size.width - 20 - ratingWidth) / 2
        drawText(count, left, ratingCenter)
        neonRating(rating, Rect(Offset(left + count.size.width + 20, ratingCenter - 21), Size(ratingWidth, 42f)), 0.47f)
    }

    private fun neonAverage(size: Float) =
        measure(average, size, 700, averageColor, spacing = 0.02f, monospace = true, glow = averageColor, glowSize = 6f)

    private fun DrawScope.neonRating(
        rating: TextLayoutResult,
        box: Rect,
        borderAlpha: Float,
    ) {
        drawGlow(box, 4f, 5f, averageColor.copy(alpha = 0.2f), roundRect(box, 4f))
        drawPanel(box, 4f, Color.Transparent, averageColor.copy(alpha = borderAlpha))
        drawText(rating, box.center.x - rating.size.width / 2, box.center.y)
    }

    private fun DrawScope.songRow(
        song: PeekRankingSong,
        top: Float,
        height: Float,
        titleSize: Float,
        ratingSize: Float,
    ) {
        val box = Rect(Offset(MARGIN, top), Size(CONTENT_WIDTH, height))
        val center = box.center.y
        val dark = Color.Black.copy(alpha = if (content.backdrop == null) 0.45f else 0.74f)
        val stops = cssStops(0.85f to dark, 1f to ratingColor(song.rating))
        drawRoundRect(
            Brush.horizontalGradient(0f to dark, *stops, startX = box.left, endX = box.right),
            box.topLeft,
            box.size,
            CornerRadius(20f),
        )
        drawPanel(box, 20f, Color.Transparent, Color.White.copy(alpha = 0.15f))

        var left = box.left + 15
        // An album is in its own order, so only an artist's songs have a place
        if (!ranking.isAlbum) {
            val number = measure(song.number.toString(), titleSize - 2, 700, Color.White.copy(alpha = 0.5f))
            val width = maxOf(30f, number.size.width.toFloat())
            drawText(number, left + width - number.size.width, center)
            left += width + 20
        }
        song.imageUrl?.let(content.songCovers::get)?.let { cover ->
            val size = height - 16
            drawArtwork(cover, Rect(Offset(left, top + 8), Size(size, size)), 6f, dark, Color.White)
            left += size + 16
        }
        val right = box.right - RATING_WIDTH
        val glow = accent.copy(alpha = 0.6f).takeIf { neon }
        val title =
            measure(song.title, titleSize, 600, if (neon) Color(0xFFF0EFFF) else Color.White, right - left, glow = glow, glowSize = 9f)
        val details = listOfNotNull(song.artist, song.album).joinToString(" • ").ifEmpty { null }
        val album = details?.let { measure(it, titleSize - 4, 400, Color.White.copy(alpha = if (neon) 0.55f else 0.7f), right - left) }
        val titleCenter = if (album == null) center else center - 0.6f * (titleSize - 4)
        drawText(title, (left + right - title.size.width) / 2, titleCenter)
        if (album != null) drawText(album, (left + right - album.size.width) / 2, center + 0.6f * titleSize)
        val rating =
            measure(formatPeekRating(song.rating), ratingSize, 800, Color.White, glow = Color.Black.copy(alpha = 0.4f), glowSize = 3f)
        drawText(rating, right + (RATING_WIDTH - rating.size.width) / 2, center)
    }

    private fun DrawScope.legend() {
        val center = footerTop - 38
        drawLegend(
            centerY = center,
            maxWidth = CONTENT_WIDTH - 58,
            textSize = 18f,
            weight = 500,
            color = Color.White.copy(alpha = 0.9f),
            swatchSize = 22f,
            swatchGap = 8f,
            gap = 20f,
            background = { _, _ ->
                val box = Rect(Offset(MARGIN, center - 30), Size(CONTENT_WIDTH, 60f))
                drawPanel(
                    box,
                    30f,
                    Color.Black.copy(
                        alpha =
                            if (content.backdrop ==
                                null
                            ) {
                                0.55f
                            } else {
                                0.78f
                            },
                    ),
                    Color.White.copy(alpha = 0.2f),
                )
            },
            swatch = { rating, position ->
                drawPanel(Rect(position, 11f), 8f, ratingColor(rating), Color.White.copy(alpha = 0.3f))
            },
        )
    }

    private fun DrawScope.glassFooter() {
        val box = Rect(MARGIN, footerTop + 20, PEEK_RANKING_WIDTH - MARGIN, PEEK_RANKING_HEIGHT - 20f)
        val center = box.center.y
        drawPanel(box, 34f, GlassPanel, GlassBorder)
        val kind = measure(texts.kind.uppercase(), 13f, 600, Color.White.copy(alpha = 0.7f), spacing = 0.06f)
        val rating = measure(average, 16f, 800, averageColor, spacing = -0.01f)
        val count = measure(texts.songCount, 15f, 600, Color.White.copy(alpha = 0.8f))
        var right = box.right - 27

        fun chip(
            text: TextLayoutResult,
            height: Float,
            padding: Float,
            fill: Color,
            border: Color,
        ) {
            val chip = Rect(right - text.size.width - 2 * padding, center - height / 2, right, center + height / 2)
            drawPanel(chip, height / 2, fill, border)
            drawText(text, chip.left + padding, center)
            right = chip.left - 8
        }
        chip(kind, 32f, 13f, Color.White.copy(alpha = 0.08f), GlassBorder)
        chip(rating, 37f, 15.5f, averageColor.copy(alpha = 0.13f), averageColor.copy(alpha = 0.33f))
        chip(count, 34f, 13f, Color.White.copy(alpha = 0.08f), GlassBorder)

        drawIcon(NoteIcon, accent, box.left + 36, center, 18f)
        val left = box.left + 55
        val name = measure(ranking.artist, 22f, 700, Color.White, (right - 6 - left) * if (ranking.album == null) 1f else 0.6f)
        drawText(name, left, center)
        ranking.album?.let { album ->
            val slash = measure("/", 18f, 400, Color.White.copy(alpha = 0.28f))
            val slashLeft = left + name.size.width + 10
            drawText(slash, slashLeft, center)
            val albumLeft = slashLeft + slash.size.width + 10
            drawText(measure(album, 20f, 500, Color.White.copy(alpha = 0.75f), right - 6 - albumLeft), albumLeft, center)
        }
    }

    private fun DrawScope.neonFooter() {
        line(MARGIN, footerTop + 16, CONTENT_WIDTH, 1f, 0.53f)
        val box = Rect(MARGIN, footerTop + 31, PEEK_RANKING_WIDTH - MARGIN, PEEK_RANKING_HEIGHT - 16f)
        val center = box.center.y
        drawPanel(box, 4f, NeonPanel, accent.copy(alpha = 0.2f))
        val kind = measure(texts.kind.uppercase(), 16f, 700, accent.copy(alpha = 0.6f), spacing = 0.1f, monospace = true)
        val rating = neonAverage(19f)
        val count = measure(texts.songCount, 18f, 500, Color.White.copy(alpha = 0.4f), monospace = true)
        val kindLeft = box.right - 17 - kind.size.width
        drawText(kind, kindLeft, center)
        val ratingBox = Rect(kindLeft - 12 - rating.size.width - 22, center - 19, kindLeft - 12, center + 19)
        neonRating(rating, ratingBox, 0.4f)
        val countLeft = ratingBox.left - 14 - count.size.width
        drawText(count, countLeft, center)

        val left = box.left + 17
        val space = countLeft - 12 - left
        val name = measure(ranking.artist, 24f, 800, Color.White.copy(alpha = 0.9f), space * if (ranking.album == null) 1f else 0.6f)
        drawText(name, left, center)
        ranking.album?.let { album ->
            val lineLeft = left + name.size.width + 8
            drawRect(accent.copy(alpha = 0.33f), Offset(lineLeft, center - 9), Size(1f, 18f))
            drawText(measure(album, 22f, 500, Color.White.copy(alpha = 0.55f), countLeft - 12 - lineLeft - 9), lineLeft + 9, center)
        }
    }

    private companion object {
        val TitleColor = Color(0xFFF0EFFF)
        val GlassPanel = Color(0xE0211F26)
        val GlassCard = Color(0xE01C1A20)
        val GlassBorder = Color(0x1AFFFFFF)
        val NeonPanel = Color(0xD9080810)
    }
}

/** Mixes in sRGB as CSS does; the `lerp` of Compose would mix in Oklab. */
internal fun lerpRgb(
    from: Color,
    to: Color,
    fraction: Float,
): Color =
    Color(
        from.red + (to.red - from.red) * fraction,
        from.green + (to.green - from.green) * fraction,
        from.blue + (to.blue - from.blue) * fraction,
    )
