/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.lyrics

object LyricsProviderRegistry {
    private val providerMap = mapOf(
        "BetterLyrics" to BetterLyricsProvider,
        "Paxsenix" to PaxsenixLyricsProvider,
        "LrcLib" to LrcLibLyricsProvider,
        "SimpMusic" to SimpMusicLyricsProvider,
        "KuGou" to KuGouLyricsProvider,
        "Musixmatch" to MusixmatchLyricsProvider,
        "LyricsPlus" to LyricsPlusProvider,
        "Zemer" to ZemerLyricsProvider,
        "YouTubeSubtitle" to YouTubeSubtitleLyricsProvider,
        "YouTube" to YouTubeLyricsProvider,
    )

    val providerNames = providerMap.keys.toList()

    fun getProviderByName(name: String): LyricsProvider? = providerMap[name]

    fun getProviderName(provider: LyricsProvider): String? =
        providerMap.entries.find { it.value == provider }?.key

    fun getDefaultProviderOrder(): List<String> = listOf(
        "BetterLyrics",
        "Paxsenix",
        "LyricsPlus",
        "LrcLib",
        "KuGou",
        "SimpMusic",
        "Zemer",
        "Musixmatch",
        "YouTubeSubtitle",
        "YouTube",
    )
}
