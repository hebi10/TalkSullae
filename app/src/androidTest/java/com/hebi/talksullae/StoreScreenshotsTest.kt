package com.hebi.talksullae

import com.hebi.talksullae.firebase.RoomReadError

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.hebi.talksullae.design.AppTopBar
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.DocumentSnapshot
import com.hebi.talksullae.design.TalkSullaeTheme
import com.hebi.talksullae.firebase.CloudMember
import com.hebi.talksullae.firebase.CloudRoom
import com.hebi.talksullae.firebase.CloudRoomIndex
import com.hebi.talksullae.firebase.Invitation
import com.hebi.talksullae.firebase.InvitationPreview
import com.hebi.talksullae.firebase.JoinResult
import com.hebi.talksullae.firebase.OnlineRoomsRepository
import com.hebi.talksullae.firebase.RoomChatRepository
import com.hebi.talksullae.firebase.RoomChatPage
import com.hebi.talksullae.ui.entry.OnboardingScreen
import com.hebi.talksullae.ui.rooms.OnlineRoomsHost
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onAllNodesWithTag
import com.hebi.talksullae.game.core.GamePhase
import com.hebi.talksullae.ui.MainNavigation
import com.hebi.talksullae.ui.rooms.OnlineGameCatalog
import com.hebi.talksullae.ui.rooms.OnlineIdentityGameHost
import com.hebi.talksullae.ui.rooms.OnlineLiarGameHost
import com.hebi.talksullae.ui.rooms.OnlineRoomWorkspace
import java.io.File
import java.security.MessageDigest
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class StoreScreenshotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val roomId = "r".repeat(20)
    private val players = listOf(
        CloudMember("owner", "민지", "active", "고양이"),
        CloudMember("friend1", "지훈", "active", "토끼"),
        CloudMember("friend2", "수빈", "active", "부엉이"),
        CloudMember("friend3", "도윤", "active", "여우")
    )
    private val room = CloudRoom(
        roomId, "금요일 게임방", "친구들과 주말에 모이는 방",
        "owner", players.size, 1, true, roomIcon = "고양이"
    )

    @Before
    fun requireCaptureMode() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("capturePlayStore") == "true")
        val activity = compose.activity
        compose.runOnUiThread {
            activity.enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
            )
        }
    }

    @Test
    fun loginExcludesDemo() {
        compose.setContent {
            StoreScreen("로그인") {
                OnboardingScreen(onContinueDemo = {}, onGoogleSignIn = {}, allowDemo = false)
            }
        }
        compose.onNodeWithTag("onboarding-google-signin").performScrollTo().assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("onboarding-continue").assertDoesNotExist()
        compose.onNodeWithTag("onboarding-nickname").assertDoesNotExist()
    }

    @Test
    fun identityChat() {
        mountIdentity(GamePhase.PLAYING)
        awaitText("내 동물 별칭: 고양이").assertExists()
        capture("01-identity-chat", awaitText("나는 미리 계획하는 게 좋아!"))
    }

    @Test
    fun liarVote() {
        val repository = CaptureGameRepository(roomId, players, "liar", GamePhase.VOTING)
        compose.setContent {
            StoreScreen {
                OnlineLiarGameHost("owner", roomId, room.name, "owner", players, {}, repository)
            }
        }
        val candidate = awaitTag("liar-vote-friend3")
        show(candidate).performClick()
        capture("02-liar-vote", candidate)
    }

    @Test
    fun identityResult() {
        mountIdentity(GamePhase.FINISHED)
        awaitText("정체 공개·결과").assertExists()
        awaitText("내 점수 300점 · 시즌 +106점")
        capture("03-identity-result", awaitText("고양이 = 민지 (300점)"))
    }

    @Test
    fun gameCatalog() {
        compose.setContent {
            StoreScreen {
                OnlineRoomWorkspace(room, "games", {}, {}) {
                    OnlineGameCatalog(room, {}, {})
                }
            }
        }
        capture("04-game-catalog", awaitTag("live-game-card-identity"))
    }

    @Test
    fun onlineRoomsAndInvite() {
        val repository = SampleRoomsRepository(room, players)
        compose.setContent {
            var roomOpen by remember { mutableStateOf(false) }
            StoreScreen(mainTab = "rooms".takeUnless { roomOpen }) {
                OnlineRoomsHost(
                    "owner", "민지", {}, {}, repository, chatRepository = SampleChatRepository(),
                    onRoomDepthChanged = { roomOpen = it }, showClose = false
                )
            }
        }
        capture("06-online-rooms", awaitText(room.name))

        show(awaitText("입장")).performClick()
        show(awaitTag("live-room-tab-members")).performClick()
        show(awaitTag("live-invite-generate")).performClick()
        awaitText("초대 코드 숨김").assertExists()
        capture("05-invite-friends", awaitText("코드 복사"))
    }

    private fun mountIdentity(phase: GamePhase) {
        val repository = CaptureGameRepository(roomId, players, "identity", phase)
        compose.setContent {
            StoreScreen {
                OnlineIdentityGameHost("owner", roomId, room.name, "owner", players, {}, repository)
            }
        }
    }

    private fun awaitTag(tag: String): SemanticsNodeInteraction {
        compose.waitUntil(8_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithTag(tag)
    }

    private fun awaitText(text: String): SemanticsNodeInteraction {
        compose.waitUntil(8_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithText(text)
    }

    private fun show(node: SemanticsNodeInteraction): SemanticsNodeInteraction {
        if (runCatching { node.assertIsDisplayed() }.isFailure) node.performScrollTo()
        return node.assertIsDisplayed()
    }

    private fun capture(name: String, anchor: SemanticsNodeInteraction) {
        show(anchor)
        save(name)
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        var renderedFrame: Bitmap? = null
        compose.waitUntil(timeoutMillis = 8_000) {
            val capture = instrumentation.uiAutomation.takeScreenshot() ?: return@waitUntil false
            val frame = if (capture.config == Bitmap.Config.HARDWARE) {
                val softwareBitmap = capture.copy(Bitmap.Config.ARGB_8888, false)
                capture.recycle()
                requireNotNull(softwareBitmap)
            } else {
                capture
            }
            if (containsRenderedContent(frame)) {
                renderedFrame = frame
                true
            } else {
                frame.recycle()
                false
            }
        }
        val screenshot = requireNotNull(renderedFrame)
        val output = File(instrumentation.targetContext.filesDir, "play-store-captures")
        output.mkdirs()
        try {
            check(screenshot.width == 1080 && screenshot.height == 1920)
            File(output, "$name.jpg").outputStream().use { stream ->
                check(screenshot.compress(Bitmap.CompressFormat.JPEG, 98, stream))
            }
        } finally {
            screenshot.recycle()
        }
    }

    private fun containsRenderedContent(frame: Bitmap): Boolean {
        var hasDarkBackground = false
        var hasLightContent = false
        for (y in 100 until frame.height - 100 step 8) {
            for (x in 40 until frame.width - 40 step 8) {
                val pixel = frame.getPixel(x, y)
                hasDarkBackground = hasDarkBackground || Color.red(pixel) < 45
                hasLightContent = hasLightContent || Color.red(pixel) > 170
                if (hasDarkBackground && hasLightContent) return true
            }
        }
        return false
    }
}

@Composable
private fun StoreScreen(
    title: String? = null,
    mainTab: String? = null,
    content: @Composable () -> Unit
) {
    TalkSullaeTheme(darkTheme = true) {
        Scaffold(
            topBar = { title?.let { AppTopBar(it, onBack = {}) } },
            bottomBar = { mainTab?.let { MainNavigation(it, {}) } }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) { content() }
        }
    }
}

