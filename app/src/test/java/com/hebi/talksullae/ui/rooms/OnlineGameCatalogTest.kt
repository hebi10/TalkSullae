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
}
