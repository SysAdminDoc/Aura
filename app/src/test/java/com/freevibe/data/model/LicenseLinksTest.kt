package com.freevibe.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LicenseLinksTest {

    @Test
    fun `a Creative Commons name leads to its own version and country`() {
        assertEquals("https://creativecommons.org/licenses/by-sa/4.0/", licenseUrlFor("CC BY-SA 4.0"))
        assertEquals("https://creativecommons.org/licenses/by/3.0/de/", licenseUrlFor("CC BY 3.0 de"))
        assertEquals("https://creativecommons.org/licenses/by-nc-nd/2.0/", licenseUrlFor("cc-by-nc-nd-2.0"))
    }

    @Test
    fun `the other licenses Commons uses have a page too`() {
        assertEquals("https://creativecommons.org/publicdomain/zero/1.0/", licenseUrlFor("CC0"))
        assertEquals("https://artlibre.org/licence/lal/en/", licenseUrlFor(" FAL "))
        assertEquals("https://www.gnu.org/licenses/old-licenses/fdl-1.2.html", licenseUrlFor("GFDL"))
    }

    @Test
    fun `a name with no single text behind it has no link`() {
        listOf("", "Public domain", "Pexels License", "CC BY", "CC BY-SA", "All rights reserved").forEach { name ->
            assertNull(name, licenseUrlFor(name))
        }
    }
}
