package com.example.mosque

/**
 * Walks over a square of [n] by [n] pixels, one tile at a time, row by row. The tile may be asked for in another
 * size at any moment, but a row keeps the size it began with: otherwise its last tile would decide
 * how far to go down, and the lower part of the tiles before it would never be drawn.
 */
internal class Tiles(private val n: Int) {
    var x = 0; private set
    var y = 0; private set
    private var side = 0
    val width get() = minOf(side, n - x)
    val height get() = minOf(side, n - y)

    /** Before drawing: the tile to draw is at [x], [y]. */
    fun size(wanted: Int) { if (x == 0) side = wanted }

    /** After drawing. True when the whole square is done, and the walk is back at its start. */
    fun next(): Boolean {
        x += side
        if (x >= n) { x = 0; y += side }
        if (y < n) return false
        y = 0
        return true
    }
}
