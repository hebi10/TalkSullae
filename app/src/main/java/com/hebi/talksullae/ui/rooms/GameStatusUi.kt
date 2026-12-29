package com.hebi.talksullae.ui.rooms

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hebi.talksullae.game.online.OnlineGameSessionRepository
import com.hebi.talksullae.game.online.OnlineGameSnapshot
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hebi.talksullae.design.ContentCard
import com.hebi.talksullae.design.SignalLabel
import com.hebi.talksullae.design.signalRed
import com.hebi.talksullae.design.spotlightBlue
import com.hebi.talksullae.design.ChatBubbleWithTime
import com.hebi.talksullae.game.online.LiarChatMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.hebi.talksullae.game.core.GamePhase

internal fun gamePhaseLabel(phase: GamePhase?): String = when (phase) {
    GamePhase.WAITING -> "참가 대기"
    GamePhase.READY -> "시작 준비 완료"
    GamePhase.ASSIGNING -> "역할 배정 중"
    GamePhase.PLAYING -> "게임 진행 중"
    GamePhase.VOTING -> "추리·투표 중"
    GamePhase.REVEAL -> "결과 공개"
    GamePhase.FINISHED -> "게임 종료"
    GamePhase.CANCELLED -> "게임 취소"
    null -> "확인 중"
}

internal fun lobbyReadinessLabel(count: Int, ready: Int, minimum: Int, phase: GamePhase?, fromCache: Boolean): String = when {
    fromCache -> "서버 상태를 확인하고 있습니다."
    count < minimum -> "시작하려면 ${minimum - count}명이 더 참가해야 합니다."
    ready < count -> "준비 완료 $ready/${count}명 · 모든 참가자의 준비를 기다립니다."
    phase != GamePhase.READY -> "서버에서 시작 가능 여부를 확인 중입니다."
    else -> "모든 참가자가 준비했습니다. 방장이 시작할 수 있습니다."
}

internal fun gameDeadlineLabel(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0)
    if (safe == 0L) return "시간 종료 · 서버 결과 확인 중"
    val minutes = safe / 60
    val rest = (safe % 60).toString().padStart(2, '0')
    return "남은 시간 $minutes:$rest · 서버 마감 기준"
}

// Only ask the server to advance. Its clock, membership and revision checks
// decide whether the stage can end. Stagger callers to avoid a burst at zero.
@Composable
internal fun RequestDueGameAdvance(
    repository: OnlineGameSessionRepository,
    snapshot: OnlineGameSnapshot?,
    uid: String,
    remainingSeconds: Long?
) {
    if (snapshot == null || snapshot.fromCache || remainingSeconds == null) return
    val session = snapshot.session
    val deadline = session.deadlineEpochMillis ?: return
    if (session.phase == GamePhase.WAITING || session.phase == GamePhase.READY ||
        session.phase.isTerminal) return
    // A client can disconnect after the server accepts its last answer but
    // before asking it to advance. Let another participant finish the handoff.
    val allSubmitted = when (session.gameId) {
        "balance" -> (session.phase == GamePhase.PLAYING || session.phase == GamePhase.VOTING) &&
            snapshot.submissionCount == snapshot.participants.size
        "liar" -> session.phase == GamePhase.VOTING &&
            snapshot.submissionCount == (if (snapshot.publicState["notice"] == "guess") 1 else snapshot.participants.size)
        else -> false
    }
    val expired = remainingSeconds == 0L
    if (!expired && !allSubmitted) return
    val slot = snapshot.participants.map { it.uid }.sorted().indexOf(uid)
    if (slot < 0) return
    val current = rememberUpdatedState(session)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(repository, uid, session.roomId, session.sessionId, session.phase, session.round, deadline, expired) {
        delay((if (expired) 250L else 1500L) + slot * 1250L)
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
            (!allSubmitted && System.currentTimeMillis() < deadline)) return@LaunchedEffect
        val latest = current.value
        try {
            repository.submitAction(
                latest.roomId, latest.sessionId, latest.gameId, latest.rulesVersion,
                latest.revision, UUID.randomUUID().toString(), mapOf("kind" to "advance")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Another player may have advanced already. The server sweep remains
            // the fallback for clock skew, interrupted clients and offline rooms.
        }
    }
}

@Composable
internal fun GameDeadlineStatus(seconds: Long) {
    Text(gameDeadlineLabel(seconds),
        style = MaterialTheme.typography.titleMedium,
        color = if (seconds in 0L..30L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun GamePhasePanel(status: String, remaining: Long?, cacheNotice: String?) {
    ContentCard {
        SignalLabel(status, if (remaining != null && remaining <= 30) MaterialTheme.colorScheme.signalRed
            else MaterialTheme.colorScheme.spotlightBlue)
        remaining?.let { GameDeadlineStatus(it) }
        cacheNotice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun GameChoiceAction(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        )
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun GameConversationMessage(message: LiarChatMessage, senderName: String, own: Boolean) {
    val time = message.createdAtMillis?.let {
        SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(it))
    }
    Column(Modifier.fillMaxWidth(),
        horizontalAlignment = if (own) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(senderName, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChatBubbleWithTime(message.text, time, own)
    }
}
