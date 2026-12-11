package com.metrolist.music.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.font.FontWeight

enum class ListTitleWeight(val fontWeight: FontWeight) {
    SLIM(FontWeight.Light),
    NORMAL(FontWeight.Normal),
    SEMI_BOLD(FontWeight.SemiBold),
    BOLD(FontWeight.Bold),
    EXTRA_BOLD(FontWeight.ExtraBold),
}

val LocalListTitleWeight = compositionLocalOf { ListTitleWeight.SEMI_BOLD }
