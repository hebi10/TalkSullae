package com.hebi.talksullae.ui.entry

import com.hebi.talksullae.BuildConfig
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * HTTPS invite codes travel in the fragment (never in the hosting HTTP request).
 * Sharing HTTPS remains disabled until the approved site and Play signing
 * association are verified. Existing scheme links remain supported.
 */
object InviteLinkCodec {
    private val codePattern = Regex("^[A-Za-z0-9]{20}\\.[A-Za-z0-9_-]{43}$")

    fun validCode(code: String): Boolean = codePattern.matches(code)

    private const val WEB_HOST = "talksullae.web.app"
    private const val WEB_PATH = "/talksullae/invite"

    fun encode(code: String, webEnabled: Boolean = BuildConfig.INVITE_WEB_ENABLED): String? {
        if (!validCode(code)) return null
        return if (webEnabled) "https://$WEB_HOST$WEB_PATH#code=$code" else "talksullae://invite?code=$code"
    }

    fun read(url: String?): String? {
        if (url.isNullOrBlank() || url.length > 512) return null
        val parsed = runCatching { URI(url) }.getOrNull() ?: return null
        if (parsed.port != -1 || parsed.rawUserInfo != null) return null
        val payload = when {
            parsed.scheme == "talksullae" && parsed.host == "invite" &&
                parsed.rawFragment == null && (parsed.rawPath == "" || parsed.rawPath == "/") -> parsed.rawQuery
            parsed.scheme == "https" && parsed.host == WEB_HOST &&
                parsed.rawPath == WEB_PATH && parsed.rawQuery == null -> parsed.rawFragment
            else -> null
        } ?: return null
        if (!payload.startsWith("code=") || payload.contains("&")) return null
        val code = runCatching {
            URLDecoder.decode(payload.removePrefix("code="), StandardCharsets.UTF_8.name())
        }.getOrNull() ?: return null
        return code.takeIf(::validCode)
    }

    internal const val INVALID_INPUT = "방 링크나 초대 코드 형식이 올바르지 않습니다. ‘내 방’에서 받은 초대 메시지 한 개 전체를 붙여 넣어 주세요."

    private const val TITLE = " 톡술래 초대"
    private const val CODE_LABEL = "초대 코드: "
    private const val INSTALL = "https://play.google.com/store/apps/details?id=com.hebi.talksullae"
    private const val ROOM_LABEL = "방 링크: "

    // Receive-only strings for copied invitations from older app versions.
    private const val TESTING = "https://play.google.com/apps/testing/com.hebi.talksullae"
    private const val PASTE = "링크가 열리지 않으면 톡술래 ‘내 방’에 이 메시지를 붙여 넣으세요. 인식되지 않으면 아래 코드만 입력하세요."
    private const val OLD_PASTE = "설치한 뒤 이 초대를 다시 열거나 앱에서 아래 코드를 입력해 주세요."

    fun shareMessage(
        roomName: String,
        code: String,
        webEnabled: Boolean = BuildConfig.INVITE_WEB_ENABLED
    ): String? {
        if (roomName.isBlank() || roomName.any { it == '\r' || it == '\n' }) return null
        val link = encode(code, webEnabled) ?: return null
        return compactMessage(link, code)
    }

    private fun compactMessage(link: String, code: String) =
        "앱 설치: $INSTALL\n$ROOM_LABEL$link\n$CODE_LABEL$code"

    private fun legacyMessage(roomName: String, link: String, code: String) =
        "$roomName$TITLE\n$link\n\n" +
            "앱이 없다면 Google Play에서 톡술래를 설치해 주세요.\n$INSTALL\n" +
            "비공개 테스트 초대를 받은 경우에는 등록된 계정으로 참여해 주세요.\n$TESTING\n\n" +
            "$PASTE\n$CODE_LABEL$code"

    fun normalizeInput(value: String): String? {
        if (value.length > 2048) return null
        val input = value.trim().replace("\r\n", "\n")
        if (validCode(input)) return input
        if (input.startsWith(CODE_LABEL) && '\n' !in input) {
            return input.removePrefix(CODE_LABEL).takeIf(::validCode)
        }
        if ('\n' !in input) return read(input.removePrefix(ROOM_LABEL))

        // Match one complete invitation. Never pick one code out of a mixed message.
        val lines = input.lines()
        if (lines.size == 3) {
            val rawLink = lines[1].removePrefix(ROOM_LABEL)
            val code = read(rawLink) ?: return null
            val link = encode(code, rawLink.startsWith("https://")) ?: return null
            return code.takeIf { input == compactMessage(link, code) }
        }
        if ((lines.size != 5 && lines.size != 10) || !lines.first().endsWith(TITLE)) return null
        val roomName = lines.first().removeSuffix(TITLE)
        if (roomName.isBlank()) return null
        val code = read(lines[1]) ?: return null
        // Version 0.5.0 shared a five-line invitation with only the app link.
        if (lines.size == 5) {
            val link = encode(code, webEnabled = false) ?: return null
            val original = "$roomName$TITLE\n$link\n\n$CODE_LABEL$code\n" +
                "앱 설치 후 링크를 다시 열거나 초대 코드를 입력해 주세요."
            return code.takeIf { input == original }
        }
        val link = encode(code, lines[1].startsWith("https://")) ?: return null
        val expected = legacyMessage(roomName, link, code)
        return code.takeIf { input == expected || input == expected.replace(PASTE, OLD_PASTE) }
    }
}
