/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.listentogether

import android.content.Context
import com.metrolist.android.deviceconnect.AndroidDeviceConnect
import com.metrolist.android.playback.PlayerConnection
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.party.PeekNowPlaying
import com.metrolist.shared.peek.party.PeekPartyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import org.koin.core.context.GlobalContext

/** PeekParty on Android: tells [PeekPartyManager] what plays here and opens rooms, also while the app is not in front. */
object AndroidPeekParty {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val currentSong = MutableStateFlow<SongItem?>(null)
    private var application: Context? = null

    val manager: PeekPartyManager by lazy {
        PeekPartyManager(
            callerScope = scope,
            friends = AndroidPeekFriends.manager,
            rooms = AndroidListenTogetherManager.managers,
            openRooms = {
                AndroidListenTogetherManager.initialize(
                    checkNotNull(application) { "PeekParty was not started" },
                    GlobalContext.get().get<PlayerConnection>(),
                )
            },
            nowPlaying =
                combine(currentSong, AndroidPeekFriends.playing, AndroidDeviceConnect.manager.remote.state) { song, playing, remote ->
                    // Music that plays on another device cannot be shared from here.
                    PeekNowPlaying(song, playing).takeIf { remote.sessionId == null }
                },
        )
    }

    /** Called by the music service whenever the song changes. */
    fun setCurrentSong(song: SongItem?) {
        currentSong.value = song
    }

    fun start(context: Context) {
        application = context.applicationContext
        manager
    }
}
