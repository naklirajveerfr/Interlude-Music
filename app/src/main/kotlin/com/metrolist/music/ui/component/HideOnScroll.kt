/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

// Turns hidden when the page is scrolled down and back when it is scrolled up. It never uses up any scroll.
class HideOnScrollState(
    private val threshold: Float,
) : NestedScrollConnection {
    var hidden by mutableStateOf(false)
        private set
    private var travelled = 0f
    var canHide: () -> Boolean = { true }

    fun show() {
        travelled = 0f
        hidden = false
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (!canHide()) return Offset.Zero
        // Leftover downward drag at the top of a page also brings the bar back.
        val moved = if (consumed.y != 0f) consumed.y else available.y.coerceAtLeast(0f)
        if (moved != 0f) {
            // Changing direction starts the count again, so tiny wobbles don't toggle the bar.
            if (moved > 0f != travelled > 0f) travelled = 0f
            travelled += moved
            if (travelled < -threshold) hidden = true
            if (travelled > threshold) hidden = false
        }
        return Offset.Zero
    }
}
