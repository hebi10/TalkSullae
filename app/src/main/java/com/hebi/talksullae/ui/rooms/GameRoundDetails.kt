package com.hebi.talksullae.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hebi.talksullae.design.ContentCard

internal fun roundInstructions(gameId: String): String = when (gameId) {
    "identity" -> "동물 별칭으로 대화하고 나를 제외한 친구와 별칭을 한 명씩 연결하세요. 추리할 때 대화를 다시 볼 수 있습니다.\n\n한 명을 맞힐 때마다 100점, 내 정체를 틀린 친구 한 명당 10점씩 최대 50점을 더 받습니다."
    "liar" -> "주제를 직접 말하지 않고 단서를 나눈 뒤 라이어를 투표로 찾습니다. 동점이면 한 번 더 투표합니다. 지목된 라이어가 마지막에 주제를 맞히면 라이어가 이깁니다.\n\n승리한 팀은 각 100점, 라이어를 맞힌 일반 참가자는 20점을 더 받습니다."
    "forbidden" -> "다른 참가자의 금지어만 보입니다. 내 금지어를 채팅에 쓰지 않도록 주의하고 친구가 금지어를 말하도록 유도하세요.\n\n끝까지 살아남으면 100점, 탈락하면 0점입니다."
    "balance" -> "두 가지 중 하나를 고른 뒤 한 친구가 고른 답을 예측하세요. 비동기 모드에서는 단계마다 최대 24시간 동안 참여할 수 있습니다.\n\n내 선택을 보내면 20점, 친구의 선택을 맞히면 100점을 더 받습니다."
    else -> ""
}

@Composable
internal fun GameRulesButton(game: OnlineGameInfo) {
    var open by remember(game.id) { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = Modifier.testTag("game-rules-${game.id}")) {
        Text("규칙과 점수 보기")
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(game.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${game.players} · ${game.duration}", style = MaterialTheme.typography.labelLarge)
                Text(roundInstructions(game.id))
                Text("방장이 1~5판을 정해요. 첫 판에 참가한 멤버가 매 판 다시 준비하고, 각 판의 게임 점수를 합산해 최종 순위를 정해요. 동점은 공동 순위예요.")
                Text("시즌 점수는 참가 점수 5점에 게임 점수를 100점 만점으로 환산해 더합니다. 승리하면 10점을 더 받습니다.")
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("확인") } }
    )
}

@Composable
internal fun GameRoomHeader(game: String, room: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(game, style = MaterialTheme.typography.titleLarge)
            Text(room, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onBack) { Text("게임 목록") }
    }
}

@Composable
internal fun MyRoundResult(personal: Map<*, *>?, onRecords: (() -> Unit)?, series: Boolean = false) {
    val result = personal?.get("result") as? Map<*, *>
    val raw = (result?.get("rawScore") as? Number)?.toInt()
    val season = (result?.get("seasonPoints") as? Number)?.toInt()
    val verdicts = result?.get("verdicts") as? Map<*, *>
    if (raw != null && season != null) {
        ContentCard(Modifier.testTag("game-my-result")) {
            val mine = if (series) "이번 판 내 점수 ${raw}점" else "내 점수 ${raw}점"
            if (LocalDensity.current.fontScale > 1.3f) {
                Text(mine, style = MaterialTheme.typography.titleMedium)
                Text("시즌 +${season}점", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("$mine · 시즌 +${season}점", style = MaterialTheme.typography.titleMedium)
            }
            if (!verdicts.isNullOrEmpty()) {
                Text("내 추리 정답 ${verdicts.values.count { it == true }}/${verdicts.size}명")
            }
        }
    }
    if (onRecords != null) {
        TextButton(onClick = onRecords, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .testTag("game-open-records")) { Text("방 기록과 친구 전적 보기") }
    }
}

internal fun guessVerdict(personal: Map<*, *>?, alias: String): String? {
    val result = personal?.get("result") as? Map<*, *> ?: return null
    return when ((result["verdicts"] as? Map<*, *>)?.get(alias)) {
        true -> "정답"
        false -> "오답"
        else -> null
    }
}

@Composable
internal fun RoundChatReview(sessionId: String, messages: @Composable () -> Unit) {
    var open by remember(sessionId) { mutableStateOf(false) }
    TextButton(onClick = { open = !open },
        modifier = Modifier.fillMaxWidth().testTag("round-chat-review")) {
        Text(if (open) "대화 접기" else "대화 다시 보기")
    }
    if (open) messages()
}
