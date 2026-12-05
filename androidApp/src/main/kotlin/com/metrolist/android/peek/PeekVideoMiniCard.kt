/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.peek

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.Player
import com.metrolist.android.ui.player.MusicVideoSurface
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.peek_video_mini_open_player
import com.metrolist.shared.peek.PeekVideoMiniCorner
import com.metrolist.shared.peek.peekVideoMiniCornerFromStored
import com.metrolist.shared.peek.snapPeekVideoMiniCorner
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val VIDEO_ASPECT_RATIO = 16f / 9f
private val CardCornerRadius = 14.dp
private val CloseHitSize = 36.dp
private val CloseCircleSize = 24.dp
private val CloseIconSize = 15.dp

/**
 * Floating 16:9 music-video card shown while the player sheet is collapsed on Android touch devices.
 * Snaps to the nearest corner inside the safe insets and delays surface attachment by one frame on entry
 * so the expanded player's surface never races for the same Media3 [Player].
 */
@Composable
fun PeekVideoMiniCard(
    visible: Boolean,
    videoPlayer: Player?,
    artworkUrl: String?,
    topInset: Dp,
    bottomInset: Dp,
    startInset: Dp,
    endInset: Dp,
    bottomEndExtraInset: Dp,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isVisible by rememberUpdatedState(visible)

    var corner by remember { mutableStateOf(peekVideoMiniCornerFromStored(Settings.shared.peekVideoMiniCorner)) }
    var isDragging by remember { mutableStateOf(false) }
    var hasInitializedPosition by remember { mutableStateOf(false) }
    var surfaceReady by remember { mutableStateOf(false) }

    // Wait one frame after becoming visible so PlayerScreen's MusicVideoSurface detaches first;
    // detach immediately when hiding so expand animations never hold two surfaces at once.
    LaunchedEffect(visible) {
        if (visible) {
            withFrameNanos { }
            surfaceReady = true
        } else {
            surfaceReady = false
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val availableWidth = (maxWidth - startInset - endInset).coerceAtLeast(152.dp)
        val availableHeight = (maxHeight - topInset - bottomInset).coerceAtLeast(86.dp)
        val isWideOrLandscape = maxWidth >= 600.dp || maxWidth > maxHeight
        val targetWidth =
            if (isWideOrLandscape) {
                (availableWidth * 0.30f).coerceIn(180.dp, 280.dp)
            } else {
                (availableWidth * 0.46f).coerceIn(152.dp, 220.dp)
            }
        val maxCardHeight = (availableHeight * if (isWideOrLandscape) 0.42f else 0.32f).coerceAtLeast(86.dp)
        val cardWidth = minOf(targetWidth, maxCardHeight * VIDEO_ASPECT_RATIO, availableWidth)
        val cardHeight = cardWidth / VIDEO_ASPECT_RATIO

        val leftInsetPx = with(density) { (if (isRtl) endInset else startInset).toPx() }
        val rightInsetPx = with(density) { (if (isRtl) startInset else endInset).toPx() }
        val topInsetPx = with(density) { topInset.toPx() }
        val bottomInsetPx = with(density) { bottomInset.toPx() }
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val cardWidthPx = with(density) { cardWidth.toPx() }
        val cardHeightPx = with(density) { cardHeight.toPx() }

        val minX = leftInsetPx
        val maxX = (maxWidthPx - rightInsetPx - cardWidthPx).coerceAtLeast(minX)
        val minY = topInsetPx
        val maxY = (maxHeightPx - bottomInsetPx - cardHeightPx).coerceAtLeast(minY)
        val bottomEndMaxY = (maxY - with(density) { bottomEndExtraInset.toPx() }).coerceAtLeast(minY)

        val isStart = corner == PeekVideoMiniCorner.TOP_START || corner == PeekVideoMiniCorner.BOTTOM_START
        val isLeft = if (isRtl) !isStart else isStart
        val isTop = corner == PeekVideoMiniCorner.TOP_START || corner == PeekVideoMiniCorner.TOP_END
        val targetX = if (isLeft) minX else maxX
        val targetY =
            when {
                isTop -> minY
                isStart -> maxY
                else -> bottomEndMaxY
            }

        val offsetX = remember { Animatable(targetX) }
        val offsetY = remember { Animatable(targetY) }

        LaunchedEffect(targetX, targetY, isDragging) {
            if (isDragging) return@LaunchedEffect
            if (!hasInitializedPosition || !isVisible) {
                offsetX.snapTo(targetX)
                offsetY.snapTo(targetY)
                hasInitializedPosition = true
            } else {
                val snapSpring = spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                launch { offsetX.animateTo(targetX, snapSpring) }
                launch { offsetY.animateTo(targetY, snapSpring) }
            }
        }

        val openPlayerLabel = stringResource(Res.string.peek_video_mini_open_player)
        val closeLabel = stringResource(Res.string.close)

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) },
            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.92f),
            exit = fadeOut(tween(120)),
        ) {
            val shape = RoundedCornerShape(CardCornerRadius)
            val finishDrag: () -> Unit = {
                val nextCorner =
                    snapPeekVideoMiniCorner(
                        cardCenterX = offsetX.value + cardWidthPx / 2f,
                        cardCenterY = offsetY.value + cardHeightPx / 2f,
                        minX = minX,
                        maxX = maxX,
                        minY = minY,
                        maxY = maxY,
                        isRtl = isRtl,
                    )
                corner = nextCorner
                Settings.shared.peekVideoMiniCorner = nextCorner.name
                isDragging = false
            }

            Surface(
                modifier =
                    Modifier
                        .width(cardWidth)
                        .height(cardHeight)
                        .pointerInput(minX, maxX, minY, maxY, cardWidthPx, cardHeightPx, isRtl) {
                            detectDragGestures(
                                onDragStart = { isDragging = true },
                                onDragEnd = finishDrag,
                                onDragCancel = finishDrag,
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch {
                                        offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(minX, maxX))
                                        offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(minY, maxY))
                                    }
                                },
                            )
                        }.clickable(
                            onClickLabel = openPlayerLabel,
                            role = Role.Button,
                            onClick = onExpand,
                        ),
                shape = shape,
                color = Color.Black,
                tonalElevation = 4.dp,
                shadowElevation = 10.dp,
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .clip(shape)
                            .background(Color.Black),
                ) {
                    AsyncImage(
                        url = artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (visible && surfaceReady && videoPlayer != null && lifecycleState.isAtLeast(Lifecycle.State.STARTED)) {
                        MusicVideoSurface(
                            player = videoPlayer,
                            artworkUrl = artworkUrl,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = CardCornerRadius,
                            fillContainer = true,
                            cropVideoToFill = true,
                            useSurfaceView = false,
                            showControls = false,
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                                .size(CloseHitSize)
                                .clip(CircleShape)
                                .clickable(
                                    onClickLabel = closeLabel,
                                    role = Role.Button,
                                    onClick = onClose,
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(CloseCircleSize)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.68f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MetrolistIcons.Default.Close,
                                contentDescription = closeLabel,
                                tint = Color.White,
                                modifier = Modifier.size(CloseIconSize),
                            )
                        }
                    }
                }
            }
        }
    }
}
