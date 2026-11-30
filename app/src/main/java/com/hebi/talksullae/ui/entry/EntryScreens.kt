package com.hebi.talksullae.ui.entry

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hebi.talksullae.data.RoomDraft
import com.hebi.talksullae.data.RoomInputRules
import com.hebi.talksullae.design.ContentCard
import com.hebi.talksullae.design.PreviewNotice
import com.hebi.talksullae.design.PrimaryAction

@Composable
fun WelcomeScreen(onlineConfigured: Boolean, onContinue: () -> Unit, onInvitePreview: () -> Unit, allowPreview: Boolean = true) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))
            Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(72.dp))
            Text("톡술래", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text("친구와 함께 쓰는 온라인 방", style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center)
            ContentCard {
                Text("모두 같은 방에서", style = MaterialTheme.typography.titleMedium)
                Text("방을 만들고 초대 코드로 친구를 모아 대화하고 익명 추리 게임을 즐겨 보세요.",
                    style = MaterialTheme.typography.bodyMedium)
            }
            PreviewNotice(
                when {
                    onlineConfigured && !allowPreview -> "Google 계정으로 로그인해 친구들과 실제 채팅과 게임을 시작할 수 있습니다."
                    onlineConfigured -> "Google 계정으로 로그인하면 온라인 방을 이용할 수 있습니다. 채팅과 게임은 데모에서 미리 볼 수 있습니다."
                    allowPreview -> "이 빌드는 기기에서 데모를 체험할 수 있습니다."
                    else -> "온라인 로그인에 연결할 수 없습니다. 앱을 업데이트한 뒤 다시 시도해 주세요."
                }
            )
            PrimaryAction(
                label = "시작하기",
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().testTag("welcome-start")
            )
            if (allowPreview) OutlinedButton(
                onClick = onInvitePreview,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("welcome-invite-demo"),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("초대받은 화면 미리보기")
            }
        }
    }
}

@Composable
fun OnboardingScreen(
    onContinueDemo: (String) -> Unit,
    onGoogleSignIn: (() -> Unit)? = null,
    signInBusy: Boolean = false,
    authError: String? = null,
    allowDemo: Boolean = true
) {
    val context = LocalContext.current
    var policyLinkError by rememberSaveable { mutableStateOf(false) }
    var nickname by rememberSaveable { mutableStateOf("게스트") }
    var avatar by rememberSaveable { mutableStateOf("부엉이") }
    val validNickname = nickname.trim().length in 2..16 && !nickname.contains("\n")

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("처음 오셨나요?", style = MaterialTheme.typography.headlineMedium)
            if (allowDemo) {
                Text("닉네임과 아바타를 선택해 UI를 체험해 보세요.", style = MaterialTheme.typography.bodyMedium)
                PreviewNotice("아래 닉네임과 아바타는 기기 내 데모에서 사용합니다.")
            } else {
                Text("Google 로그인 후 실제 닉네임을 설정할 수 있습니다.")
            }
            if (allowDemo) OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it },
                modifier = Modifier.fillMaxWidth().testTag("onboarding-nickname"),
                label = { Text("닉네임") },
                supportingText = { Text("2~16자, 이 기기 화면에서만 사용") },
                isError = !validNickname,
                singleLine = true
            )
            if (allowDemo) Text("기본 아바타", style = MaterialTheme.typography.titleMedium)
            if (allowDemo) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("부엉이", "토끼", "고양이").forEach { choice ->
                    FilterChip(
                        selected = avatar == choice,
                        onClick = { avatar = choice },
                        label = { Text(choice) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("avatar-${choice}")
                    )
                }
            }
            ContentCard {
                Text("온라인 로그인", style = MaterialTheme.typography.titleSmall)
                Text(if (onGoogleSignIn == null) "온라인 로그인에 연결할 수 없습니다."
                     else "Google 계정으로 로그인해 온라인 방을 이용할 수 있습니다.")
                val googleLabel = if (signInBusy) "Google 로그인 진행 중…" else "Google 계정으로 로그인"
                if (allowDemo) {
                    OutlinedButton(
                        onClick = { onGoogleSignIn?.invoke() },
                        enabled = onGoogleSignIn != null && !signInBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("onboarding-google-signin")
                    ) {
                        Text(googleLabel)
                    }
                } else {
                    PrimaryAction(
                        label = googleLabel,
                        onClick = { onGoogleSignIn?.invoke() },
                        enabled = onGoogleSignIn != null && !signInBusy,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding-google-signin")
                    )
                }
                if (!allowDemo) {
                    OutlinedButton(onClick = {
                        policyLinkError = try {
                            context.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/hebi10/TalkSullae/blob/main/docs/privacy-policy.md")))
                            false
                        } catch (_: Exception) { true }
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("onboarding-privacy-policy")) {
                        Text("개인정보처리방침 보기")
                    }
                    if (policyLinkError) Text("정책 문서를 열지 못했습니다. 잠시 후 다시 시도해 주세요.",
                        color = MaterialTheme.colorScheme.error)
                }
                if (authError != null) {
                    Text(authError, color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(4.dp))
            if (allowDemo) PrimaryAction(
                label = "데모로 시작",
                onClick = { onContinueDemo(nickname.trim()) },
                modifier = Modifier.fillMaxWidth().testTag("onboarding-continue"),
                enabled = validNickname
            )
        }
    }
}

@Composable
fun CreateRoomScreen(onCreatePreview: (RoomDraft) -> Unit, onCancel: () -> Unit) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var requiresApproval by rememberSaveable { mutableStateOf(true) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val nameError = RoomInputRules.nameError(name)
    val descriptionError = RoomInputRules.descriptionError(description)
    val valid = nameError == null && descriptionError == null

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("새 방", style = MaterialTheme.typography.headlineMedium)
        PreviewNotice("만든 방은 이 실행 중에만 보이는 로컬 데모입니다. 서버 저장이나 카카오톡 초대가 진행되지 않습니다.")
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; touched = true },
            modifier = Modifier.fillMaxWidth().testTag("create-room-name"),
            label = { Text("방 이름 *") },
            supportingText = {
                Text(if (touched && nameError != null) nameError else "${name.length}/24자")
            },
            isError = touched && nameError != null,
            singleLine = true
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            modifier = Modifier.fillMaxWidth().testTag("create-room-description"),
            label = { Text("설명 (선택)") },
            supportingText = { Text(descriptionError ?: "${description.length}/120자") },
            isError = descriptionError != null,
            minLines = 2,
            maxLines = 4
        )
        ContentCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("가입 시 방장 승인", style = MaterialTheme.typography.titleSmall)
                    Text("초대받은 사용자의 가입 요청을 방장이 승인", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = requiresApproval,
                    onCheckedChange = { requiresApproval = it },
                    modifier = Modifier.testTag("create-room-approval")
                )
            }
        }
        Text("방은 비공개로 설정됩니다. 실제 참여 권한은 서버 연동 후 검증합니다.", style = MaterialTheme.typography.bodySmall)
        PrimaryAction(
            label = "방 미리보기 생성",
            modifier = Modifier.fillMaxWidth().testTag("create-room-submit"),
            enabled = valid,
            onClick = {
                if (RoomInputRules.valid(name, description)) {
                    keyboard?.hide()
                    focus.clearFocus()
                    onCreatePreview(RoomDraft(name.trim(), description.trim(), requiresApproval))
                }
            }
        )
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("취소")
        }
    }
}
