package com.metrolist.desktop.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.content.ArtistState
import com.metrolist.desktop.state.content.PlaylistAlbumState
import com.metrolist.desktop.ui.components.SongContextMenu
import com.metrolist.desktop.utils.rememberPeekRankingExport
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.ui.menu.cursorContextMenu
import com.metrolist.shared.ui.menu.rememberCursorContextMenuState
import com.metrolist.shared.ui.screens.PeekRatingsScreen

/** PeekMusic: the page with all Music Companion ratings and the desktop's song menu. */
@Composable
fun PeekRatings() {
    val songMenu = rememberCursorContextMenuState()
    var menuSong by remember { mutableStateOf<SongItem?>(null) }
    PeekRatingsScreen(
        onSongMenu = {
            menuSong = it
            songMenu.open()
        },
        onArtistClick = { ArtistState.fetchArtistData(it) },
        onAlbumClick = { PlaylistAlbumState.fetchAlbumData(it) },
        rankingExport = rememberPeekRankingExport(),
        modifier = Modifier.cursorContextMenu(songMenu, openOnSecondaryClick = false),
        contentPadding = PaddingValues(bottom = 100.dp),
    )
    menuSong?.let { song ->
        SongContextMenu(song = song, expanded = songMenu.expanded, offset = songMenu.offset, onDismiss = { songMenu.dismiss() })
    }
}
