package com.example.smoke

import com.example.mosque.Tiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TilesTest {
    /** The speed of the phone changes all the time, and so does the size that is asked for. */
    @Test
    fun everyPixelIsDrawnExactlyOnceWhateverSizeIsAskedFor() {
        val random = Random(9)
        for (n in listOf(256, 512, 1024)) repeat(20) {
            val drawn = IntArray(n * n)
            val tiles = Tiles(n)
            var steps = 0
            do {
                tiles.size(listOf(32, 64, 128, 256).random(random))
                assertTrue(tiles.width > 0 && tiles.height > 0)
                for (y in tiles.y until tiles.y + tiles.height) for (x in tiles.x until tiles.x + tiles.width) drawn[y * n + x]++
                assertTrue(++steps <= n * n / 1024)
            } while (!tiles.next())
            assertTrue("a hole or a double tile", drawn.all { it == 1 })
            assertEquals(0, tiles.x + tiles.y)
        }
    }
}
