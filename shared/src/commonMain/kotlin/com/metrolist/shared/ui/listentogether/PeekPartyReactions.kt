/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.listentogether

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.peek_party_reacted
import com.metrolist.shared.generated.resources.peek_party_reaction_celebrate
import com.metrolist.shared.generated.resources.peek_party_reaction_cry
import com.metrolist.shared.generated.resources.peek_party_reaction_fire
import com.metrolist.shared.generated.resources.peek_party_reaction_heart
import com.metrolist.shared.generated.resources.peek_party_reaction_laugh
import com.metrolist.shared.generated.resources.peek_party_you
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.peek.party.PeekReaction
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

private val PeekReaction.label: StringResource
    get() =
        when (this) {
            PeekReaction.FIRE -> Res.string.peek_party_reaction_fire
            PeekReaction.HEART -> Res.string.peek_party_reaction_heart
            PeekReaction.LAUGH -> Res.string.peek_party_reaction_laugh
            PeekReaction.CELEBRATE -> Res.string.peek_party_reaction_celebrate
            PeekReaction.CRY -> Res.string.peek_party_reaction_cry
        }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PeekReactionButtons(
    onReact: (PeekReaction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberMetrolistHaptics()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        PeekReaction.entries.forEach { reaction ->
            val label = stringResource(reaction.label)
            FilledTonalButton(
                onClick = {
                    haptics.perform(HapticEvent.PRESS)
                    onReact(reaction)
                },
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.weight(1f).height(48.dp).semantics { contentDescription = label },
            ) {
                Text(reaction.emoji, style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
}

private data class PeekShownReaction(
    val id: Long,
    val reaction: PeekReaction,
    val name: String?,
    val position: BiasAlignment,
)

/** What people in the party send right now, for a moment over the player. It never takes a touch. */
@Composable
internal fun PeekReactions(
    manager: ListenTogetherManager,
    modifier: Modifier = Modifier,
) {
    val userId by manager.userId.collectAsState()
    val shown = remember { mutableStateListOf<PeekShownReaction>() }
    LaunchedEffect(manager) {
        var nextId = 0L
        manager.peekReactions.collect { received ->
            val name =
                manager.roomState.value
                    ?.users
                    ?.firstOrNull { it.userId == received.userId }
                    ?.username
            val item =
                PeekShownReaction(
                    id = nextId++,
                    reaction = received.reaction ?: return@collect,
                    name = name.takeIf { received.userId != userId },
                    position = BiasAlignment(Random.nextFloat() * 1.6f - 0.8f, Random.nextFloat() * 2f - 1f),
                )
            if (shown.size == MAX_SHOWN) shown.removeAt(0)
            shown += item
            launch {
                delay(SHOWN_MS.milliseconds)
                shown -= item
            }
        }
    }
    Box(modifier.fillMaxWidth().height(320.dp)) {
        shown.forEach { item ->
            key(item.id) { PeekReactionBubble(item, Modifier.align(item.position)) }
        }
    }
}

@Composable
private fun PeekReactionBubble(
    item: PeekShownReaction,
    modifier: Modifier,
) {
    val name = item.name ?: stringResource(Res.string.peek_party_you)
    val spoken = stringResource(Res.string.peek_party_reacted, name, stringResource(item.reaction.label))
    val appear = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { appear.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
        delay((SHOWN_MS - FADE_MS).milliseconds)
        fade.animateTo(0f)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            modifier
                .graphicsLayer {
                    translationY = (1f - appear.value) * 48.dp.toPx()
                    scaleX = 0.4f + 0.6f * appear.value
                    scaleY = scaleX
                    alpha = fade.value * appear.value.coerceIn(0f, 1f)
                }.background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.9f), CircleShape)
                .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    liveRegion = LiveRegionMode.Polite
                },
    ) {
        Text(item.reaction.emoji, style = MaterialTheme.typography.headlineSmall)
        Text(
            name,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val MAX_SHOWN = 8
private const val SHOWN_MS = 2_600L
private const val FADE_MS = 500L
