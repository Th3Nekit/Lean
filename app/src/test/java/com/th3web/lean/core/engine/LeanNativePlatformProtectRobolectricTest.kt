package com.th3web.lean.core.engine

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LeanNativePlatformProtectRobolectricTest {
    @Test
    fun autoDetectInterfaceControlDoesNotThrowWhenNoVPNServiceIsInstalled() {
        val platform = LeanNativePlatform(RuntimeEnvironment.getApplication())

        platform.autoDetectInterfaceControl(fd = 42)
    }

    @Test
    fun autoDetectInterfaceControlStillProtectsThroughTheInstalledService() {
        val platform = LeanNativePlatform(RuntimeEnvironment.getApplication())
        val service = RecordingProtectService()
        ActiveNativeService.install(service)
        try {
            platform.autoDetectInterfaceControl(fd = 7)
            org.junit.Assert.assertEquals(listOf(7), service.protectedFds)
        } finally {
            ActiveNativeService.uninstall(service)
        }
    }

    private class RecordingProtectService : NativeServiceBridge {
        val protectedFds = mutableListOf<Int>()
        override fun openTun(tunJson: String, platformOptionsJson: String): Long = 1L
        override fun protectSocket(fd: Int) { protectedFds += fd }
        override fun currentNetwork(): android.net.Network? = null
        override fun selectorChanged(tag: String, selected: String) = Unit
    }
}
