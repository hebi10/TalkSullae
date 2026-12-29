package com.hebi.talksullae

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import com.hebi.talksullae.ui.rooms.OnlineBalanceGameHost
import com.hebi.talksullae.firebase.CloudMember
import com.hebi.talksullae.game.core.GamePhase
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertTextContains
import com.hebi.talksullae.game.online.GameReadError
import com.hebi.talksullae.game.online.OnlineGameSessionRepository
import com.hebi.talksullae.game.online.OnlineGameSnapshot
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hebi.talksullae.firebase.CloudRoom
import com.hebi.talksullae.ui.rooms.OnlineRoomWorkspace
import com.hebi.talksullae.ui.rooms.OnlineGameCatalog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.hebi.talksullae.design.TalkSullaeTheme
import com.hebi.talksullae.ui.rooms.LiveRoomSectionTabs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LiveRoomSectionsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun roomTabsExposeServerChatGamesRecordsAndManagement() {
        var selected = "chat"
        compose.setContent {
            TalkSullaeTheme {
                LiveRoomSectionTabs(selected, onSelect = { selected = it })
            }
        }
        compose.onNodeWithTag("live-room-tab-games").performClick()
        assertEquals("games", selected)
        compose.onNodeWithTag("live-room-tab-records").performClick()
        assertEquals("records", selected)
        compose.onNodeWithTag("live-room-tab-members").performScrollTo().performClick()
        assertEquals("members", selected)
    }

    @Test fun compactWorkspaceHasRoomNavigationAndCatalog() {
        var selected = ""
        val room=CloudRoom("a".repeat(20),"친구 방","","owner",4,0,true)
        compose.setContent {
            TalkSullaeTheme {
                Box(Modifier.width(360.dp)) {
                    OnlineRoomWorkspace(room,"games",{selected=it},{}) {
                        OnlineGameCatalog(room,{}, {selected=it})
                    }
                }
            }
        }
        compose.onNodeWithTag("live-room-compact").assertExists()
        compose.onNodeWithTag("live-game-card-identity").assertExists()
        compose.onNodeWithTag("live-room-tab-members").assertIsDisplayed().performClick()
        assertEquals("members",selected)
    }

    @Test fun activeLobbyShowsReadinessAndOneWayBackToThatGame() {
        var opened = ""
        val room = CloudRoom("b".repeat(20),"친구 방","","owner",4,0,true,
            activeGameSessionId = "c".repeat(64))
        val people = listOf("owner","b","c","d").map { CloudMember(it, it, "active") }
        val games = CaptureGameRepository(room.id, people, "liar", GamePhase.WAITING)
        compose.setContent {
            TalkSullaeTheme(darkTheme = true) {
                OnlineRoomWorkspace(room, "games", {}, {}) {
                    OnlineGameCatalog(room, { opened = it }, { error("Duplicate game action") }, games)
                }
            }
        }
        compose.waitUntil(6000) { compose.onAllNodesWithTag("active-game-resume").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("참가 4명 · 준비 1/4명").assertIsDisplayed()
        compose.onNodeWithTag("live-game-liar").assertDoesNotExist()
        compose.onNodeWithTag("active-game-resume").performScrollTo().performClick()
        assertEquals("liar", opened)
    }

    @Test fun twoPlayersShareFirstPlaceWithoutAThirdOrAnEarlyTrophy() {
        val roomId = "b".repeat(20)
        val people = listOf(CloudMember("owner","도윤","active"), CloudMember("b","민지","active"))
        val games = CaptureGameRepository(roomId, people, "balance", GamePhase.FINISHED,
            gameNumber = 2, gameCount = 3, totals = listOf(140, 140))
        compose.setContent {
            TalkSullaeTheme {
                OnlineBalanceGameHost("b", roomId, "친구 방", "owner", people, {}, games)
            }
        }
        compose.waitUntil(6000) { compose.onAllNodesWithTag("match-interim").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("match-final").assertDoesNotExist()
        compose.onAllNodesWithText("공동 1위").assertCountEquals(2)
        compose.onNodeWithText("3위").assertDoesNotExist()
        compose.onNodeWithTag("balance-create-next").assertDoesNotExist()
    }

    @Test fun finishedGameKeepsTotalsUntilPlayerOpensTheNextLobby() {
        val room = "a".repeat(20)
        val people = listOf(CloudMember("owner","도윤","active"), CloudMember("b","민지","active"))
        val first = "c".repeat(64)
        val second = "d".repeat(64)
        val active = mutableStateOf(first)
        val finished = CaptureGameRepository(room, people, "balance", GamePhase.FINISHED,
            gameCount = 3, totals = listOf(120, 20))
        val lobby = CaptureGameRepository(room, people, "balance", GamePhase.WAITING,
            gameNumber = 2, gameCount = 3, sessionId = second)
        val games = object : OnlineGameSessionRepository by finished {
            override suspend fun findActiveSession(roomId: String) = active.value
            private fun source(id: String) = if (id == first) finished else lobby
            override fun watchSession(roomId: String, sessionId: String,
                onResult: (OnlineGameSnapshot?) -> Unit, onError: (GameReadError) -> Unit) =
                source(sessionId).watchSession(roomId, sessionId, onResult, onError)
            override suspend fun restoreMySession(roomId: String, sessionId: String) =
                source(sessionId).restoreMySession(roomId, sessionId)
        }
        compose.setContent {
            TalkSullaeTheme {
                OnlineBalanceGameHost("b", room, "친구 방", "owner", people, {}, games,
                    roomActiveSessionId = active.value, onResumeGame = { error("Must refresh the same game") })
            }
        }
        fun waitFor(tag: String) = compose.waitUntil(6000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        waitFor("match-interim")
        compose.runOnIdle { active.value = second }
        waitFor("active-game-resume")
        compose.onNodeWithText("120점").assertExists()
        compose.onNodeWithTag("active-game-resume").performScrollTo().performClick()
        waitFor("balance-ready")
        compose.onNodeWithText("게임 횟수 · 2/3판").assertExists()
        compose.onNodeWithTag("balance-ready").assertTextContains("준비 완료")
        compose.onNodeWithTag("match-interim").assertDoesNotExist()
        compose.onNodeWithTag("game-my-result").assertDoesNotExist()
        compose.onNodeWithTag("active-game-resume").assertDoesNotExist()
    }

    @Test fun guestSeesTheSelectedCountWithoutOwnerControls() {
        val roomId = "a".repeat(20)
        val people = listOf(CloudMember("owner","도윤","active"), CloudMember("b","민지","active"))
        val games = CaptureGameRepository(roomId, people, "balance", GamePhase.WAITING, gameCount = 5)
        compose.setContent {
            TalkSullaeTheme {
                OnlineBalanceGameHost("b", roomId, "친구 방", "owner", people, {}, games)
            }
        }
        compose.waitUntil(6000) { compose.onAllNodesWithTag("balance-ready").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("게임 횟수 · 1/5판").assertExists()
        compose.onNodeWithTag("game-count-1").assertDoesNotExist()
    }

    @Test fun actualWindowUsesMatchingOnlineWorkspaceLayout() {
        var expected = ""
        val room=CloudRoom("b".repeat(20),"친구 방","설명","owner",4,0,true)
        compose.setContent {
            TalkSullaeTheme {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val tag=if(maxWidth>=600.dp)"live-room-expanded" else "live-room-compact"
                    SideEffect { expected=tag }
                    OnlineRoomWorkspace(room,"games",{},{}) { OnlineGameCatalog(room,{}, {}) }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(expected).assertExists()
        compose.onNodeWithTag("live-game-card-identity").assertExists()
        compose.onNodeWithTag("live-game-card-balance").assertExists()
    }
}
