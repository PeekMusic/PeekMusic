package com.metrolist.android.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.metrolist.android.LocalMiniPlayerBottomInset
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.android.ui.menu.SongMenu
import com.metrolist.android.utils.ArtistPhotoSaver
import com.metrolist.android.utils.savePeekRankingImages
import com.metrolist.android.utils.sharePeekRankingImages
import com.metrolist.android.utils.shareText
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.generated.resources.share_song
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.components.isLikedAsState
import com.metrolist.shared.ui.ranking.PeekRankingExport
import com.metrolist.shared.ui.screens.PeekRatingsScreen
import com.metrolist.shared.utils.ShareUrls
import kotlinx.coroutines.CompletableDeferred
import org.jetbrains.compose.resources.stringResource

/** PeekMusic: the page with all Music Companion ratings and Android's song menu. */
@Composable
fun PeekRatings(
    onNavigateBack: () -> Unit,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (String) -> Unit,
) {
    val playerConnection = LocalPlayerConnection.current
    val context = LocalContext.current
    val shareText = stringResource(Res.string.share_song)
    var menuSong by remember { mutableStateOf<SongItem?>(null) }
    PeekRatingsScreen(
        onSongMenu = { menuSong = it },
        onArtistClick = onArtistClick,
        onAlbumClick = onAlbumClick,
        onNavigateBack = onNavigateBack,
        contentPadding = PaddingValues(bottom = LocalMiniPlayerBottomInset.current),
        rankingExport = rememberRankingExport(),
    )
    menuSong?.let { song ->
        SongMenu(
            song = song,
            isLiked = SongLikeState.isLikedAsState(song.id),
            onDismiss = { menuSong = null },
            onStartRadio = { playerConnection?.startRadio(song) },
            onPlayNext = { playerConnection?.addToQueue(song, playNext = true) },
            onAddToQueue = { playerConnection?.addToQueue(song) },
            onLike = { SongLikeState.toggleLike(song) },
            onShare = { context.shareText(ShareUrls.song(song.id), shareText) },
            onGoToArtist = onArtistClick,
            onGoToAlbum = song.album?.id?.let { albumId -> { onAlbumClick(albumId) } },
        )
    }
}

@Composable
private fun rememberRankingExport(): PeekRankingExport {
    val context = LocalContext.current
    val shareTitle = stringResource(Res.string.share)
    var permissionResult by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permissionResult?.complete(it) }
    return remember(context, shareTitle, permissionLauncher) {
        PeekRankingExport(
            save = { images ->
                val granted =
                    !ArtistPhotoSaver.needsStoragePermission ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                        PackageManager.PERMISSION_GRANTED ||
                        CompletableDeferred<Boolean>()
                            .also {
                                permissionResult = it
                                permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            }.await()
                check(granted) { "Storage permission denied" }
                savePeekRankingImages(context, images)
                true
            },
            share = { images -> sharePeekRankingImages(context, images, shareTitle) },
        )
    }
}
