package com.freevibe.ui.screens.settings

import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.OwnSource
import com.freevibe.data.model.OwnSourceAddress
import com.freevibe.data.repository.OwnSourceRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnSourcesViewModelTest {

    private val sources = MutableStateFlow(emptyList<OwnSource>())
    private val switchedOn = MutableStateFlow(false)
    private val passwords = mutableMapOf<String, String>()
    private var phoneKeepsPasswords = true
    private val prefs = mockk<PreferencesManager>()
    private val repository = mockk<OwnSourceRepository>()
    private val address = OwnSourceAddress.Usable("https://nas.example.test/walls/", "matt", "p4ss")

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { prefs.ownSources } returns sources
        every { prefs.ownSourcesSwitchedOn } returns switchedOn
        every { prefs.ownSourcePassword(any()) } answers { passwords[firstArg()].orEmpty() }
        coEvery { prefs.setOwnSourcesSwitchedOn(any()) } answers { switchedOn.value = firstArg() }
        coEvery { prefs.saveOwnSource(any(), any()) } answers {
            val source = firstArg<OwnSource>()
            if (phoneKeepsPasswords) {
                sources.value = sources.value.filterNot { it.id == source.id } + source
                passwords[source.id] = secondArg()
            }
            phoneKeepsPasswords
        }
        coEvery { prefs.removeOwnSource(any()) } answers {
            sources.value = sources.value.filterNot { it.id == firstArg() }
            passwords.remove(firstArg())
        }
        every { repository.statuses } returns MutableStateFlow(emptyMap())
        coEvery { repository.check(any()) } returns emptyList()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the first address switches the sources on and is checked`() {
        OwnSourcesViewModel(prefs, repository).add(address)

        val added = sources.value.single()
        assertEquals("https://nas.example.test/walls/", added.url)
        assertEquals("p4ss", passwords[added.id])
        assertTrue(switchedOn.value)
        coVerify(exactly = 1) { repository.check(listOf(added)) }
    }

    @Test
    fun `adding an address again changes its login and nothing else`() {
        val viewModel = OwnSourcesViewModel(prefs, repository)
        viewModel.add(address)
        val id = sources.value.single().id

        viewModel.add(address.copy(userName = "anna", password = "new"))

        assertEquals(OwnSource(id, address.url, "anna"), sources.value.single())
        assertEquals("new", passwords[id])
    }

    @Test
    fun `Undo brings back a removed address with its password and leaves a paused switch alone`() {
        val viewModel = OwnSourcesViewModel(prefs, repository)
        viewModel.add(address)
        val added = sources.value.single()
        viewModel.setSwitchedOn(false)

        viewModel.remove(added)
        assertTrue(sources.value.isEmpty())
        assertTrue(passwords.isEmpty())
        assertEquals(added, viewModel.removedSource.value)

        viewModel.undoRemove()
        assertEquals(listOf(added), sources.value)
        assertEquals("p4ss", passwords[added.id])
        assertNull(viewModel.removedSource.value)
        assertFalse(switchedOn.value)
        coVerify(exactly = 1) { repository.check(any()) }
    }

    @Test
    fun `a password the phone can't keep is reported, and a good one clears that`() {
        val viewModel = OwnSourcesViewModel(prefs, repository)
        phoneKeepsPasswords = false
        viewModel.add(address)
        assertTrue(viewModel.saveFailed.value)
        assertTrue(sources.value.isEmpty())
        coVerify(exactly = 0) { repository.check(any()) }

        phoneKeepsPasswords = true
        viewModel.add(address)
        assertFalse(viewModel.saveFailed.value)
    }

    @Test
    fun `nothing is asked while the switch is off, and switching on asks at once`() {
        val viewModel = OwnSourcesViewModel(prefs, repository)
        sources.value = listOf(OwnSource("a", address.url))

        viewModel.check()
        coVerify(exactly = 0) { repository.check(any()) }

        viewModel.setSwitchedOn(true)
        coVerify(exactly = 1) { repository.check(sources.value) }
    }
}
