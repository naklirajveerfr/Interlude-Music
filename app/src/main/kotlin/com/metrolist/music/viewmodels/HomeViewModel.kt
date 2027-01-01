/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.Artist
import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.SongItem
import kotlinx.coroutines.flow.combine
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.innertube.models.BrowseEndpoint
import com.metrolist.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.metrolist.innertube.models.YTItem
import com.metrolist.innertube.models.filterExplicit
import com.metrolist.innertube.models.filterVideoSongs
import com.metrolist.innertube.models.filterYoutubeShorts
import com.metrolist.innertube.pages.ExplorePage
import com.metrolist.innertube.pages.HomePage
import com.metrolist.innertube.utils.completed
import com.metrolist.innertube.utils.parseCookieString
import com.metrolist.music.constants.AccountNameKey
import com.metrolist.music.constants.HideExplicitKey
import com.metrolist.music.constants.HideVideoSongsKey
import com.metrolist.music.constants.HideYoutubeShortsKey
import com.metrolist.music.constants.HomeExcludedItemsKey
import com.metrolist.music.constants.InnerTubeCookieKey
import com.metrolist.music.constants.QuickPicks
import com.metrolist.music.constants.QuickPicksKey
import com.metrolist.music.constants.ShowWrappedCardKey
import com.metrolist.music.constants.WrappedSeenYearKey
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.db.entities.Album
import com.metrolist.music.db.entities.LocalItem
import com.metrolist.music.db.entities.Song
import com.metrolist.music.db.entities.SpeedDialItem
import com.metrolist.music.extensions.filterVideoSongs
import com.metrolist.music.extensions.toEnum
import com.metrolist.music.models.GenreRecommendation
import com.metrolist.music.models.SimilarRecommendation
import com.metrolist.music.models.toMediaMetadata
import com.metrolist.music.ui.screens.wrapped.WrappedAudioService
import com.metrolist.music.ui.screens.wrapped.WrappedConstants
import com.metrolist.music.ui.screens.wrapped.WrappedManager
import com.metrolist.music.utils.GenreTaste
import com.metrolist.music.utils.NetworkConnectivityObserver
import com.metrolist.music.utils.NotInterested
import com.metrolist.music.utils.SyncUtils
import com.metrolist.music.utils.TasteProfile
import com.metrolist.music.utils.dataStore
import com.metrolist.music.utils.fetchFollowedArtistReleases
import com.metrolist.music.utils.findTimeCapsule
import com.metrolist.music.utils.safeDataStoreEdit
import com.metrolist.music.utils.get
import com.metrolist.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.random.Random

data class DailyDiscoverItem(
    val seed: Song,
    val recommendation: YTItem,
    val relatedEndpoint: BrowseEndpoint?
)

data class CommunityPlaylistItem(
    val playlist: PlaylistItem,
    val songs: List<SongItem>
)

private const val EXCLUSION_DURATION_MS = 2 * 60 * 60 * 1000L
private const val ONBOARDING_SYNC_WAIT_MS = 60_000L

/** Parses "id|expiryMillis,id|expiryMillis" into the entries that haven't expired yet. */
private fun parseExcluded(raw: String?, now: Long): Map<String, Long> =
    raw.orEmpty().split(",").mapNotNull { entry ->
        val parts = entry.split("|")
        if (parts.size != 2) return@mapNotNull null
        parts[1].toLongOrNull()?.takeIf { it > now }?.let { parts[0] to it }
    }.toMap()

internal const val SPEED_DIAL_SIZE = 27

internal fun buildSpeedDialItems(
    pinned: List<YTItem>,
    keepListening: List<YTItem>,
    quickPicks: List<YTItem>,
    home: List<YTItem>,
    artistPicks: List<YTItem> = emptyList(),
    limit: Int = SPEED_DIAL_SIZE,
): List<YTItem> =
    (pinned + keepListening + quickPicks + artistPicks + home)
        .distinctBy { it.id }
        .take(limit)

