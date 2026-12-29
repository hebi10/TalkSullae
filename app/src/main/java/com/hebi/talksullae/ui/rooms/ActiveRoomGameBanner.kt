package com.hebi.talksullae.ui.rooms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import com.hebi.talksullae.design.CardShape
import com.hebi.talksullae.design.PrimaryAction
import com.hebi.talksullae.design.SignalLabel
import com.hebi.talksullae.design.signalRed
import com.hebi.talksullae.design.spotlightBlue
import com.hebi.talksullae.game.core.GamePhase
import com.hebi.talksullae.game.core.GameMode
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hebi.talksullae.game.online.FirestoreOnlineGameSessionRepository
import com.hebi.talksullae.game.online.OnlineGameSessionRepository
import com.hebi.talksullae.game.online.OnlineGameSnapshot

internal object ActiveRoomGameLabels {
    fun label(gameId: String): String? = onlineGameCatalog.firstOrNull { it.id == gameId }?.name

    fun available(snapshot: OnlineGameSnapshot?): Boolean =
        snapshot != null && !snapshot.session.phase.isTerminal &&
            label(snapshot.session.gameId) != null
}

/** One listener for the active card and its catalog. Private roles and votes are never read. */
@Composable
internal fun ActiveRoomGameBanner(
    roomId: String,
    sessionId: String,
    onResume: (String) -> Unit,
    repository: OnlineGameSessionRepository? = null,
    compact: Boolean = false,
    catalog: (@Composable (String?) -> Unit)? = null
) {
    val repo = remember(repository) { repository ?: FirestoreOnlineGameSessionRepository() }
    var snapshot by remember(roomId, sessionId, repo) { mutableStateOf<OnlineGameSnapshot?>(null) }
    var loaded by remember(roomId, sessionId, repo) { mutableStateOf(false) }
    var failed by remember(roomId, sessionId, repo) { mutableStateOf(false) }
    var attempt by remember(roomId, sessionId, repo) { mutableStateOf(0) }
    DisposableEffect(roomId, sessionId, repo, attempt) {
        val listener = repo.watchSession(roomId, sessionId,
            onResult = { snapshot = it; failed = false; loaded = true },
            onError = { failed = true; snapshot = null; loaded = false }
        )
        onDispose { listener.remove() }
    }
    val current = snapshot?.takeIf { ActiveRoomGameLabels.available(it) }
    if (current != null) {
        ActiveGameCard(current, compact) { onResume(current.session.gameId) }
    } else if (failed) {
        TextButton(onClick = { failed = false; attempt++ },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("게임 상태를 불러오지 못했어요. 다시 시도")
        }
    }
    if (!loaded && !failed && catalog != null) {
        Text("열린 게임을 확인하고 있어요.", style = MaterialTheme.typography.bodyMedium)
    }
    if (loaded) catalog?.invoke(current?.session?.gameId)
}

@Composable
private fun ActiveGameCard(snapshot: OnlineGameSnapshot, compact: Boolean, onResume: () -> Unit) {
    val game = onlineGameCatalog.first { it.id == snapshot.session.gameId }
    val phase = snapshot.session.phase
    val lobby = phase == GamePhase.WAITING || phase == GamePhase.READY
    val count = snapshot.participants.size
    val detail = when {
        snapshot.fromCache -> "연결 후 다시 입장할 수 있어요."
        lobby -> "참가 ${count}명 · 준비 ${snapshot.participants.count { it.ready }}/${count}명"
        else -> "참가 ${count}명 · " + if (snapshot.mode == GameMode.ASYNC) "비동기" else "실시간"
    }
    val action = when {
        lobby && snapshot.gameNumber > 1 -> "다음 판 대기실 입장"
        lobby -> "대기실 입장"
        phase == GamePhase.REVEAL -> "결과 보기"
        else -> "게임 이어하기"
    }
    val colors = MaterialTheme.colorScheme
    val margin = if (compact) Modifier.padding(horizontal = 12.dp, vertical = 4.dp) else Modifier
    Surface(
        modifier = margin.fillMaxWidth().testTag("active-game-banner"),
        color = colors.surface, shape = CardShape,
        border = BorderStroke(1.dp, if (snapshot.fromCache) colors.outlineVariant else colors.spotlightBlue)
    ) {
        Column(Modifier.padding(if (compact) 10.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val status = gamePhaseLabel(phase) + if (snapshot.gameCount > 1) " · ${snapshot.gameNumber}/${snapshot.gameCount}판" else ""
            if (!compact) SignalLabel(status, if (lobby) colors.spotlightBlue else colors.signalRed)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!compact || LocalDensity.current.fontScale <= 1.3f) {
                    Box(Modifier.size(if (compact) 36.dp else 48.dp).background(colors.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(gameIcon(game.id), contentDescription = null, tint = colors.primary)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(game.name, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge)
                    Text(if (compact && !snapshot.fromCache) status else detail,
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                if (compact) {
                    TextButton(onClick = onResume, enabled = !snapshot.fromCache,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("active-game-resume")) {
                        Text(when {
                            lobby && snapshot.gameNumber > 1 -> "다음 판"
                            lobby -> "입장"
                            phase == GamePhase.REVEAL -> "결과"
                            else -> "이어하기"
                        })
                    }
                }
            }
            if (!compact) {
                PrimaryAction(action, onClick = onResume, enabled = !snapshot.fromCache,
                    modifier = Modifier.fillMaxWidth().testTag("active-game-resume"))
            }
        }
    }
}

/** A guest may already be on this screen when the host creates the lobby. */
@Composable
internal fun RoomGameUpdates(
    roomId: String,
    activeSessionId: String?,
    current: OnlineGameSnapshot?,
    waiting: Boolean,
    otherGameActive: Boolean,
    repository: OnlineGameSessionRepository,
    refresh: () -> Unit,
    onResume: ((String) -> Unit)?
) {
    // The initial lookup is owned by the game ViewModel. Queue changes until
    // that lookup finishes, without restarting it on unrelated room updates.
    var observed by remember(roomId) { mutableStateOf(activeSessionId) }
    LaunchedEffect(activeSessionId, waiting) {
        if (waiting && observed != activeSessionId) {
            observed = activeSessionId
            refresh()
        }
    }
    // Keep the last result visible until the player chooses the next game.
    val finished = current?.session?.phase?.isTerminal == true
    if (activeSessionId != null && onResume != null &&
        (otherGameActive || (finished && activeSessionId != current?.session?.sessionId))) {
        ActiveRoomGameBanner(
            roomId, activeSessionId,
            onResume = { gameId ->
                if (gameId == current?.session?.gameId) refresh() else onResume(gameId)
            },
            repository = repository, compact = finished
        )
    }
}
