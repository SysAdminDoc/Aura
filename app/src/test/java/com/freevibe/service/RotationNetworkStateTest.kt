package com.freevibe.service

import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

/** Reads the phone's own network state, the part every other rotation test fakes. */
@RunWith(RobolectricTestRunner::class)
class RotationNetworkStateTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    @Before
    fun setUp() {
        shadowOf(connectivity).setDefaultNetworkActive(true)
    }

    @Test
    fun `a validated network is connected`() {
        activeNetworkHas(NetworkCapabilities.NET_CAPABILITY_INTERNET, NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        assertEquals(
            RotationNetworkState(connected = true, metered = connectivity.isActiveNetworkMetered),
            readRotationNetworkState(context),
        )
    }

    @Test
    fun `a captive portal reads as offline`() {
        activeNetworkHas(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        assertEquals(false, readRotationNetworkState(context).connected)
    }

    @Test
    fun `a network with no internet access reads as offline`() {
        activeNetworkHas(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        assertEquals(false, readRotationNetworkState(context).connected)
    }

    @Test
    fun `no active network reads as offline`() {
        activeNetworkHas(NetworkCapabilities.NET_CAPABILITY_INTERNET, NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        shadowOf(connectivity).setDefaultNetworkActive(false)

        assertEquals(false, readRotationNetworkState(context).connected)
    }

    @Test
    fun `metered follows what Android says about the active network`() {
        listOf(true, false).forEach { metered ->
            val manager = mockk<ConnectivityManager>()
            every { manager.activeNetwork } returns connectivity.activeNetwork
            every { manager.getNetworkCapabilities(any()) } returns null
            every { manager.isActiveNetworkMetered } returns metered

            assertEquals(
                RotationNetworkState(connected = false, metered = metered),
                readRotationNetworkState(contextWith(manager)),
            )
        }
    }

    @Test
    fun `an unreadable network lets the rotation try but never on Wi-Fi only`() {
        val broken = mockk<ConnectivityManager>()
        every { broken.activeNetwork } throws SecurityException("ACCESS_NETWORK_STATE")

        listOf(contextWith(null), contextWith(broken)).forEach { unreadable ->
            val state = readRotationNetworkState(unreadable)
            assertEquals(RotationNetworkAccess.ALLOWED, rotationNetworkAccess(state, wifiOnly = false))
            assertEquals(RotationNetworkAccess.WAITING_FOR_WIFI, rotationNetworkAccess(state, wifiOnly = true))
        }
    }

    private fun activeNetworkHas(vararg capabilities: Int) {
        val networkCapabilities = ShadowNetworkCapabilities.newInstance()
        capabilities.forEach { shadowOf(networkCapabilities).addCapability(it) }
        shadowOf(connectivity).setNetworkCapabilities(connectivity.activeNetwork, networkCapabilities)
    }

    private fun contextWith(manager: ConnectivityManager?): Context = object : ContextWrapper(context) {
        override fun getSystemService(name: String): Any? =
            if (name == Context.CONNECTIVITY_SERVICE) manager else super.getSystemService(name)
    }
}
