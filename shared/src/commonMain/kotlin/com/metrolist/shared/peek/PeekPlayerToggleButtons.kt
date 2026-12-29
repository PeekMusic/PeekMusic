/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.peek

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.action_like
import com.metrolist.shared.generated.resources.canvas
import com.metrolist.shared.generated.resources.more_options
import com.metrolist.shared.generated.resources.peek_comments
import com.metrolist.shared.generated.resources.peek_companion_rate
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.playerControlBlend
import com.metrolist.shared.ui.components.playerControlContentColor
import com.metrolist.shared.ui.components.playerInactiveControlContainerColor
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.menu.PeekCompanionRatingDialog
import com.metrolist.shared.ui.menu.formatPeekRating
import com.metrolist.shared.ui.navigation.navigationPopupSource
import com.metrolist.shared.ui.tv.tvFocusHighlight
import org.jetbrains.compose.resources.stringResource

private data class PeekButton(
    val icon: ImageVector,
    val label: String,
    val checked: Boolean,
    val onClick: () -> Unit,
    /** Shown in place of the icon, such as the song's rating. */
    val text: String? = null,
)

/** Canvas toggle shown beside like unless hidden in the player style; Peek lives inside the unified lyrics menu. */
@Composable
private fun peekButtons(toggles: PeekPlayerToggles): List<PeekButton> =
    listOfNotNull(
        PeekButton(
            PeekIcons.Animation,
            stringResource(Res.string.canvas),
            toggles.canvasOn,
            toggles::toggleCanvas,
        ).takeIf { Settings.shared.peekShowCanvasButton },
    )

/** Modern and Vintage players: Peek and moving artwork, connected with the like button. */
@Composable
internal fun PeekActionButtonGroup(
    toggles: PeekPlayerToggles,
    isLiked: Boolean,
    onLikeClick: () -> Unit,
    groupHeight: Dp,
    buttonWidth: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier,
) {
    val song by toggles.viewModel.currentSongItem.collectAsState()
    PeekConnectedButtonGroup(
        buttons = peekButtons(toggles) + listOfNotNull(companionRateButton(song)) + likeButton(isLiked, onLikeClick),
        groupHeight = groupHeight,
        buttonWidth = buttonWidth,
        iconSize = iconSize,
        modifier = modifier,
    )
}

/**
 * Desktop full player: Canvas and like in place of upstream's like/share group, with an optional ⋮ button.
 * Peek lives on the desktop's lyrics button, share stays in the ⋮ menu.
 */
@Composable
fun PeekCanvasLikeButtons(
    canvasOn: Boolean,
    onCanvasClick: () -> Unit,
    isLiked: Boolean,
    onLikeClick: () -> Unit,
    groupHeight: Dp,
    buttonWidth: Dp,
    iconSize: Dp,
    onMoreClick: (() -> Unit)? = null,
    isMoreActive: Boolean = false,
    song: SongItem? = null,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.height(groupHeight), verticalAlignment = Alignment.CenterVertically) {
        PeekConnectedButtonGroup(
            buttons =
                listOfNotNull(
                    PeekButton(PeekIcons.Animation, stringResource(Res.string.canvas), canvasOn, onCanvasClick)
                        .takeIf { Settings.shared.peekShowCanvasButton },
                    companionRateButton(song),
                    likeButton(isLiked, onLikeClick),
                ),
            groupHeight = groupHeight,
            buttonWidth = buttonWidth,
            iconSize = iconSize,
            modifier = Modifier.playerControlBlend(),
        )
        if (onMoreClick != null) {
            Spacer(Modifier.width(8.dp))
            PeekMoreButton(isMoreActive, onMoreClick, groupHeight, buttonWidth, iconSize)
        }
    }
}

/** Expressive like button without share for fullscreen music-video bars, with the comments beside it. */
@Composable
fun PeekFullscreenLikeButton(
    isLiked: Boolean,
    onLikeClick: () -> Unit,
    groupHeight: Dp,
    buttonWidth: Dp = groupHeight,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    onCommentsClick: (() -> Unit)? = null,
) {
    val comments = onCommentsClick?.let { PeekButton(PeekIcons.Forum, stringResource(Res.string.peek_comments), false, it) }
    PeekConnectedButtonGroup(
        buttons = listOfNotNull(likeButton(isLiked, onLikeClick), comments),
        groupHeight = groupHeight,
        buttonWidth = buttonWidth,
        iconSize = iconSize,
        modifier = modifier.playerControlBlend(),
        tvFocus = true,
    )
}

