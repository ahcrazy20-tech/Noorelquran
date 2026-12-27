package com.example.stories

import com.example.studio.Scene
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The places of the stories, each drawn by assets/story/[file].glsl. Only nature and buildings:
 * no prophet, no angel and no person is ever drawn, and nothing of the unseen.
 */
enum class World(val file: String, val kind: Int, /** What a phone without OpenGL 3 shows. */ val instead: Scene, /** How far the eye slowly moves in, in metres. */ val push: Float = 0f) {
    SKY("sky", 0, Scene.NIGHT), DEEP("deep", 0, Scene.SEA),
    SEA("sea", 0, Scene.SEA, 10f), ARK("sea", 1, Scene.RAIN, 18f), PARTED("sea", 2, Scene.SEA, 60f),
    DUNES("land", 0, Scene.DESERT, 4f), PEAKS("land", 1, Scene.DAWN, 10f), VALLEY("land", 2, Scene.DESERT, 5f), TOWN("land", 3, Scene.DESERT, 5f),
    NILE("land", 4, Scene.DAWN, 6f), OASIS("land", 5, Scene.DAWN, 2f), BARRIER("land", 6, Scene.DESERT, 12f), JUDI("land", 7, Scene.DAWN, 14f), FIELD("land", 8, Scene.DAWN, 14f), ROCK("land", 9, Scene.DESERT, 9f),
    CAVE("cave", 0, Scene.NIGHT, 1.6f), WELL("cave", 1, Scene.NIGHT, 1.2f), PRISON("cave", 2, Scene.NIGHT, 1f), MIHRAB("cave", 3, Scene.ORNAMENT, 1.6f),
    FIRE("fire", 0, Scene.DESERT, 3f), TRENCH("fire", 1, Scene.DESERT, 3f), FORGE("fire", 2, Scene.DESERT, .6f),
    PALACE("hall", 0, Scene.ORNAMENT, 14f), GLASS("hall", 1, Scene.ORNAMENT, 14f)
}

/** A world at one moment: the hour, the weather, and what stands in it. Angles are degrees. */
data class Look(
    val world: World,
    /** Height of the sun; below -15 it is night. */ val sun: Float, val sunSide: Float = 18f,
    val moon: Float = 36f, val moonSide: Float = -14f,
    val cloud: Float = .35f, val storm: Float = 0f, val haze: Float = .15f,
    /** What the world is told; its shader says what each one does. */ val a: Float = 0f, val b: Float = 0f, val c: Float = 0f, val d: Float = 0f,
    val height: Float = 3f, val ahead: Float = 0f, val up: Float = 9f, val zoom: Float = .75f,
    /** Seconds in which the look before turns into this one, when they are of one world. */ val over: Float = 5f
) {
    internal fun numbers() = floatArrayOf(sun, sunSide, moon, moonSide, cloud, storm, haze, a, b, c, d, height, ahead, up, zoom)
}

/** From [word] of [ayah] on, [look] is on screen. */
class Cue(val ayah: Int, val word: Int, val look: Look)

