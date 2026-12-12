package com.hebi.talksullae.ui.rooms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineGameCatalogTest {
    @Test fun prioritizesGamesTheRoomCanPlayWithoutHidingTheRest() {
        val original = listOf("identity", "liar", "forbidden", "balance")
        assertEquals(original, gamesForRoom(1).map { it.id })
        assertEquals(listOf("balance", "identity", "liar", "forbidden"), gamesForRoom(2).map { it.id })
        assertEquals(listOf("forbidden", "balance", "identity", "liar"), gamesForRoom(3).map { it.id })
        assertEquals(original, gamesForRoom(4).map { it.id })
        assertEquals(original, gamesForRoom(20).map { it.id })
    }

    @Test fun allSupportedGamesHaveDistinctGuidance() {
        assertEquals(setOf("identity","liar","forbidden","balance"),onlineGameCatalog.map{it.id}.toSet())
        assertTrue(onlineGameCatalog.all{it.players.isNotBlank()&&it.duration.isNotBlank()&&it.rules.isNotBlank()})
        assertEquals("친",roomInitial(" 친구 방"))
        assertEquals("방",roomInitial(""))
    }

    @Test fun scoreRulesAndVerdictsAreExplicitAndDoNotInferMissingScores() {
        assertTrue(onlineGameCatalog.all { roundInstructions(it.id).contains("점") })
        val info = mapOf("result" to mapOf("verdicts" to mapOf("사슴" to true, "호랑이" to false)))
        assertEquals("정답", guessVerdict(info, "사슴"))
        assertEquals("오답", guessVerdict(info, "호랑이"))
        assertEquals(null, guessVerdict(info, "코알라"))
        assertEquals(null, guessVerdict(null, "사슴"))
        assertTrue(listOf("고양이","토끼","부엉이","여우","강아지","곰","사슴","호랑이","펭귄","코알라")
            .mapNotNull { com.hebi.talksullae.design.avatarResource(it) }.toSet().size == 10)
    }

    @Test fun olderPagesDoNotCountAsNewMessages() {
        assertEquals(0, unreadGameMessages(listOf("a", "b"), "b"))
        assertEquals(2, unreadGameMessages(listOf("older", "a", "b", "c", "d"), "b"))
        assertEquals(0, unreadGameMessages(listOf("a", "b"), "expired"))
    }
}
