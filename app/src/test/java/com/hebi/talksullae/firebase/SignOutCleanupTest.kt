package com.hebi.talksullae.firebase

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

class SignOutCleanupTest {
    @Test
    fun notificationFailureStillClearsTheLocalSession() = runBlocking {
        val cleared = mutableListOf<String>()
        completeLocalSignOut(
            disablePush = { error("Notification service unavailable") },
            clearAuth = { cleared += "auth" },
            clearDrafts = { cleared += "drafts" }
        )
        assertEquals(listOf("auth", "drafts"), cleared)
    }

    @Test
    fun cancellationClearsTheLocalSessionAndIsPropagated() = runBlocking {
        val cleared = mutableListOf<String>()
        val cancellation = CancellationException("Sign-out interrupted")
        try {
            completeLocalSignOut(
                disablePush = { throw cancellation },
                clearAuth = { cleared += "auth" },
                clearDrafts = { cleared += "drafts" }
            )
            fail("Expected cancellation")
        } catch (actual: CancellationException) {
            // Coroutine stacktrace recovery can copy an exception across suspension.
            assertEquals(cancellation.message, actual.message)
        }
        assertEquals(listOf("auth", "drafts"), cleared)
    }

    @Test
    fun authenticationCleanupFailureStillClearsDrafts() = runBlocking {
        var draftsCleared = false
        val failure = IllegalStateException("Authentication cleanup failed")
        try {
            completeLocalSignOut(
                disablePush = {},
                clearAuth = { throw failure },
                clearDrafts = { draftsCleared = true }
            )
            fail("Expected authentication cleanup failure")
        } catch (actual: IllegalStateException) {
            assertSame(failure, actual)
        }
        assertEquals(true, draftsCleared)
    }

    @Test
    fun notificationCleanupRunsBeforeLocalSignOut() = runBlocking {
        val cleared = mutableListOf<String>()
        completeLocalSignOut(
            disablePush = { cleared += "push" },
            clearAuth = { cleared += "auth" },
            clearDrafts = { cleared += "drafts" }
        )
        assertEquals(listOf("push", "auth", "drafts"), cleared)
    }
}
