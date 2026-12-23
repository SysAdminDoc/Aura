package com.freevibe.service

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A profile's sounds go out with their titles and come back only onto sounds with those titles. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileSoundsTest {

    private val resolver: ContentResolver = ApplicationProvider.getApplicationContext<Context>().contentResolver

    @Test
    fun `a sound leaves with its title in its address`() {
        FakeMediaSounds.install(5L to "Bell")
        val raw = serializeProfiles(
            listOf(
                night(ringtone = "$MEDIA/5", notification = "$MEDIA/6?title=Chime&canonical=1"),
                night(ringtone = "$MEDIA/7", notification = "content://some.app/ring"),
            ),
        )

        val sounds = parseProfiles(resolver.withSoundTitles(raw)).map { it.ringtoneUri to it.notificationUri }

        assertEquals("$MEDIA/5?title=Bell&canonical=1" to "$MEDIA/6?title=Chime&canonical=1", sounds[0])
        assertEquals("what can't be named goes as it is", "$MEDIA/7" to "content://some.app/ring", sounds[1])
    }

    @Test
    fun `profiles with nothing to add stay as they were written`() {
        val raw = """[{"id":"night","name":"Night","fromANewerAura":1}]"""

        assertSame(raw, resolver.withSoundTitles(raw))
    }

    @Test
    fun `a sound is found where this phone keeps it`() {
        FakeMediaSounds.install(5L to "Horn", 9L to "Bell")

        val restored = night(ringtone = "$MEDIA/5?title=Bell&canonical=1").withSoundsFrom(resolver, here = emptyList())

        assertEquals("$MEDIA/9?title=Bell&canonical=1", restored.ringtoneUri)
        assertEquals(emptySet<String>(), restored.repick)
    }

    @Test
    fun `a sound Android had on the other phone is found among the added ones here`() {
        FakeMediaSounds.install(5L to "Horn").added[70L] = "Bell"

        val restored = night(ringtone = "$MEDIA/5?title=Bell&canonical=1").withSoundsFrom(resolver, here = emptyList())

        assertEquals("content://media/external/audio/media/70?title=Bell&canonical=1", restored.ringtoneUri)
        assertEquals(emptySet<String>(), restored.repick)
    }

    @Test
    fun `a sound this phone doesn't have is asked for again and the rest stay`() {
        FakeMediaSounds.install(5L to "Horn", 9L to "Rain")
        val profile = night(ringtone = "$MEDIA/5?title=Bell&canonical=1", notification = "$MEDIA/9?title=Rain&canonical=1")

        val restored = profile.withSoundsFrom(resolver, here = emptyList())

        assertEquals("row 5 is a horn here", "", restored.ringtoneUri)
        assertEquals(setOf("RINGTONE"), restored.repick)
        assertEquals(profile.notificationUri, restored.notificationUri)
    }

    @Test
    fun `an address with no title to go by is asked for again`() {
        FakeMediaSounds.install(5L to "Horn")

        listOf("$MEDIA/5", "content://some.app/ring").forEach { address ->
            val restored = night(ringtone = address).withSoundsFrom(resolver, here = emptyList())

            assertEquals(address, night(ringtone = "").copy(repick = setOf("RINGTONE")), restored)
        }
    }

    @Test
    fun `a sound the same profile already has here is left alone`() {
        val here = night(ringtone = "$MEDIA/5")

        assertEquals(here, here.withSoundsFrom(resolver, here = listOf(here)))
        assertEquals(
            "another profile with that address proves nothing",
            setOf("RINGTONE"),
            here.withSoundsFrom(resolver, here = listOf(here.copy(id = "work"))).repick,
        )
    }

    @Test
    fun `a library that can't look a title up counts as not having it`() {
        // Android 8 hands the address back untouched.
        FakeMediaSounds.install(5L to "Horn").looksUpTitles = false

        val restored = night(ringtone = "$MEDIA/5?title=Bell&canonical=1").withSoundsFrom(resolver, here = emptyList())

        assertEquals(setOf("RINGTONE"), restored.repick)
    }

    @Test
    fun `the copy a theme pack carries is used only for a sound this phone doesn't have`() {
        FakeMediaSounds.install(9L to "Rain")
        val added = mutableListOf<SoundShuffleTarget>()

        val restored = night(ringtone = "$MEDIA/5?title=Bell&canonical=1", notification = "$MEDIA/6?title=Rain&canonical=1")
            .withSoundsFrom(resolver, here = emptyList()) { target ->
                added += target
                Uri.parse("$MEDIA/70")
            }

        assertEquals(listOf(SoundShuffleTarget.RINGTONE), added)
        assertEquals("$MEDIA/70" to "$MEDIA/9?title=Rain&canonical=1", restored.ringtoneUri to restored.notificationUri)
        assertEquals(emptySet<String>(), restored.repick)
    }

    @Test
    fun `a path from another install is asked for again`() {
        val profile = night(ringtone = "/data/user/0/com.freevibe/files/theme_packs/import-1/ring.ogg")

        assertEquals(setOf("RINGTONE"), profile.withSoundsFrom(resolver, here = emptyList()).repick)
    }

    private fun night(ringtone: String, notification: String = "") =
        SoundProfile(id = "night", name = "Night", ringtoneUri = ringtone, notificationUri = notification)

    private companion object {
        const val MEDIA = "content://media/internal/audio/media"
    }
}
