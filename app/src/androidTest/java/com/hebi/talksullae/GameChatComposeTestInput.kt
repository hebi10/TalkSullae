package com.hebi.talksullae

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

internal fun AndroidComposeTestRule<*, ComponentActivity>.configureGameChatWindow() {
    val host = activity
    runOnUiThread {
        host.enableEdgeToEdge()
        host.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
}

internal fun AndroidComposeTestRule<*, ComponentActivity>.typeAndSendGameChat(
    inputTag: String,
    sendTag: String,
    text: String,
) {
    val input = onNodeWithTag(inputTag)
    if (!input.isDisplayed()) input.performScrollTo()
    input.assertIsDisplayed().assertIsEnabled().performClick()

    val decor = activity.window.decorView
    waitUntil(8_000) {
        runOnUiThread {
            ViewCompat.getRootWindowInsets(decor)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
    }
    input.performTextInput(text)
    waitForIdle()

    val send = onNodeWithTag(sendTag)
    if (!send.isDisplayed()) send.performScrollTo()
    send.assertIsDisplayed().assertIsEnabled().performClick()
}
