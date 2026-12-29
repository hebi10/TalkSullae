package com.hebi.talksullae

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.google.firebase.firestore.ListenerRegistration
import com.hebi.talksullae.firebase.CloudMember
import com.hebi.talksullae.game.core.GamePhase
import com.hebi.talksullae.game.online.BalanceGameViewModel
import com.hebi.talksullae.game.online.ForbiddenGameViewModel
import com.hebi.talksullae.game.online.GameReadError
import com.hebi.talksullae.game.online.IdentityChatPage
import com.hebi.talksullae.game.online.IdentityGameViewModel
import com.hebi.talksullae.game.online.LiarGameViewModel
import com.hebi.talksullae.game.online.OnlineGameSessionRepository
import com.hebi.talksullae.game.online.OnlineGameSnapshot
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GameConnectionRecoveryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val roomId = "12345678901234567890"
    private val people = listOf(
        CloudMember("owner", "민지", "active"),
        CloudMember("friend1", "지훈", "active"),
        CloudMember("friend2", "수빈", "active"),
        CloudMember("friend3", "도윤", "active")
    )

    private fun repository(gameId: String, delayFirstRestore: Boolean = false) =
        InterruptedRepository(
            CaptureGameRepository(roomId, people, gameId, GamePhase.PLAYING, submitted = true),
            delayFirstRestore
        )

    @Test fun identityRecoversWithoutLosingDraftOrUncertainMessageId() {
        val repo = repository("identity")
        val vm = IdentityGameViewModel(repo)
        compose.setContent {}
        try {
            compose.runOnIdle { vm.start(roomId, "owner") }
            compose.waitUntil(8000) { vm.state.value.personal != null }
            compose.runOnIdle {
                vm.editMessage("계속 이야기해요")
                vm.sendMessage()
            }
            compose.waitUntil(8000) {
                vm.state.value.pendingMessage != null && !vm.state.value.sending
            }
            compose.runOnIdle {
                val pending = vm.state.value.pendingMessage
                repo.disconnect()
                assertTrue(vm.state.value.reconnecting)
                assertNull(vm.state.value.session)
                assertNull(vm.state.value.personal)
                assertTrue(vm.state.value.messages.isEmpty())
                assertEquals("계속 이야기해요", vm.state.value.draft)
                assertEquals(pending, vm.state.value.pendingMessage)
                assertFalse(repo.sessionListenerRemoved)
                repo.reconnect()
            }
            compose.waitUntil(8000) {
                !vm.state.value.reconnecting && vm.state.value.personal != null &&
                    vm.state.value.messages.isNotEmpty()
            }
            compose.runOnIdle { vm.retryMessage() }
            compose.waitUntil(8000) { vm.state.value.pendingMessage == null }
            compose.runOnIdle {
                assertEquals(2, repo.messageRequestIds.size)
                assertEquals(repo.messageRequestIds[0], repo.messageRequestIds[1])
                assertEquals("", vm.state.value.draft)
            }
        } finally {
            compose.runOnIdle { vm.stop() }
        }
    }

    @Test fun latePersonalResponseStaysHiddenUntilServerReconnection() {
        val repo = repository("identity", delayFirstRestore = true)
        val vm = IdentityGameViewModel(repo)
        compose.setContent {}
        try {
            compose.runOnIdle { vm.start(roomId, "owner") }
            compose.waitUntil(8000) { repo.restoreAttempts == 1 }
            compose.runOnIdle {
                repo.disconnect()
                repo.firstRestoreGate.complete(Unit)
            }
            compose.waitUntil(8000) { repo.completedRestores == 1 }
            compose.runOnIdle {
                assertNull(vm.state.value.personal)
                assertNull(vm.state.value.session)
                assertTrue(vm.state.value.reconnecting)
                repo.reconnect()
            }
            compose.waitUntil(8000) { vm.state.value.personal != null }
            compose.runOnIdle { assertEquals(2, repo.restoreAttempts) }
        } finally {
            repo.firstRestoreGate.complete(Unit)
            compose.runOnIdle { vm.stop() }
        }
    }

    @Test fun liarPermissionFailureClearsDraftAndRejectsLateServerEvents() {
        val repo = repository("liar")
        val vm = LiarGameViewModel(repo)
        compose.setContent {}
        try {
            compose.runOnIdle { vm.start(roomId, "owner") }
            compose.waitUntil(8000) { vm.state.value.role != null }
            compose.runOnIdle {
                vm.editMessage("제 단서예요")
                repo.disconnect()
                assertTrue(vm.state.value.reconnecting)
                assertNull(vm.state.value.personal)
                assertEquals("제 단서예요", vm.state.value.draft)
                repo.reconnect()
            }
            compose.waitUntil(8000) { vm.state.value.role != null }
            compose.runOnIdle {
                repo.revokeAccess()
                assertTrue(repo.sessionListenerRemoved)
                assertFalse(vm.state.value.reconnecting)
                assertNull(vm.state.value.session)
                assertNull(vm.state.value.personal)
                assertTrue(vm.state.value.messages.isEmpty())
                assertEquals("", vm.state.value.draft)
                repo.reconnect()
                assertNull(vm.state.value.personal)
                assertNull(vm.state.value.session)
            }
        } finally {
            compose.runOnIdle { vm.stop() }
        }
    }

    @Test fun forbiddenRecoversPrivateWordsOnlyAfterServerConfirmation() {
        val repo = repository("forbidden")
        val vm = ForbiddenGameViewModel(repo)
        compose.setContent {}
        try {
            compose.runOnIdle { vm.start(roomId, "owner") }
            compose.waitUntil(8000) { vm.state.value.personal != null }
            compose.runOnIdle {
                vm.editMessage("다음 대화")
                repo.disconnect()
                assertNull(vm.state.value.personal)
                assertTrue(vm.state.value.messages.isEmpty())
                assertEquals("다음 대화", vm.state.value.draft)
                assertFalse(repo.sessionListenerRemoved)
                repo.reconnect()
            }
            compose.waitUntil(8000) {
                vm.state.value.personal != null && !vm.state.value.reconnecting
            }
            compose.runOnIdle {
                assertEquals("다음 대화", vm.state.value.draft)
                assertEquals(2, repo.restoreAttempts)
            }
        } finally {
            compose.runOnIdle { vm.stop() }
        }
    }

    @Test fun balanceKeepsUncertainActionAndHidesPersonalChoiceWhileReconnecting() {
        val repo = repository("balance")
        val vm = BalanceGameViewModel(repo)
        compose.setContent {}
        try {
            compose.runOnIdle { vm.start(roomId, "owner") }
            compose.waitUntil(8000) { vm.state.value.ownChoice == "A" }
            compose.runOnIdle { vm.action("submit", mapOf("choice" to "A")) }
            compose.waitUntil(8000) {
                vm.state.value.pending != null && !vm.state.value.busy
            }
            compose.runOnIdle {
                val pending = vm.state.value.pending
                repo.disconnect()
                assertTrue(vm.state.value.reconnecting)
                assertNull(vm.state.value.session)
                assertNull(vm.state.value.personal)
                assertNull(vm.state.value.ownChoice)
                assertEquals(pending, vm.state.value.pending)
                assertFalse(repo.sessionListenerRemoved)
                repo.reconnect()
            }
            compose.waitUntil(8000) {
                vm.state.value.ownChoice == "A" && !vm.state.value.reconnecting
            }
            compose.runOnIdle { vm.retryAction() }
            compose.waitUntil(8000) { vm.state.value.pending == null }
            compose.runOnIdle {
                assertEquals(2, repo.actionRequestIds.size)
                assertEquals(repo.actionRequestIds[0], repo.actionRequestIds[1])
            }
        } finally {
            compose.runOnIdle { vm.stop() }
        }
    }

    @Test fun stoppingDuringReconnectClearsDraftAndIgnoresLateSnapshot() {
        val repo = repository("identity")
        val vm = IdentityGameViewModel(repo)
        compose.setContent {}
        compose.runOnIdle { vm.start(roomId, "owner") }
        compose.waitUntil(8000) { vm.state.value.personal != null }
        compose.runOnIdle {
            vm.editMessage("로그아웃 전에 입력")
            repo.disconnect()
            vm.stop()
            repo.reconnect()
            assertTrue(repo.sessionListenerRemoved)
            assertNull(vm.state.value.session)
            assertNull(vm.state.value.personal)
            assertEquals("", vm.state.value.draft)
            assertFalse(vm.state.value.reconnecting)
        }
    }

    @Test fun messageCacheResetRechecksSessionWithoutWaitingForAnotherSessionEvent() {
        val repo = repository("identity")
        val vm = IdentityGameViewModel(repo)
        compose.setContent {}
        try {
            compose.runOnIdle { vm.start(roomId, "owner") }
            compose.waitUntil(8000) { vm.state.value.personal != null }
            compose.runOnIdle {
                vm.editMessage("채팅 연결 복구 후 전송")
                repo.disconnectMessages()
            }
            compose.waitUntil(8000) {
                repo.sessionSubscriptions == 2 && vm.state.value.personal != null &&
                    !vm.state.value.reconnecting
            }
            compose.runOnIdle {
                assertEquals("채팅 연결 복구 후 전송", vm.state.value.draft)
                assertEquals(2, repo.restoreAttempts)
            }
        } finally {
            compose.runOnIdle { vm.stop() }
        }
    }

    private class InterruptedRepository(
        private val delegate: OnlineGameSessionRepository,
        private val delayFirstRestore: Boolean
    ) : OnlineGameSessionRepository by delegate {
        private var onSession: ((OnlineGameSnapshot?) -> Unit)? = null
        private var onSessionError: ((GameReadError) -> Unit)? = null
        private var onMessagesError: ((GameReadError) -> Unit)? = null
        @Volatile var sessionSubscriptions = 0
        private var snapshot: OnlineGameSnapshot? = null
        @Volatile var sessionListenerRemoved = false
        @Volatile var restoreAttempts = 0
        @Volatile var completedRestores = 0
        val firstRestoreGate = CompletableDeferred<Unit>()
        val messageRequestIds = mutableListOf<String>()
        val actionRequestIds = mutableListOf<String>()

        override fun watchSession(
            roomId: String,
            sessionId: String,
            onResult: (OnlineGameSnapshot?) -> Unit,
            onError: (GameReadError) -> Unit
        ): ListenerRegistration {
            sessionSubscriptions++
            onSession = onResult
            onSessionError = onError
            sessionListenerRemoved = false
            val listener = delegate.watchSession(roomId, sessionId, {
                snapshot = it
                onResult(it)
            }, onError)
            return ListenerRegistration {
                sessionListenerRemoved = true
                listener.remove()
            }
        }

        override fun watchIdentityMessages(
            roomId: String,
            sessionId: String,
            onPage: (IdentityChatPage) -> Unit,
            onError: (GameReadError) -> Unit
        ): ListenerRegistration {
            onMessagesError = onError
            return delegate.watchIdentityMessages(roomId, sessionId, onPage, onError)
        }

        fun disconnectMessages() {
            onMessagesError?.invoke(GameReadError("채팅 서버 연결 대기", waitingForServer = true))
        }

        fun disconnect() {
            onSessionError?.invoke(GameReadError("서버 연결 대기", waitingForServer = true))
        }

        fun reconnect() {
            // Deliberately deliver even after removal to verify stale callback guards.
            onSession?.invoke(snapshot)
        }

        fun revokeAccess() {
            onSessionError?.invoke(GameReadError("게임 접근 권한이 없습니다."))
        }

        override suspend fun restoreMySession(
            roomId: String,
            sessionId: String
        ): Pair<OnlineGameSnapshot, Map<*, *>?> {
            val result = delegate.restoreMySession(roomId, sessionId)
            restoreAttempts++
            if (delayFirstRestore && restoreAttempts == 1) firstRestoreGate.await()
            completedRestores++
            return result
        }

        override suspend fun sendIdentityMessage(
            roomId: String,
            sessionId: String,
            requestId: String,
            text: String
        ): String {
            messageRequestIds += requestId
            if (messageRequestIds.size == 1) error("서버 응답을 받지 못했습니다.")
            return "stored"
        }

        override suspend fun submitAction(
            roomId: String,
            sessionId: String,
            gameId: String,
            rulesVersion: Int,
            revision: Long,
            requestId: String,
            action: Map<String, Any>
        ): Long {
            if (action["kind"] == "advance") return revision + 1
            actionRequestIds += requestId
            if (actionRequestIds.size == 1) error("서버 응답을 받지 못했습니다.")
            return revision + 1
        }
    }
}
