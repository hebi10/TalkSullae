package com.hebi.talksullae.data

import com.hebi.talksullae.BuildConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ReleaseDemoDataTest {
    @Test
    fun releaseDoesNotCompileDebugDemoFixtures() {
        assertFalse(BuildConfig.DEMO_MODE_ENABLED)
        assertNull(localDemoData)
        assertThrows(ClassNotFoundException::class.java) {
            Class.forName("com.hebi.talksullae.data.DemoCatalog", false, javaClass.classLoader)
        }
        assertThrows(ClassNotFoundException::class.java) {
            Class.forName("com.hebi.talksullae.data.DemoRoomMembers", false, javaClass.classLoader)
        }
    }
}
