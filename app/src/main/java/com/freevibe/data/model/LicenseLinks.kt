package com.freevibe.data.model

import java.util.Locale

private val CREATIVE_COMMONS_NAME = Regex("""(?i)^CC[ -](BY(?:-NC)?(?:-SA|-ND)?)[ -](\d\.\d)(?:[ -]([a-z]{2,5})\b)?""")

/**
 * The text of a license given by its short name, such as "CC BY-SA 4.0" or "CC BY 3.0 de".
 *
 * Null for a name with no single text behind it, "Public domain" included, since what puts a file there differs.
 */
fun licenseUrlFor(name: String): String? {
    val license = name.trim()
    CREATIVE_COMMONS_NAME.find(license)?.let { match ->
        val (terms, version, port) = match.destructured
        val path = listOf(terms, version, port).filter { it.isNotEmpty() }.joinToString("/") { it.lowercase(Locale.ROOT) }
        return "https://creativecommons.org/licenses/$path/"
    }
    return when (license.uppercase(Locale.ROOT)) {
        "CC0", "CC0 1.0" -> "https://creativecommons.org/publicdomain/zero/1.0/"
        "FAL" -> "https://artlibre.org/licence/lal/en/"
        "GFDL", "GFDL 1.2" -> "https://www.gnu.org/licenses/old-licenses/fdl-1.2.html"
        else -> null
    }
}
