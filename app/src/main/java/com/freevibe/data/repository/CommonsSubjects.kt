package com.freevibe.data.repository

import java.util.Locale

/**
 * The Commons categories of reviewed pictures that answer [query], or nothing when a word in it isn't a subject here.
 *
 * Commons' own text search is often too busy to answer, so a typed search reads its "Featured pictures of" categories
 * instead. Every word has to be a known subject: answering "red car" with cars of any color would look like a match.
 */
internal fun commonsCategoriesFor(query: String): List<String> {
    val words = query.lowercase(Locale.ROOT).split(WORD_BREAK).filter { it.isNotEmpty() && it !in FILLER_WORDS }
    return words
        .flatMap { word -> COMMONS_SUBJECTS[word] ?: return emptyList() }
        .distinct()
        .map { "Category:Featured pictures of $it" }
}

private val WORD_BREAK = Regex("[^\\p{L}\\p{N}]+")

/** Words people add to a wallpaper search that say nothing about what's in the picture. */
private val FILLER_WORDS = setOf(
    "wallpaper", "wallpapers", "background", "backgrounds", "picture", "pictures", "photo", "photos", "image", "images",
    "hd", "uhd", "4k", "8k", "phone", "mobile", "beautiful", "best", "a", "the", "of", "in", "and",
)

private val ANIMALS = listOf(
    "birds in flight",
    "animals in Australia",
    "animals in Estonia",
    "mammals by Charlesjsharp",
    "birds by Charlesjsharp",
)
private val BIRDS = listOf("birds in flight", "birds by Charlesjsharp")
private val SPACE = listOf("galaxies", "astronomy", "planets", "the Moon")
private val WATER = listOf("bodies of water", "the Atlantic Ocean", "coasts", "beaches")

/** Each list was checked on Commons to hold at least 20 pictures. */
private val COMMONS_SUBJECTS: Map<String, List<String>> = buildMap {
    fun subject(vararg words: String, categories: List<String>) = words.forEach { put(it, categories) }

    subject("nature", "landscape", "landscapes", "scenery", "scenic", categories = listOf("landscapes"))
    subject("forest", "forests", "wood", "woods", "jungle", categories = listOf("forests", "trees"))
    subject("tree", "trees", categories = listOf("trees"))
    subject("mountain", "mountains", "peak", "peaks", "alps", categories = listOf("mountains"))
    subject("volcano", "volcanoes", "volcanos", categories = listOf("volcanoes"))
    subject("lake", "lakes", categories = listOf("lakes"))
    subject("waterfall", "waterfalls", categories = listOf("waterfalls"))
    subject("ocean", "oceans", "sea", "seas", "water", categories = WATER)
    subject("beach", "beaches", categories = listOf("beaches"))
    subject("coast", "coasts", "seaside", "shore", categories = listOf("coasts", "beaches"))
    subject("island", "islands", categories = listOf("islands"))
    subject("snow", "ice", "winter", categories = listOf("snow", "ice"))
    subject("fog", "mist", "misty", "foggy", categories = listOf("fog"))
    subject("cloud", "clouds", categories = listOf("clouds"))
    subject("sky", "skies", categories = listOf("clouds", "twilights"))
    subject("sunset", "sunsets", categories = listOf("sunsets"))
    subject("sunrise", "sunrises", "dawn", categories = listOf("sunrises"))
    subject("twilight", "dusk", categories = listOf("twilights"))
    subject("reflection", "reflections", categories = listOf("reflections"))

    subject("space", "galaxy", "galaxies", "nebula", "nebulae", "universe", "cosmos", "astronomy", categories = SPACE)
    subject("moon", categories = listOf("the Moon"))

    subject("city", "cities", "cityscape", "cityscapes", "urban", categories = listOf("cityscapes", "skylines"))
    subject("skyline", "skylines", categories = listOf("skylines"))
    subject("bridge", "bridges", categories = listOf("bridges"))
    subject("tower", "towers", categories = listOf("towers"))
    subject("castle", "castles", categories = listOf("castles"))
    subject("lighthouse", "lighthouses", categories = listOf("lighthouses"))
    subject("architecture", "building", "buildings", categories = listOf("architecture", "towers"))
    subject("stairs", "staircase", categories = listOf("stairs"))

    subject("flower", "flowers", "floral", categories = listOf("flowers"))
    subject("plant", "plants", categories = listOf("plants", "flowers"))
    subject("mushroom", "mushrooms", "fungi", categories = listOf("fungi"))
    subject("fruit", "fruits", categories = listOf("fruit"))
    subject("food", categories = listOf("food", "fruit"))

    subject("animal", "animals", "wildlife", categories = ANIMALS)
    subject("bird", "birds", categories = BIRDS)
    subject("horse", "horses", categories = listOf("horses"))

    subject("car", "cars", "automobile", "automobiles", categories = listOf("automobiles"))
    subject("ship", "ships", "boat", "boats", categories = listOf("ships"))
}
