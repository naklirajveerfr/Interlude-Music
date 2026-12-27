package com.metrolist.music.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.pages.MoodAndGenres
import com.metrolist.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

@HiltViewModel
class SearchBrowseViewModel
@Inject
constructor() : ViewModel() {
    // null while loading
    val sections = MutableStateFlow<List<MoodAndGenres>?>(null)
    val covers = MutableStateFlow<Map<String, String>>(emptyMap())

    private val requested = mutableSetOf<String>()
    private val limit = Semaphore(4)

    init {
        viewModelScope.launch {
            YouTube
                .moodAndGenres()
                .onSuccess { sections.value = it }
                .onFailure {
                    sections.value = emptyList()
                    reportException(it)
                }
        }
    }

    // Moods have no artwork of their own, so borrow the first cover inside each one.
    fun loadCover(item: MoodAndGenres.Item) {
        if (!requested.add(item.coverKey)) return
        viewModelScope.launch {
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
                    }.onFailure {
                        requested.remove(item.coverKey)
                        covers.update { it + (item.coverKey to "") }
                        reportException(it)
                    }
            }
        }
    }
}

val MoodAndGenres.Item.coverKey: String
    get() = "${endpoint.browseId}_${endpoint.params}"
