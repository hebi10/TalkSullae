package com.hebi.talksullae.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TalkSullaeRouteRestorationTest {
    private val previewRoutes = listOf("create", "room", "game", "invite", "members")

    @Test fun releaseRestoresPreviewRoutesToOnlineSignIn() {
        for (route in previewRoutes) {
            assertEquals("onboarding", restoreTalkSullaeRoute(route, allowDemo = false, configured = true))
        }
    }

    @Test fun unavailableServiceRestoresPreviewRoutesToWelcome() {
        for (route in previewRoutes) {
            assertEquals("welcome", restoreTalkSullaeRoute(route, allowDemo = false, configured = false))
        }
    }

    @Test fun restoresLegitimateRoutesForTheirBuild() {
        assertEquals("room", restoreTalkSullaeRoute("room", allowDemo = true, configured = false))
        assertEquals("main", restoreTalkSullaeRoute("main", allowDemo = false, configured = true))
        assertEquals("settings", restoreTalkSullaeRoute("settings", allowDemo = false, configured = true))
    }
}