/** Which place is seen with which ayah. What changes, changes with the word that tells of it. */
object StoryFilm {
    // The moods the film is made of.
    private val stars = Look(World.SKY, -30f, c = 1f, d = 1f, height = 6f, up = 14f, cloud = .05f)
    private val heights = Look(World.SKY, 7f, c = 1f, d = 1f, height = 6f, up = 8f)
    private val dunes = Look(World.DUNES, 10f, 28f, height = 6f)
    private val nightDunes = dunes.copy(sun = -30f, cloud = .05f)
    private val storm = dunes.copy(sun = 22f, cloud = .8f, storm = .5f, haze = .5f, a = .9f)
    private val peaks = Look(World.PEAKS, 8f, 28f, b = .8f, height = 20f, up = 8f)
    private val nightPeaks = Look(World.PEAKS, -30f, cloud = .05f, b = .4f, height = 14f, up = 13f)
    private val valley = Look(World.VALLEY, 26f, 45f, cloud = .25f)
    private val town = Look(World.TOWN, 9f, 24f, height = 9f)
    private val dusk = Look(World.TOWN, -4f, 20f, b = 1f, height = 9f)
    private val nightTown = dusk.copy(sun = -30f, cloud = .1f)
    private val ruin = Look(World.TOWN, 11f, 30f, cloud = .6f, storm = .3f, haze = .35f, a = 1f, height = 8f)
    private val nile = Look(World.NILE, 8f, -12f, a = .5f, up = 8f)
    private val oasis = Look(World.OASIS, 11f, 15f, a = 1f, b = 1f, height = 2.2f, up = 10f)
    private val nightOasis = oasis.copy(sun = -30f, cloud = .1f)
    private val field = Look(World.FIELD, 16f, 30f, cloud = .5f, a = 1f, b = .2f, up = 8f)
    private val burnt = field.copy(sun = 3f, cloud = .7f, storm = .4f, haze = .35f, a = 0f)
    private val rock = Look(World.ROCK, 26f, 140f, up = 15f)
    private val sea = Look(World.SEA, 6f, 10f, a = .32f, d = .8f, height = 5f, up = 5f)
    private val nightSea = sea.copy(sun = -30f, moon = 26f, moonSide = 0f, cloud = .15f, a = .18f)
    private val rough = sea.copy(cloud = 1f, storm = .95f, haze = .5f, a = 1.3f, d = 1.6f, height = 7f)
    private val ark = Look(World.ARK, 6f, -20f, a = .3f, d = .8f, height = 6f, up = 5f, zoom = .5f)
    private val flood = ark.copy(sun = 9f, cloud = 1f, storm = .97f, haze = .5f, a = 1.5f, d = 1.6f, height = 9f)
    private val judi = Look(World.JUDI, 9f, -30f, b = 1f, height = 20f, ahead = 26f, up = 7f, zoom = .6f)
    private val shut = Look(World.PARTED, 7f, 8f, cloud = .5f, haze = .25f, a = .5f, d = 1f, height = 6f, up = 2f)
    private val split = shut.copy(b = 1f, height = 7f, up = -4f, over = 9f)
    private val between = shut.copy(b = 1f, height = -8.4f, up = 9f, zoom = .85f, over = 9f)
    private val deep = Look(World.DEEP, 20f, a = 1f, b = .10f, d = 1f, up = 10f)
    private val cave = Look(World.CAVE, 22f, a = .6f, b = 1f, height = .2f, ahead = 1f, up = 0f, cloud = .3f)
    private val well = Look(World.WELL, 55f, a = .5f, b = 1f, height = 0f, ahead = .5f, up = 0f, moon = 80f)
    private val prison = Look(World.PRISON, 32f, a = .5f, b = 1.1f, c = .10f, height = .2f, ahead = -2.4f, up = 4f)
    private val mihrab = Look(World.MIHRAB, -30f, moon = 20f, moonSide = 0f, b = .4f, c = 1f, height = .8f, ahead = -4f, up = 5f, cloud = .1f)
    private val fire = Look(World.FIRE, -28f, cloud = .1f, a = 1f, c = 1f, height = 2.5f)
    private val trench = Look(World.TRENCH, -11f, cloud = .5f, storm = .3f, haze = .25f, a = 1f, c = 1f, height = 2.5f)
    private val forge = Look(World.FORGE, -12f, a = 1f, c = 1f, height = 1.6f)
    private val palace = Look(World.PALACE, 25f, 40f, b = 1f, c = .25f, a = .15f, height = 2f, up = 8f)
    private val nightPalace = palace.copy(sun = -20f, a = 1f, b = .12f, c = 0f)
    private val glass = Look(World.GLASS, 25f, 40f, a = .4f, b = 1f, c = .05f, height = 2.2f, up = 1f)
    private val barrier = Look(World.BARRIER, 7f, 24f, height = 4f, up = 15f)

    private infix fun Int.to(look: Look) = Cue(this, 1, look)
    /** [word] of the ayah counts from 1. */
    private fun at(ayah: Int, word: Int, look: Look) = Cue(ayah, word, look)

