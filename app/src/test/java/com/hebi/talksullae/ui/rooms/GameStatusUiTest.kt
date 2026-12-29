package com.hebi.talksullae.ui.rooms

import com.hebi.talksullae.game.core.GamePhase
import com.hebi.talksullae.game.core.GameMode
import com.hebi.talksullae.game.core.GameSessionView
import com.hebi.talksullae.game.online.GameLobbyPlayer
import com.hebi.talksullae.game.online.OnlineGameSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameStatusUiTest {
    @Test fun lobbyReadinessDistinguishesMinimumReadyAndCache() {
        assertTrue(lobbyReadinessLabel(2,2,4,GamePhase.WAITING,false).contains("2명이"))
        assertTrue(lobbyReadinessLabel(4,3,4,GamePhase.WAITING,false).contains("3/4명"))
        assertTrue(lobbyReadinessLabel(4,4,4,GamePhase.READY,false).contains("방장이"))
        assertTrue(lobbyReadinessLabel(4,4,4,GamePhase.READY,true).contains("서버 상태"))
    }
    @Test fun countdownAndKoreanPhaseAreReadable() {
        assertEquals("참가 대기",gamePhaseLabel(GamePhase.WAITING))
        assertTrue(gameDeadlineLabel(65).contains("1:05"))
        assertTrue(gameDeadlineLabel(0).contains("서버 결과"))
    }
    @Test fun equalSeasonPointsShareCompetitionRank() {
        val rows = listOf(SeasonRank("b",100,3,2),SeasonRank("a",100,1,1),SeasonRank("c",80,2,1))
        assertEquals(listOf(1,1,3),competitionRanks(rows).map{it.first})
    }

    @Test fun matchTotalsRequireEveryPlayerAndOnlyRankFinishedGames() {
        val players = listOf("d", "c", "a", "b").map { GameLobbyPlayer(it, true) }
        val game = GameSessionView("a".repeat(20), "b".repeat(64), "liar", 1,
            GamePhase.FINISHED, 19L, 3, null)
        val snapshot = OnlineGameSnapshot(game, GameMode.REALTIME, players, emptyMap(), false,
            gameNumber = 2, gameCount = 2)
        val points = mapOf<String, Number>("a" to 240, "b" to 140L, "c" to 140.0, "d" to 40)
        fun result(totals: Map<String, Number>) = mapOf("result" to mapOf("totalScores" to totals))
        val ranked = matchRanks(snapshot, result(points))
        assertEquals(listOf(1, 2, 2, 4), ranked.map { it.first })
        assertEquals(listOf("a", "b", "c", "d"), ranked.map { it.second.uid })
        assertEquals(listOf(1, 2, 3, 3),
            matchRanks(snapshot, result(points + ("c" to 40))).map { it.first })
        for (invalid in listOf(points - "d", points + ("d" to -1), points + ("c" to 1.5),
            points - "a" + ("outsider" to 240), points + ("c" to Double.NaN))) {
            assertTrue(matchRanks(snapshot, result(invalid)).isEmpty())
        }
        assertTrue(matchRanks(snapshot.copy(fromCache = true), result(points)).isEmpty())
        for (phase in listOf(GamePhase.REVEAL, GamePhase.CANCELLED, GamePhase.PLAYING)) {
            assertTrue(matchRanks(snapshot.copy(session = game.copy(phase = phase)), result(points)).isEmpty())
        }
    }
}
