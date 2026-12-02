package com.hebi.talksullae.data

import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ReleaseDemoDataTest {
    @Test
    fun releaseDoesNotCompileDebugDemoFixtures() {
        assertNull(localDemoData)
        assertThrows(ClassNotFoundException::class.java) {
            Class.forName("com.hebi.talksullae.data.DemoCatalog", false, javaClass.classLoader)
        }
        assertThrows(ClassNotFoundException::class.java) {
            Class.forName("com.hebi.talksullae.data.DemoRoomMembers", false, javaClass.classLoader)
        }
    }
}
