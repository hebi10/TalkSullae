package com.hebi.talksullae

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.hebi.talksullae.ui.entry.WelcomeScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.hebi.talksullae.design.TalkSullaeTheme
import com.hebi.talksullae.firebase.CloudMember
import com.hebi.talksullae.firebase.CloudRoom
import com.hebi.talksullae.firebase.CloudRoomIndex
import com.hebi.talksullae.firebase.Invitation
import com.hebi.talksullae.firebase.InvitationPreview
import com.hebi.talksullae.firebase.JoinResult
import com.hebi.talksullae.firebase.OnlineRoomsRepository
import com.hebi.talksullae.firebase.RoomChatPage
import com.hebi.talksullae.firebase.RoomChatRepository
import com.hebi.talksullae.firebase.RoomReadError
import com.hebi.talksullae.ui.entry.InviteLinkCodec
import com.hebi.talksullae.ui.rooms.OnlineRoomsHost
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OnlineInviteFlowTest {
    @get:Rule val compose = createComposeRule()

    private class PreviewRepository : OnlineRoomsRepository {
        var previewCalls = 0
        var acceptedCalls = 0
        var lastPreviewCode: String? = null
        var failNextPreview = false
        var expiredPreview = false
        var failNextList = false
        var requiresApproval = true
        var joinStatus = "pending"
        var ownerId = "room-owner"
        var watchedRoomId: String? = null
        private val roomId = "a".repeat(20)
        private var onRoomsChanged: ((List<CloudRoomIndex>) -> Unit)? = null

        fun updateMembership(status: String) {
            onRoomsChanged?.invoke(listOf(CloudRoomIndex(roomId, "친구 게임방", status)))
        }
        private fun listener() = object : ListenerRegistration {
            override fun remove() = Unit
        }
        override fun watchMyRooms(uid: String, onResult: (List<CloudRoomIndex>) -> Unit,
                                  onError: (RoomReadError) -> Unit): ListenerRegistration {
            onRoomsChanged = onResult
            if (failNextList) {
                failNextList = false
                onError(RoomReadError("방 목록을 확인하지 못했습니다."))
            } else {
                onResult(emptyList())
            }
            return listener()
        }
        override fun watchRoom(roomId: String, onResult: (CloudRoom?) -> Unit,
                               onError: (RoomReadError) -> Unit): ListenerRegistration {
            watchedRoomId = roomId
            onResult(CloudRoom(roomId, "친구 게임방", "", ownerId, 1, 0, requiresApproval))
            return listener()
        }
        override fun watchMembers(roomId: String, onResult: (List<CloudMember>) -> Unit,
                                  onError: (RoomReadError) -> Unit): ListenerRegistration {
            onResult(emptyList())
            return listener()
        }
        override suspend fun createRoom(name: String, description: String,
                                        approval: Boolean): String = roomId
        override suspend fun createInvitation(roomId: String): Invitation = error("not used")
        override suspend fun previewInvitation(code: String): InvitationPreview {
            previewCalls++
            lastPreviewCode = code
            if (expiredPreview) error("초대가 만료되었거나 취소되었습니다.")
            if (failNextPreview) {
                failNextPreview = false
                error("일시적인 연결 오류")
            }
            return InvitationPreview(roomId, "친구 게임방", "우리만의 방",
                3, requiresApproval, System.currentTimeMillis()+60_000)
        }
        override suspend fun requestJoin(code: String): JoinResult {
            acceptedCalls++
            return JoinResult(roomId, joinStatus)
        }
        override suspend fun changeMember(roomId: String, targetUid: String,
                                          action: String) = Unit
        override suspend fun leaveRoom(roomId: String) = Unit
    }

    @Test
    fun welcomeSeparatesStartAndInviteAtLargeFontScale() {
        var start = 0
        var invite = 0
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(
                LocalDensity provides Density(density, 2f)
            ) {
                TalkSullaeTheme(darkTheme = false) {
                    WelcomeScreen(true, { start++ }, { invite++ }, false)
                }
            }
        }
        compose.onNodeWithText("초대 코드로 입장").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(0, start) }
        compose.onNodeWithText("게임 시작하기").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, invite)
            assertEquals(1, start)
        }
    }

    @Test fun codeEntryAfterLoginOpensOnlyOneFormAndNeverAutoJoins() {
        val repo = PreviewRepository()
        var handled = 0
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "code-entry", accountName = "민지", accountAvatar = "부엉이",
                    onClose = {}, onSignOut = {}, repository = repo,
                    openCodeEntry = true, onCodeEntryOpened = { handled++ }
                )
            }
        }
        compose.onNodeWithTag("online-join-code").assertExists()
        compose.onNodeWithTag("online-create-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("online-join-code").assertDoesNotExist()
        compose.onNodeWithTag("online-room-name").assertExists()
        compose.onNodeWithTag("online-join-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("online-room-name").assertDoesNotExist()
        compose.onNodeWithTag("online-join-code").assertExists()
        compose.runOnIdle {
            assertEquals(1, handled)
            assertEquals(0, repo.previewCalls)
            assertEquals(0, repo.acceptedCalls)
        }
    }

    @Test fun pendingInviteWaitsForListRetryInsteadOfHidingAccessFailure() {
        val repo = PreviewRepository().apply { failNextList = true }
        val code = "a".repeat(20) + "." + "B".repeat(43)
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "invite-recovery", accountName = "민지",
                    onClose = {}, onSignOut = {}, repository = repo,
                    incomingInviteCode = code, incomingInviteDeliveryId = 1L
                )
            }
        }
        compose.onNodeWithTag("room-connection-waiting").assertDoesNotExist()
        compose.onNodeWithText("오류: 방 목록을 확인하지 못했습니다.").assertExists()
        compose.onNodeWithTag("online-create-toggle").assertDoesNotExist()
        compose.onNodeWithTag("online-join-submit").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, repo.previewCalls) }
        compose.onNodeWithText("방 목록 다시 시도").performScrollTo().performClick()
        compose.onNodeWithTag("live-invite-confirm").assertExists()
        compose.runOnIdle { assertEquals(1, repo.previewCalls) }
    }

    @Test fun pastedFullMessageRequiresExplicitConfirmationAndClearsAfterJoin() {
        val code = "a".repeat(20) + "." + "B".repeat(43)
        val repo = PreviewRepository()
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "paste-test", accountName = "민지",
                    onClose = {}, onSignOut = {}, repository = repo
                )
            }
        }
        val text = requireNotNull(InviteLinkCodec.shareMessage("친구 게임방", code, false))
        compose.onNodeWithTag("online-join-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("online-join-code").performScrollTo().performTextInput("talksullae://invite?code=bad")
        compose.onNodeWithTag("online-join-submit").performScrollTo().performClick()
        compose.onNodeWithText("방 링크나 초대 코드 형식이 올바르지 않습니다.", substring = true).assertExists()
        compose.runOnIdle { assertEquals(0, repo.previewCalls) }
        compose.onNodeWithTag("live-invite-replace").performScrollTo().performClick()
        compose.onNodeWithTag("online-join-code").performScrollTo().performTextInput(text)
        compose.onNodeWithTag("online-join-submit").performScrollTo().performClick()
        compose.onNodeWithTag("live-invite-confirm").assertExists()
        compose.runOnIdle {
            assertEquals(code, repo.lastPreviewCode)
            assertEquals(1, repo.previewCalls)
            assertEquals(0, repo.acceptedCalls)
        }
        compose.onNodeWithTag("live-invite-confirm").performClick()
        compose.onNodeWithText("가입 요청이 접수됐습니다. 방장의 승인을 기다립니다.").assertExists()
        compose.onNodeWithTag("online-join-code").assertDoesNotExist()
        compose.onNodeWithTag("online-join-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("online-join-code").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))
        )
        compose.runOnIdle { assertEquals(1, repo.acceptedCalls) }
    }

    @Test fun pastedVersion050InvitationCanBeCancelledWithoutJoining() {
        val code = "a".repeat(20) + "." + "B".repeat(43)
        val repo = PreviewRepository()
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "paste-old-test", accountName = "민지",
                    onClose = {}, onSignOut = {}, repository = repo
                )
            }
        }
        val old = "친구 게임방 톡술래 초대\ntalksullae://invite?code=$code\n\n초대 코드: $code\n" +
            "앱 설치 후 링크를 다시 열거나 초대 코드를 입력해 주세요."
        compose.onNodeWithTag("online-join-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("online-join-code").performScrollTo().performTextInput(old)
        compose.onNodeWithTag("online-join-submit").performScrollTo().performClick()
        compose.onNodeWithTag("live-invite-confirm").assertExists()
        compose.onNodeWithText("취소").performClick()
        compose.onNodeWithTag("live-invite-confirm").assertDoesNotExist()
        compose.onNodeWithTag("online-join-code").assertDoesNotExist()
        compose.onNodeWithTag("online-join-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("online-join-code").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))
        )
        compose.runOnIdle {
            assertEquals(code, repo.lastPreviewCode)
            assertEquals(1, repo.previewCalls)
            assertEquals(0, repo.acceptedCalls)
        }
    }

    @Test fun incomingInviteShowsServerPreviewBeforeConfirmedJoin() {
        val code = "a".repeat(20) + "." + "B".repeat(43)
        val repo = PreviewRepository()
        var handled = 0
        var pending by mutableStateOf(InviteLinkCodec.read(InviteLinkCodec.encode(code)))
        var deliveryId by mutableLongStateOf(1L)
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "invite-test-user", accountName = "실제닉네임",
                    onClose = {}, onSignOut = {}, repository = repo,
                    incomingInviteCode = pending,
                    incomingInviteDeliveryId = deliveryId,
                    onInviteCodeHandled = { pending = null; handled++ }
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("가입 승인 필요").assertExists()
        compose.onNodeWithTag("live-invite-confirm").assertExists().performClick()
        compose.waitForIdle()
        assertEquals(1, repo.previewCalls)
        assertEquals(1, repo.acceptedCalls)
        assertEquals(1, handled)
        compose.onNodeWithText("가입 요청이 접수됐습니다. 방장의 승인을 기다립니다.").assertExists()
        compose.onNodeWithTag("live-invite-enter-room").assertDoesNotExist()
        compose.runOnIdle { repo.updateMembership("pending") }
        compose.onNodeWithTag("live-invite-enter-room").assertDoesNotExist()
        compose.runOnIdle { repo.updateMembership("active") }
        compose.onNodeWithText("방장이 가입을 승인했습니다.").assertExists()
        compose.onNodeWithTag("live-invite-enter-room").assertExists()
        compose.runOnIdle { repo.updateMembership("removed") }
        compose.onNodeWithTag("live-invite-enter-room").assertDoesNotExist()
    }

    @Test fun sameExternalInviteRedeliveryRetriesAfterNetworkFailure() {
        val code = "a".repeat(20) + "." + "B".repeat(43)
        val repo = PreviewRepository().apply { failNextPreview = true }
        var pending by mutableStateOf<String?>(code)
        var deliveryId by mutableLongStateOf(1L)
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "retry-invite-user", accountName = "실제닉네임",
                    onClose = {}, onSignOut = {}, repository = repo,
                    incomingInviteCode = pending,
                    incomingInviteDeliveryId = deliveryId,
                    onInviteCodeHandled = { pending = null }
                )
            }
        }
        compose.waitForIdle()
        assertEquals(1, repo.previewCalls)
        compose.onNodeWithTag("live-invite-replace").assertDoesNotExist()
        compose.runOnIdle { deliveryId++ }
        compose.waitForIdle()
        compose.onNodeWithTag("live-invite-confirm").assertExists()
        assertEquals(2, repo.previewCalls)
        compose.onNodeWithText("취소").performClick()
        compose.runOnIdle {
            repo.expiredPreview = true
            pending = code
            deliveryId++
        }
        compose.waitForIdle()
        compose.onNodeWithText("방장에게 새 초대를 요청해 주세요.", substring = true).assertExists()
        compose.onNodeWithTag("live-invite-replace").performScrollTo().performClick()
        compose.onNodeWithTag("online-join-code").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))
        )
        compose.runOnIdle {
            assertEquals(0, repo.acceptedCalls)
            assertEquals(3, repo.previewCalls)
            repo.expiredPreview = false
            pending = "c".repeat(20) + "." + "D".repeat(43)
            deliveryId++
        }
        compose.waitForIdle()
        compose.onNodeWithTag("live-invite-confirm").assertExists()
        assertEquals(4, repo.previewCalls)
    }


    @Test fun directJoinDoesNotShowApprovalOnlyRestriction() {
        val code = "a".repeat(20) + "." + "B".repeat(43)
        val repo = PreviewRepository().apply { requiresApproval = false }
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(uid = "direct-invite-user", accountName = "QA",
                    onClose = {}, onSignOut = {}, repository = repo,
                    incomingInviteCode = code, incomingInviteDeliveryId = 1L)
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("바로 가입 가능").assertExists()
        compose.onNodeWithText("승인 전에는 방의 채팅·멤버 정보·게임 기록을 볼 수 없습니다.").assertDoesNotExist()
        compose.onNodeWithTag("live-invite-confirm").assertExists()
        compose.runOnIdle { assertEquals(0, repo.acceptedCalls) }
    }

    @Test fun activeJoinOffersEntryAfterTheRoomListConfirmsAccess() {
        val code = "a".repeat(20) + "." + "B".repeat(43)
        val repo = PreviewRepository().apply {
            requiresApproval = false
            joinStatus = "active"
        }
        var incomingCode by mutableStateOf<String?>(code)
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "active-invite-user", accountName = "QA",
                    onClose = {}, onSignOut = {}, repository = repo,
                    chatRepository = EmptyChatRepository(),
                    incomingInviteCode = incomingCode, incomingInviteDeliveryId = 1,
                    onInviteCodeHandled = { incomingCode = null }
                )
            }
        }
        compose.onNodeWithTag("live-invite-confirm").assertIsDisplayed().performClick()
        compose.onNodeWithText("방 목록과 동기화하는 중입니다.").assertExists()
        compose.onNodeWithTag("live-invite-enter-room").assertDoesNotExist()
        compose.runOnIdle { repo.updateMembership("active") }
        compose.runOnIdle { assertEquals(null, repo.watchedRoomId) }
        compose.onNodeWithTag("live-invite-enter-room").assertIsDisplayed().performClick()
        compose.onNodeWithTag("online-chat-host").assertExists()
        compose.onNodeWithTag("live-room-first-invite").assertDoesNotExist()
        compose.runOnIdle { assertEquals("a".repeat(20), repo.watchedRoomId) }
    }

    @Test fun newRoomOwnerCanOpenInvitationControlsFromChat() {
        val uid = "new-room-owner"
        val repo = PreviewRepository().apply { ownerId = uid }
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = uid, accountName = "QA", onClose = {}, onSignOut = {},
                    repository = repo, chatRepository = EmptyChatRepository()
                )
            }
        }
        compose.onNodeWithTag("online-create-toggle").performClick()
        compose.onNodeWithTag("online-room-name").performScrollTo().performTextInput("친구 게임방")
        compose.onNodeWithTag("online-create-submit").performScrollTo().performClick()
        compose.runOnIdle { repo.updateMembership("active") }
        compose.onNodeWithTag("live-room-first-invite").assertIsDisplayed().performClick()
        compose.onNodeWithTag("live-invite-generate").assertExists()
    }

    private class EmptyChatRepository : RoomChatRepository {
        override fun watchRecent(
            roomId: String, onPage: (RoomChatPage) -> Unit, onError: (String) -> Unit
        ): ListenerRegistration {
            onPage(RoomChatPage(emptyList(), null, false, false))
            return object : ListenerRegistration {
                override fun remove() = Unit
            }
        }

        override suspend fun loadOlder(roomId: String, cursor: DocumentSnapshot): RoomChatPage =
            RoomChatPage(emptyList(), null, false, false)

        override suspend fun sendMessage(roomId: String, requestId: String, text: String): String =
            error("not used")
    }
}
