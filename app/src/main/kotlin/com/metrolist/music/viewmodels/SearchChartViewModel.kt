package com.metrolist.music.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

private const val GLOBAL_CHART = "ZZ"
const val CHART_SIZE = 8

data class SearchChart(
    val playlistId: String,
    val songs: List<SongItem>,
)

@HiltViewModel
class SearchChartViewModel
@Inject
constructor() : ViewModel() {
    // null while loading
    private val _chart = MutableStateFlow<SearchChart?>(null)
    val chart = _chart.asStateFlow()

    init {
        viewModelScope.launch {
            _chart.value =
                runCatching {
                    val playlistId = withContext(Dispatchers.IO) { chartPlaylistId(GLOBAL_CHART) }
                    val songs = YouTube.playlist(playlistId).getOrThrow().songs
                    SearchChart(playlistId, songs.distinctBy { it.id }.take(CHART_SIZE))
                }.onFailure {
                    reportException(it)
                }.getOrDefault(SearchChart("", emptyList()))
        }
    }

    // The shared client cannot pick a chart country, so ask for the charts page directly.
    private fun chartPlaylistId(code: String): String {
        val version = "1." + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".01.00"
        val client =
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", version)
                .put("hl", "en")
                .put("gl", YouTube.locale.gl)
        val body =
            JSONObject()
                .put("context", JSONObject().put("client", client))
                .put("browseId", "FEmusic_charts")
                .put("formData", JSONObject().put("selectedValues", JSONArray().put(code)))
        val request =
            Request
                .Builder()
                .url("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false")
                .header("Origin", "https://music.youtube.com")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

        OkHttpClient
            .Builder()
            .proxy(YouTube.proxy)
            .build()
            .newCall(request)
            .execute()
            .use { response ->
                check(response.isSuccessful) { "Charts request failed: ${response.code}" }
                return findPlaylistId(JSONObject(response.body!!.string()))
                    ?: error("No chart playlist for $code")
            }
    }

    // First playlist card on the page
    private fun findPlaylistId(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val id =
                    node
                        .optJSONObject("musicTwoRowItemRenderer")
                        ?.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")
                        ?.optString("browseId")
                if (id != null && id.startsWith("VL")) return id.removePrefix("VL")
                for (key in node.keys()) {
                    findPlaylistId(node.opt(key))?.let { return it }
                }
            }

            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findPlaylistId(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }
}
