/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen

// Where the screen was last touched, so popups can open from there.
object LastTouch {
    var position: Offset = Offset.Unspecified
}

// For content in its own window (like bottom sheets), which the activity's touch events don't cover.
fun Modifier.recordTouch(): Modifier =
    composed {
        val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
        onGloballyPositioned { coordinates.value = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val change =
                            awaitPointerEvent(PointerEventPass.Initial)
                                .changes
                                .firstOrNull { it.changedToDownIgnoreConsumed() }
                                ?: continue
                        val layout = coordinates.value?.takeIf { it.isAttached } ?: continue
                        LastTouch.position = layout.positionOnScreen() + change.position
                    }
                }
            }
    }