    private val cues: Map<Int, List<Cue>> = mapOf(
        2 to listOf(
            30 to peaks.copy(sun = 3f), 31 to heights, 34 to stars,
            67 to town, 71 to field.copy(b = .7f), 72 to dusk,
            125 to valley.copy(a = 1f), 126 to valley.copy(a = 1f, sun = 12f), 127 to valley.copy(sun = 8f, a = .12f), at(127, 2, valley.copy(sun = 12f, a = .55f, over = 22f)), 128 to valley.copy(sun = 5f, a = .8f, over = 12f), 129 to valley.copy(sun = -8f, a = .9f, over = 12f),
            132 to dusk, 133 to nightTown,
            246 to town, 248 to dusk, 249 to nile.copy(sun = 14f), 250 to dunes.copy(a = .3f), 251 to peaks,
            258 to nightPalace, at(258, 31, heights.copy(sun = -4f)), at(258, 34, heights.copy(sun = 9f, over = 7f)), 260 to peaks
        ),
        3 to listOf(
            35 to mihrab, 36 to nightTown, 37 to mihrab, 38 to mihrab.copy(c = .7f, b = 1f), 39 to mihrab.copy(c = 1.3f), 41 to mihrab.copy(sun = -5f, c = .7f),
            42 to mihrab, 43 to mihrab.copy(b = 1f), 44 to nightOasis, 45 to heights, 47 to stars, 48 to town, 49 to peaks, 52 to dusk, 53 to nightOasis, 54 to stars
        ),
        4 to listOf(157 to nightTown, 158 to stars),
        5 to listOf(
            20 to dunes, 21 to oasis, 22 to town, 24 to dunes.copy(a = .25f), 26 to nightDunes,
            27 to field, 28 to peaks, 30 to ruin.copy(a = .2f), 31 to dunes.copy(sun = 2f, a = .2f),
            112 to dusk, 114 to heights, 115 to heights.copy(sun = 14f), 116 to stars, 118 to stars.copy(sun = -12f)
        ),
        6 to listOf(
            74 to dusk, 75 to stars,
            // He looks at a planet, the moon and the sun, and each one sets (6:76-78).
            76 to stars.copy(moon = -20f), at(76, 5, stars.copy(moon = -20f, b = 1f, over = 2f)), at(76, 10, stars.copy(moon = -20f, over = 3f)),
            77 to stars.copy(moon = 24f, moonSide = 0f, over = 4f), at(77, 8, stars.copy(moon = -14f, moonSide = 0f, over = 4f)),
            78 to heights.copy(sun = 12f, sunSide = 0f, cloud = .15f, over = 4f), at(78, 10, heights.copy(sun = -9f, sunSide = 0f, cloud = .15f, over = 5f)),
            79 to stars, 80 to town, 82 to heights, 86 to field
        ),
        7 to listOf(
            11 to peaks.copy(sun = 3f), 12 to stars, 14 to nightPeaks, 18 to storm.copy(a = .5f),
            19 to heights.copy(sun = 16f), 22 to heights.copy(sun = 2f, cloud = .7f), 24 to peaks.copy(sun = 4f), 25 to field,
            65 to dunes, 69 to town, 71 to town.copy(cloud = .8f, storm = .5f, haze = .4f), 72 to storm,
            73 to oasis, 74 to rock, 77 to rock.copy(cloud = .8f, storm = .5f), 78 to rock.copy(cloud = .9f, storm = .8f, haze = .6f, a = 1f, over = 2f), 79 to ruin,
            85 to town, 86 to dunes, 88 to dusk, 91 to ruin.copy(haze = .6f), 93 to ruin,
            130 to field.copy(a = .35f, b = 1f), 132 to nile, 133 to rough, 135 to nile, 136 to rough,
            142 to nightPeaks, 143 to peaks, at(143, 28, peaks.copy(cloud = .9f, storm = .5f, haze = 1f, b = 1f, over = 3f)), 144 to peaks.copy(sun = 5f), 145 to nightPeaks
        ),
        8 to listOf(9 to nightDunes, 11 to nightDunes.copy(cloud = .8f, storm = .75f), 12 to dunes.copy(sun = 3f)),
        9 to listOf(40 to cave.copy(sun = 5f, a = .3f), at(40, 24, cave.copy(sun = 24f, a = -.2f, over = 12f))),
        10 to listOf(98 to town.copy(sun = 6f, cloud = .7f), at(98, 9, town.copy(sun = 16f, cloud = .2f))),
        11 to listOf(
            36 to town.copy(cloud = .7f, storm = .3f), 37 to judi.copy(b = 0f, sun = 14f), 39 to judi.copy(b = .4f, cloud = .8f, storm = .4f), 40 to flood.copy(a = .5f, storm = .8f), 41 to flood.copy(a = .8f, storm = .85f),
            42 to flood, 43 to flood.copy(a = 1.7f, storm = 1f),
            // «يا أرض ابلعي ماءك ويا سماء أقلعي»: the storm stops with these words, and the ark comes to rest.
            44 to flood, at(44, 2, ark.copy(a = .7f, storm = .25f, cloud = .7f, over = 6f)), at(44, 11, judi), 45 to judi.copy(sun = 4f), 48 to judi.copy(sun = 15f, b = .6f),
            50 to dunes, 52 to dunes.copy(cloud = .8f, storm = .5f), 53 to town, 56 to heights, 57 to storm.copy(a = .4f),
            69 to nightDunes, 70 to nightTown, 71 to dusk, 73 to stars,
            77 to dusk, 80 to nightTown, 81 to nightTown.copy(sun = -14f), 82 to ruin.copy(storm = .9f, cloud = 1f, haze = .8f), 83 to ruin,
            84 to town, 87 to dusk, 88 to oasis, 92 to town.copy(cloud = .8f, storm = .4f), 94 to ruin.copy(storm = .8f, haze = .7f), 95 to ruin
        ),
        12 to listOf(
            // Eleven stars, then the sun and the moon (12:4).
            4 to stars.copy(moon = -20f), at(4, 8, stars.copy(moon = -20f, a = 1f, over = 4f)), at(4, 11, stars.copy(sun = 4f, sunSide = 14f, moon = 22f, moonSide = -14f, a = 1f, over = 5f)), 5 to nightTown, 6 to stars,
            7 to town, 10 to dunes, 13 to nightDunes, 15 to well, 16 to nightTown, 18 to nightDunes,
            19 to well.copy(a = -.3f), 20 to dunes.copy(sun = 5f), 21 to nile, 22 to palace,
            23 to nightPalace, 25 to palace, 30 to dusk, 31 to nightPalace, 33 to prison.copy(sun = -28f, b = .3f, c = .5f), 35 to prison,
            36 to prison, 38 to prison.copy(a = -.2f), 40 to prison.copy(a = -.5f, sun = 12f, over = 14f), 42 to prison.copy(sun = -28f, b = .4f, c = .6f),
            43 to palace, 46 to prison, 47 to field, at(47, 8, field.copy(b = 1f)), 48 to field.copy(a = .25f, b = 1f, haze = .3f), 49 to field.copy(cloud = .9f, storm = .6f, over = 6f), 50 to prison, 51 to palace, 54 to palace.copy(a = .6f), 56 to nile, 57 to stars,
            58 to nile, 60 to palace, 62 to dunes, 63 to dusk, 67 to town, 69 to palace, 70 to dunes.copy(sun = 20f), 72 to palace, 80 to nile.copy(sun = -4f), 83 to nightTown, 84 to nightDunes, 87 to dunes,
            88 to palace, 90 to palace.copy(a = .8f), 93 to dunes, 94 to nightDunes.copy(sun = -8f), 96 to town.copy(sun = 14f), 99 to nile, 100 to nightPalace.copy(b = .5f), 101 to stars.copy(a = 1f)
        ),
        14 to listOf(35 to valley, 37 to valley.copy(sun = 32f), 38 to nightDunes, 39 to stars, 40 to valley.copy(sun = 5f), 41 to valley.copy(sun = -8f)),
        15 to listOf(26 to peaks.copy(sun = 5f), 28 to heights, 29 to stars, 61 to nightTown, 66 to nightTown.copy(sun = -12f), 67 to dusk, 73 to ruin.copy(storm = .9f, cloud = 1f, haze = .8f), 75 to ruin),
        17 to listOf(1 to stars),
        18 to listOf(
            // The sun leans away from their cave to the right, and leaves them to the left (18:17).
            9 to peaks, 10 to cave.copy(sun = 8f), 11 to cave.copy(sun = -28f, b = .4f), 13 to town, 14 to peaks, 16 to cave, 17 to cave.copy(a = .9f, sun = 14f, over = 3f), at(17, 11, cave.copy(a = -.9f, sun = 9f, over = 12f)), 18 to cave.copy(sun = -26f, a = -.2f, b = .5f), 19 to cave.copy(sun = 10f, a = .4f), at(19, 26, town), 21 to peaks, 22 to stars, 25 to cave.copy(sun = -26f, b = .5f), 26 to stars,
            32 to field.copy(b = .1f), 33 to oasis, 34 to field.copy(b = .6f), 37 to heights, 39 to oasis, 40 to field.copy(cloud = .9f, storm = .6f), 42 to burnt, 44 to burnt.copy(sun = 8f, storm = 0f),
            60 to sea, 63 to sea.copy(height = 3f), 64 to dunes, 65 to sea.copy(sun = 14f), 71 to sea.copy(a = .55f, cloud = .7f), 74 to town, 77 to dusk, 78 to sea.copy(sun = 3f), 79 to sea.copy(a = .5f, cloud = .7f), 80 to town, 82 to dusk,
            83 to peaks, 86 to sea.copy(sun = 1.5f, sunSide = 0f), 87 to town, 89 to dunes, 90 to dunes.copy(sun = 6f, sunSide = 0f), 91 to peaks,
            92 to barrier, 94 to barrier.copy(sun = 3f), 95 to barrier.copy(a = .12f), 96 to barrier.copy(a = .35f, over = 8f), at(96, 5, barrier.copy(a = 1f, over = 14f)), at(96, 12, barrier.copy(a = 1f, b = .85f, sun = -5f, over = 6f)), 97 to barrier.copy(a = 1f, b = .12f, sun = -5f, over = 10f), 98 to barrier.copy(a = 1f, sun = 5f)
        ),
        19 to listOf(
            2 to mihrab, 7 to mihrab.copy(b = 1f, c = .8f), 8 to nightTown, 10 to nightOasis, 11 to mihrab.copy(sun = -5f),
            12 to peaks, 14 to field, 15 to heights,
            16 to town, 17 to mihrab, 22 to dunes, 23 to nightOasis.copy(a = 0f, b = .3f), 24 to nightOasis.copy(b = .5f, over = 6f), 25 to oasis.copy(sun = -4f), 26 to oasis, 27 to town, 30 to heights, 34 to town.copy(sun = 5f), 36 to stars,
            41 to town, 43 to dusk, 46 to nightTown, 48 to nightDunes, 49 to peaks,
            51 to nightPeaks, 52 to nightPeaks.copy(a = .8f), 53 to peaks, 54 to valley.copy(a = 1f), 55 to valley.copy(a = 1f, sun = -6f), 56 to stars, 57 to heights
        ),
        20 to listOf(
            // The fire seen from afar on the side of the Tur (20:10).
            9 to nightPeaks.copy(b = .2f), at(10, 3, nightPeaks.copy(b = .2f, a = 1f, over = 3f)), 11 to nightPeaks.copy(a = 1f, ahead = 40f, over = 12f), 17 to nightPeaks.copy(a = .8f, b = .2f), 24 to palace, 25 to nightPeaks.copy(a = .5f), 29 to nightPeaks.copy(a = .5f), 33 to stars, 36 to nightPeaks,
            83 to peaks, 85 to dunes, 87 to fire, 88 to dunes.copy(cloud = .7f), 90 to dunes, 92 to dunes.copy(sun = 3f), 95 to dusk, 97 to fire, at(97, 24, sea), 98 to heights,
            115 to heights, 117 to heights.copy(sun = 16f), 120 to heights.copy(sun = 3f, cloud = .7f), 121 to heights.copy(sun = -4f, cloud = .8f), 122 to stars, 123 to peaks
        ),
        21 to listOf(
            51 to town, 52 to palace, 56 to heights, 57 to nightPalace, 59 to palace, 66 to dusk,
            // «كوني بردًا وسلامًا»: the fire becomes cool and safe with these words (21:69).
            68 to fire, 69 to fire, at(69, 3, fire.copy(sun = -12f, a = 0f, b = 1f, over = 8f)), 70 to fire.copy(sun = -4f, a = 0f, b = 1f),
            72 to field, 73 to valley.copy(a = 1f, sun = 12f),
            78 to field, 79 to peaks, 80 to forge, 81 to dunes.copy(a = .35f), 82 to deep.copy(a = .3f, b = .9f, c = 1f),
            83 to dusk, 84 to oasis, 85 to dunes, 86 to field,
            87 to deep.copy(b = .02f), at(87, 11, deep.copy(b = .16f)), 88 to deep.copy(a = .25f, b = 1f, up = 30f, over = 9f),
            89 to mihrab, 90 to mihrab.copy(sun = -5f, b = 1f, c = .7f)
        ),
        26 to listOf(
            10 to nightPeaks, 16 to nile, 18 to palace, 30 to palace.copy(a = .6f), 36 to nile, 38 to town, 43 to dunes, 46 to dunes.copy(sun = 18f), 49 to palace.copy(b = .5f), 50 to heights,
            52 to nightTown, 53 to palace, 57 to oasis, 58 to palace.copy(a = .8f), 60 to shut.copy(sun = 3f), 61 to shut, 62 to shut,
            // The sea parts with the word «فانفلق» (26:63).
            63 to shut, at(63, 8, split), 64 to split, 65 to between, 66 to split.copy(b = 0f, a = 1.2f, storm = .3f, cloud = .8f, height = 9f, up = 0f, over = 5f), 67 to shut.copy(a = .3f), 68 to shut.copy(a = .25f, sun = 12f),
            105 to town, 109 to heights, 111 to dusk, 116 to town.copy(cloud = .8f, storm = .5f), 117 to nightPeaks, 176 to field, 181 to town, 185 to town.copy(cloud = .7f, haze = .4f), 189 to ruin.copy(storm = 1f, cloud = 1f, haze = .6f), 190 to ruin
        ),
        27 to listOf(
            15 to glass, 16 to peaks, 17 to dunes, 18 to valley.copy(height = .35f, up = 7f), 19 to valley.copy(height = .35f, up = 12f, sun = 10f), 20 to heights, 22 to heights.copy(sun = 15f), 23 to palace, 24 to heights.copy(sun = 5f, sunSide = 0f), 25 to stars, 27 to palace, 28 to heights,
            29 to palace, 34 to ruin.copy(a = .4f), 35 to dunes, 36 to glass, 37 to dunes.copy(a = .3f), 38 to glass, 41 to glass.copy(a = .9f, b = .3f), 44 to glass, at(44, 18, glass.copy(sun = 12f, b = 1.2f)),
            45 to rock, 48 to rock.copy(sun = -3f, sunSide = 20f), 49 to nightTown, 51 to ruin.copy(storm = .8f, cloud = 1f), 52 to ruin, 53 to dunes
        ),
        28 to listOf(
            3 to nile, 4 to palace, 5 to dusk, 7 to nightTown, at(7, 10, nile.copy(sun = -5f)), 8 to palace, 9 to palace.copy(a = .6f), 10 to nightTown, 11 to nile, 13 to dusk, 14 to nile.copy(sun = 14f),
            15 to town, 18 to town.copy(sun = 5f), 20 to dusk, 21 to nightDunes,
            22 to dunes, 23 to oasis, 24 to oasis.copy(sun = 20f), 25 to dusk, 27 to field, 28 to nightOasis,
            76 to palace.copy(a = .8f), 78 to nightPalace, 79 to palace.copy(a = 1f), 80 to town, 81 to palace.copy(a = 0f, c = 1f, b = .6f, haze = 1f), at(81, 5, ruin), 82 to ruin.copy(storm = 0f, sun = 8f)
        ),
        29 to listOf(28 to town, 29 to dusk, 30 to nightTown),
        31 to listOf(12 to oasis, 14 to field, 16 to rock.copy(sun = 30f), 17 to mihrab, 18 to peaks, 19 to dusk),
        33 to listOf(9 to nightDunes, at(9, 13, nightDunes.copy(a = .85f, cloud = .8f, storm = .4f)), 10 to dunes.copy(sun = -4f, a = .3f), 12 to nightTown, 13 to dusk),
        34 to listOf(
            10 to peaks, at(10, 10, forge), 11 to forge,
            12 to heights.copy(d = 6f), at(12, 7, forge), 13 to palace, 14 to glass.copy(a = 0f, b = .5f, c = .8f),
            15 to field.copy(b = .1f), at(15, 11, oasis), 16 to rough.copy(sun = 12f), at(16, 6, field.copy(a = .15f, b = 1f, haze = .4f)), 17 to burnt, 18 to dunes, 19 to ruin
        ),
        36 to listOf(13 to town, 18 to town.copy(cloud = .7f), 20 to dunes, 22 to heights, 26 to heights.copy(sun = 14f), 28 to town.copy(cloud = .7f, storm = .5f), 29 to ruin),
        37 to listOf(
            99 to dunes, 101 to dusk, 102 to valley.copy(sun = 30f), 103 to peaks, 104 to heights, 107 to valley.copy(sun = 10f), 109 to stars, 112 to field, 113 to oasis,
            123 to town, 125 to palace, 126 to heights, 127 to dusk, 129 to peaks,
            139 to town, 140 to sea, 141 to rough, 142 to deep.copy(b = .06f), 143 to deep, 145 to sea.copy(sun = 3f, a = .2f), 146 to oasis, 147 to town.copy(sun = 14f)
        ),
        38 to listOf(
            17 to peaks, 18 to peaks.copy(sun = 3f), at(18, 7, peaks.copy(sun = 12f, over = 6f)), 20 to palace, 21 to mihrab, 24 to mihrab.copy(c = .7f), 25 to stars, 26 to palace,
            30 to glass, 31 to dunes.copy(sun = 4f), 32 to dunes.copy(sun = -5f, over = 8f), 34 to nightPalace, 35 to mihrab, 36 to heights.copy(d = 6f), 37 to deep.copy(a = .3f, b = .9f, c = 1f), 39 to glass, 40 to stars,
            // Cool water from the ground (38:42).
            41 to dusk, 42 to oasis.copy(a = 0f, b = .1f), at(42, 3, oasis.copy(over = 7f)), 43 to field, 44 to oasis.copy(sun = 5f), 48 to peaks
        ),
        46 to listOf(21 to dunes, 22 to town, 24 to dunes.copy(cloud = 1f, storm = .55f, over = 7f), at(24, 15, storm.copy(over = 4f)), 25 to storm.copy(a = 1f), at(25, 6, ruin)),
        48 to listOf(1 to valley.copy(a = 1f, sun = 9f), 2 to heights, 3 to dunes, 27 to valley.copy(a = 1f, sun = 14f), 28 to heights, 29 to field.copy(b = .3f)),
        51 to listOf(24 to dusk, 26 to nightTown, 28 to nightDunes, 30 to stars),
        53 to listOf(1 to stars, 7 to stars.copy(cloud = .2f), 13 to stars),
        54 to listOf(
            9 to town, 10 to nightPeaks, 11 to rough, 12 to rough.copy(a = 1.5f), 13 to flood, 15 to judi,
            23 to rock, 27 to oasis, 29 to rock.copy(cloud = .8f, storm = .5f), 31 to rock.copy(cloud = 1f, storm = .9f, haze = .6f, a = 1f)
        ),
        66 to listOf(12 to mihrab),
        68 to listOf(17 to field.copy(b = .8f), 19 to field.copy(sun = -28f, b = .8f), 20 to burnt.copy(sun = -6f), 21 to dusk.copy(sun = -7f), 23 to dunes.copy(sun = 3f), 26 to burnt, 32 to burnt.copy(sun = 10f, storm = 0f, a = .12f), 48 to deep, 49 to sea.copy(sun = 2f), 50 to sea.copy(sun = 12f)),
        69 to listOf(6 to storm, 7 to storm.copy(a = 1f), at(7, 8, ruin), 8 to ruin.copy(haze = .6f)),
        71 to listOf(
            1 to town, 5 to nightTown, at(5, 7, town.copy(sun = 20f, over = 5f)), 7 to town.copy(cloud = .7f), 8 to town.copy(sun = 24f), 10 to dusk,
            11 to field.copy(cloud = .9f, storm = .65f), 12 to oasis, 13 to stars, 16 to stars, at(16, 5, heights.copy(sun = 12f)), 17 to field, 18 to dunes, 19 to peaks, 20 to valley
        ),
        74 to listOf(1 to nightTown, 3 to stars, 5 to peaks.copy(sun = 4f)),
        85 to listOf(4 to trench, 8 to trench.copy(sun = -28f), 9 to stars, 10 to trench),
        93 to listOf(1 to heights.copy(sun = 13f), 2 to stars, 3 to peaks.copy(sun = 4f), 6 to dunes, 9 to nightTown, 11 to field),
        96 to listOf(1 to cave.copy(sun = -28f, a = .1f, b = .7f), 2 to nightPeaks, 3 to stars, 5 to heights.copy(sun = 3f)),
        105 to listOf(1 to valley.copy(a = 1f, sun = 7f), 2 to valley.copy(a = 1f, cloud = .7f), 3 to valley.copy(a = 1f, cloud = 1f, storm = .7f), 5 to field.copy(a = .1f, b = 1f, haze = .3f)),
        110 to listOf(1 to valley.copy(a = 1f, sun = 8f), 2 to dunes, 3 to stars)
    )