/** Desktop fullscreen video bar: like and ⋮ without the redundant share button. */
@Composable
fun PeekLikeMoreButtons(
    isLiked: Boolean,
    onLikeClick: () -> Unit,
    onMoreClick: () -> Unit,
    isMoreActive: Boolean,
    groupHeight: Dp = 36.dp,
    buttonWidth: Dp = groupHeight,
    iconSize: Dp = 18.dp,
    modifier: Modifier = Modifier,
    onCommentsClick: (() -> Unit)? = null,
) {
    Row(modifier = modifier.height(groupHeight), verticalAlignment = Alignment.CenterVertically) {
        PeekFullscreenLikeButton(
            isLiked = isLiked,
            onLikeClick = onLikeClick,
            groupHeight = groupHeight,
            buttonWidth = buttonWidth,
            iconSize = iconSize,
            onCommentsClick = onCommentsClick,
        )
        Spacer(Modifier.width(8.dp))
        PeekMoreButton(isMoreActive, onMoreClick, groupHeight, buttonWidth, iconSize)
    }
}

/** The ⋮ button beside Peek's like groups. */
@Composable
private fun PeekMoreButton(
    isMoreActive: Boolean,
    onMoreClick: () -> Unit,
    groupHeight: Dp,
    buttonWidth: Dp,
    iconSize: Dp,
) {
    val darkTheme = Settings.shared.getCurrentThemeIsDark()
    val moreDesc = stringResource(Res.string.more_options)
    ToggleButton(
        checked = isMoreActive,
        onCheckedChange = { onMoreClick() },
        shapes = ToggleButtonDefaults.shapesFor(groupHeight),
        contentPadding = PaddingValues(0.dp),
        colors =
            ToggleButtonDefaults.colors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (darkTheme) 0.5f else 1f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
        modifier =
            Modifier
                .size(buttonWidth, groupHeight)
                .semantics { contentDescription = moreDesc }
                .navigationPopupSource(),
    ) {
        Icon(MetrolistIcons.Default.MoreVert, contentDescription = null, modifier = Modifier.size(iconSize))
    }
}

/** Music Companion rating beside like, shown while a paired account may rate; filled once the song is rated. */
@Composable
private fun companionRateButton(song: SongItem?): PeekButton? {
    val account by PeekCompanion.account.collectAsState()
    if (song == null || account?.canRate != true || !Settings.shared.peekShowRatingButton) return null
    val revision by PeekCompanion.revision.collectAsState()
    val rating by produceState<Double?>(null, song.id, revision) {
        // The previous song's rating must not linger while this one loads
        value = null
        val matched = (PeekCompanion.songState(song) as? PeekCompanion.SongState.Matched)?.song
        // The rating of an ignored song does not count
        value = matched?.takeUnless { it.hidden }?.rating?.takeIf { it >= 0 }
    }
    // Back from the website, where the song may just have been rated
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(song.id, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { PeekCompanion.recheck(song) }
    }
    var showDialog by remember(song.id) { mutableStateOf(false) }
    if (showDialog) PeekCompanionRatingDialog(song) { showDialog = false }
    return PeekButton(
        MetrolistIcons.Outlined.Star,
        stringResource(Res.string.peek_companion_rate),
        rating != null,
        onClick = { showDialog = true },
        text = rating?.let(::formatPeekRating),
    )
}

fun peekShowsCommentsButton(song: SongItem?): Boolean =
    song != null && Settings.shared.peekShowCommentsButton && PeekComments.isAvailable(song)

