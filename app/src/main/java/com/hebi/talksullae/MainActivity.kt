package com.hebi.talksullae

import android.os.Bundle
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import com.hebi.talksullae.ui.entry.InviteLinkCodec
import com.hebi.talksullae.firebase.RoomNotificationTarget
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.core.view.WindowCompat
import com.hebi.talksullae.ui.TalkSullaeApp
import androidx.compose.runtime.CompositionLocalProvider
import com.hebi.talksullae.update.LocalPlayUpdates
import com.hebi.talksullae.update.PlayUpdates

class MainActivity : ComponentActivity() {
    private var pendingInviteCode by mutableStateOf<String?>(null)
    private var inviteDeliveryId by mutableLongStateOf(0L)
    private var notificationTarget by mutableStateOf<RoomNotificationTarget?>(null)
    private var notificationDeliveryId by mutableLongStateOf(0L)

    private fun readNotification(intent: Intent?) {
        if (intent?.action != RoomNotificationTarget.ACTION) return
        notificationTarget = RoomNotificationTarget.parse(
            intent.getStringExtra(RoomNotificationTarget.EXTRA_UID),
            intent.getStringExtra(RoomNotificationTarget.EXTRA_ROOM),
            intent.getStringExtra(RoomNotificationTarget.EXTRA_KIND)
        )
        notificationDeliveryId++
    }

    private fun readInvite(intent: Intent?) {
        val code = InviteLinkCodec.read(intent?.dataString)
        if (code != null) {
            pendingInviteCode = code
            inviteDeliveryId++
        } else if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            intent.data = null
            Toast.makeText(this, "잘못된 방 링크입니다. ‘내 방’에 초대 메시지 전체를 붙여 넣으세요.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readInvite(intent)
        readNotification(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val updates = PlayUpdates(this)
        lifecycle.addObserver(updates)
        readInvite(intent)
        readNotification(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            CompositionLocalProvider(LocalPlayUpdates provides updates) {
            TalkSullaeApp(
                incomingInviteCode = pendingInviteCode,
                incomingInviteDeliveryId = inviteDeliveryId,
                onInviteCodeHandled = {
                    pendingInviteCode = null
                    intent?.let { it.data = null }
                },
                incomingNotification = notificationTarget,
                notificationDeliveryId = notificationDeliveryId,
                onNotificationHandled = {
                    notificationTarget = null
                    intent?.takeIf { it.action == RoomNotificationTarget.ACTION }?.apply {
                        action = null
                        removeExtra(RoomNotificationTarget.EXTRA_UID)
                        removeExtra(RoomNotificationTarget.EXTRA_ROOM)
                        removeExtra(RoomNotificationTarget.EXTRA_KIND)
                    }
                },
                onDarkThemeChanged = { isDark ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            })
            }
        }
    }
}
