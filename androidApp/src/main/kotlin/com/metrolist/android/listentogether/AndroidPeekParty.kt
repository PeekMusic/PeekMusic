/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.listentogether

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.metrolist.android.MainActivity
import com.metrolist.android.R
import com.metrolist.android.deviceconnect.AndroidDeviceConnect
import com.metrolist.android.playback.PlayerConnection
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.party.PeekNowPlaying
import com.metrolist.shared.peek.party.PeekPartyManager
import com.metrolist.shared.peek.party.PeekPartyRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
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
            recentSongs = {
                val dao = GlobalContext.get().get<MusicDatabase>().dao()
                val ids = dao.peekRecentSongIds(RECENT_SONGS)
                val songs = dao.getSongsByIds(ids).associateBy { it.id }
                ids.mapNotNull { songs[it]?.toSongItem() }
            },
        )
    }

    /** Called by the music service whenever the song changes. */
    fun setCurrentSong(song: SongItem?) {
        currentSong.value = song
    }

    fun start(context: Context) {
        application = context.applicationContext
        scope.launch { manager.partyRequests.collect { notifyPartyRequest(context.applicationContext, it.firstOrNull()) } }
    }

    /** Tapping it opens the app, which asks the question. */
    private fun notifyPartyRequest(
        context: Context,
        request: PeekPartyRequest?,
    ) {
        if (request == null) {
            NotificationManagerCompat.from(context).cancel(PARTY_REQUEST_TAG, 0)
            return
        }
        AndroidPeekFriends.postInBackground(
            context,
            PARTY_REQUEST_TAG,
            context.getString(R.string.peek_party_request_title, request.username),
            context.getString(R.string.peek_party_request_text),
            Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_LISTEN_TOGETHER),
        )
    }

    private const val RECENT_SONGS = 30
    private const val PARTY_REQUEST_TAG = "peek-party-request"
}
