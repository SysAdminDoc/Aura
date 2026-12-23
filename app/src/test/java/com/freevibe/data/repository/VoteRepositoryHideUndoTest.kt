package com.freevibe.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.local.PreferencesManager
import com.freevibe.service.CommunityIdentityProvider
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Guards the reversibility the hide/undo snackbar relies on: a non-admin downvote hides an
 * item locally, and undoDownvote restores it. Without this, an accidental Hide is unrecoverable.
 */
@RunWith(RobolectricTestRunner::class)
class VoteRepositoryHideUndoTest {

    private val callable = mockk<CommunityCallableClient>(relaxed = true)
    private val identity = mockk<CommunityIdentityProvider>(relaxed = true)

    private fun newRepository(communityOn: Boolean = true, guidelinesAccepted: Boolean = true): VoteRepository {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = mockk<PreferencesManager>(relaxed = true) {
            every { communityProviderEnabled } returns flowOf(communityOn)
            every { communityGuidelinesAccepted } returns flowOf(guidelinesAccepted)
        }
        return VoteRepository(context, identity, callable, prefs)
    }

    @Test
    fun `local hide then undoDownvote restores the item to the feed`() = runTest {
        val repo = newRepository()
        val id = "sound-abc123"

        assertTrue("feed starts unhidden", repo.hiddenIds.first().isEmpty())

        repo.hideLocally(id)
        assertFalse("item is hidden after downvote", repo.hiddenIds.first().isEmpty())

        repo.undoDownvote(id)
        assertTrue("undo restores the item", repo.hiddenIds.first().isEmpty())
    }

    @Test
    fun `Hide works without community features, survives a restart and undoes`() = runTest {
        // Community is off by default, and on without the guidelines accepted it still can't post.
        for ((communityOn, guidelinesAccepted) in listOf(false to false, true to false)) {
            val repo = newRepository(communityOn, guidelinesAccepted)
            val id = "rd_phonephoto$communityOn"
            val label = HiddenItemLabel(HiddenItemKind.WALLPAPER, "Looking for this wallpaper", "https://i.redd.it/p.jpg", "Reddit")

            repo.downvote(id, label)

            assertTrue("hidden with community=$communityOn guidelines=$guidelinesAccepted", repo.isHidden(id))
            assertTrue(id in repo.hiddenIds.first())
            val restarted = newRepository(communityOn, guidelinesAccepted)
            assertEquals(label, restarted.localHiddenItems.first().single { it.id == id }.label)

            restarted.undoDownvote(id)
            assertFalse("undo brings it back", newRepository(communityOn, guidelinesAccepted).isHidden(id))
        }
    }

    @Test
    fun `a Like for a picture only this phone has never reaches the community service`() = runTest {
        every { identity.currentFirebaseUid() } returns null
        val repo = newRepository()

        for (source in listOf("SELF_HOSTED", "PROCEDURAL", "LOCAL")) {
            assertFalse(repo.upvote("WALLPAPER::$source::own-0a1b2c"))
        }
        coVerify(exactly = 0) { callable.recordCommunityVote(any()) }
        coVerify(exactly = 0) { identity.ensureSignedIn() }

        repo.upvote("WALLPAPER::WALLHAVEN::own-0a1b2c")
        coVerify(exactly = 1) { callable.recordCommunityVote("WALLPAPER::WALLHAVEN::own-0a1b2c") }
    }

    @Test
    fun `an admin's Hide stays on the phone for a picture only the phone has`() {
        assertFalse(mayModerate("WALLPAPER::SELF_HOSTED::own-0a1b2c", isAdmin = true))
        assertFalse(mayModerate("WALLPAPER::LOCAL::content://media/1", isAdmin = true))
        assertTrue(mayModerate("WALLPAPER::WALLHAVEN::abc", isAdmin = true))
        assertTrue("an id with no source in it is a community sound", mayModerate("-Nabc123", isAdmin = true))
        assertFalse(mayModerate("WALLPAPER::WALLHAVEN::abc", isAdmin = false))
    }

    @Test
    fun `labelled hides survive a restart and restore one or all`() = runTest {
        val first = newRepository()
        val neon = HiddenItemLabel(HiddenItemKind.VIDEO, "Neon rain loop", "https://i.redd.it/a.jpg", "Reddit")
        first.hideLocally("reddit_a", neon)
        first.hideLocally("reddit_b", neon.copy(title = "Ocean waves"))
        // Hides from before labels were saved have only the ID.
        first.hideLocally("legacy-id")

        // A new instance reads the same preferences, the way the app does after a restart.
        val restarted = newRepository()
        val items = restarted.localHiddenItems.first()
        assertEquals(setOf("reddit_a", "reddit_b", "legacy-id"), items.map { it.id }.toSet())
        assertEquals(neon, items.first { it.id == "reddit_a" }.label)
        assertNull(items.first { it.id == "legacy-id" }.label)
        assertEquals("unlabeled hides sort last", "legacy-id", items.last().id)

        restarted.unhideLocally(listOf("reddit_a"))
        assertEquals(setOf("reddit_b", "legacy-id"), newRepository().localHiddenIds.value)

        restarted.unhideLocally(restarted.localHiddenItems.first().map { it.id })
        assertTrue(newRepository().localHiddenItems.first().isEmpty())
        assertTrue(newRepository().hiddenIds.first().isEmpty())
    }

    @Test
    fun `undo puts restored items back with their labels and times`() = runTest {
        val repo = newRepository()
        repo.hideLocally("w1", HiddenItemLabel(HiddenItemKind.WALLPAPER, "Space", "https://example.com/t.jpg", "Wallhaven"))
        repo.hideLocally("s1", HiddenItemLabel(HiddenItemKind.SOUND, "Chime", sourceName = "Aura Originals"))
        val before = repo.localHiddenItems.first()

        repo.unhideLocally(before.map { it.id })
        repo.hideLocally(before)

        assertEquals(before, newRepository().localHiddenItems.first())
    }

    @Test
    fun `a damaged label store still lists every hide`() = runTest {
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("aura_votes", Context.MODE_PRIVATE)
            .edit()
            .putStringSet("hidden_ids", setOf("a"))
            .putString("hidden_labels", "{not json")
            .commit()

        assertEquals(listOf(HiddenItem("a", null, 0L)), newRepository().localHiddenItems.first())
    }

    @Test
    fun `a restore finds the stored hide whether it was saved raw or sanitized`() {
        val local = setOf("reddit/a.b", "yt_c_d", "unrelated")

        assertEquals(setOf("reddit/a.b", "yt_c_d"), localHidesFor(listOf("reddit/a.b", "yt.c#d", "not-hidden"), local))
    }
}