/** Opens the comments of the playing [song], beside the player's ⋮ button. */
@Composable
fun PeekCommentsPlayerButton(
    song: SongItem?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
) {
    if (song == null || !peekShowsCommentsButton(song)) return
    val haptics = rememberMetrolistHaptics()
    FilledTonalIconButton(
        onClick = {
            haptics.perform(HapticEvent.PRESS)
            PeekComments.open(song)
        },
        shapes = IconButtonDefaults.shapes(shape = CircleShape),
        colors =
            IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = playerInactiveControlContainerColor(),
                contentColor = playerControlContentColor(),
            ),
        modifier = modifier.playerControlBlend(),
    ) {
        Icon(
            PeekIcons.Forum,
            contentDescription = stringResource(Res.string.peek_comments),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun likeButton(
    isLiked: Boolean,
    onLikeClick: () -> Unit,
) = PeekButton(
    if (isLiked) MetrolistIcons.Default.Favorite else MetrolistIcons.Outlined.FavoriteBorder,
    stringResource(Res.string.action_like),
    isLiked,
    onLikeClick,
)

/** Connected toggle buttons: pressed buttons widen and shapes morph smoothly, like upstream's like/share group. */
@Composable
private fun PeekConnectedButtonGroup(
    buttons: List<PeekButton>,
    groupHeight: Dp,
    buttonWidth: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    tvFocus: Boolean = false,
) {
    val haptics = rememberMetrolistHaptics()
    val colors =
        ToggleButtonDefaults.colors(
            containerColor = playerInactiveControlContainerColor(),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
        )
    val interactionSources = remember(buttons.size) { List(buttons.size) { peekPressSource() } }
    val shapes: List<ToggleButtonShapes> =
        buttons.indices.map { index ->
            when {
                buttons.size == 1 -> ToggleButtonDefaults.shapesFor(groupHeight)
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == buttons.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
        }
    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        expandedRatio = 1f,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(groupHeight),
    ) {
        buttons.forEachIndexed { index, button ->
            customItem(
                buttonGroupContent = {
                    ToggleButton(
                        checked = button.checked,
                        onCheckedChange = {
                            haptics.perform(HapticEvent.PRESS)
                            button.onClick()
                        },
                        shapes = shapes[index],
                        contentPadding = PaddingValues(0.dp),
                        colors = colors,
                        interactionSource = interactionSources[index],
                        modifier =
                            Modifier
                                .size(width = buttonWidth, height = groupHeight)
                                .animateWidth(interactionSources[index], 12.dp)
                                .then(
                                    if (tvFocus) {
                                        Modifier.tvFocusHighlight(
                                            RoundedCornerShape(50),
                                            scale = 1f,
                                            color =
                                                if (button.checked) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                        )
                                    } else {
                                        Modifier
                                    },
                                ).semantics { contentDescription = button.label },
                    ) {
                        PeekButtonContent(button, iconSize)
                    }
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        leadingIcon = { Icon(button.icon, contentDescription = null) },
                        text = { Text(button.label) },
                        onClick = {
                            button.onClick()
                            menuState.dismiss()
                        },
                    )
                },
            )
        }
    }
}

/** Classic player: Peek and moving artwork as round buttons, in place of upstream's share button. */
@Composable
internal fun PeekClassicToggleButtons(
    toggles: PeekPlayerToggles,
    buttonColor: Color,
    onButtonColor: Color,
) {
    val song by toggles.viewModel.currentSongItem.collectAsState()
    val buttons = peekButtons(toggles) + listOfNotNull(companionRateButton(song))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        buttons.forEach { PeekClassicRoundButton(it, buttonColor, onButtonColor) }
    }
}

/** Desktop Classic player: the Music Companion rating as a round button beside the header actions. */
@Composable
fun PeekCompanionClassicRateButton(
    song: SongItem?,
    buttonColor: Color,
    onButtonColor: Color,
) {
    companionRateButton(song)?.let { PeekClassicRoundButton(it, buttonColor, onButtonColor) }
}

@Composable
private fun PeekClassicRoundButton(
    button: PeekButton,
    buttonColor: Color,
    onButtonColor: Color,
) {
    val haptics = rememberMetrolistHaptics()
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                // Checked buttons use the primary colours like the connected groups of the other players
                .background(if (button.checked) MaterialTheme.colorScheme.primary else buttonColor.copy(alpha = 0.35f))
                .semantics {
                    contentDescription = button.label
                    selected = button.checked
                }.clickable(role = Role.Button) {
                    haptics.perform(HapticEvent.PRESS)
                    button.onClick()
                },
    ) {
        val tint = if (button.checked) MaterialTheme.colorScheme.onPrimary else onButtonColor
        if (button.text != null) {
            Text(button.text, color = tint, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        } else {
            Icon(
                button.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp).alpha(if (button.checked) 1f else 0.7f),
            )
        }
    }
}

/** The icon, or the button's text (a rating) sized to sit where the icon would. */
@Composable
private fun PeekButtonContent(
    button: PeekButton,
    iconSize: Dp,
) {
    if (button.text != null) {
        Text(button.text, fontSize = (iconSize.value * 0.75f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    } else {
        Icon(button.icon, contentDescription = null, modifier = Modifier.size(iconSize))
    }
}
