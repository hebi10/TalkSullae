package com.hebi.talksullae.ui.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hebi.talksullae.design.PrimaryAction
import com.hebi.talksullae.design.MaskAvatar
import com.hebi.talksullae.design.CardShape
import com.hebi.talksullae.design.ContentCard
import com.hebi.talksullae.design.spotlightBlue
import com.hebi.talksullae.firebase.NicknamePolicy
import com.hebi.talksullae.firebase.UserProfile

@Composable
fun UserProfileEditorScreen(
    current: UserProfile?,
    firstSetup: Boolean,
    saving: Boolean,
    error: String?,
    onSave: (String, String) -> Unit
) {
    var nickname by rememberSaveable(current?.nickname) {
        mutableStateOf(current?.nickname.orEmpty())
    }
    var avatar by rememberSaveable(current?.avatar) {
        mutableStateOf(current?.avatar ?: NicknamePolicy.avatars.first())
    }
    val valid = NicknamePolicy.isValid(nickname)
    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (firstSetup) Text("오늘 밤, 어떤 가면을 쓸까요?",
                style = MaterialTheme.typography.headlineSmall)
            ContentCard {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    MaskAvatar(avatar, 56.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(if (valid) NicknamePolicy.normalize(nickname) else "내 닉네임",
                            style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("profile-preview"))
                        Text("선택한 아바타: $avatar", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("profile-avatar-selection"))
                    }
                }
            }
            Text("친구에게 보일 이름입니다. Google 계정 이름은 공개하지 않습니다.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it },
                label = { Text("닉네임") },
                trailingIcon = if (firstSetup) ({
                    IconButton(enabled = !saving, onClick = {
                        val ideas = listOf("수상한", "잠복한", "눈치빠른", "태연한", "호기심많은")
                        nickname = ideas.map { it + avatar }.filterNot { it == nickname }.random()
                    }, modifier = Modifier.testTag("profile-nickname-suggest")) {
                        Icon(Icons.Default.Casino, contentDescription = "닉네임 추천")
                    }
                }) else null,
                singleLine = true,
                enabled = !saving,
                isError = nickname.isNotEmpty() && !valid,
                supportingText = { Text("2~16자 · 다른 사람과 같은 닉네임도 사용할 수 있습니다.") },
                modifier = Modifier.fillMaxWidth().testTag("profile-nickname")
            )
            Text("아바타 선택", style = MaterialTheme.typography.titleMedium)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = when {
                    LocalDensity.current.fontScale >= 1.5f || maxWidth < 270.dp -> 1
                    maxWidth < 320.dp || LocalDensity.current.fontScale > 1.2f -> 2
                    else -> 3
                }
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NicknamePolicy.avatars.chunked(columns).forEach { options ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            options.forEach { option ->
                                val selected = avatar == option
                                val colors = MaterialTheme.colorScheme
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = CardShape,
                                    color = if (selected) colors.primaryContainer else colors.surface,
                                    contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
                                    border = BorderStroke(if (selected) 2.dp else 1.dp,
                                        if (selected) colors.spotlightBlue else colors.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().testTag("profile-avatar-$option")
                                            .selectable(selected, enabled = !saving, role = Role.RadioButton,
                                            onClick = { avatar = option }
                                        ).padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MaskAvatar(option, 38.dp)
                                        Row(verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null,
                                                modifier = Modifier.size(16.dp))
                                            Text(option, style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                            repeat(columns - options.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            PrimaryAction(
                label = if (saving) "저장 중…" else "프로필 저장",
                enabled = valid && !saving,
                onClick = { onSave(NicknamePolicy.normalize(nickname), avatar) },
                modifier = Modifier.fillMaxWidth().testTag("profile-save")
            )
        }
    }
}
