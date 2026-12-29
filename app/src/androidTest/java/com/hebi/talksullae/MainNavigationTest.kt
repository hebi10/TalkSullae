package com.hebi.talksullae

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test

class MainNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun openDemo() {
        composeRule.onNodeWithTag("welcome-start").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.waitUntil(10000) { composeRule.onAllNodesWithTag("onboarding-nickname").fetchSemanticsNodes().size == 1 }
        composeRule.onNodeWithTag("onboarding-nickname").assertExists()
        composeRule.onNodeWithText("닉네임").assertExists()
        composeRule.onNodeWithTag("onboarding-continue").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.waitUntil(10000) { composeRule.onAllNodesWithTag("room-list").fetchSemanticsNodes().size == 1 }
        composeRule.onNodeWithTag("room-list").assertIsDisplayed()
    }

    private fun tapRoomListItem(tag: String) {
        composeRule.onNodeWithTag("room-list").performScrollToNode(hasTestTag(tag))
        composeRule.onNodeWithTag(tag).assertIsDisplayed().performClick()
    }

    @Test
    fun downloadedUpdateOpensInADialogAndCanBeDeferred() {
        val scenario = composeRule.activityRule.scenario
        scenario.onActivity { it.intent.putExtra("play_update_preview", "downloaded") }
        scenario.recreate()

        val installPrompt = hasTestTag("play-update-install") and hasAnyAncestor(isDialog())
        composeRule.onNode(installPrompt, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("재시작 후 설치").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("나중에").assertIsDisplayed().performClick()

        composeRule.onNode(isDialog(), useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("play-update-install").assertDoesNotExist()
        composeRule.onNodeWithTag("welcome-start").assertExists()
    }

    @Test
    fun onboardingNavigatesToRoomsAndGames() {
        openDemo()
        tapRoomListItem("room-friday")
        composeRule.onNodeWithTag("room-screen").assertExists()
        composeRule.onNodeWithTag("room-tab-chat").assertExists()
        composeRule.onNodeWithTag("room-tab-games").performClick()
        composeRule.onNodeWithTag("game-list").assertExists()
    }

    @Test
    fun recordsBottomTabOpensPreview() {
        openDemo()
        composeRule.onNodeWithTag("main-tab-records").performClick()
        composeRule.onNodeWithTag("ranking-screen").assertExists()
    }

    @Test
    fun roomCreationRequiresValidNameAndShowsLocalRoom() {
        openDemo()
        tapRoomListItem("rooms-create")
        composeRule.onNodeWithTag("create-room-submit").assertIsNotEnabled()
        composeRule.onNodeWithTag("create-room-name").performTextInput("주말 톡술래")
        composeRule.onNodeWithTag("create-room-submit").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("room-screen").assertExists()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("room-members-open").fetchSemanticsNodes().size == 1
        }
        composeRule.onNodeWithTag("room-members-open").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("members-screen").assertIsDisplayed()
    }

    @Test
    fun invitePreviewCanShowApprovalPending() {
        openDemo()
        tapRoomListItem("room-friday")
        composeRule.onNodeWithTag("room-invite-open").performClick()
        composeRule.onNodeWithTag("invite-screen").assertExists()
        composeRule.onNodeWithTag("invite-switch-role").performClick()
        composeRule.onNodeWithTag("guest-join-request").performClick()
        composeRule.onNodeWithTag("join-state-PENDING").assertExists()
        composeRule.onNodeWithText("가입 승인을 기다리는 중").assertExists()
    }

    @Test
    fun roomOwnerCanConfirmLocalKick() {
        openDemo()
        tapRoomListItem("room-friday")
        composeRule.onNodeWithTag("room-members-open").performClick()
        composeRule.onNodeWithTag("members-screen").assertExists()
        composeRule.onNodeWithTag("member-actions-minji").performClick()
        composeRule.onNodeWithText("강퇴 시연").performClick()
        composeRule.onNodeWithTag("confirm-kick").performClick()
        composeRule.onNodeWithTag("member-minji").assertDoesNotExist()
    }

    @Test
    fun ordinaryMemberDoesNotSeeOwnerInviteControls() {
        openDemo()
        tapRoomListItem("room-friends")
        composeRule.onNodeWithTag("room-invite-open").assertDoesNotExist()
        composeRule.onNodeWithTag("room-members-open").performClick()
        composeRule.onNodeWithTag("members-screen").assertExists()
        composeRule.onNodeWithTag("members-invite").assertDoesNotExist()
        composeRule.onNodeWithTag("member-actions-minji").assertDoesNotExist()
    }

    @Test
    fun roomListCanPreviewEmptyState() {
        openDemo()
        tapRoomListItem("rooms-state-EMPTY")
        composeRule.onNodeWithTag("room-list").performScrollToNode(hasText("아직 참여한 방이 없습니다"))
        composeRule.onNodeWithText("아직 참여한 방이 없습니다").assertExists()
        composeRule.onNodeWithTag("room-list").performScrollToNode(hasTestTag("rooms-create"))
        composeRule.onNodeWithTag("rooms-create").assertIsDisplayed()
    }

    @Test
    fun profileThemeAndSettingsExposePrivacyAndDeletionRequest() {
        openDemo()
        composeRule.onNodeWithTag("main-tab-profile").performClick()
        composeRule.onNodeWithContentDescription("프로필 다크 모드 전환").assertExists()
        composeRule.onNodeWithTag("profile-settings-open").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-theme-switch").assertExists()
        composeRule.onNodeWithText("안전 및 지원").assertExists()
        composeRule.onNodeWithTag("privacy-policy-open").assertExists()
        composeRule.onNodeWithTag("account-deletion-request-open").assertExists()
        composeRule.onNodeWithTag("safety-report-open").assertExists()
        composeRule.onNodeWithTag("account-deletion-in-app").performScrollTo().performClick()
        composeRule.onNodeWithTag("account-deletion-screen").assertExists()
        composeRule.onNodeWithText("삭제 범위").assertExists()
        composeRule.onNodeWithText("요청 전 확인").assertExists()
        composeRule.onNodeWithTag("account-deletion-reauth").assertIsNotEnabled()
        composeRule.onNodeWithTag("account-deletion-open-confirm").assertIsNotEnabled()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithTag("account-deletion-in-app").assertExists()
    }

    @Test
    fun safetyReportOpensFromSettingsForGuests() {
        openDemo()
        composeRule.onNodeWithTag("main-tab-profile").performClick()
        composeRule.onNodeWithTag("profile-settings-open").performScrollTo().performClick()
        composeRule.onNodeWithTag("safety-report-open").performScrollTo().performClick()
        composeRule.onNodeWithTag("safety-report-screen").assertExists()
        composeRule.onNodeWithTag("safety-report-details").performScrollTo().performTextInput("기능 확인용 신고입니다.")
        composeRule.onNodeWithText("신고 전 확인").assertExists()
        composeRule.onNodeWithTag("safety-report-send").assertIsNotEnabled()
        composeRule.onNodeWithTag("safety-report-policy").assertExists()
        composeRule.onNodeWithTag("safety-report-receipt").assertDoesNotExist()
    }
}
