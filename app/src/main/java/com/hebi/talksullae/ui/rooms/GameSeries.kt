package com.hebi.talksullae.ui.rooms

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hebi.talksullae.R
import com.hebi.talksullae.design.ContentCard
import com.hebi.talksullae.design.MaskAvatar
import com.hebi.talksullae.firebase.CloudMember
import com.hebi.talksullae.game.core.GamePhase
import com.hebi.talksullae.game.online.OnlineGameSnapshot

internal val OnlineGameSnapshot.gameProgress: String
    get() = "${gameNumber}/${gameCount}판"

@Composable
internal fun GameCountPicker(
    snapshot: OnlineGameSnapshot, owner: Boolean, enabled: Boolean, onSelect: (Int) -> Unit
) {
    if (!owner || snapshot.gameNumber != 1) {
        Text("게임 횟수 · ${snapshot.gameProgress}", style = MaterialTheme.typography.titleSmall)
        return
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("게임 횟수", style = MaterialTheme.typography.titleSmall)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 272.dp || LocalDensity.current.fontScale > 1.4f) 3 else 5
            val shape = RoundedCornerShape(8.dp)
            Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { count ->
                            val selected = snapshot.gameCount == count
                            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(shape)
                                .background(if (selected) colors.primary else colors.surfaceVariant)
                                .selectable(selected, enabled = enabled && !snapshot.fromCache, role = Role.RadioButton,
                                    onClick = { if (!selected) onSelect(count) })
                                .testTag("game-count-$count"),
                                contentAlignment = Alignment.Center) {
                                Text("${count}판", style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        Text("변경하면 모두 다시 준비해요.", style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant)
    }
}

internal data class MatchScore(val uid: String, val points: Long)

// Only use complete server totals. A display name, public summary or season score cannot
// identify a player or reconstruct the scores of a particular series.
internal fun matchRanks(snapshot: OnlineGameSnapshot, personal: Map<*, *>?): List<Pair<Int, MatchScore>> {
    if (snapshot.session.phase != GamePhase.FINISHED || snapshot.fromCache) return emptyList()
    val result = personal?.get("result") as? Map<*, *> ?: return emptyList()
    val totals = result["totalScores"] as? Map<*, *> ?: return emptyList()
    if (totals.size != snapshot.participants.size) return emptyList()
    val scores = snapshot.participants.map { player ->
        val value = totals[player.uid] as? Number ?: return emptyList()
        val score = value.toLong()
        if (score !in 0L..(snapshot.gameNumber * 10_000L) || value.toDouble() != score.toDouble()) return emptyList()
        MatchScore(player.uid, score)
    }
    return ranksByPoints(scores, MatchScore::points, MatchScore::uid)
}

@Composable
internal fun MatchStandings(
    snapshot: OnlineGameSnapshot, personal: Map<*, *>?, uid: String, members: List<CloudMember>,
    loading: Boolean, onRetry: () -> Unit
) {
    if (snapshot.session.phase != GamePhase.FINISHED || snapshot.fromCache ||
        snapshot.participants.none { it.uid == uid }) return
    val ranks = matchRanks(snapshot, personal)
    if (ranks.isEmpty()) {
        if (loading) Text("합산 점수를 불러오고 있어요.", style = MaterialTheme.typography.bodyMedium)
        else TextButton(onClick = onRetry, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .testTag("match-retry")) { Text("합산 점수 다시 불러오기") }
        return
    }
    val final = snapshot.gameNumber == snapshot.gameCount
    val colors = MaterialTheme.colorScheme
    val scored = ranks.first().second.points > 0
    val byId = members.associateBy { it.uid }
    val ties = ranks.groupingBy { it.first }.eachCount()
    ContentCard(Modifier.testTag(if (final) "match-final" else "match-interim")) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (final && scored) {
                Image(painterResource(R.drawable.match_trophy), contentDescription = null,
                    modifier = Modifier.size(width = 144.dp, height = 96.dp))
            }
            Text(if (final) "최종 순위" else "중간 순위", style = MaterialTheme.typography.headlineSmall)
            Text("${snapshot.gameProgress} · 게임 점수 합계", style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant)
        }
        HorizontalDivider(color = colors.outlineVariant)
        if (!scored) {
            Text(if (final) "모두 0점으로 경기를 마쳤어요." else "아직 득점한 멤버가 없어요.", modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        } else {
            val shared = ties.any { (rank, count) -> rank <= 3 && count > 1 }
            ranks.filter { (rank, score) -> rank <= 3 || score.uid == uid }.forEach { (rank, score) ->
                if (rank > 3) HorizontalDivider(color = colors.outlineVariant)
                val member = byId[score.uid]
                val label = (if (ties.getValue(rank) > 1) "공동 " else "") + "${rank}위"
                val name = (member?.name ?: "이전 멤버") + if (score.uid == uid) " (나)" else ""
                StandingRow(rank, label, name, member?.avatar, score.points, shared)
            }
        }
    }
}

@Composable
private fun StandingRow(rank: Int, label: String, name: String, avatar: String?, points: Long, shared: Boolean) {
    val colors = MaterialTheme.colorScheme
    val medal = when (rank) {
        1 -> Color(0xFFFFD369)
        2 -> Color(0xFFD1DDED)
        3 -> Color(0xFFF0B28D)
        else -> colors.secondaryContainer
    }
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        val stack = LocalDensity.current.fontScale > 1.3f || maxWidth < (if (shared) 300.dp else 278.dp)
        Row(Modifier.fillMaxWidth().align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = RoundedCornerShape(8.dp), color = medal,
                contentColor = if (rank <= 3) Color(0xFF211A13) else colors.onSecondaryContainer) {
                Text(label, Modifier.widthIn(min = if (shared && !stack) 76.dp else 40.dp)
                    .padding(horizontal = 9.dp, vertical = 5.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge)
            }
            if (!stack) MaskAvatar(avatar, 32.dp)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                if (stack) Text("${points}점", style = MaterialTheme.typography.titleMedium, color = colors.primary)
            }
            if (!stack) Text("${points}점", style = MaterialTheme.typography.titleMedium,
                color = if (rank == 1) colors.tertiary else colors.onSurface)
        }
    }
}