    /** True when the ayah is told in one of the stories, so there is a place to show with it. */
    fun covers(surah: Int, ayah: Int): Boolean = Stories.all.any { s -> s.parts.any { it.surah == surah && ayah in it.from..it.to } }

    fun covers(surah: Int, from: Int, to: Int): Boolean = covers(surah, from) && covers(surah, to)

    /** What is seen while [word] (from 1) of the ayah is recited. */
    fun at(surah: Int, ayah: Int, word: Int = 1): Look {
        val list = cues[surah] ?: return stars
        return (list.lastOrNull { it.ayah < ayah || (it.ayah == ayah && it.word <= maxOf(1, word)) } ?: list.first()).look
    }

    internal fun cuesOf(surah: Int): List<Cue> = cues[surah].orEmpty()
}

/**
 * Moves from look to look. It lives on the clock of the film, not on that of the phone, so that the
 * screen and the saved video show the same.
 */
class FilmReel {
    var look: Look? = null; private set
    /** The numbers of [Look.numbers], on their way to those of [look]. */
    val now = FloatArray(15)
    var time = 0f; private set
    /** Seconds since this world appeared. */
    var here = 0f; private set
    var fade = 0f; private set
    /** A number of its own for every appearance, so that no two skies have the same clouds. */
    var seed = 0f; private set
    private var next: Look? = null

