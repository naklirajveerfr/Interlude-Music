package com.metrolist.music.video

import kotlin.math.abs

data class VideoCandidate(
    val id: String,
    val title: String,
    val artists: List<String>,
    val durationSec: Int?,
    val isOfficial: Boolean,
)

/** Orders search results by how likely they are to be the song's music video. Audio matching has the final say. */
object VideoCandidates {
    private val notAVideo =
        setOf("lyric", "lyrics", "lyrical", "audio", "karaoke", "reaction", "status", "teaser", "trailer", "visualizer", "visualiser", "jukebox")
    private val otherVersion =
        setOf("cover", "instrumental", "slowed", "reverb", "sped", "lofi", "remix", "mashup", "live", "8d", "dance", "tutorial")
    // "Song - Remastered 2011" and "Song feat. X" are still just "Song" in a video's title.
    private val suffix = Regex("""(\s[-–|]\s.*\b(remaster(ed)?|version|from|edit|mono|stereo)\b.*|\s(feat|ft)\.?\s.*)$""", RegexOption.IGNORE_CASE)
    private val brackets = Regex("""\([^)]*\)|\[[^]]*]""")
    // Marks (\p{M}) must stay, or Hindi and Punjabi words fall apart at their vowel signs.
    private val separators = Regex("""[^\p{L}\p{M}\p{N}]+""")

    private fun words(text: String): List<String> = text.lowercase().split(separators).filter { it.isNotEmpty() }

    fun rank(
        title: String,
        artists: List<String>,
        durationSec: Int,
        candidates: List<VideoCandidate>,
    ): List<VideoCandidate> {
        val plain = title.replace(brackets, " ").replace(suffix, "")
        val titleWords = words(plain).ifEmpty { words(title) }
        if (titleWords.isEmpty()) return emptyList()
        val ownWords = words(title).toSet()
        val artistWords = artists.map(::words).filter { it.isNotEmpty() }

        return candidates
            .mapNotNull { candidate ->
                val found = words(candidate.title).toSet()
                val titleShare = titleWords.count { it in found }.toFloat() / titleWords.size
                if (titleShare < 0.6f) return@mapNotNull null
                val extra = found - ownWords
                if (extra.any { it in notAVideo }) return@mapNotNull null
                val length = candidate.durationSec
                if (durationSec > 0 && length != null && (length < durationSec * 0.7 || length > durationSec + 300)) {
                    return@mapNotNull null
                }
                val everywhere = found + candidate.artists.flatMap(::words)
                var score = titleShare * 3f
                if (artistWords.any { name -> name.all { it in everywhere } }) score += 3f
                if (candidate.isOfficial) score += 3f
                if ("official" in found) score += 1f
                if ("video" in found) score += 1f
                score -= 4f * extra.count { it in otherVersion }
                if (durationSec > 0 && length != null) score -= abs(length - durationSec) / 120f
                candidate to score
            }.filter { it.second > 0f }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}
