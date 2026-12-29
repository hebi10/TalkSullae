package com.hebi.talksullae.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Cosmetic only. A ring never identifies a game role or a real player behind an alias.
private val animals = mapOf(
    "부엉이" to "🦉", "고양이" to "🐱", "토끼" to "🐰", "강아지" to "🐶",
    "곰" to "🐻", "여우" to "🦊", "판다" to "🐼", "펭귄" to "🐧",
    "사슴" to "🦌", "호랑이" to "🐯", "코알라" to "🐨"
)

@Composable
internal fun MaskAvatar(
    avatar: String?, size: Dp, modifier: Modifier = Modifier, fallbackName: String = ""
) {
    val colors = MaterialTheme.colorScheme
    val ring = when (avatar) {
        "고양이", "여우", "호랑이" -> colors.signalRed
        "토끼", "곰", "강아지" -> colors.tertiary
        else -> colors.spotlightBlue
    }
    val animal = avatar?.let(animals::get)
    Box(
        modifier.size(size).background(colors.surfaceVariant, CircleShape)
            .border(if (size < 40.dp) 1.5.dp else 2.dp, ring, CircleShape)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        val name = fallbackName.trim()
        if (animal != null || name.isNotEmpty()) {
            val scale = if (animal != null) 0.55f else 0.41f
            val iconSize = with(LocalDensity.current) { (size * scale).toSp() }
            Text(animal ?: name.substring(0, name.offsetByCodePoints(0, 1)),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = iconSize, lineHeight = iconSize * 1.25f),
                maxLines = 1, color = colors.onSurface)
        } else {
            ProfileAvatar(avatar, Modifier.size(size * 0.6f))
        }
    }
}

@Composable
internal fun SignalLabel(label: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(7.dp).background(color, CircleShape))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun LobbyHeading(avatar: String?, modifier: Modifier = Modifier) {
    Row(modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MaskAvatar(avatar, 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("내 방", style = MaterialTheme.typography.headlineSmall)
            Text(if (LocalDensity.current.fontScale >= 1.5f) "오늘 한 판,\n누구부터 의심할까요?" else "오늘 한 판, 누구부터 의심할까요?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun LobbyActions(
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    creating: Boolean = false,
    joining: Boolean = false,
    enabled: Boolean = true,
    preview: Boolean = false
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        val stacked = maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.35f
        val create: @Composable (Modifier) -> Unit = { modifier ->
            LobbyAction(
                if (creating) "생성 닫기" else "방 만들기", if (creating) Icons.Default.Close else Icons.Default.Add,
                modifier.testTag(if (preview) "rooms-create" else "online-create-toggle"), true, enabled, onCreate
            )
        }
        val join: @Composable (Modifier) -> Unit = { modifier ->
            LobbyAction(
                if (joining) "입력 닫기" else "코드 입장", if (joining) Icons.Default.Close else Icons.Default.Tag,
                modifier.testTag(if (preview) "rooms-join-preview" else "online-join-toggle"), false, enabled, onJoin
            )
        }
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                create(Modifier.fillMaxWidth())
                join(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                create(Modifier.weight(1f))
                join(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LobbyAction(
    label: String, icon: ImageVector, modifier: Modifier, primary: Boolean, enabled: Boolean, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 60.dp),
        shape = CardShape, contentPadding = PaddingValues(10.dp),
        border = if (primary) null else BorderStroke(1.dp, colors.outlineVariant),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) colors.actionBlue else colors.surface,
            contentColor = if (primary) Color.White else colors.onSurface
        )
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(23.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun LobbyRoomCard(
    name: String,
    memberCount: Int?,
    detail: String?,
    unread: Long,
    roomId: String,
    modifier: Modifier = Modifier,
    icon: String? = null,
    myAvatar: String? = null,
    gameInProgress: Boolean? = null,
    onOpen: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale >= 1.5f
    ContentCard(modifier.clickable(role = Role.Button, onClickLabel = "방 입장", onClick = onOpen)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            // The index reports an open session, including its lobby, but not its phase.
            SignalLabel(when (gameInProgress) {
                true -> "게임 열림"
                false -> "대화방"
                null -> "참여 중"
            }, if (gameInProgress == true) colors.signalRed else colors.spotlightBlue, Modifier.weight(1f, fill = false))
            if (unread > 0) {
                Surface(
                    color = if (colors.onError == Color.White) colors.error else colors.signalRed,
                    contentColor = colors.onError,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.testTag("room-unread-" + roomId).clearAndSetSemantics {
                        contentDescription = "읽지 않은 메시지 " + unread + "개"
                    }
                ) {
                    Text(if (unread > 99) "99+" else unread.toString(),
                        modifier = Modifier.widthIn(min = 26.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!large) {
                val paired = icon != null && myAvatar != null && myAvatar != icon
                Box {
                    MaskAvatar(icon, 40.dp, fallbackName = name)
                    if (paired) Box(Modifier.padding(start = 32.dp)) { MaskAvatar(myAvatar, 40.dp) }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                val info = listOfNotNull(memberCount?.let { it.toString() + "명" }, detail).joinToString(" · ")
                if (info.isNotEmpty()) Text(info, style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
                if (large) Text("입장", style = MaterialTheme.typography.labelLarge, color = colors.primary)
            }
            if (!large) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("입장", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant)
                }
            }
        }
    }
}
