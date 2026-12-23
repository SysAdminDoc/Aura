package com.freevibe.data.local

import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.legal.ProviderBlock
import com.freevibe.data.legal.blockFor
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.OwnSource
import com.freevibe.data.model.OwnSourceAddress
import com.freevibe.data.model.parseOwnSourceAddress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PreferencesManagerOwnSourcesTest {

    private val prefs = PreferencesManager(ApplicationProvider.getApplicationContext())
    private val nas = OwnSource("a", "https://nas.example.test/walls/", "matt")
    private val web = OwnSource("b", "https://web.example.test/list.json")

    @Before
    fun setUp(): Unit = runBlocking {
        prefs.ownSources.first().forEach { prefs.removeOwnSource(it.id) }
        prefs.setOwnSourcesSwitchedOn(false)
    }

    @Test
    fun `addresses are kept in order, changed in place and removed`() = runBlocking {
        assertTrue(prefs.saveOwnSource(nas, ""))
        assertTrue(prefs.saveOwnSource(web, ""))
        assertTrue(prefs.saveOwnSource(nas.copy(userName = "anna"), ""))
        assertEquals(listOf(nas.copy(userName = "anna"), web), prefs.ownSources.first())

        prefs.removeOwnSource("a")
        assertEquals(listOf(web), prefs.ownSources.first())
    }

    @Test
    fun `an address isn't added when the phone can't keep its password`() = runBlocking {
        // Robolectric has no Android Keystore, so the encrypted store refuses every write here.
        assertFalse(prefs.saveOwnSource(nas, "p4ss"))

        assertTrue(prefs.ownSources.first().isEmpty())
        assertEquals("", prefs.ownSourcePassword("a"))
    }

    @Test
    fun `the source is off until an address is there and the switch is on`() = runBlocking {
        suspend fun block() = prefs.providerSetup.first().blockFor(ContentSource.SELF_HOSTED)

        prefs.setOwnSourcesSwitchedOn(true)
        assertEquals("nothing added", ProviderBlock.TURNED_OFF, block())
        prefs.saveOwnSource(web, "")
        assertNull(block())
        prefs.setOwnSourcesSwitchedOn(false)
        assertEquals("paused", ProviderBlock.TURNED_OFF, block())
    }

    @Test
    fun `a typed address is checked, and a login in it is moved out`() {
        assertEquals(
            OwnSourceAddress.Usable("https://nas.example.test/walls/?a=1", "matt", "p@ss"),
            parseOwnSourceAddress(" https://matt:p%40ss@nas.example.test/walls/?a=1#top "),
        )
        assertEquals(OwnSourceAddress.Usable("https://nas.example.test/", "", ""), parseOwnSourceAddress("nas.example.test"))
        assertEquals(OwnSourceAddress.Cleartext, parseOwnSourceAddress("HTTP://nas.example.test/"))
        listOf("ftp://nas.example.test/", "https://", "two words", "file:///sdcard/1.jpg").forEach {
            assertEquals(it, OwnSourceAddress.Invalid, parseOwnSourceAddress(it))
        }
    }
}
