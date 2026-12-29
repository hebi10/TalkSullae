package com.hebi.talksullae

import com.hebi.talksullae.game.online.GameReadError

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.hebi.talksullae.design.TalkSullaeTheme
import com.hebi.talksullae.firebase.CloudMember
import com.hebi.talksullae.game.core.GameMode
import com.hebi.talksullae.game.core.GamePhase
import com.hebi.talksullae.game.core.GameSessionView
import com.hebi.talksullae.game.online.IdentityChatMessage
import com.hebi.talksullae.game.online.IdentityChatPage
import com.hebi.talksullae.game.online.OnlineGameSessionRepository
import com.hebi.talksullae.game.online.OnlineGameSnapshot
import com.hebi.talksullae.game.online.GameLobbyPlayer
import com.hebi.talksullae.ui.rooms.OnlineIdentityGameHost
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class IdentityGameComposeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val roomId = "12345678901234567890"
    private val sessionId = "a".repeat(64)
    private val users = listOf(
        CloudMember("owner","민지","active"),
        CloudMember("player2","지훈","active"),
        CloudMember("player3","수빈","active"),
        CloudMember("player4","도윤","active")
    )

    private inner class FakeGameRepo(
        private var phase: GamePhase, private val failFirstRestore: Boolean = false,
        private val deferFirstRestore: Boolean = false,
        private val deadline: Long = System.currentTimeMillis() + 60_000L
    ) : OnlineGameSessionRepository {
        @Volatile var restoreAttempts = 0
        @Volatile var advanceCalls = 0
        fun updateRevision() {
            revision++
            onSession?.invoke(snapshot())
        }
        private var revision: Long = 1L
        private var onSession: ((OnlineGameSnapshot?) -> Unit)? = null
        private val firstRestoreGate = CompletableDeferred<Unit>()

        fun advanceToPlaying() {
            phase = GamePhase.PLAYING
            revision = 2L
            onSession?.invoke(snapshot())
        }

        fun finishFirstRestore() { firstRestoreGate.complete(Unit) }
        @Volatile var lastAction: Map<String, Any>? = null
        @Volatile var lastMessage: String? = null

        private fun snapshot() = OnlineGameSnapshot(
            session = GameSessionView(
                roomId = roomId, sessionId = sessionId, gameId = "identity",
                rulesVersion = 1, phase = phase, revision = revision, round = 1,
                deadlineEpochMillis = deadline
            ),
            mode = GameMode.REALTIME,
            participants = users.map { GameLobbyPlayer(it.uid, true) },
            publicState = mapOf(
                "prompt" to "가장 오래 살아남을 친구는?",
                "options" to listOf("고양이","토끼","부엉이","여우")
            ),
            fromCache = false
        )

        override fun watchSession(
            roomId: String, sessionId: String,
            onResult: (OnlineGameSnapshot?) -> Unit,
            onError: (GameReadError) -> Unit
        ): ListenerRegistration {
            onSession = onResult
            onResult(snapshot())
            return listener()
        }

        override fun watchIdentityMessages(
            roomId: String, sessionId: String,
            onPage: (IdentityChatPage) -> Unit,
            onError: (GameReadError) -> Unit
        ): ListenerRegistration {
            onPage(IdentityChatPage(
                messages = listOf(
                    IdentityChatMessage("one","토끼","안녕하세요",System.currentTimeMillis())
                ),cursor = null,hasMore = false
            ))
            return listener()
        }

        private fun listener() = object : ListenerRegistration {
            override fun remove() = Unit
        }

        override suspend fun loadOlderIdentityMessages(
            roomId: String, sessionId: String, cursor: DocumentSnapshot
        ): IdentityChatPage = IdentityChatPage(emptyList(),null,false)

        override suspend fun sendIdentityMessage(
            roomId: String, sessionId: String, requestId: String, text: String
        ): String {
            lastMessage = text
            return "stored"
        }

        override suspend fun findActiveSession(roomId: String): String? = sessionId

        override suspend fun createSession(
            roomId: String, gameId: String, mode: String, requestId: String
        ): String = sessionId

        override suspend fun submitAction(
            roomId: String, sessionId: String, gameId: String,
            rulesVersion: Int, revision: Long, requestId: String,
            action: Map<String, Any>
        ): Long {
            if (action["kind"] == "advance") advanceCalls++
            lastAction = action
            return revision+1
        }

        override suspend fun restoreMySession(
            roomId: String, sessionId: String
        ): Pair<OnlineGameSnapshot, Map<*, *>?> {
            val captured = snapshot()
            restoreAttempts++
            if (deferFirstRestore && restoreAttempts == 1) firstRestoreGate.await()
            if (failFirstRestore && restoreAttempts == 1) error("Temporary restore failure")
            val personal = if (captured.session.phase == GamePhase.WAITING ||
                captured.session.phase == GamePhase.READY) null
            else if (captured.session.phase == GamePhase.REVEAL) mapOf(
                "alias" to "고양이", "submitted" to true, "result" to mapOf(
                    "rawScore" to 100L, "seasonPoints" to 35L,
                    "verdicts" to mapOf("토끼" to true, "부엉이" to false, "여우" to false)
                )
            ) else if (captured.session.phase == GamePhase.FINISHED) mapOf(
                "result" to mapOf("rawScore" to 320L, "seasonPoints" to 110L,
                    "totalScores" to mapOf("player4" to 20L, "player2" to 110L,
                        "owner" to 320L, "player3" to 230L))
            ) else mapOf("alias" to "고양이", "submitted" to false)
            return captured to personal
        }
    }

    @Test fun ownerSelectsThreeGamesInTheLobby() {
        val repo = FakeGameRepo(GamePhase.WAITING)
        compose.setContent {
            TalkSullaeTheme {
                OnlineIdentityGameHost("owner", roomId, "친구방", "owner", users, {}, repo)
            }
        }
        compose.waitUntil(6000) { compose.onAllNodesWithTag("game-count-3").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("game-count-3").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(5000) { repo.lastAction != null }
        assertEquals(mapOf("kind" to "set_game_count", "gameCount" to 3), repo.lastAction)
    }

    @Test fun aFinishedGamePresentsTheTopThreeTotals() {
        val repo = FakeGameRepo(GamePhase.FINISHED)
        compose.setContent {
            TalkSullaeTheme(darkTheme = true) {
                OnlineIdentityGameHost("owner", roomId, "친구방", "owner", users, {}, repo)
            }
        }
        compose.waitUntil(6000) { compose.onAllNodesWithTag("match-final").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("match-final").assertExists()
        compose.onNodeWithText("320점").assertExists()
        compose.onNodeWithText("230점").assertExists()
        compose.onNodeWithText("110점").assertExists()
        compose.onNodeWithText("20점").assertDoesNotExist()
        compose.onNodeWithTag("game-count-3").assertDoesNotExist()
    }

    @Test
    fun expiredChatAsksTheServerOnceWithoutChangingTheLocalPhase() {
        val repo = FakeGameRepo(GamePhase.PLAYING, deadline = System.currentTimeMillis() - 1000L)
        compose.setContent {
            TalkSullaeTheme {
                OnlineIdentityGameHost(
                    uid = "owner", roomId = roomId, roomName = "친구방",
                    ownerId = "owner", members = users, onBack = {}, repository = repo
                )
            }
        }
        compose.waitUntil(8000) { repo.advanceCalls == 1 }
        compose.runOnIdle { repo.updateRevision() }
        compose.waitUntil(8000) { repo.restoreAttempts >= 2 }
        compose.mainClock.advanceTimeBy(2000L)
        compose.onNodeWithTag("identity-chat-input").assertExists()
        compose.runOnIdle { assertEquals(1, repo.advanceCalls) }
    }

    @Test
    fun spectatorCannotRequestAnAdvanceWhenTheTimerExpires() {
        val repo = FakeGameRepo(GamePhase.PLAYING, deadline = System.currentTimeMillis() - 1000L)
        compose.setContent {
            TalkSullaeTheme {
                OnlineIdentityGameHost(
                    uid = "observer", roomId = roomId, roomName = "친구방",
                    ownerId = "owner", members = users, onBack = {}, repository = repo
                )
            }
        }
        compose.waitUntil(8000) {
            compose.onAllNodesWithText("시간 종료 · 서버 결과 확인 중").fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(6000L)
        compose.runOnIdle { assertEquals(0, repo.advanceCalls) }
    }

    @Test
    fun ownerCannotCancelAfterReveal() {
        val repo = FakeGameRepo(GamePhase.REVEAL)
        var recordsOpened = false
        compose.setContent {
            TalkSullaeTheme(darkTheme = true) {
                OnlineIdentityGameHost(
                    uid = "owner",roomId = roomId,roomName = "실제 친구방",
                    ownerId = "owner",members = users,onBack = {},repository = repo,
                    onRecords = { recordsOpened = true }
                )
            }
        }
        compose.onNodeWithText("정체 공개").assertExists()
        compose.onNodeWithText("게임 취소").assertDoesNotExist()
        compose.onNodeWithText("내 점수 100점 · 시즌 +35점").assertExists()
        compose.onNodeWithText("내 추리 정답 1/3명").assertExists()
        compose.onNodeWithTag("game-open-records").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(true, recordsOpened) }
    }

    @Test
    fun fourPersonLobbyShowsReadyAndSubmitsOnlyPlayerIntent() {
        val repo = FakeGameRepo(GamePhase.WAITING)
        compose.setContent {
            TalkSullaeTheme(darkTheme = true) {
                OnlineIdentityGameHost(
                    uid = "owner",roomId = roomId,roomName = "실제 친구방",
                    ownerId = "owner",members = users,onBack = {},
                    repository = repo
                )
            }
        }
        compose.waitUntil(6000) {
            compose.onAllNodesWithTag("identity-ready").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("민지 (나)").assertExists()
        compose.onNodeWithText("지훈").assertExists()
        compose.onNodeWithTag("identity-ready").performScrollTo().performClick()
        compose.waitUntil(6000) { repo.lastAction != null }
        compose.runOnIdle {
            assertEquals("set_ready",repo.lastAction?.get("kind"))
        }
    }

    @Test
    fun anonymousGameChatShowsAliasNotRealIdentityAndSendsText() {
        val repo = FakeGameRepo(GamePhase.PLAYING)
        compose.configureGameChatWindow()
        compose.setContent {
            TalkSullaeTheme(darkTheme = true) {
                OnlineIdentityGameHost(
                    uid = "owner",roomId = roomId,roomName = "실제 친구방",
                    ownerId = "owner",members = users,onBack = {},
                    repository = repo
                )
            }
        }
        compose.waitUntil(6000) {
            compose.onAllNodesWithText("내 동물 별칭: 고양이").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("토끼").assertExists()
        compose.onNodeWithText("안녕하세요").assertExists()
        compose.typeAndSendGameChat("identity-chat-input", "identity-chat-send", "비밀 대화")
        compose.waitUntil(6000) { repo.lastMessage != null }
        compose.runOnIdle { assertEquals("비밀 대화", repo.lastMessage) }
    }
    @Test
    fun finishedGuessPermutationCanBeSwappedBeforeSubmission() {
        val repo = FakeGameRepo(GamePhase.VOTING)
        compose.setContent {
            TalkSullaeTheme(darkTheme = true) {
                OnlineIdentityGameHost(
                    uid = "owner",roomId = roomId,roomName = "실제 친구방",
                    ownerId = "owner",members = users,onBack = {},
                    repository = repo
                )
            }
        }
        compose.waitUntil(6000) {
            compose.onAllNodesWithTag("identity-guess-select-토끼")
                .fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("개인 별칭 확인 중…")
                    .fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("round-chat-review").performScrollTo().performClick()
        compose.onNodeWithText("안녕하세요").assertExists()
        compose.onNodeWithTag("identity-chat-input").assertDoesNotExist()
        compose.onNodeWithTag("round-chat-review").performScrollTo().performClick()
        fun select(alias: String, candidate: String) {
            compose.onNodeWithTag("identity-guess-select-$alias").performScrollTo().performClick()
            compose.onNodeWithTag("identity-guess-option-$alias-$candidate").performClick()
        }
        select("토끼", "player2")
        select("부엉이", "player3")
        select("여우", "player4")
        compose.onNodeWithTag("identity-guess-send").assertIsEnabled()
        select("토끼", "player3")
        compose.onNodeWithTag("identity-guess-select-토끼").assertTextContains("수빈")
        compose.onNodeWithTag("identity-guess-select-부엉이").assertTextContains("지훈")
        compose.onNodeWithTag("identity-guess-send").assertIsEnabled()
    }

    @Test
    fun failedPersonalRestoreCanBeRetriedWithoutReenteringTheGame() {
        val repo = FakeGameRepo(GamePhase.PLAYING, failFirstRestore = true)
        compose.setContent {
            TalkSullaeTheme(darkTheme = true) {
                OnlineIdentityGameHost(
                    uid = "owner",roomId = roomId,roomName = "실제 친구방",
                    ownerId = "owner",members = users,onBack = {},
                    repository = repo
                )
            }
        }
        compose.waitUntil(6000) {
            compose.onAllNodesWithTag("identity-personal-retry")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("identity-chat-input").assertIsNotEnabled()
        compose.onNodeWithTag("identity-personal-retry").performClick()
        compose.waitUntil(6000) {
            compose.onAllNodesWithText("내 동물 별칭: 고양이")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("identity-chat-input").assertIsEnabled()
        compose.runOnIdle { assertEquals(2,repo.restoreAttempts) }
    }

    @Test
    fun playingSnapshotDuringReadyRestoreTriggersFreshPersonalRead() {
        val repo = FakeGameRepo(GamePhase.READY, deferFirstRestore = true)
        compose.setContent {
            TalkSullaeTheme(darkTheme = true) {
                OnlineIdentityGameHost(
                    uid = "owner",roomId = roomId,roomName = "실제 친구방",
                    ownerId = "owner",members = users,onBack = {},
                    repository = repo
                )
            }
        }
        compose.waitUntil(6000) { repo.restoreAttempts >= 1 }
        compose.runOnIdle {
            repo.advanceToPlaying()
            repo.finishFirstRestore()
        }
        compose.waitUntil(6000) {
            repo.restoreAttempts >= 2 &&
                compose.onAllNodesWithText("내 동물 별칭: 고양이")
                    .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("identity-chat-input").assertIsEnabled()
        compose.runOnIdle { assertEquals(2,repo.restoreAttempts) }
    }

}
