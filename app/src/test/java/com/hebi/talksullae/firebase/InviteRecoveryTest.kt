package com.hebi.talksullae.firebase

import com.hebi.talksullae.ui.entry.InviteLinkCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteRecoveryTest {
    private val state = OnlineRoomsState(
        loading = false,
        joinPreview = InvitationPreview("room", "우리 방", "", 3, true, 1000L),
        pendingJoinCode = "example"
    )

    @Test fun expiredAndMalformedInvitesCannotReuseAnEarlierConfirmation() {
        val expired = state.withInviteFailure("초대가 만료되었거나 취소되었습니다.")
        val invalid = state.withInviteFailure(InviteLinkCodec.INVALID_INPUT)
        for (failed in listOf(expired, invalid)) {
            assertTrue(failed.canReplaceInvite)
            assertNull(failed.joinPreview)
            assertNull(failed.pendingJoinCode)
        }
        assertTrue(expired.error.orEmpty().contains("방장에게 새 초대"))
        assertTrue(invalid.error.orEmpty().contains("형식"))
    }

    @Test fun networkAndRestrictionErrorsDoNotSuggestBypassingMembershipChecks() {
        for (message in listOf("일시적인 연결 오류", "이 방에서는 참여가 제한되어 새 초대 코드로도 다시 들어갈 수 없습니다.")) {
            val failed = state.withInviteFailure(message)
            assertFalse(failed.canReplaceInvite)
            assertEquals(message, failed.error)
        }
    }
}
