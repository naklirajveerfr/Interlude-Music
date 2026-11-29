package com.metrolist.music.video

private const val NEAR_BLACK = 24

/**
 * The colours a small video frame would cast around itself: the average of the top half of each column, left
 * to right, followed by the same for the bottom half. Near-black pixels are left out, so black bars built into
 * a video do not dim its light; a part with nothing else in it comes out black.
 */
fun ambientColors(pixels: IntArray, width: Int, height: Int, columns: Int): IntArray =
    IntArray(columns * 2) { part ->
        val column = part % columns
        val rows = if (part < columns) 0 until height / 2 else height / 2 until height
        var red = 0
        var green = 0
        var blue = 0
        var count = 0
        for (y in rows) {
            for (x in width * column / columns until width * (column + 1) / columns) {
                val pixel = pixels[y * width + x]
                val r = pixel shr 16 and 0xFF
                val g = pixel shr 8 and 0xFF
                val b = pixel and 0xFF
                if (maxOf(r, g, b) < NEAR_BLACK) continue
                red += r
                green += g
                blue += b
                count++
            }
        }
        val divisor = maxOf(count, 1)
        (0xFF shl 24) or (red / divisor shl 16) or (green / divisor shl 8) or (blue / divisor)
    }
