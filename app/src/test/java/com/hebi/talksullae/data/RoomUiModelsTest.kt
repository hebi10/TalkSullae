package com.hebi.talksullae.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomUiModelsTest {
    @Test
    fun roomNameMustContainBetween2And24Characters() {
        assertFalse(RoomInputRules.valid(" ", ""))
        assertFalse(RoomInputRules.valid("a", ""))
        assertFalse(RoomInputRules.valid("가".repeat(25), ""))
        assertTrue(RoomInputRules.valid("방 이름", ""))
        assertNull(RoomInputRules.nameError("  주말 톡술래 "))
        assertEquals("방 이름에는 줄바꿈을 사용할 수 없습니다.", RoomInputRules.nameError("첫째\n둘째"))
    }

    @Test
    fun descriptionCanBeEmptyButNotTooLong() {
        assertNull(RoomInputRules.descriptionError(""))
        assertNull(RoomInputRules.descriptionError("설명".repeat(60)))
        assertFalse(RoomInputRules.valid("방 이름", "길다".repeat(61)))
    }

    @Test
    fun invitationStatesHaveDistinctMessages() {
        val messages = JoinPreviewState.entries.map { joinStateMessage(it).first }
        assertEquals(6, messages.size)
        assertEquals(6, messages.toSet().size)
    }
}
