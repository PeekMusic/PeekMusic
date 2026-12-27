package com.metrolist.shared.peek

/** PeekMusic: the rated songs of one artist or album. A 0 means "left out" and does not count, as on Music Companion. */
class PeekRatingGroup(
    val id: String,
    val name: String,
    val imageUrl: String?,
    val songs: List<PeekCompanionApi.RatedSong>,
) {
    private val scored = songs.filter { it.rating > 0 }
    val count: Int = scored.size
    val average: Double = if (scored.isEmpty()) 0.0 else scored.sumOf { it.rating } / scored.size

    /** Artists of an album, those with most of its songs first. */
    val artists: List<String> =
        songs
            .mapNotNull { it.artists.firstOrNull() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }

    companion object {
        /** Fewer rated songs say little about an artist or album, so they never lead a list sorted by average. */
        const val MIN_SONGS_TO_RANK = 3

        fun byArtist(rated: List<PeekCompanionApi.RatedSong>): List<PeekRatingGroup> =
            rated
                .flatMap { song ->
                    song.artists.indices.map { index ->
                        (song.artistIds.getOrNull(index) ?: song.artists[index]) to
                            (song to index)
                    }
                }.groupBy({ it.first }, { it.second })
                .map { (id, entries) ->
                    val (song, index) = entries.first()
                    PeekRatingGroup(id, song.artists[index], song.artistImageUrls.getOrNull(index), entries.map { it.first })
                }.filter { it.count > 0 }

        /**
         * The albums and EPs with all rated songs on them, as [albums] lists them. Without that list, which an older Music
         * Companion does not have, each song is only on the album it came with.
         */
        fun byAlbum(
            rated: List<PeekCompanionApi.RatedSong>,
            albums: List<PeekCompanionApi.RatedAlbum>?,
            withSingles: Boolean = false,
        ): List<PeekRatingGroup> {
            if (albums == null) {
                return rated
                    .filter { it.albumId != null && it.album != null && (withSingles || it.albumType != "single") }
                    .groupBy { it.albumId.orEmpty() }
                    .map { (id, songs) ->
                        PeekRatingGroup(id, songs.first().album.orEmpty(), songs.firstNotNullOfOrNull { it.imageUrl }, songs)
                    }.filter { it.count > 0 }
            }
            val byId = rated.associateBy { it.songId }
            return albums
                .filter { withSingles || it.type != "single" }
                .map { album ->
                    val songs =
                        album.songs.mapNotNull { track ->
                            byId[track.songId]?.let {
                                it.copy(
                                    album = album.title,
                                    albumId = album.id,
                                    albumType = album.type,
                                    discNumber = track.discNumber,
                                    trackNumber = track.trackNumber,
                                    imageUrl = album.imageUrl ?: it.imageUrl,
                                )
                            }
                        }
                    PeekRatingGroup(album.id, album.title, album.imageUrl ?: songs.firstNotNullOfOrNull { it.imageUrl }, songs)
                }.filter { it.count > 0 }
                // Stores sell one album in several versions; those with the same songs are listed once
                .groupBy { group -> group.name.lowercase().replace(VersionNote, "") to group.songs.mapTo(mutableSetOf()) { it.songId } }
                .values
                .map { versions -> versions.minBy { it.name.length } }
        }

        private val VersionNote = Regex("""\s*[(\[][^)\]]*\b(version|ver|edition)\b[^)\]]*[)\]]\s*$""")
    }
}
