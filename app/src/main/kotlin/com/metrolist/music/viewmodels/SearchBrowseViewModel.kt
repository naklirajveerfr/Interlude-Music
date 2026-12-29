package com.metrolist.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.pages.MoodAndGenres
import com.metrolist.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

// Lives as long as the app, so the search cards can be loaded before the search screen is opened.
object SearchBrowseCache {
    // null while loading
    val sections = MutableStateFlow<List<MoodAndGenres>?>(null)
    val covers = MutableStateFlow<Map<String, String>>(emptyMap())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requested = ConcurrentHashMap.newKeySet<String>()
    private val limit = Semaphore(4)
    private val sectionsLock = Mutex()
    private var loadedLocale: Any? = null

    fun load(context: Context) {
        scope.launch {
            sectionsLock.withLock {
                // Fetch again only if the last try failed or the content language or country changed.
                val locale = YouTube.locale
                if (sections.value.isNullOrEmpty() || loadedLocale != locale) {
                    YouTube
                        .moodAndGenres()
                        .onSuccess {
                            sections.value = it
                            loadedLocale = locale
                        }.onFailure {
                            if (sections.value == null) sections.value = emptyList()
                            reportException(it)
                        }
                }
            }
            sections.value?.forEach { section ->
                section.items.forEach { loadCover(context, it) }
            }
        }
    }

    // Moods have no artwork of their own, so borrow the first cover inside each one.
    fun loadCover(
        context: Context,
        item: MoodAndGenres.Item,
    ) {
        if (!requested.add(item.coverKey)) return
        scope.launch {
            limit.withPermit {
                YouTube
                    .browse(item.endpoint.browseId, item.endpoint.params)
                    .onSuccess { result ->
                        val url =
                            result.items
                                .asSequence()
                                .flatMap { it.items.asSequence() }
                                .firstNotNullOfOrNull { it.thumbnail }
                        covers.update { it + (item.coverKey to url.orEmpty()) }
                        // Download the picture now so it is already cached when the card is shown.
                        if (url != null) {
                            SingletonImageLoader.get(context).enqueue(
                                ImageRequest
                                    .Builder(context)
                                    .data(url)
                                    .size(384)
                                    .build(),
                            )
                        }
                    }.onFailure {
                        requested.remove(item.coverKey)
                        covers.update { it + (item.coverKey to "") }
                        reportException(it)
                    }
            }
        }
    }
}

@HiltViewModel
class SearchBrowseViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val sections = SearchBrowseCache.sections
    val covers = SearchBrowseCache.covers

    init {
        SearchBrowseCache.load(context)
    }

    fun loadCover(item: MoodAndGenres.Item) = SearchBrowseCache.loadCover(context, item)
}

val MoodAndGenres.Item.coverKey: String
    get() = "${endpoint.browseId}_${endpoint.params}"