/** Home feed results don't always carry a video type, so only then is a YouTube frame thumbnail taken to mean video. */
private fun YTItem.isVideoForSpeedDial() =
    this is SongItem && (isVideoSong || (musicVideoType == null && thumbnail.contains("i.ytimg.com")))

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext val context: Context,
    val database: MusicDatabase,
    val syncUtils: SyncUtils,
    val wrappedManager: WrappedManager,
    private val wrappedAudioService: WrappedAudioService,
    private val networkConnectivity: NetworkConnectivityObserver,
) : ViewModel() {
    val isRefreshing = MutableStateFlow(false)
    val isLoading = MutableStateFlow(true)
    val isRandomizing = MutableStateFlow(false)

    private val quickPicksEnum = context.dataStore.data.map {
        it[QuickPicksKey].toEnum(QuickPicks.QUICK_PICKS)
    }.distinctUntilChanged()

    val quickPicks = MutableStateFlow<List<Song>?>(null)
    val dailyDiscover = MutableStateFlow<List<DailyDiscoverItem>?>(null)
    val forgottenFavorites = MutableStateFlow<List<Song>?>(null)
    val timeCapsule = MutableStateFlow<List<Song>?>(null)
    val timeCapsuleYearsAgo = MutableStateFlow(1)
    val newReleases = MutableStateFlow<List<AlbumItem>?>(null)
    val keepListening = MutableStateFlow<List<LocalItem>?>(null)
    val similarRecommendations = MutableStateFlow<List<SimilarRecommendation>?>(null)
    val genreRecommendations = MutableStateFlow<List<GenreRecommendation>?>(null)
    val accountPlaylists = MutableStateFlow<List<PlaylistItem>?>(null)
    val weekStats = MutableStateFlow<WeekStats?>(null)
    val dayPart = MutableStateFlow(DayPart.of(LocalDateTime.now().hour))
    private val timeOfDayPicks = MutableStateFlow<List<Song>?>(null)
    val homePage = MutableStateFlow<HomePage?>(null)
    val explorePage = MutableStateFlow<ExplorePage?>(null)
    val communityPlaylists = MutableStateFlow<List<CommunityPlaylistItem>?>(null)
    val selectedChip = MutableStateFlow<HomePage.Chip?>(null)
    private val previousHomePage = MutableStateFlow<HomePage?>(null)

    // Official API data for podcast sections
    val savedPodcastShows = MutableStateFlow<List<com.metrolist.innertube.models.PodcastItem>>(emptyList())
    val episodesForLater = MutableStateFlow<List<SongItem>>(emptyList())

    val allLocalItems = MutableStateFlow<List<LocalItem>>(emptyList())
    val allYtItems = MutableStateFlow<List<YTItem>>(emptyList())

    /** Songs by followed artists, so Speed Dial follows the user's taste instead of falling back to YouTube's generic home feed. */
    private val artistPicks = MutableStateFlow<List<YTItem>>(emptyList())

    val pinnedSpeedDialItems: StateFlow<List<SpeedDialItem>> =
        database.speedDialDao.getAll()
            .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Ids hidden from quick picks and speed dial after a long-press refresh; entries expire after 2 hours. */
    private val excludedIds: Flow<Set<String>> =
        context.dataStore.data
            .map { parseExcluded(it[HomeExcludedItemsKey], System.currentTimeMillis()).keys }
            .distinctUntilChanged()

    /** Every speed dial candidate in priority order; [homeFeed] trims it after removing items shown elsewhere. */
    private val speedDialPool: StateFlow<List<YTItem>> =
        combine(
            combine(database.speedDialDao.getAll(), artistPicks) { pinned, picks -> pinned to picks },
            keepListening,
            quickPicks,
            homePage,
            excludedIds,
        ) { (pinned, picks), keepListening, quick, home, excluded ->
            buildSpeedDialItems(
                pinned = pinned.map { it.toYTItem() },
                keepListening =
                    keepListening.orEmpty().mapNotNull { item ->
                        when (item) {
                            is Song ->
                                if (item.song.isVideo) null else SongItem(
                                    id = item.id,
                                    title = item.title,
                                    artists = item.artists.map { Artist(name = it.name, id = it.id) },
                                    thumbnail = item.thumbnailUrl ?: "",
                                    musicVideoType = MUSIC_VIDEO_TYPE_ATV,
                                )

                            is Album ->
                                AlbumItem(
                                    browseId = item.id,
                                    playlistId = item.album.playlistId ?: "",
                                    title = item.title,
                                    artists = item.artists.map { Artist(name = it.name, id = it.id) },
                                    year = item.album.year,
                                    thumbnail = item.thumbnailUrl ?: "",
                                )

                            is com.metrolist.music.db.entities.Artist ->
                                ArtistItem(
                                    id = item.id,
                                    title = item.title,
                                    thumbnail = item.thumbnailUrl,
                                    shuffleEndpoint = null,
                                    radioEndpoint = null,
                                )

                            else -> null
                        }
                    }.filterNot { it.id in excluded },
                quickPicks =
                    quick.orEmpty().filterNot { it.song.isVideo }.map { song ->
                        SongItem(
                            id = song.id,
                            title = song.title,
                            artists = song.artists.map { Artist(name = it.name, id = it.id) },
                            thumbnail = song.thumbnailUrl ?: "",
                            musicVideoType = MUSIC_VIDEO_TYPE_ATV,
                        )
                    }.filterNot { it.id in excluded },
                artistPicks = picks.filterNot { it.id in excluded },
                home = home?.sections.orEmpty().flatMap { it.items }.filterNot { it.id in excluded },
                limit = Int.MAX_VALUE,
            ).let { items ->
                // Videos stay off Speed Dial, except ones the user pinned there.
                val pinnedIds = pinned.map { it.id }.toSet()
                items.filter { it.id in pinnedIds || !it.isVideoForSpeedDial() }
            }
        }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private data class ListSources(
        val quickPicks: List<Song>?,
        val dailyDiscover: List<DailyDiscoverItem>?,
        val keepListening: List<LocalItem>?,
        val forgottenFavorites: List<Song>?,
        val similarRecommendations: List<SimilarRecommendation>?,
    )

    private data class OtherSources(
        val genreRecommendations: List<GenreRecommendation>?,
        val homePage: HomePage?,
        val chipActive: Boolean,
        val speedDialPool: List<YTItem>,
        val pinnedIds: Set<String>,
    )

    /** What the home screen shows, with every item appearing in only one section. */
    val homeFeed: StateFlow<HomeFeed> =
        combine(
            combine(quickPicks, dailyDiscover, keepListening, forgottenFavorites, similarRecommendations) {
                    quick, daily, keep, forgotten, similar,
                ->
                ListSources(quick, daily, keep, forgotten, similar)
            },
            combine(genreRecommendations, homePage, selectedChip, speedDialPool, pinnedSpeedDialItems) {
                    genre, home, chip, pool, pinned,
                ->
                OtherSources(genre, home, chip != null, pool, pinned.map { it.id }.toSet())
            },
            timeCapsule,
            newReleases,
            combine(timeOfDayPicks, artistPicks, excludedIds) { timeOfDay, picks, excluded ->
                timeOfDay?.filterNot { it.id in excluded } to
                    picks.filterIsInstance<SongItem>().filterNot { it.id in excluded }
            },
        ) { lists, others, capsule, releases, (timeOfDay, followed) ->
            dedupeHomeFeed(
                // Speed Dial isn't shown, so it must not hold items back from the other sections
                pinnedIds = emptySet(),
                quickPicks = lists.quickPicks,
                dailyDiscover = lists.dailyDiscover,
                keepListening = lists.keepListening,
                forgottenFavorites = lists.forgottenFavorites,
                genreRecommendations = others.genreRecommendations,
                similarRecommendations = lists.similarRecommendations,
                speedDialPool = emptyList(),
                homePage = others.homePage,
                chipActive = others.chipActive,
                timeCapsule = capsule,
                newReleases = releases,
                timeOfDayPicks = timeOfDay,
                followedPicks = followed,
            )
        }.stateIn(viewModelScope, SharingStarted.Lazily, HomeFeed())

    suspend fun getRandomItem(): YTItem? {
        try {
            isRandomizing.value = true
            // Visual feedback for the animation
            kotlinx.coroutines.delay(1000)

            val userSongs = mutableListOf<YTItem>()
            val otherSources = mutableListOf<YTItem>()

            quickPicks.value?.let { songs ->
                userSongs.addAll(songs.map { song ->
                    SongItem(
                        id = song.id,
                        title = song.title,
                        artists = song.artists.map { Artist(name = it.name, id = it.id) },
                        thumbnail = song.thumbnailUrl ?: "",
                        explicit = false
                    )
                })
            }

            keepListening.value?.let { items ->
                items.forEach { item ->
                    when (item) {
                        is Song -> userSongs.add(SongItem(
                            id = item.id,
                            title = item.title,
                            artists = item.artists.map { Artist(name = it.name, id = it.id) },
                            thumbnail = item.thumbnailUrl ?: "",
                            explicit = false
                        ))
                        is Album -> otherSources.add(AlbumItem(
                            browseId = item.id,
                            playlistId = item.album.playlistId ?: "",
                            title = item.title,
                            artists = item.artists.map { Artist(name = it.name, id = it.id) },
                            year = item.album.year,
                            thumbnail = item.thumbnailUrl ?: ""
                        ))
                        is com.metrolist.music.db.entities.Artist -> otherSources.add(ArtistItem(
                            id = item.id,
                            title = item.title,
                            thumbnail = item.thumbnailUrl,
                            shuffleEndpoint = null,
                            radioEndpoint = null
                        ))
                        else -> {}
                    }
                }
            }

            otherSources.addAll(allYtItems.value)

            // Probability: 80% User Songs, 20% Other Sources
            val item = if (userSongs.isNotEmpty() && (otherSources.isEmpty() || Random.nextFloat() < 0.8f)) {
                userSongs.distinctBy { it.id }.shuffled().firstOrNull()
            } else {
                otherSources.distinctBy { it.id }.shuffled().firstOrNull()
            } ?: userSongs.firstOrNull() ?: otherSources.firstOrNull()

            return item
        } finally {
            isRandomizing.value = false
        }
    }

    val accountName = MutableStateFlow("Guest")
    val accountImageUrl = MutableStateFlow<String?>(null)

    val showWrappedCard: StateFlow<Boolean> = context.dataStore.data.map { prefs ->
        val forceShow = prefs[ShowWrappedCardKey] ?: false
        val seen = prefs[WrappedSeenYearKey] == WrappedConstants.YEAR

        forceShow || (WrappedConstants.isSeason(LocalDate.now()) && !seen)
    }.stateIn(viewModelScope, SharingStarted.Lazily, false)

    val wrappedSeen: StateFlow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[WrappedSeenYearKey] == WrappedConstants.YEAR
    }.stateIn(viewModelScope, SharingStarted.Lazily, false)

    fun markWrappedAsSeen() {
        viewModelScope.launch(Dispatchers.IO) {
            context.safeDataStoreEdit {
                it[WrappedSeenYearKey] = WrappedConstants.YEAR
            }
        }
    }
    /** Removes songs, albums and artists the user marked "not interested" from everything already on the home screen. */
    private suspend fun applyBlocked(blocked: NotInterested.Blocked? = null) {
        val b = blocked ?: NotInterested.current(context)
        if (b.songs.isEmpty() && b.artists.isEmpty()) return
        quickPicks.value = quickPicks.value?.filterNot { b.blocks(it) }
        forgottenFavorites.value = forgottenFavorites.value?.filterNot { b.blocks(it) }
        timeCapsule.value = timeCapsule.value?.filterNot { b.blocks(it) }
        keepListening.value = keepListening.value?.filterNot { b.blocks(it) }
        timeOfDayPicks.value = timeOfDayPicks.value?.filterNot { b.blocks(it) }
        artistPicks.value = artistPicks.value.filterNot { it is SongItem && b.blocks(it) }
        dailyDiscover.value = dailyDiscover.value?.filterNot { b.blocks(it.seed) || b.blocks(it.recommendation) }
        similarRecommendations.value =
            similarRecommendations.value
                ?.filterNot { b.blocks(it.title) }
                ?.map { rec -> rec.copy(items = rec.items.filterNot { b.blocks(it) }) }
                ?.filter { it.items.isNotEmpty() }
        genreRecommendations.value =
            genreRecommendations.value
                ?.map { rec -> rec.copy(items = rec.items.filterNot { b.blocks(it) }) }
                ?.filter { it.items.isNotEmpty() }
    }

    private suspend fun getDailyDiscover() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val likedSongs = database.likedSongsByCreateDateAsc().first()
            .ifEmpty { getFollowedArtistSongs(hideVideoSongs, TasteProfile.artistScores(database)) }
        if (likedSongs.isEmpty()) return

        val seeds = likedSongs.shuffled().distinctBy { it.id }.take(5)
        
        // Use a synchronized list to collect results safely from concurrent coroutines
        val items = java.util.Collections.synchronizedList(mutableListOf<DailyDiscoverItem>())

        kotlinx.coroutines.coroutineScope {
            seeds.map { seed ->
                launch(Dispatchers.IO) {
                    val endpoint = YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                    if (endpoint != null) {
                        YouTube.related(endpoint).onSuccess { page ->
                            val recommendations = page.songs
                                .filter { item ->
                                    if (hideVideoSongs && item.isVideoSong) return@filter false
                                    if (item.explicit) return@filter false
                                    true
                                }
                                .shuffled()

                            // Simple check to avoid immediate duplicate of seed
                            val recommendation = recommendations.firstOrNull { rec ->
                                rec.id != seed.id
                            }

                            if (recommendation != null) {
                                items.add(
                                    DailyDiscoverItem(
                                        seed = seed,
                                        recommendation = recommendation,
                                        relatedEndpoint = endpoint
                                    )
                                )
                            }
                        }
                    }
                }
            }.forEach { it.join() }
        }
        
        // Final deduplication just in case multiple seeds recommended the same song
        dailyDiscover.value = items.toList().distinctBy { it.recommendation.id }.shuffled()
        applyBlocked()
    }

    /** Top songs of a few followed artists (favouring the ones listened to most), so quick picks reflect them even with no listening history. */
    private suspend fun getFollowedArtistSongs(
        hideVideoSongs: Boolean,
        artistScores: Map<String, Double>,
    ): List<Song> {
        val seeds = TasteProfile.pickWeighted(
            database.bookmarkedArtistEntitiesByNameAsc().filter { it.isYouTubeArtist },
            3,
        ) { artistScores[it.id] ?: 0.0 }

        return coroutineScope {
            seeds.map { seed ->
                async(Dispatchers.IO) {
                    val page = YouTube.artist(seed.id).getOrNull() ?: return@async emptyList<Song>()
                    page.sections.flatMap { it.items }
                        .filterIsInstance<SongItem>()
                        .filter { !hideVideoSongs || !it.isVideoSong }
                        .take(6)
                        .mapNotNull { songItem ->
                            database.insert(songItem.toMediaMetadata())
                            database.song(songItem.id).first()
                        }
                }
            }.awaitAll().flatten()
        }
    }

    /** Songs from the followed artists the user likes most, interleaved so no single artist fills Speed Dial. */
    private suspend fun getArtistPicks() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val blocked = NotInterested.current(context)
        val artistScores = TasteProfile.artistScores(database, blocked.artists)
        val seeds = TasteProfile.pickWeighted(
            database.bookmarkedArtistEntitiesByNameAsc().filter { it.isYouTubeArtist },
            6,
        ) { artistScores[it.id] ?: 0.0 }

        val perArtist = coroutineScope {
            seeds.map { seed ->
                async(Dispatchers.IO) {
                    YouTube.artist(seed.id).getOrNull()?.sections.orEmpty()
                        .flatMap { it.items }
                        .filterIsInstance<SongItem>()
                        .filter { (!hideExplicit || !it.explicit) && (!hideVideoSongs || !it.isVideoSong) }
                        .filterNot { blocked.blocks(it) }
                        .take(12)
                }
            }.awaitAll()
        }
        val rounds = perArtist.maxOfOrNull { it.size } ?: 0
        artistPicks.value = (0 until rounds).flatMap { i -> perArtist.mapNotNull { it.getOrNull(i) } }
    }

    private suspend fun getQuickPicks() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val excluded = excludedIds.first()
        when (quickPicksEnum.first()) {
            QuickPicks.QUICK_PICKS -> {
                val relatedSongs = database.quickPicks().first().filterVideoSongs(hideVideoSongs)
                val forgotten = database.forgottenFavorites().first().filterVideoSongs(hideVideoSongs).take(8)

                // Get similar songs from YouTube based on recent listening
                val recentSong = database.latestEvent().first()?.song
                val ytSimilarSongs = mutableListOf<Song>()

                if (recentSong != null) {
                    val endpoint = YouTube.next(WatchEndpoint(videoId = recentSong.id)).getOrNull()?.relatedEndpoint
                    if (endpoint != null) {
                        YouTube.related(endpoint).onSuccess { page ->
                            // Convert YouTube songs to local Song format if they exist in database
                            page.songs.take(10).forEach { ytSong ->
                                database.song(ytSong.id).first()?.let { localSong ->
                                    if (!hideVideoSongs || !localSong.song.isVideo) {
                                        ytSimilarSongs.add(localSong)
                                    }
                                }
                            }
                        }
                    }
                }

                val artistScores = TasteProfile.artistScores(database, NotInterested.current(context).artists)
                val followedSongs = getFollowedArtistSongs(hideVideoSongs, artistScores)

                // Combine all sources and remove duplicates, favouring artists the user likes
                val combined = TasteProfile.weightedOrder(
                    (followedSongs + relatedSongs + forgotten + ytSimilarSongs)
                        .filterNot { it.id in excluded }
                        .distinctBy { it.id },
                ) { song -> 1.0 + (song.artists.maxOfOrNull { artistScores[it.id] ?: 0.0 } ?: 0.0) }
                    .take(20)

                quickPicks.value = combined.ifEmpty { relatedSongs.filterNot { it.id in excluded }.shuffled().take(20) }
            }
            QuickPicks.LAST_LISTEN -> {
                val song = database.latestEvent().first()?.song
                if (song != null && database.hasRelatedSongs(song.id)) {
                    quickPicks.value = database.getRelatedSongs(song.id).first().filterVideoSongs(hideVideoSongs)
                        .filterNot { it.id in excluded }.shuffled().take(20)
                }
            }
        }
    }

    /** Songs for the one or two genres the user listens to most, found by searching YouTube for the genre. */
    private suspend fun getGenreRecommendations() {
        try {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val blocked = NotInterested.current(context)
            val artistScores = TasteProfile.artistScores(database, blocked.artists)
            if (artistScores.isEmpty()) return

            val topArtistIds = artistScores.entries.sortedByDescending { it.value }.take(12).map { it.key }
            val topGenres =
                GenreTaste.genreScores(artistScores, GenreTaste.genresFor(context, topArtistIds))
                    .take(2)
                    .map { it.first }
            if (topGenres.isEmpty()) return

            val knownArtists = topArtistIds.toSet()
            genreRecommendations.value =
                topGenres.mapNotNull { genre ->
                    val items =
                        YouTube.search("$genre songs", YouTube.SearchFilter.FILTER_SONG).getOrNull()?.items
                            .orEmpty()
                            .filterExplicit(hideExplicit)
                            .filterVideoSongs(hideVideoSongs)
                            .filterNot { blocked.blocks(it) }
                            .shuffled()
                            // Songs by artists the user doesn't already listen to go first, so this section is for discovery
                            .sortedBy { item -> if (item is SongItem && item.artists.all { artist -> artist.id?.let { it in knownArtists } == true }) 1 else 0 }
                            .take(12)
                    if (items.isEmpty()) null else GenreRecommendation(genre, items)
                }
        } catch (e: Exception) {
            reportException(e)
        }
    }

    private suspend fun getCommunityPlaylists() {
        val fromTimeStamp = LocalDateTime.now().minusWeeks(4)
        val artistScores = TasteProfile.artistScores(database, NotInterested.current(context).artists)
        val artistSeeds = TasteProfile.pickWeighted(
            (
                database.artistsBookmarkedByNameAsc().first() +
                    database.mostPlayedArtists(fromTimeStamp, limit = 10).first()
                ).filter { it.artist.isYouTubeArtist }.distinctBy { it.id },
            5,
        ) { artistScores[it.id] ?: 0.0 }
        val songSeeds = database.mostPlayedSongs(fromTimeStamp = fromTimeStamp, limit = 5, offset = 0, toTimeStamp = LocalDateTime.now()).first()
            .shuffled().take(2)

        val candidatePlaylists = java.util.Collections.synchronizedList(mutableListOf<PlaylistItem>())

        kotlinx.coroutines.coroutineScope {
            artistSeeds.map { seed ->
                launch(Dispatchers.IO) {
                    YouTube.artist(seed.id).onSuccess { page ->
                        page.sections.forEach { section ->
                            section.items.filterIsInstance<PlaylistItem>().forEach { playlist ->
                                if (playlist.author?.name != "YouTube Music" && 
                                    playlist.author?.name != "YouTube" && 
                                    playlist.author?.name != "Playlist" &&
                                    playlist.author?.name != seed.artist.name &&
                                    !playlist.id.startsWith("RD") &&
                                    !playlist.id.startsWith("OLAK")
                                ) {
                                    candidatePlaylists.add(playlist)
                                }
                            }
                        }
                    }
                }
            }
            
            songSeeds.map { seed ->
                launch(Dispatchers.IO) {
                    val endpoint = YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                    if (endpoint != null) {
                        YouTube.related(endpoint).onSuccess { page ->
                            page.playlists.forEach { playlist ->
                                if (playlist.author?.name != "YouTube Music" && 
                                    playlist.author?.name != "YouTube" && 
                                    playlist.author?.name != "Playlist" &&
                                    !playlist.id.startsWith("RD") &&
                                    !playlist.id.startsWith("OLAK")
                                ) {
                                    candidatePlaylists.add(playlist)
                                }
                            }
                        }
                    }
                }
            }
        }

        val uniqueCandidates = candidatePlaylists.distinctBy { it.id }.shuffled().take(5)

        val playlists = java.util.Collections.synchronizedList(mutableListOf<CommunityPlaylistItem>())

        kotlinx.coroutines.coroutineScope {
            uniqueCandidates.map { playlist ->
                launch(Dispatchers.IO) {
                    YouTube.playlist(playlist.id).onSuccess { page ->
                        val songs = page.songs.take(10)
                        if (songs.isNotEmpty()) {
                            // Use song count from the playlist page if available, otherwise use original
                            val songCountText = page.playlist.songCountText ?: playlist.songCountText
                            val updatedPlaylist = playlist.copy(songCountText = songCountText)
                            playlists.add(CommunityPlaylistItem(updatedPlaylist, songs))
                        }
                    }
                }
            }.forEach { it.join() }
        }

        communityPlaylists.value = playlists.shuffled()
    }

    // Serialised so a reload started after onboarding can't be overwritten by the slower first load.
    private val loadMutex = Mutex()

    private suspend fun load() {
        loadMutex.withLock {
            try {
                loadInner()
            } finally {
                isLoading.value = false
            }
        }
    }

    private suspend fun loadTimeCapsule(hideVideoSongs: Boolean) {
        val capsule = database.findTimeCapsule(hideVideoSongs)
        capsule?.let { timeCapsuleYearsAgo.value = it.yearsAgo }
        timeCapsule.value = capsule?.songs
    }

    private suspend fun loadInner() {
        isLoading.value = true
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
        val fromTimeStamp = LocalDateTime.now().minusWeeks(2)
        val blocked = NotInterested.current(context)

        // Phase 1: Load essential sections in parallel — local DB (fast) + YouTube home page.
        // isLoading is set to false as soon as all Phase 1 tasks complete so the UI appears quickly.
        coroutineScope {
            launch(Dispatchers.IO) { getQuickPicks() }

            launch(Dispatchers.IO) { getArtistPicks() }

            launch(Dispatchers.IO) { weekStats.value = loadWeekStats(database) }

            launch(Dispatchers.IO) { loadTimeOfDay() }

            launch(Dispatchers.IO) {
                forgottenFavorites.value = database.forgottenFavorites().first()
                    .filterVideoSongs(hideVideoSongs).shuffled().take(20)
            }

            launch(Dispatchers.IO) { loadTimeCapsule(hideVideoSongs) }

            launch(Dispatchers.IO) {
                val songs = database.mostPlayedSongs(fromTimeStamp = fromTimeStamp, limit = 15, offset = 5, toTimeStamp = LocalDateTime.now()).first()
                    .filterVideoSongs(hideVideoSongs).shuffled().take(10)
                val albums = database.mostPlayedAlbums(fromTimeStamp, limit = 8, offset = 2).first()
                    .filter { it.album.thumbnailUrl != null }.shuffled().take(5)
                val artists = database.mostPlayedArtists(fromTimeStamp).first()
                    .filter { it.artist.isYouTubeArtist && it.artist.thumbnailUrl != null }.shuffled().take(5)
                keepListening.value = (songs + albums + artists).shuffled()
            }

            launch(Dispatchers.IO) {
                YouTube.home().onSuccess { page ->
                    homePage.value = page.copy(
                        sections = page.sections.mapNotNull { section ->
                            val filtered = section.items
                                .filterOutNulls()
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .filterYoutubeShorts(hideYoutubeShorts)
                                .filterNot { blocked.blocks(it) }
                            if (filtered.isEmpty()) null else section.copy(items = filtered)
                        }
                    )
                }.onFailure { reportException(it) }
            }

            if (YouTube.cookie != null) {
                launch(Dispatchers.IO) { loadAccountInfo() }
                launch(Dispatchers.IO) { loadAccountPlaylists() }
            }
        }

        applyBlocked(blocked)
        allLocalItems.value = (quickPicks.value.orEmpty() + forgottenFavorites.value.orEmpty() + keepListening.value.orEmpty())
            .filter { it is Song || it is Album }
        isLoading.value = false

        // Phase 2: Heavy multi-request operations — run in background without blocking the UI.
        viewModelScope.launch(Dispatchers.IO) { getDailyDiscover() }

        viewModelScope.launch(Dispatchers.IO) { getCommunityPlaylists() }

        viewModelScope.launch(Dispatchers.IO) {
            newReleases.value =
                fetchFollowedArtistReleases(database, maxArtists = 8)
                    .filter { !hideExplicit || !it.explicit }
                    .filterNot { blocked.blocks(it) }
                    .take(20)
                    .takeIf { it.isNotEmpty() }
        }

        viewModelScope.launch(Dispatchers.IO) { getGenreRecommendations() }

        viewModelScope.launch(Dispatchers.IO) {
            YouTube.explore().onSuccess { page ->
                explorePage.value = page.copy(
                    newReleaseAlbums = page.newReleaseAlbums.filterOutNulls().filterExplicit(hideExplicit),
                    moodAndGenres = page.moodAndGenres.filterOutNulls()
                )
            }.onFailure { reportException(it) }
        }

        viewModelScope.launch(Dispatchers.IO) {
            val artistScores = TasteProfile.artistScores(database, NotInterested.current(context).artists)
            val artistRecommendations = TasteProfile.pickWeighted(
                (
                    database.artistsBookmarkedByNameAsc().first() +
                        database.mostPlayedArtists(fromTimeStamp, limit = 15).first()
                    ).filter { it.artist.isYouTubeArtist }.distinctBy { it.id },
                6,
            ) { artistScores[it.id] ?: 0.0 }
                .mapNotNull {
                    val items = mutableListOf<YTItem>()
                    YouTube.artist(it.id).onSuccess { page ->
                        page.sections.takeLast(3).forEach { section -> items += section.items }
                    }
                    SimilarRecommendation(
                        title = it,
                        items = items
                            .distinctBy { item -> item.id }
                            .filterExplicit(hideExplicit)
                            .filterVideoSongs(hideVideoSongs)
                            .shuffled().take(12)
                            .ifEmpty { return@mapNotNull null }
                    )
                }

            val songRecommendations = database.mostPlayedSongs(fromTimeStamp = fromTimeStamp, limit = 15, offset = 0, toTimeStamp = LocalDateTime.now()).first()
                .filter { it.album != null }
                .shuffled().take(3)
                .mapNotNull { song ->
                    val endpoint = YouTube.next(WatchEndpoint(videoId = song.id)).getOrNull()?.relatedEndpoint
                        ?: return@mapNotNull null
                    val page = YouTube.related(endpoint).getOrNull() ?: return@mapNotNull null
                    SimilarRecommendation(
                        title = song,
                        items = (page.songs.shuffled().take(10) +
                                page.albums.shuffled().take(5) +
                                page.artists.shuffled().take(3) +
                                page.playlists.shuffled().take(3))
                            .distinctBy { it.id }
                            .filterExplicit(hideExplicit)
                            .filterVideoSongs(hideVideoSongs)
                            .shuffled()
                            .ifEmpty { return@mapNotNull null }
                    )
                }

            val albumRecommendations = database.mostPlayedAlbums(fromTimeStamp, limit = 10).first()
                .filter { it.album.thumbnailUrl != null }
                .shuffled().take(2)
                .mapNotNull { album ->
                    val items = mutableListOf<YTItem>()
                    YouTube.album(album.id).onSuccess { page ->
                        page.otherVersions.let { items += it }
                    }
                    album.artists.firstOrNull()?.id?.let { artistId ->
                        YouTube.artist(artistId).onSuccess { page ->
                            page.sections.lastOrNull()?.items?.let { items += it }
                        }
                    }
                    SimilarRecommendation(
                        title = album,
                        items = items
                            .distinctBy { it.id }
                            .filterExplicit(hideExplicit)
                            .filterVideoSongs(hideVideoSongs)
                            .shuffled().take(10)
                            .ifEmpty { return@mapNotNull null }
                    )
                }

            // Sections seeded by what the user likes most come first, with some randomness so the home screen stays fresh
            similarRecommendations.value =
                TasteProfile.weightedOrder(artistRecommendations + songRecommendations + albumRecommendations) {
                    1.0 + TasteProfile.seedScore(it.title, artistScores)
                }
            applyBlocked()
            allYtItems.value = similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                    homePage.value?.sections?.flatMap { it.items }.orEmpty()
        }
    }

    private val _isLoadingMore = MutableStateFlow(false)
    fun loadMoreYouTubeItems(continuation: String?) {
        if (continuation == null || _isLoadingMore.value) return
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)

        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingMore.value = true
            val nextSections = YouTube.home(continuation).getOrNull() ?: run {
                _isLoadingMore.value = false
                return@launch
            }

            homePage.value = nextSections.copy(
                chips = homePage.value?.chips,
                sections = (homePage.value?.sections.orEmpty() + nextSections.sections).mapNotNull { section ->
                    val filteredItems = section.items
                        .filterOutNulls()
                        .filterExplicit(hideExplicit)
                        .filterVideoSongs(hideVideoSongs)
                        .filterYoutubeShorts(hideYoutubeShorts)
                    if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
                }
            )
            _isLoadingMore.value = false
        }
    }

    fun toggleChip(chip: HomePage.Chip?) {
        if (chip == null || chip == selectedChip.value && previousHomePage.value != null) {
            homePage.value = previousHomePage.value
            previousHomePage.value = null
            selectedChip.value = null
            return
        }

        if (selectedChip.value == null) {
            previousHomePage.value = homePage.value
        }

        viewModelScope.launch(Dispatchers.IO) {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
            val nextSections = YouTube.home(params = chip.endpoint?.params).getOrNull() ?: return@launch

            homePage.value = nextSections.copy(
                chips = homePage.value?.chips,
                sections = nextSections.sections.mapNotNull { section ->
                    section.copy(items = section.items.filterOutNulls().filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts))
                }
            )
            selectedChip.value = chip

            // Fetch podcast-specific data when podcasts chip is selected
            if (chip.title.contains("Podcast", ignoreCase = true)) {
                fetchPodcastData()
            }
        }
    }

    private suspend fun fetchPodcastData() {
        // Fetch saved podcast shows from official API
        YouTube.savedPodcastShows().onSuccess { shows ->
            savedPodcastShows.value = shows.filterOutNulls()
        }.onFailure {
            reportException(it)
        }

        // Fetch episodes for later from official API
        YouTube.episodesForLater().onSuccess { episodes ->
            episodesForLater.value = episodes.filterOutNulls()
        }.onFailure {
            reportException(it)
        }
    }

    private suspend fun loadAccountInfo() {
        YouTube.accountInfo().onSuccess { info ->
            accountName.value = info.name
            accountImageUrl.value = info.thumbnailUrl
        }.onFailure {
            reportException(it)
        }
    }

    private suspend fun loadAccountPlaylists() {
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
        YouTube.library("FEmusic_liked_playlists").completed().onSuccess {
            accountPlaylists.value = it.items.filterIsInstance<PlaylistItem>()
                .filterOutNulls()
                .filterNot { it.id == "SE" }
                .filterYoutubeShorts(hideYoutubeShorts)
        }.onFailure {
            reportException(it)
        }
    }

    /**
     * Safely filters out null items from a list whose type says non-null
     * but may contain nulls at runtime due to JSON parsing.
     */
    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> List<T>.filterOutNulls(): List<T> =
        (this as List<T?>).filterNotNull()

    fun refresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        viewModelScope.launch(Dispatchers.IO) {
            // If a chip is selected, reload the chip's content instead of the default home
            val currentChip = selectedChip.value
            if (currentChip != null) {
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
                val nextSections = YouTube.home(params = currentChip.endpoint?.params).getOrNull()
                if (nextSections != null) {
                    homePage.value = nextSections.copy(
                        chips = homePage.value?.chips,
                        sections = nextSections.sections.mapNotNull { section ->
                            section.copy(items = section.items.filterOutNulls().filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts))
                        }
                    )
                }
            } else {
                load()
            }
            isRefreshing.value = false
        }
        // Run sync when user manually refreshes
        viewModelScope.launch(Dispatchers.IO) {
            syncUtils.tryAutoSync()
        }
    }

    /**
     * Hides everything currently in quick picks and speed dial (except pinned speed dial items)
     * for 2 hours and reloads the home screen so other songs take their place.
     */
    fun refreshWithoutCurrentPicks() {
        if (isRefreshing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            val pinnedIds = database.speedDialDao.getAll().first().map { it.id }.toSet()
            val shownFeed = homeFeed.value
            val shownIds =
                shownFeed.quickPicks.orEmpty().map { it.id } +
                    shownFeed.speedDialItems.map { it.id }.filterNot { it in pinnedIds }
            val now = System.currentTimeMillis()
            context.safeDataStoreEdit { prefs ->
                val active = parseExcluded(prefs[HomeExcludedItemsKey], now).toMutableMap()
                shownIds.forEach { active[it] = now + EXCLUSION_DURATION_MS }
                prefs[HomeExcludedItemsKey] = active.entries.joinToString(",") { "${it.key}|${it.value}" }
            }
            refresh()
        }
    }

    private var onboardingReloadJob: Job? = null

    /**
     * Reloads home when onboarding saves the user's choices. Unlike [refresh] it waits for a running
     * refresh instead of being dropped, and for signed-in users it reloads once more after the
     * library sync it kicks off has finished, so home is complete without a manual pull-to-refresh.
     */
    fun refreshAfterOnboarding() {
        onboardingReloadJob?.cancel()
        onboardingReloadJob = viewModelScope.launch(Dispatchers.IO) {
            isRefreshing.first { !it }
            isRefreshing.value = true
            try {
                syncUtils.tryAutoSync()
                load()
            } finally {
                isRefreshing.value = false
            }

            val cookie = context.dataStore.get(InnerTubeCookieKey, "")
            if ("SAPISID" in parseCookieString(cookie)) {
                withTimeoutOrNull(ONBOARDING_SYNC_WAIT_MS) { syncUtils.awaitIdle() }
                load()
            }
        }
    }

    /** Brings back everything hidden by [refreshWithoutCurrentPicks] and reloads the home screen. */
    fun restoreHiddenPicks() {
        if (isRefreshing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            context.safeDataStoreEdit { it.remove(HomeExcludedItemsKey) }
            refresh()
        }
    }

    override fun onCleared() {
        super.onCleared()
        wrappedManager.dispose()
    }

    init {
        // Hide things right away when the user taps "not interested" in a menu
        viewModelScope.launch(Dispatchers.IO) {
            NotInterested.flow(context).collect { applyBlocked(it) }
        }
        viewModelScope.launch {
            kotlinx.coroutines.delay(20_000)
            isLoading.value = false
        }
        // Run sync in separate coroutine with cooldown to avoid blocking UI
        viewModelScope.launch(Dispatchers.IO) {
            syncUtils.tryAutoSync()
        }

        var wasOffline = !networkConnectivity.networkStatus.value
        viewModelScope.launch(Dispatchers.IO) {
            networkConnectivity.networkStatus.collect { isConnected ->
                if (!isConnected) {
                    wasOffline = true
                } else if (wasOffline) {
                    wasOffline = false
                    refresh()
                }
            }
        }

        // Prepare wrapped data in background
        viewModelScope.launch(Dispatchers.IO) {
            showWrappedCard.collect { shouldShow ->
                if (shouldShow && !wrappedManager.state.value.isDataReady) {
                    try {
                        wrappedManager.prepare()
                        val state = wrappedManager.state.first { it.isDataReady }
                        val trackMap = state.trackMap
                        if (trackMap.isNotEmpty()) {
                            val firstTrackId = trackMap.entries.first().value
                            wrappedAudioService.prepareTrack(firstTrackId)
                        }
                    } catch (e: Exception) {
                        reportException(e)
                    }
                }
            }
        }

        // Listen for cookie changes and reload account data
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[InnerTubeCookieKey] to it[AccountNameKey] }
                .distinctUntilChanged()
                .collect { (cookie, savedAccountName) ->
                    if (!cookie.isNullOrEmpty()) {
                        YouTube.cookie = cookie
                        accountName.value = savedAccountName.orEmpty().ifBlank { "Guest" }
                        loadAccountInfo()
                    } else {
                        accountName.value = "Guest"
                        accountImageUrl.value = null
                        accountPlaylists.value = null
                    }
                }
        }

        // Listen for HideYoutubeShorts preference changes and reload account playlists instantly
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[HideYoutubeShortsKey] ?: false }
                .distinctUntilChanged()
                .collect {
                    if (YouTube.cookie != null && accountPlaylists.value != null) {
                        loadAccountPlaylists()
                    }
                }
        }
    }

    /** Changes every 2 hours, and also when the part of the day changes. */
    private fun timeOfDayKey(): Pair<Long, DayPart> {
        val now = LocalDateTime.now()
        return (now.toLocalDate().toEpochDay() * 12 + now.hour / 2) to DayPart.of(now.hour)
    }

    private suspend fun loadTimeOfDay() {
        val (slot, part) = timeOfDayKey()
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val blocked = NotInterested.current(context)
        val songs = loadTimeOfDaySongs(database, part)
            .filterVideoSongs(hideVideoSongs)
            .filterNot { blocked.blocks(it) }
            // Seeded by the slot, so the picks stay put for 2 hours and then change
            .shuffled(Random(slot))
        dayPart.value = part
        timeOfDayPicks.value = songs
    }

    init {
        // Checked every minute, because one long delay drifts while the phone sleeps
        viewModelScope.launch(Dispatchers.IO) {
            var shown = timeOfDayKey()
            while (true) {
                delay(60_000)
                val key = timeOfDayKey()
                if (key != shown) {
                    shown = key
                    loadTimeOfDay()
                }
            }
        }
    }

    private var isHomeDataLoaded = false

    fun loadHomeData() {
        if (isHomeDataLoaded) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cookie = context.dataStore.data
                    .map { it[InnerTubeCookieKey] }
                    .distinctUntilChanged()
                    .first()

                if (!cookie.isNullOrEmpty()) {
                    YouTube.cookie = cookie
                }

                isHomeDataLoaded = true
                load()
            } catch (e: Exception) {
                isHomeDataLoaded = false
                Timber.e(e, "Failed to load home data")
            }
        }
    }
}