    fun aim(to: Look) { if (to != next) next = to }

    /** One step of [dt] seconds. True when another world has just appeared. */
    fun step(dt: Float): Boolean {
        time += dt; here += dt
        val want = next ?: return false
        val old = look
        if (old == null || old.world != want.world) {
            fade = if (old == null) 0f else fade - dt / OUT
            if (fade <= 0f) { fade = 0f; look = want; want.numbers().copyInto(now); here = 0f; seed += 1f; return true }
        } else {
            look = want
            fade = minOf(1f, fade + dt / IN)
            val to = want.numbers()
            // About nine tenths of the way in the time that was asked for.
            val k = 1f - exp(-dt * 2.3f / want.over)
            for (i in now.indices) now[i] += (to[i] - now[i]) * k
        }
        return false
    }

    /** Lightning, at moments of its own, only in a real storm. */
    fun flash(): Float {
        val storm = now[5]
        if (storm < .7f) return 0f
        val n = (time / 3.1f).toInt()
        val start = 3.1f * n + 2.2f * frac(sin(n * 12.99f) * 437.5f)
        val t = time - start
        if (frac(sin(n * 78.23f) * 437.5f) > .62f || t < 0f || t > .7f) return 0f
        return (storm - .6f) * 2.2f * (exp(-t * 9f) + if (t > .16f) .7f * exp(-(t - .16f) * 11f) else 0f)
    }

    /** The slow breathing of the camera: side to side in degrees. */
    fun sway(): Float = 2.2f * sin(time * .11f) + .8f * sin(time * .047f * PI.toFloat())

    private fun frac(x: Float) = x - kotlin.math.floor(x)

    companion object { private const val OUT = .55f; private const val IN = 1.1f }
}
