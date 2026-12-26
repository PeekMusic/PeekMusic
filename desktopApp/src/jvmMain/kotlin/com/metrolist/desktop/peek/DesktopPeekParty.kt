/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.desktop.peek

import com.metrolist.desktop.deviceconnect.DesktopDeviceConnect
import com.metrolist.desktop.state.app.AppState
import com.metrolist.desktop.state.playback.ListenTogetherState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.api.playlistSongs
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.db.hasCompleteStoredSongs
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.party.PeekNowPlaying
import com.metrolist.shared.peek.party.PeekPartyManager
import com.metrolist.shared.peek.party.PeekPartyPlaylist
import com.metrolist.shared.state.GlobalYouTubeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext

/** PeekParty on desktop, the counterpart of Android's AndroidPeekParty: tells [PeekPartyManager] what plays here. */
object DesktopPeekParty {
    private val dao get() = GlobalContext.get().get<MusicDatabase>().dao()

    val manager: PeekPartyManager by lazy {
        PeekPartyManager(
            callerScope = AppState.scope,
            friends = DesktopPeekFriends.manager,
            rooms = MutableStateFlow(ListenTogetherState.listenTogetherManager),
            openRooms = { ListenTogetherState.listenTogetherManager },
            nowPlaying =
                combine(
                    PlayerState.player.currentSong,
                    PlayerState.player.isPlaying,
                    DesktopDeviceConnect.manager.remote.state,
                ) { song, playing, remote ->
                    // Music that plays on another device cannot be shared from here.
                    PeekNowPlaying(song, playing).takeIf { remote.sessionId == null }
                },
            recentSongs = {
                val ids = dao.peekRecentSongIds(RECENT_SONGS)
                val songs = dao.getSongsByIds(ids).associateBy { it.id }
                ids.mapNotNull { songs[it]?.toSongItem() }
            },
            playlists =
                dao.playlistsByUpdatedDateAsc().map { playlists ->
                    playlists
                        .asReversed()
                        .map { PeekPartyPlaylist(it.id, it.title, maxOf(it.songCount, it.playlist.remoteSongCount ?: 0)) }
                        .filter { it.songCount > 0 }
                },
            playlistSongs = ::playlistSongs,
            ownQueueSize = {
                val queue = PlayerState.queue.snapshots.value
                queue.displayedItems.size - queue.currentIndex - 1
            },
        )
    }

    /** From here on friends can listen in. */
    fun start() {
        manager
    }

    private suspend fun playlistSongs(playlistId: String): List<SongItem> {
        val playlist = dao.playlist(playlistId).first()?.playlist ?: return emptyList()
        val stored = dao.playlistSongs(playlistId).first().map { it.toSongItem() }
        val remoteId = playlist.browseId
        if (remoteId == null || playlist.hasCompleteStoredSongs(stored)) return stored
        val loaded = withContext(Dispatchers.IO) { GlobalYouTubeRepository.instance.getPlaylist(remoteId, useLocalCache = true) }
        return loaded.playlistSongs().ifEmpty { stored }
    }

    private const val RECENT_SONGS = 30
}
