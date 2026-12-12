package com.hebi.talksullae

import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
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
    val host = activity
    val decor = host.window.decorView
    val ime = WindowInsetsCompat.Type.ime()
    val keyboardTimeoutMillis = 8_000L
    val keyboardDeadline = SystemClock.uptimeMillis() + keyboardTimeoutMillis
    waitUntil("window focus for $inputTag", keyboardTimeoutMillis) {
        runOnUiThread { decor.hasWindowFocus() }
    }

    val input = onNodeWithTag(inputTag)
    if (!input.isDisplayed()) input.performScrollTo()
    input.assertIsDisplayed().assertIsEnabled().performTouchInput { click() }
    input.assertIsFocused()

    runOnUiThread {
        if (ViewCompat.getRootWindowInsets(decor)?.isVisible(ime) != true) {
            WindowCompat.getInsetsController(host.window, host.currentFocus ?: decor).show(ime)
        }
    }
    val remainingMillis = (keyboardDeadline - SystemClock.uptimeMillis()).coerceAtLeast(0L)
    waitUntil("visible software keyboard for $inputTag", remainingMillis) {
        runOnUiThread { ViewCompat.getRootWindowInsets(decor)?.isVisible(ime) == true }
    }
    input.performTextInput(text)
    waitForIdle()

    val send = onNodeWithTag(sendTag)
    if (!send.isDisplayed()) send.performScrollTo()
    send.assertIsDisplayed().assertIsEnabled().performClick()
}