private class SampleRoomsRepository(
    room: CloudRoom,
    private val players: List<CloudMember>
) : OnlineRoomsRepository {
    private var sample = room
    private var roomListener: ((CloudRoom?) -> Unit)? = null

    override fun watchMyRooms(uid: String, onResult: (List<CloudRoomIndex>) -> Unit, onError: (RoomReadError) -> Unit): ListenerRegistration {
        onResult(listOf(CloudRoomIndex(sample.id, sample.name, "active"), CloudRoomIndex("sample-pending", "동네 친구들", "pending")))
        return ListenerRegistration {}
    }

    override fun watchRoom(roomId: String, onResult: (CloudRoom?) -> Unit, onError: (RoomReadError) -> Unit): ListenerRegistration {
        roomListener = onResult
        onResult(sample)
        return ListenerRegistration { roomListener = null }
    }

    override fun watchMembers(roomId: String, onResult: (List<CloudMember>) -> Unit, onError: (RoomReadError) -> Unit): ListenerRegistration {
        onResult(players + CloudMember("sample-pending", "하늘", "pending", "판다"))
        return ListenerRegistration {}
    }

    override suspend fun createInvitation(roomId: String): Invitation {
        val token = "B".repeat(43)
        val hash = MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val expiresAt = System.currentTimeMillis() + 3_600_000
        sample = sample.copy(activeInviteHash = hash, activeInviteExpiresAtMillis = expiresAt)
        roomListener?.invoke(sample)
        return Invitation("$roomId.$token", expiresAt)
    }
    override suspend fun previewInvitation(code: String): InvitationPreview = error("Screenshot fixture")
    override suspend fun createRoom(name: String, description: String, approval: Boolean): String = error("Screenshot fixture")
    override suspend fun requestJoin(code: String): JoinResult = error("Screenshot fixture")
    override suspend fun changeMember(roomId: String, targetUid: String, action: String) = error("Screenshot fixture")
    override suspend fun leaveRoom(roomId: String) = error("Screenshot fixture")
}


private class SampleChatRepository : RoomChatRepository {
    override fun watchRecent(
        roomId: String, onPage: (RoomChatPage) -> Unit, onError: (String) -> Unit
    ): ListenerRegistration {
        onPage(RoomChatPage(emptyList(), null, false, false))
        return ListenerRegistration {}
    }

    override suspend fun loadOlder(roomId: String, cursor: DocumentSnapshot): RoomChatPage =
        RoomChatPage(emptyList(), null, false, false)

    override suspend fun sendMessage(roomId: String, requestId: String, text: String): String =
        error("Screenshot fixture does not send messages")
}
