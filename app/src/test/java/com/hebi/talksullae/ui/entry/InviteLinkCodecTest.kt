package com.hebi.talksullae.ui.entry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteLinkCodecTest {
    private val code = "a".repeat(20) + "." + "B".repeat(43)

    @Test fun roundTripsSecureInviteCode() {
        val link = InviteLinkCodec.encode(code, webEnabled = false)
        assertEquals("talksullae://invite?code=$code", link)
        assertEquals(code, InviteLinkCodec.read(link))
        assertEquals(code, InviteLinkCodec.normalizeInput(link!!))
        assertEquals(code, InviteLinkCodec.normalizeInput(code))
    }

    @Test fun rejectsUnsupportedDomainsAndTamperedPayload() {
        assertNull(InviteLinkCodec.read("https://example.com/invite?code=$code"))
        assertNull(InviteLinkCodec.read("talksullae://host?code=$code"))
        assertNull(InviteLinkCodec.read("talksullae://invite?code=$code&next=1"))
        assertNull(InviteLinkCodec.read("talksullae://invite/path?code=$code"))
        assertNull(InviteLinkCodec.read("talksullae://invite?code=invalid"))
        assertNull(InviteLinkCodec.read("talksullae://invite?code=$code#fragment"))
        assertNull(InviteLinkCodec.read("talksullae://guest@invite?code=$code"))
        assertNull(InviteLinkCodec.read("talksullae://invite?code=$code%0A"))
        assertNull(InviteLinkCodec.encode("short"))
        assertNull(InviteLinkCodec.normalizeInput("http://not-an-invite"))
    }

    @Test fun verifiedHostFragmentRoundTripAndHostValidation() {
        val web = InviteLinkCodec.encode(code, webEnabled = true)
        assertEquals("https://talksullae.web.app/talksullae/invite#code=$code", web)
        assertEquals(code, InviteLinkCodec.read(web))
        assertEquals(code, InviteLinkCodec.normalizeInput(web!!))
        assertNull(InviteLinkCodec.read("https://talksullae.web.app.evil.example/talksullae/invite#code=$code"))
        assertNull(InviteLinkCodec.read("https://talksullae.web.app:443/talksullae/invite#code=$code"))
        assertNull(InviteLinkCodec.read("https://guest@talksullae.web.app/talksullae/invite#code=$code"))
        assertNull(InviteLinkCodec.read("https://talksullae.web.app/talksullae/invite?code=$code"))
        assertNull(InviteLinkCodec.read("https://talksullae.web.app/talksullae/invite#code=$code&next=1"))
        assertNull(InviteLinkCodec.read("https://talksullae.web.app/other#code=$code"))
        assertNull(InviteLinkCodec.read("http://talksullae.web.app/talksullae/invite#code=$code"))
    }

    @Test fun acceptsCopiedInvitesAfterInstallationInEitherLinkMode() {
        for (web in listOf(false, true)) {
            val text = requireNotNull(InviteLinkCodec.shareMessage("친구 게임방", code, web))
            val link = if (web) "https://talksullae.web.app/talksullae/invite#code=$code"
                else "talksullae://invite?code=$code"
            assertEquals(listOf(
                "앱 설치: https://play.google.com/store/apps/details?id=com.hebi.talksullae",
                "방 링크: $link",
                "초대 코드: $code"
            ), text.lines())
            assertEquals(code, InviteLinkCodec.normalizeInput(link))
            assertEquals(code, InviteLinkCodec.normalizeInput(text))
            assertEquals(code, InviteLinkCodec.normalizeInput(text.replace("\n", "\r\n") + "\n"))
            assertEquals(code, InviteLinkCodec.normalizeInput(text.lines()[1]))
            assertEquals(code, InviteLinkCodec.normalizeInput(text.lines().last()))
            assertNull(InviteLinkCodec.normalizeInput("방 링크: $link&next=1"))
            assertNull(InviteLinkCodec.normalizeInput("방 링크: $link\n방 링크: $link"))
            assertNull(InviteLinkCodec.read(text))
        }
        val legacy = "친구 게임방 톡술래 초대\ntalksullae://invite?code=$code\n\n" +
            "앱이 없다면 Google Play에서 톡술래를 설치해 주세요.\n" +
            "https://play.google.com/store/apps/details?id=com.hebi.talksullae\n" +
            "비공개 테스트 초대를 받은 경우에는 등록된 계정으로 참여해 주세요.\n" +
            "https://play.google.com/apps/testing/com.hebi.talksullae\n\n" +
            "설치한 뒤 이 초대를 다시 열거나 앱에서 아래 코드를 입력해 주세요.\n" +
            "초대 코드: $code"
        assertEquals(code, InviteLinkCodec.normalizeInput(legacy))
        val previous = legacy.replace(
            "설치한 뒤 이 초대를 다시 열거나 앱에서 아래 코드를 입력해 주세요.",
            "링크가 열리지 않으면 톡술래 ‘내 방’에 이 메시지를 붙여 넣으세요. 인식되지 않으면 아래 코드만 입력하세요."
        ).replace("talksullae://invite?code=", "https://talksullae.web.app/talksullae/invite#code=")
        assertEquals(code, InviteLinkCodec.normalizeInput(previous))
        assertNull(InviteLinkCodec.normalizeInput(previous.replaceFirst(code, "b".repeat(20) + "." + "C".repeat(43))))
        assertNull(InviteLinkCodec.normalizeInput(previous.replace("/apps/testing/", "/unknown/")))
    }

    @Test fun acceptsOnlyMatchingFiveLineInvitesFromVersion050() {
        val link = "talksullae://invite?code=$code"
        val old = "친구 게임방 톡술래 초대\n$link\n\n초대 코드: $code\n" +
            "앱 설치 후 링크를 다시 열거나 초대 코드를 입력해 주세요."
        assertEquals(code, InviteLinkCodec.normalizeInput(old))
        assertEquals(code, InviteLinkCodec.normalizeInput(old.replace("\n", "\r\n")))
        val other = "c".repeat(20) + "." + "D".repeat(43)
        assertNull(InviteLinkCodec.normalizeInput(old.replaceFirst(code, other)))
        assertNull(InviteLinkCodec.normalizeInput(old.replace("talksullae://invite", "https://example.org")))
        assertNull(InviteLinkCodec.normalizeInput(old.replace("친구 게임방", "")))
        assertNull(InviteLinkCodec.normalizeInput(old.substringBeforeLast("\n")))
        assertNull(InviteLinkCodec.normalizeInput(old + "\n" + old))
    }

    @Test fun rejectsMixedLinksOrCodesInsteadOfPickingOneRoom() {
        val other = "c".repeat(20) + "." + "D".repeat(43)
        val text = requireNotNull(InviteLinkCodec.shareMessage("친구 게임방", code, true))
        assertNull(InviteLinkCodec.normalizeInput(text.replaceFirst(code, other)))
        assertNull(InviteLinkCodec.normalizeInput(text.replace("talksullae.web.app", "example.org")))
        assertNull(InviteLinkCodec.normalizeInput(text.replace("play.google.com", "example.org")))
        assertNull(InviteLinkCodec.normalizeInput(text + "\n" + text))
        assertNull(InviteLinkCodec.normalizeInput("초대 코드: $code\n초대 코드: $other"))
        assertNull(InviteLinkCodec.normalizeInput("임의의 메시지\n초대 코드: $code"))
        assertNull(InviteLinkCodec.shareMessage("잘못된\n제목", code, false))
        assertNull(InviteLinkCodec.shareMessage("친구", "invalid", true))
    }
}
