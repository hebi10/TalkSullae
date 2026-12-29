package com.hebi.talksullae

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.hebi.talksullae.game.core.GamePhase
import com.hebi.talksullae.game.online.GameReadError
import com.hebi.talksullae.game.online.OnlineGameSessionRepository
import com.hebi.talksullae.game.online.OnlineGameSnapshot
import com.hebi.talksullae.ui.rooms.OnlineRoomsHost
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnlineRoomGameRecoveryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val roomId = "12345678901234567890"
    private val people = listOf(
        CloudMember("owner", "민지", "active"),
        CloudMember("friend1", "지훈", "active"),
        CloudMember("friend2", "수빈", "active"),
        CloudMember("friend3", "도윤", "active")
    )

    private enum class Source { LIST, ROOM, MEMBERS }
    private data class Fixture(val rooms: Rooms, val games: Games)

    private fun mount(gameId: String): Fixture {
        val rooms = Rooms(CloudRoom(roomId, "친구 게임방", "", "owner", 4, 0, false), people)
        val games = Games(CaptureGameRepository(roomId, people, gameId, GamePhase.PLAYING))
        val chat = EmptyChatRepository()
        compose.configureGameChatWindow()
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "owner", accountName = "민지", onClose = {}, onSignOut = {},
                    repository = rooms, chatRepository = chat, gameRepository = games
                )
            }
        }
        openGame(gameId)
        return Fixture(rooms, games)
    }

    private fun waitTag(tag: String) {
        compose.waitUntil(8000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitText(text: String) {
        compose.waitUntil(8000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun clickTag(tag: String) {
        val node = compose.onNodeWithTag(tag)
        if (!node.isDisplayed()) node.performScrollTo()
        node.performClick()
    }

    private fun clickText(text: String) {
        val node = compose.onNodeWithText(text)
        if (!node.isDisplayed()) node.performScrollTo()
        node.performClick()
    }

    private fun openGame(gameId: String) {
        waitText("입장")
        clickText("입장")
        waitTag("live-room-tab-games")
        clickTag("live-room-tab-games")
        waitTag("live-game-" + gameId)
        clickTag("live-game-" + gameId)
        waitTag(gameId + "-game-host")
    }

    private fun waitForHost(openedGame: String, createdGame: String = openedGame) {
        val room = CloudRoom(roomId, "친구 게임방", "", "owner", 4, 0, false)
        val rooms = Rooms(room, people)
        val games = Games(
            CaptureGameRepository(roomId, people.take(3), createdGame, GamePhase.WAITING)
        ).apply { available = false }
        val chat = EmptyChatRepository()
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "friend3", accountName = "도윤", onClose = {}, onSignOut = {},
                    repository = rooms, chatRepository = chat, gameRepository = games
                )
            }
        }
        openGame(openedGame)
        waitText("게임 다시 확인")
        compose.onNodeWithTag("$openedGame-join").assertDoesNotExist()
        val active = room.copy(activeGameSessionId = "c".repeat(64))
        compose.runOnIdle {
            assertEquals(1, games.findCalls)
            games.available = true
            rooms.updateRoomSnapshot(active)
        }
        if (createdGame != openedGame) {
            waitTag("active-game-resume")
            clickTag("active-game-resume")
            waitTag("$createdGame-game-host")
            compose.onNodeWithTag("$openedGame-game-host").assertDoesNotExist()
        }
        waitTag("$createdGame-join")
        val lookups = games.findCalls
        compose.runOnIdle { rooms.updateRoomSnapshot(active.copy(memberCount = 5)) }
        compose.runOnIdle {
            assertEquals(lookups, games.findCalls)
            assertEquals(0, games.actionCalls)
        }
    }

    @Test fun earlyIdentityGuestDiscoversTheLobby() = waitForHost("identity")
    @Test fun earlyLiarGuestDiscoversTheLobby() = waitForHost("liar")
    @Test fun earlyForbiddenGuestDiscoversTheLobby() = waitForHost("forbidden")
    @Test fun earlyBalanceGuestDiscoversTheLobby() = waitForHost("balance")
    @Test fun wrongGameOpensTheCurrentLobbyWithOneTap() = waitForHost("identity", "liar")

    @Test fun pendingApprovalClosesWhenAnotherDeviceApprovesOrTransfersOwnership() {
        val room = CloudRoom(roomId, "친구 게임방", "", "owner", 3, 1, true)
        val pending = people.take(3) + people.last().copy(status = "pending")
        val rooms = Rooms(room, pending)
        val chat = EmptyChatRepository()
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "owner", accountName = "민지", onClose = {}, onSignOut = {},
                    repository = rooms, chatRepository = chat
                )
            }
        }
        waitText("입장")
        clickText("입장")
        waitTag("live-room-tab-members")
        clickTag("live-room-tab-members")
        clickText("승인")
        waitText("가입 승인")
        compose.runOnIdle { rooms.updateMembersSnapshot(people) }
        compose.onNodeWithText("가입 승인").assertDoesNotExist()
        compose.runOnIdle { rooms.updateMembersSnapshot(pending) }
        clickText("승인")
        waitText("가입 승인")
        compose.runOnIdle { rooms.updateRoomSnapshot(room.copy(ownerId = "friend1")) }
        compose.onNodeWithText("가입 승인").assertDoesNotExist()
        compose.onNodeWithText("승인").assertDoesNotExist()
    }

    @Test fun offlineRoomListHidesCachedNamesAndStillAllowsSignOut() {
        val rooms = Rooms(CloudRoom(roomId, "친구 게임방", "", "owner", 4, 0, false), people)
        var signedOut = false
        compose.setContent {
            TalkSullaeTheme {
                OnlineRoomsHost(
                    uid = "owner", accountName = "민지", onClose = {},
                    onSignOut = { signedOut = true }, repository = rooms, showClose = false
                )
            }
        }
        waitText("입장")
        compose.runOnIdle { rooms.disconnect(Source.LIST) }
        waitTag("room-connection-waiting")
        compose.onNodeWithText("친구 게임방").assertDoesNotExist()
        compose.onNodeWithText("입장").assertDoesNotExist()
        clickText("Google 계정 로그아웃")
        compose.runOnIdle { assertTrue(signedOut) }
    }

    @Test fun listCacheLossKeepsRealGameHostAndMessageRequest() =
        verifyIdentityRecovery(Source.LIST)

    @Test fun roomCacheLossKeepsRealGameHostAndMessageRequest() =
        verifyIdentityRecovery(Source.ROOM)

    @Test fun memberCacheLossKeepsRealGameHostAndMessageRequest() =
        verifyIdentityRecovery(Source.MEMBERS)

    private fun verifyIdentityRecovery(source: Source) {
        val (rooms, games) = mount("identity")
        val draft = "연결이 복구되면 이어서 이야기해요"
        try {
            waitText("내 동물 별칭: 고양이")
            compose.typeAndSendGameChat("identity-chat-input", "identity-chat-send", draft)
            waitText("메시지 재시도")
            compose.runOnIdle {
                games.holdRecoveryRestore = true
                rooms.disconnect(source)
            }
            waitTag("room-connection-waiting")
            compose.onNodeWithTag("identity-chat-input").assertDoesNotExist()
            compose.onNodeWithText("내 동물 별칭: 고양이").assertDoesNotExist()
            compose.onNodeWithText("나는 즉흥 여행이 좋아.").assertDoesNotExist()
            compose.runOnIdle {
                // The game query can still be server-confirmed while its parent is not.
                games.replaySession()
                assertEquals(1, games.restoreCalls)
                assertEquals(1, games.findCalls)
                assertEquals(0, games.sessionRemovals)
                assertEquals(2, rooms.listSubscriptions)
                assertEquals(2, rooms.roomSubscriptions)
                assertEquals(2, rooms.memberSubscriptions)
                rooms.confirmList()
            }
            compose.onNodeWithTag("room-connection-waiting").assertExists()
            compose.runOnIdle { rooms.confirmRoom() }
            compose.onNodeWithTag("room-connection-waiting").assertExists()
            compose.runOnIdle {
                rooms.holdSnapshots = false
                rooms.confirmMembers()
            }
            compose.waitUntil(8000) { games.restoreCalls == 2 }
            compose.onNodeWithText("내 동물 별칭: 고양이").assertDoesNotExist()
            compose.onNodeWithTag("identity-chat-input").assertTextContains(draft)
            compose.runOnIdle { games.recoveryRestoreGate.complete(Unit) }
            waitText("내 동물 별칭: 고양이")
            compose.runOnIdle {
                assertEquals(1, games.findCalls)
                assertEquals(2, games.sessionSubscriptions)
            }
            clickText("메시지 재시도")
            compose.waitUntil(8000) { games.messageCalls == 2 }
            compose.runOnIdle {
                assertEquals(games.messageRequestIds[0], games.messageRequestIds[1])
                assertEquals(listOf(draft, draft), games.messageTexts)
            }
            compose.onNodeWithTag("identity-chat-input").assert(
                SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))
            )
        } finally {
            compose.runOnIdle { games.recoveryRestoreGate.complete(Unit) }
        }
    }

    @Test fun balanceParentRecoveryKeepsTheUncertainChoiceRequest() {
        val (rooms, games) = mount("balance")
        waitTag("balance-choice-A")
        clickTag("balance-choice-A")
        clickTag("balance-own-submit")
        waitText("같은 요청 재시도")
        compose.runOnIdle { rooms.disconnect(Source.ROOM) }
        waitTag("room-connection-waiting")
        compose.onNodeWithTag("balance-choice-A").assertDoesNotExist()
        compose.runOnIdle { rooms.resumeAll() }
        waitText("같은 요청 재시도")
        compose.runOnIdle {
            assertEquals(1, games.findCalls)
            assertEquals(2, games.sessionSubscriptions)
        }
        clickText("같은 요청 재시도")
        compose.waitUntil(8000) { games.actionCalls == 2 }
        compose.runOnIdle {
            assertEquals(games.actionRequestIds[0], games.actionRequestIds[1])
            assertEquals(mapOf("kind" to "submit", "choice" to "A"), games.actions[1])
        }
    }

    @Test fun fatalMemberRevocationClearsTheGameAndRejectsLateParentCallbacks() {
        val (rooms, games) = mount("identity")
        waitText("내 동물 별칭: 고양이")
        compose.typeAndSendGameChat(
            "identity-chat-input", "identity-chat-send", "권한 제거 전의 작성 내용"
        )
        waitText("메시지 재시도")
        compose.runOnIdle { rooms.disconnect(Source.MEMBERS) }
        waitTag("room-connection-waiting")
        compose.runOnIdle { rooms.revokeMembers() }
        waitTag("online-rooms-host")
        compose.runOnIdle {
            assertTrue(games.sessionRemovals > 0)
            // Removed parent and game listeners deliberately deliver late results.
            rooms.resumeAll()
            games.replaySession()
        }
        compose.onNodeWithTag("identity-game-host").assertDoesNotExist()
        compose.onNodeWithText("권한 제거 전의 작성 내용").assertDoesNotExist()
        compose.onNodeWithText("메시지 재시도").assertDoesNotExist()
        openGame("identity")
        waitText("내 동물 별칭: 고양이")
        compose.onNodeWithTag("identity-chat-input").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))
        )
        compose.onNodeWithText("메시지 재시도").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(2, games.findCalls)
            assertEquals(1, games.messageCalls)
        }
    }

    private class Watch<T>(
        val result: (T) -> Unit,
        val error: (RoomReadError) -> Unit
    ) {
        var removed = false
        fun registration() = ListenerRegistration { removed = true }
    }

    private class Rooms(
        private val room: CloudRoom,
        private val people: List<CloudMember>
    ) : OnlineRoomsRepository {
        var holdSnapshots = false
        @Volatile var listSubscriptions = 0
        @Volatile var roomSubscriptions = 0
        @Volatile var memberSubscriptions = 0
        private lateinit var listWatch: Watch<List<CloudRoomIndex>>
        private lateinit var roomWatch: Watch<CloudRoom?>
        private lateinit var memberWatch: Watch<List<CloudMember>>

        private fun entries() = listOf(CloudRoomIndex(room.id, room.name, "active"))

        override fun watchMyRooms(
            uid: String, onResult: (List<CloudRoomIndex>) -> Unit,
            onError: (RoomReadError) -> Unit
        ): ListenerRegistration {
            listSubscriptions++
            val watch = Watch(onResult, onError)
            listWatch = watch
            if (!holdSnapshots) watch.result(entries())
            return watch.registration()
        }

        override fun watchRoom(
            roomId: String, onResult: (CloudRoom?) -> Unit,
            onError: (RoomReadError) -> Unit
        ): ListenerRegistration {
            roomSubscriptions++
            val watch = Watch(onResult, onError)
            roomWatch = watch
            if (!holdSnapshots) watch.result(room)
            return watch.registration()
        }

        override fun watchMembers(
            roomId: String, onResult: (List<CloudMember>) -> Unit,
            onError: (RoomReadError) -> Unit
        ): ListenerRegistration {
            memberSubscriptions++
            val watch = Watch(onResult, onError)
            memberWatch = watch
            if (!holdSnapshots) watch.result(people)
            return watch.registration()
        }

        fun disconnect(source: Source) {
            holdSnapshots = true
            val error = RoomReadError("방 서버 연결 대기", waitingForServer = true)
            when (source) {
                Source.LIST -> listWatch.error(error)
                Source.ROOM -> roomWatch.error(error)
                Source.MEMBERS -> memberWatch.error(error)
            }
        }

        // Ignoring removed here verifies generation checks against queued callbacks.
        fun updateRoomSnapshot(value: CloudRoom) = roomWatch.result(value)
        fun updateMembersSnapshot(value: List<CloudMember>) = memberWatch.result(value)
        fun confirmList() = listWatch.result(entries())
        fun confirmRoom() = roomWatch.result(room)
        fun confirmMembers() = memberWatch.result(people)
        fun resumeAll() {
            holdSnapshots = false
            confirmList()
            confirmRoom()
            confirmMembers()
        }
        fun revokeMembers() = memberWatch.error(RoomReadError("방 접근 권한이 변경되었습니다."))

        override suspend fun createRoom(name: String, description: String, approval: Boolean): String =
            error("not used")
        override suspend fun createInvitation(roomId: String): Invitation = error("not used")
        override suspend fun previewInvitation(code: String): InvitationPreview = error("not used")
        override suspend fun requestJoin(code: String): JoinResult = error("not used")
        override suspend fun changeMember(roomId: String, targetUid: String, action: String) = Unit
        override suspend fun leaveRoom(roomId: String) = Unit
    }

    private class Games(
        private val delegate: OnlineGameSessionRepository
    ) : OnlineGameSessionRepository by delegate {
        var available = true
        @Volatile var findCalls = 0
        @Volatile var restoreCalls = 0
        @Volatile var sessionSubscriptions = 0
        @Volatile var sessionRemovals = 0
        @Volatile var messageCalls = 0
        @Volatile var actionCalls = 0
        var holdRecoveryRestore = false
        val recoveryRestoreGate = CompletableDeferred<Unit>()
        val messageRequestIds = mutableListOf<String>()
        val messageTexts = mutableListOf<String>()
        val actionRequestIds = mutableListOf<String>()
        val actions = mutableListOf<Map<String, Any>>()
        private var lastSession: OnlineGameSnapshot? = null
        private var onSession: ((OnlineGameSnapshot?) -> Unit)? = null

        override suspend fun findActiveSession(roomId: String): String? {
            findCalls++
            return if (available) delegate.findActiveSession(roomId) else null
        }

        override fun watchSession(
            roomId: String, sessionId: String, onResult: (OnlineGameSnapshot?) -> Unit,
            onError: (GameReadError) -> Unit
        ): ListenerRegistration {
            sessionSubscriptions++
            onSession = onResult
            val registration = delegate.watchSession(roomId, sessionId, {
                lastSession = it
                onResult(it)
            }, onError)
            return ListenerRegistration {
                sessionRemovals++
                registration.remove()
            }
        }

        fun replaySession() = onSession?.invoke(lastSession)

        override suspend fun restoreMySession(
            roomId: String, sessionId: String
        ): Pair<OnlineGameSnapshot, Map<*, *>?> {
            val result = delegate.restoreMySession(roomId, sessionId)
            restoreCalls++
            if (holdRecoveryRestore && restoreCalls > 1) recoveryRestoreGate.await()
            return result
        }

        override suspend fun sendIdentityMessage(
            roomId: String, sessionId: String, requestId: String, text: String
        ): String {
            messageRequestIds += requestId
            messageTexts += text
            messageCalls++
            if (messageCalls == 1) error("서버 응답을 받지 못했습니다.")
            return "stored"
        }

        override suspend fun submitAction(
            roomId: String, sessionId: String, gameId: String, rulesVersion: Int,
            revision: Long, requestId: String, action: Map<String, Any>
        ): Long {
            if (action["kind"] == "advance") return revision + 1
            actionRequestIds += requestId
            actions += action
            actionCalls++
            if (actionCalls == 1) error("서버 응답을 받지 못했습니다.")
            return revision + 1
        }
    }

    private class EmptyChatRepository : RoomChatRepository {
        override fun watchRecent(
            roomId: String, onPage: (RoomChatPage) -> Unit, onError: (String) -> Unit
        ): ListenerRegistration {
            onPage(RoomChatPage(emptyList(), null, false, false))
            return ListenerRegistration {}
        }
        override suspend fun loadOlder(roomId: String, cursor: DocumentSnapshot): RoomChatPage =
            RoomChatPage(emptyList(), null, false, false)
        override suspend fun sendMessage(roomId: String, requestId: String, text: String): String =
            error("not used")
    }
}
